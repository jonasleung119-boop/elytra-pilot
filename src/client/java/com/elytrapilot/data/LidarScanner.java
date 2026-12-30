package com.elytrapilot.data;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Real-time 3D LiDAR obstacle & building crash detector for Elytra Pilot.
 * Performs forward 3D cone raycasting + 360-degree perimeter scanning to detect
 * buildings, walls, cliffs, trees, ceilings, and nearby entities, compute Time-To-Collision (TTC),
 * and solve optimal open escape corridors for Tesla-style FSD Auto-Evade.
 */
public class LidarScanner {
	public static final double FORWARD_RANGE = 76.0;
	public static final double PERIMETER_RANGE = 46.0;
	public static final int RING_RAYS = 36; // 10-degree resolution

	public enum CollisionRisk {
		CLEAR,
		CAUTION,
		CRITICAL
	}

	public enum ObstacleKind {
		NONE("CLEAR"),
		BUILDING("BLDG"),
		WALL("WALL"),
		TREE("TREE"),
		TERRAIN("TERRAIN"),
		CEILING("ROOF");

		public final String shortName;

		ObstacleKind(String shortName) {
			this.shortName = shortName;
		}
	}

	public static final class LidarPoint {
		public final float right;   // meters right of aircraft (+right, -left)
		public final float forward; // meters ahead of aircraft (+fwd, -behind)
		public final float up;      // meters above aircraft (+up, -below)
		public final float dist;
		public final ObstacleKind kind;
		public final boolean verticalWall;
		public final boolean inPath;

		public LidarPoint(float right, float forward, float up, float dist, ObstacleKind kind, boolean verticalWall, boolean inPath) {
			this.right = right;
			this.forward = forward;
			this.up = up;
			this.dist = dist;
			this.kind = kind;
			this.verticalWall = verticalWall;
			this.inPath = inPath;
		}
	}

	public static final class EntityBlip {
		public final float right;
		public final float forward;
		public final float dist;
		public final boolean hostileOrPlayer;

		public EntityBlip(float right, float forward, float dist, boolean hostileOrPlayer) {
			this.right = right;
			this.forward = forward;
			this.dist = dist;
			this.hostileOrPlayer = hostileOrPlayer;
		}
	}

	// Scan results
	public final List<LidarPoint> points = new ArrayList<>(64);
	public final List<EntityBlip> entityBlips = new ArrayList<>(16);

	public CollisionRisk risk = CollisionRisk.CLEAR;
	public ObstacleKind threatKind = ObstacleKind.NONE;
	public double frontCenterDist = FORWARD_RANGE;
	public double leftClearDist = PERIMETER_RANGE;
	public double rightClearDist = PERIMETER_RANGE;
	public double upClearDist = PERIMETER_RANGE;
	public double ttcSec = 99.0;

	// Threat screen-relative angles for HUD target lock bracket
	public float threatYawDeltaDeg = 0f;
	public float threatPitchDeltaDeg = 0f;
	public boolean hasThreatTarget = false;

	// Escape corridor solver output for Tesla FSD Auto-Evade
	public boolean needsEvade = false;
	public float evadeYawOffsetDeg = 0f;
	public float evadePitchOffsetDeg = 0f;
	public String evadeActionLabel = "";

	public void scan(ClientLevel level, LocalPlayer player, FlightTelemetry telemetry) {
		points.clear();
		entityBlips.clear();

		risk = CollisionRisk.CLEAR;
		threatKind = ObstacleKind.NONE;
		frontCenterDist = FORWARD_RANGE;
		leftClearDist = PERIMETER_RANGE;
		rightClearDist = PERIMETER_RANGE;
		upClearDist = PERIMETER_RANGE;
		ttcSec = 99.0;
		hasThreatTarget = false;
		needsEvade = false;
		evadeYawOffsetDeg = 0f;
		evadePitchOffsetDeg = 0f;
		evadeActionLabel = "";

		if (level == null || player == null) return;

		Vec3 eye = player.getEyePosition();
		double yawRad = Math.toRadians(telemetry.yawDeg);
		// Horizontal forward and right unit vectors (Minecraft: yaw 0 -> +Z, yaw 90 -> -X)
		double fwdX = -Math.sin(yawRad);
		double fwdZ = Math.cos(yawRad);
		// Right vector = cross(fwd, UP) = (-fwdZ, 0, fwdX)
		double rightX = -fwdZ;
		double rightZ = fwdX;

		// Use velocity pitch when flying fast so rays look down the true flight corridor
		float basePitch = telemetry.flying && telemetry.speedBps > 6.0
			? Mth.clamp(telemetry.flightPathPitchDeg, -35f, 35f)
			: Mth.clamp(telemetry.pitchDeg, -35f, 35f);

		// 1. Forward 3D High-Resolution Collision Cone (7 yaw columns x 3 pitch rows = 21 rays)
		float[] coneYaws = {-28f, -18f, -9f, 0f, 9f, 18f, 28f};
		float[] conePitches = {-8f, 0f, 9f};

		double minCenterDist = FORWARD_RANGE;
		ObstacleKind bestThreatKind = ObstacleKind.NONE;
		float bestThreatYaw = 0f;
		float bestThreatPitch = 0f;
		boolean foundThreat = false;

		for (float dYaw : coneYaws) {
			for (float dPitch : conePitches) {
				Vec3 dir = directionFromAviation(telemetry.yawDeg + dYaw, basePitch + dPitch);
				BlockHitResult hit = raycast(level, player, eye, dir, FORWARD_RANGE);
				if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
					Vec3 loc = hit.getLocation();
					double dist = loc.distanceTo(eye);
					boolean vertical = hit.getDirection().getAxis().isHorizontal();
					ObstacleKind kind = classifyHit(level, hit);
					boolean inCorePath = Math.abs(dYaw) <= 10f && Math.abs(dPitch) <= 9f;

					Vec3 rel = loc.subtract(eye);
					float pRight = (float) (rel.x * rightX + rel.z * rightZ);
					float pFwd = (float) (rel.x * fwdX + rel.z * fwdZ);
					float pUp = (float) rel.y;
					points.add(new LidarPoint(pRight, pFwd, pUp, (float) dist, kind, vertical, inCorePath));

					// Ignore shallow far ground hits if not actually descending into them
					boolean dangerousHit = inCorePath && (vertical || dPitch >= -2f || dist < 24.0);
					if (dangerousHit && dist < minCenterDist) {
						minCenterDist = dist;
						bestThreatKind = kind;
						bestThreatYaw = dYaw;
						bestThreatPitch = dPitch;
						foundThreat = true;
					}
				}
			}
		}

		// 2. 360-degree Horizontal Perimeter LiDAR Ring (36 rays @ 10° spacing)
		for (int i = 0; i < RING_RAYS; i++) {
			float relAngle = i * (360f / RING_RAYS);
			if (relAngle > 180f) relAngle -= 360f;
			// Skip tight forward cone already scanned at higher precision
			if (Math.abs(relAngle) <= 25f) continue;

			Vec3 dir = directionFromAviation(telemetry.yawDeg + relAngle, 0f);
			BlockHitResult hit = raycast(level, player, eye, dir, PERIMETER_RANGE);
			if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
				Vec3 loc = hit.getLocation();
				double dist = loc.distanceTo(eye);
				boolean vertical = hit.getDirection().getAxis().isHorizontal();
				ObstacleKind kind = classifyHit(level, hit);
				Vec3 rel = loc.subtract(eye);
				float pRight = (float) (rel.x * rightX + rel.z * rightZ);
				float pFwd = (float) (rel.x * fwdX + rel.z * fwdZ);
				points.add(new LidarPoint(pRight, pFwd, (float) rel.y, (float) dist, kind, vertical, false));

				if (relAngle < -30f && relAngle > -120f && dist < leftClearDist) {
					leftClearDist = dist;
				} else if (relAngle > 30f && relAngle < 120f && dist < rightClearDist) {
					rightClearDist = dist;
				}
			}
		}

		// Also check vertical clearance directly above + slightly forward
		BlockHitResult upHit = raycast(level, player, eye, directionFromAviation(telemetry.yawDeg, 55f), PERIMETER_RANGE);
		if (upHit != null && upHit.getType() == HitResult.Type.BLOCK) {
			upClearDist = upHit.getLocation().distanceTo(eye);
		}

		// 3. Scan nearby living entities for FSD blips
		AABB box = player.getBoundingBox().inflate(PERIMETER_RANGE, 24.0, PERIMETER_RANGE);
		List<Entity> nearby = level.getEntities(player, box, e -> e instanceof LivingEntity && e.isAlive());
		for (Entity e : nearby) {
			Vec3 rel = e.position().subtract(player.position());
			double dist = rel.length();
			if (dist > PERIMETER_RANGE || dist < 1.0) continue;
			float pRight = (float) (rel.x * rightX + rel.z * rightZ);
			float pFwd = (float) (rel.x * fwdX + rel.z * fwdZ);
			boolean isPlayer = e instanceof net.minecraft.world.entity.player.Player;
			entityBlips.add(new EntityBlip(pRight, pFwd, (float) dist, isPlayer));
		}

		// 4. Compute TTC & Collision Risk
		frontCenterDist = minCenterDist;
		threatKind = bestThreatKind;
		threatYawDeltaDeg = bestThreatYaw;
		threatPitchDeltaDeg = bestThreatPitch;
		hasThreatTarget = foundThreat;

		double closingSpeed = telemetry.flying ? Math.max(8.0, telemetry.speedBps) : Math.max(1.0, telemetry.speedBps);
		ttcSec = (frontCenterDist < FORWARD_RANGE - 0.5) ? (frontCenterDist / closingSpeed) : 99.0;

		if (foundThreat) {
			if ((telemetry.flying && (ttcSec < 1.65 || frontCenterDist < 22.0)) || (!telemetry.flying && frontCenterDist < 12.0)) {
				risk = CollisionRisk.CRITICAL;
			} else if ((telemetry.flying && (ttcSec < 3.0 || frontCenterDist < 42.0)) || (!telemetry.flying && frontCenterDist < 24.0)) {
				risk = CollisionRisk.CAUTION;
			}
		}

		// 5. Solve Optimal Escape Corridor when approaching an obstacle/building!
		if (foundThreat && (risk != CollisionRisk.CLEAR || frontCenterDist < 44.0)) {
			needsEvade = true;
			solveEscapeCorridor(level, player, eye, telemetry.yawDeg, basePitch);
		}
	}

	private void solveEscapeCorridor(ClientLevel level, LocalPlayer player, Vec3 eye, float yawDeg, float basePitch) {
		// Candidate corridors: {yawOffsetDeg, pitchOffsetDeg, preferenceBonus, label}
		double[] cYaw =   { -24,  24, -44,  44,   0, -24,  24 };
		double[] cPitch = {   2,   2,   2,   2,  24,  18,  18 };
		double[] cBonus = { 4.5, 4.5, 2.0, 2.0, 3.5, 2.5, 2.5 };
		String[] cLabel = {
			"← EVADE LEFT",
			"EVADE RIGHT →",
			"← HARD LEFT",
			"HARD RIGHT →",
			"▲ CLIMB OVER",
			"↖ CLIMB LEFT",
			"↗ CLIMB RIGHT"
		};

		double bestScore = -1.0;
		int bestIdx = 4; // default climb over

		for (int i = 0; i < cYaw.length; i++) {
			float testYaw = yawDeg + (float) cYaw[i];
			float testPitch = Mth.clamp(basePitch + (float) cPitch[i], -15f, 38f);
			// Probe 3 rays (center + +/-6 deg) to make sure corridor is wide enough for wingspan!
			double d0 = rayDist(level, player, eye, directionFromAviation(testYaw, testPitch), 54.0);
			double dL = rayDist(level, player, eye, directionFromAviation(testYaw - 6f, testPitch), 54.0);
			double dR = rayDist(level, player, eye, directionFromAviation(testYaw + 6f, testPitch), 54.0);
			double minClear = Math.min(d0, Math.min(dL, dR));
			double score = minClear + cBonus[i];
			// Small penalty for climbing if ceiling overhead is close
			if (cPitch[i] > 10 && upClearDist < 14.0) {
				score -= 22.0;
			}
			if (score > bestScore) {
				bestScore = score;
				bestIdx = i;
			}
		}

		evadeYawOffsetDeg = (float) cYaw[bestIdx];
		evadePitchOffsetDeg = (float) cPitch[bestIdx];
		evadeActionLabel = cLabel[bestIdx];
	}

	private static double rayDist(ClientLevel level, LocalPlayer player, Vec3 from, Vec3 dir, double range) {
		BlockHitResult hit = raycast(level, player, from, dir, range);
		if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
			return hit.getLocation().distanceTo(from);
		}
		return range;
	}

	private static BlockHitResult raycast(ClientLevel level, LocalPlayer player, Vec3 from, Vec3 dir, double range) {
		Vec3 to = from.add(dir.scale(range));
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
	}

	/**
	 * Converts Minecraft yaw + aviation pitch (+UP, -DOWN) into a unit direction vector.
	 */
	private static Vec3 directionFromAviation(float mcYawDeg, float aviationPitchDeg) {
		double yawRad = Math.toRadians(mcYawDeg);
		double pitchRad = Math.toRadians(aviationPitchDeg);
		double cosP = Math.cos(pitchRad);
		double dx = -Math.sin(yawRad) * cosP;
		double dy = Math.sin(pitchRad);
		double dz = Math.cos(yawRad) * cosP;
		return new Vec3(dx, dy, dz);
	}

	private static ObstacleKind classifyHit(ClientLevel level, BlockHitResult hit) {
		if (hit.getDirection() == Direction.DOWN) {
			return ObstacleKind.CEILING;
		}
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();

		if (id.contains("leaves") || id.contains("log") || id.contains("wood") || id.contains("bamboo")) {
			return ObstacleKind.TREE;
		}
		if (id.contains("brick") || id.contains("plank") || id.contains("concrete") || id.contains("glass")
			|| id.contains("quartz") || id.contains("iron") || id.contains("copper") || id.contains("terracotta")
			|| id.contains("wool") || id.contains("slab") || id.contains("stair") || id.contains("pillar")
			|| id.contains("smooth_stone") || id.contains("polished") || id.contains("cobblestone")
			|| id.contains("wall") || id.contains("fence") || id.contains("lantern") || id.contains("prismarine")
			|| id.contains("purpur") || id.contains("obsidian") || id.contains("blackstone")) {
			return ObstacleKind.BUILDING;
		}
		if (hit.getDirection().getAxis().isHorizontal()) {
			return ObstacleKind.WALL;
		}
		return ObstacleKind.TERRAIN;
	}
}
