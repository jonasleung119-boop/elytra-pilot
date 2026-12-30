package com.elytrapilot.data;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.control.PilotSounds;
import com.elytrapilot.mixin.FireworkRocketEntityAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

public class FlightTelemetry {
	public static final int HISTORY_SIZE = 60;
	public static final int RADAR_SAMPLES = 36;
	public static final int RADAR_RANGE_BLOCKS = 216; // 6 blocks per sample

	public enum WarningLevel {
		NONE,
		CAUTION,
		WARNING
	}

	public enum FlightMode {
		STANDBY("STBY", 0xFF8AA4B8),
		GLIDE("GLIDE", 0xFF38F5D4),
		CRUISE("CRUISE", 0xFF4CD964),
		BOOST("BOOST", 0xFFFFB020),
		CLIMB("CLIMB", 0xFF56C2FF),
		DIVE("DIVE", 0xFFFF9248),
		FLARE("FLARE", 0xFFE6FF5E),
		STALL("STALL!", 0xFFFF4040),
		TERRAIN("PULL UP!", 0xFFFF2A2A),
		COLLISION("CRASH!", 0xFFFF2233),
		EVADE("FSD EVADE", 0xFFFF6E20),
		TESLA_FSD("TESLA FSD", 0xFF3E9BFF),
		AUTO_LVL("AUTO-LVL", 0xFF66FFAA),
		WP_NAV("WP-NAV", 0xFF69D2FF),
		AP_DUAL("AP-DUAL", 0xFFAA88FF);

		public final String label;
		public final int color;

		FlightMode(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	// Real-time 3D LiDAR building & obstacle scanner
	public final LidarScanner lidar = new LidarScanner();
	public boolean collisionWarning = false;
	private int audioFcwCooldown = 0;

	// Core kinematics (per-second units: 1 tick = 0.05s)
	public boolean flying = false;
	public boolean wearingElytra = false;
	public double x, y, z;
	public double vx, vy, vz;
	public double speedBps = 0;         // true airspeed (blocks/s)
	public double groundSpeedBps = 0;   // horizontal speed (blocks/s)
	public double verticalSpeedBps = 0; // climb/sink rate (blocks/s)
	public double mach = 0;             // fun scaled Mach (speed / 34.0)
	public float pitchDeg = 0;          // positive = nose down in MC? We convert to aviation: +UP, -DOWN!
	public float yawDeg = 0;
	public float headingDeg = 0;        // 0=N, 90=E, 180=S, 270=W
	public float bankDeg = 0;           // simulated roll/bank angle (+right bank, -left bank)
	public float prevBankDeg = 0;
	public float yawRateDps = 0;        // degrees per second
	public float aoaDeg = 0;            // angle of attack between nose and flight vector
	public float flightPathPitchDeg = 0;
	public float flightPathYawDeltaDeg = 0;
	public double glideRatio = 0;       // L:D (horizontal / sink)
	public double gForce = 1.0;
	public double maxG = 1.0;
	public double energyAlt = 0;        // total specific energy (y + v^2 / 2g_eff)

	// Altitude & terrain
	public int aglBlocks = 0;           // height above ground directly underneath
	public int surfaceY = 64;
	public int seaLevel = 63;
	public boolean overWater = false;
	public boolean overLava = false;
	public String altitudeBand = "SURF";

	// Forward Terrain Radar profile
	public final int[] radarHeights = new int[RADAR_SAMPLES];
	public final byte[] radarSurfaceType = new byte[RADAR_SAMPLES]; // 0=solid, 1=water, 2=lava, 3=unloaded
	public int radarImpactSample = -1;
	public double radarImpactDist = -1;
	public double radarImpactSec = -1;

	// Airframe & propulsion
	public int elytraRemaining = 0;
	public int elytraMax = 432;
	public float elytraPct = 100f;
	public boolean elytraBroken = false;
	public int totalRockets = 0;
	public int hotbarRockets = 0;
	public int activeRocketDuration = 0; // tier 1-3
	public boolean boostActive = false;
	public float boostProgress = 0f;     // 0..1 remaining
	public int boostTicksLeft = 0;
	public int boostBurnTier = 0;
	public int boostCooldownHint = 0;
	public int flightDurationTicks = 0;

	// Environment
	public String dimensionId = "minecraft:overworld";
	public String dimensionShort = "OVERWORLD";
	public String biomeName = "Plains";
	public int chunkX, chunkZ;
	public int skyLight = 15;
	public int blockLight = 0;
	public boolean raining = false;
	public boolean thundering = false;
	public String clockText = "12:00";
	public String dayPhase = "DAY";
	public int netherX, netherZ;

	// Waypoint Nav
	public Waypoint activeWaypoint = null;
	public double wpDistance = 0;
	public float wpBearingDeg = 0;
	public float wpRelativeDeg = 0;
	public double wpEtaSec = -1;
	public double wpRequiredGlide = 0;
	public boolean wpCanGlide = false;
	public double wpAltDelta = 0;

	// Warnings & mode
	public FlightMode mode = FlightMode.STANDBY;
	public WarningLevel warningLevel = WarningLevel.NONE;
	public String warningText = "";
	public String cautionText = "";
	public boolean stallWarning = false;
	public boolean terrainWarning = false;
	public boolean sinkRateWarning = false;
	public boolean lowDurabilityWarning = false;
	public boolean bingoFuelWarning = false;

	// Session flight stats
	public boolean sessionActive = false;
	public int sessionTicks = 0;
	public double sessionDistance = 0;
	public double sessionMaxSpeed = 0;
	public double sessionMaxAlt = -999;
	public double sessionMaxG = 1.0;
	public int sessionRocketsUsed = 0;
	public double sessionEfficiency = 0; // blocks per rocket
	public double lastVerticalSpeed = 0;

	// Rolling history sparklines
	public final float[] speedHistory = new float[HISTORY_SIZE];
	public final float[] altHistory = new float[HISTORY_SIZE];
	public final float[] vsiHistory = new float[HISTORY_SIZE];
	public int historyHead = 0;
	private int historyTimer = 0;

	// Debrief toast
	public FlightLogEntry lastDebrief = null;
	public int debriefTicksLeft = 0;

	// Internal tracking
	private double prevVx = 0, prevVy = 0, prevVz = 0;
	private float prevYaw = 0;
	private double prevX = 0, prevY = 0, prevZ = 0;
	private boolean hasPrevPos = false;
	private boolean prevBoostActive = false;
	private int prevTotalRockets = -1;
	private boolean prevWaypointNotified = false;
	private double radarUpdateTimer = 0;
	private int audioTerrainCooldown = 0;
	private int audioStallCooldown = 0;
	private int audioCautionCooldown = 0;

	public void tick(Minecraft mc, boolean autoLevelOn, boolean waypointNavOn, boolean fsdOn, boolean evading) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null) {
			flying = false;
			sessionActive = false;
			hasPrevPos = false;
			return;
		}

		PilotConfig cfg = PilotConfig.get();
		if (debriefTicksLeft > 0) debriefTicksLeft--;
		if (audioTerrainCooldown > 0) audioTerrainCooldown--;
		if (audioStallCooldown > 0) audioStallCooldown--;
		if (audioCautionCooldown > 0) audioCautionCooldown--;
		if (audioFcwCooldown > 0) audioFcwCooldown--;

		boolean wasFlying = flying;
		flying = player.isFallFlying();
		flightDurationTicks = player.getFallFlyingTicks();

		// Position
		x = player.getX();
		y = player.getY();
		z = player.getZ();

		// Velocity (use delta movement, clamped nicely)
		Vec3 vel = player.getDeltaMovement();
		vx = vel.x * 20.0;
		vy = vel.y * 20.0;
		vz = vel.z * 20.0;
		groundSpeedBps = Math.hypot(vx, vz);
		speedBps = Math.sqrt(vx * vx + vy * vy + vz * vz);
		verticalSpeedBps = vy;
		mach = speedBps / 34.0;
		energyAlt = y + (speedBps * speedBps) / (2.0 * 16.0);

		// Angles (convert MC pitch where +XRot is down to aviation where +pitch is UP!)
		yawDeg = player.getYRot();
		pitchDeg = -player.getXRot();
		// Heading: MC yaw 0=South(180°), 90=West(270°), 180=North(0°), -90=East(90°)
		headingDeg = wrap360(yawDeg + 180.0f);

		// Smooth yaw rate & bank angle
		float dYaw = wrap180(yawDeg - prevYaw);
		prevYaw = yawDeg;
		float rawYawRate = dYaw * 20.0f;
		yawRateDps = Mth.lerp(0.28f, yawRateDps, rawYawRate);

		prevBankDeg = bankDeg;
		float targetBank = 0f;
		if (flying) {
			float speedFactor = (float) Mth.clamp(groundSpeedBps / 22.0, 0.35, 1.35);
			targetBank = Mth.clamp(yawRateDps * 0.42f * speedFactor * cfg.cameraBankStrength, -48.0f, 48.0f);
		}
		bankDeg = Mth.lerp(flying ? 0.16f : 0.22f, bankDeg, targetBank);

		// G-Force from acceleration vector
		double ax = (vx - prevVx) * 20.0;
		double ay = (vy - prevVy) * 20.0;
		double az = (vz - prevVz) * 20.0;
		prevVx = vx;
		prevVy = vy;
		prevVz = vz;
		double totalAccel = Math.sqrt(ax * ax + (ay + 12.0) * (ay + 12.0) + az * az);
		double rawG = Mth.clamp(totalAccel / 12.0, 0.0, 9.9);
		gForce = Mth.lerp(0.25, gForce, rawG);
		if (!flying && !sessionActive) {
			gForce = Mth.lerp(0.25, gForce, 1.0);
		}
		if (flying && gForce > maxG) maxG = gForce;

		// Angle of attack & Flight Path Vector
		if (speedBps > 1.5) {
			flightPathPitchDeg = (float) Math.toDegrees(Math.atan2(vy, Math.max(0.01, groundSpeedBps)));
			float velYaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
			flightPathYawDeltaDeg = wrap180(velYaw - yawDeg);
			aoaDeg = pitchDeg - flightPathPitchDeg;
		} else {
			flightPathPitchDeg = pitchDeg;
			flightPathYawDeltaDeg = 0f;
			aoaDeg = 0f;
		}

		// Glide ratio L:D
		if (verticalSpeedBps < -0.25) {
			glideRatio = Mth.clamp(groundSpeedBps / Math.abs(verticalSpeedBps), 0.0, 99.9);
		} else if (groundSpeedBps > 2.0 && verticalSpeedBps >= -0.25) {
			glideRatio = 99.9;
		} else {
			glideRatio = 0.0;
		}

		// Elytra durability
		ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
		wearingElytra = chest.is(Items.ELYTRA);
		if (wearingElytra) {
			elytraMax = chest.getMaxDamage();
			elytraRemaining = Math.max(0, elytraMax - chest.getDamageValue());
			elytraPct = elytraMax > 0 ? (elytraRemaining * 100.0f / elytraMax) : 0f;
			elytraBroken = elytraRemaining <= 1;
		} else {
			elytraMax = 432;
			elytraRemaining = 0;
			elytraPct = 0f;
			elytraBroken = false;
		}

		// Fireworks inventory & active rocket boost
		updateFireworks(player, level);

		// Session tracking & landing debrief
		if (flying && !wasFlying) {
			startFlightSession();
		}
		if (flying && sessionActive) {
			sessionTicks++;
			if (hasPrevPos) {
				double step = Math.hypot(x - prevX, z - prevZ);
				if (step < 30.0) sessionDistance += step;
			}
			if (speedBps > sessionMaxSpeed) sessionMaxSpeed = speedBps;
			if (y > sessionMaxAlt) sessionMaxAlt = y;
			if (gForce > sessionMaxG) sessionMaxG = gForce;
			if (boostActive && !prevBoostActive) {
				sessionRocketsUsed++;
			} else if (prevTotalRockets >= 0 && totalRockets < prevTotalRockets && (boostActive || flightDurationTicks > 2)) {
				// Caught rocket consumption even if entity flashed past
				if (!boostActive) sessionRocketsUsed += (prevTotalRockets - totalRockets);
			}
			sessionEfficiency = sessionRocketsUsed > 0 ? sessionDistance / sessionRocketsUsed : sessionDistance;
			lastVerticalSpeed = verticalSpeedBps;
		}
		if (!flying && wasFlying && sessionActive) {
			finishFlightSession(mc);
		}
		prevBoostActive = boostActive;
		prevTotalRockets = totalRockets;
		prevX = x;
		prevY = y;
		prevZ = z;
		hasPrevPos = true;

		// Environment & terrain directly below
		updateEnvironment(level, player);
		updateGroundClearance(level);

		// Terrain radar profile every 2 ticks
		radarUpdateTimer++;
		if (radarUpdateTimer >= 2 || !wasFlying && flying) {
			radarUpdateTimer = 0;
			updateTerrainRadar(level);
		}

		// Real-time 3D Tesla LiDAR building/obstacle scan
		if (flying || cfg.groundPreview) {
			lidar.scan(level, player, this);
		}

		// Waypoint nav
		updateWaypointNav(mc, cfg);

		// Warnings & GPWS + Tesla FCW
		updateWarnings(mc, cfg);

		// Flight mode label
		updateFlightMode(autoLevelOn, waypointNavOn, fsdOn, evading);

		// Rolling sparklines (sample every 3 ticks = ~9 seconds window)
		historyTimer++;
		if (historyTimer >= 3) {
			historyTimer = 0;
			speedHistory[historyHead] = (float) speedBps;
			altHistory[historyHead] = (float) y;
			vsiHistory[historyHead] = (float) verticalSpeedBps;
			historyHead = (historyHead + 1) % HISTORY_SIZE;
		}
	}

	private void startFlightSession() {
		sessionActive = true;
		sessionTicks = 0;
		sessionDistance = 0;
		sessionMaxSpeed = speedBps;
		sessionMaxAlt = y;
		sessionMaxG = 1.0;
		maxG = 1.0;
		sessionRocketsUsed = 0;
		sessionEfficiency = 0;
		lastVerticalSpeed = verticalSpeedBps;
	}

	private void finishFlightSession(Minecraft mc) {
		sessionActive = false;
		double durSec = sessionTicks / 20.0;
		if (durSec < 1.5 && sessionDistance < 10.0) return;

		double touchVsi = Math.abs(lastVerticalSpeed);
		String rating;
		boolean smooth;
		if (touchVsi < 2.2) {
			rating = "BUTTER!";
			smooth = true;
		} else if (touchVsi < 4.5) {
			rating = "SMOOTH";
			smooth = true;
		} else if (touchVsi < 8.5) {
			rating = "FIRM";
			smooth = true;
		} else {
			rating = "HARD LDG";
			smooth = false;
		}

		FlightLogEntry entry = new FlightLogEntry(
			dimensionShort,
			durSec,
			sessionDistance,
			sessionMaxSpeed,
			sessionMaxAlt < -900 ? y : sessionMaxAlt,
			sessionMaxG,
			sessionRocketsUsed,
			lastVerticalSpeed,
			rating
		);
		lastDebrief = entry;
		debriefTicksLeft = 140; // 7 seconds
		PilotConfig.get().addFlightLog(entry);
		PilotSounds.playLandingRating(mc, smooth);
	}

	private void updateFireworks(LocalPlayer player, ClientLevel level) {
		int total = 0;
		int hotbar = 0;
		int tier = 0;
		int size = player.getInventory().getContainerSize();
		for (int i = 0; i < size; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.FIREWORK_ROCKET)) {
				total += stack.getCount();
				if (i < 9) hotbar += stack.getCount();
				if (tier == 0) {
					Fireworks fw = stack.get(DataComponents.FIREWORKS);
					tier = fw != null ? fw.flightDuration() : 1;
				}
			}
		}
		ItemStack off = player.getOffhandItem();
		if (off.is(Items.FIREWORK_ROCKET)) {
			// Offhand is already inside inventory container size in some versions, guard against double count by reading stack size if needed
			Fireworks fw = off.get(DataComponents.FIREWORKS);
			if (tier == 0) tier = fw != null ? fw.flightDuration() : 1;
		}
		totalRockets = total;
		hotbarRockets = hotbar;
		activeRocketDuration = tier;

		// Active boost detection via attached FireworkRocketEntity
		boostActive = false;
		boostProgress = 0f;
		boostTicksLeft = 0;
		boostBurnTier = 0;
		AABB box = player.getBoundingBox().inflate(6.0);
		List<FireworkRocketEntity> rockets = level.getEntitiesOfClass(FireworkRocketEntity.class, box);
		for (FireworkRocketEntity rocket : rockets) {
			FireworkRocketEntityAccessor acc = (FireworkRocketEntityAccessor) rocket;
			LivingEntity attached = acc.elytrapilot$getAttachedToEntity();
			boolean isMine = attached == player;
			if (!isMine) {
				OptionalInt opt = rocket.getEntityData().get(FireworkRocketEntityAccessor.elytrapilot$getAttachedTargetData());
				if (opt.isPresent() && opt.getAsInt() == player.getId()) {
					isMine = true;
				}
			}
			if (isMine) {
				int life = acc.elytrapilot$getLife();
				int lifetime = acc.elytrapilot$getLifetime();
				ItemStack rocketStack = rocket.getItem();
				Fireworks fw = rocketStack.get(DataComponents.FIREWORKS);
				int durTier = fw != null ? Math.max(1, fw.flightDuration()) : 1;
				// Note: FireworkRocketEntity.lifetime is server-only (0 on client), so derive expected burn ticks from synced flightDuration
				int effectiveLifetime = lifetime > 0 ? lifetime : (durTier * 10 + 15);
				boostActive = true;
				boostTicksLeft = Math.max(0, effectiveLifetime - life);
				boostProgress = Mth.clamp(1.0f - (life / (float) Math.max(1, effectiveLifetime)), 0.05f, 1f);
				boostBurnTier = durTier;
				break;
			}
		}

		// Boost hint when losing energy
		if (flying && !boostActive && speedBps < 14.0 && pitchDeg > -4.0f) {
			boostCooldownHint = 1;
		} else {
			boostCooldownHint = 0;
		}
	}

	private void updateEnvironment(ClientLevel level, LocalPlayer player) {
		ResourceKey<Level> dimKey = level.dimension();
		Identifier dimLoc = dimKey.identifier();
		dimensionId = dimLoc.toString();
		String path = dimLoc.getPath();
		if (path.equals("overworld")) dimensionShort = "OVERWORLD";
		else if (path.equals("the_nether")) dimensionShort = "NETHER";
		else if (path.equals("the_end")) dimensionShort = "THE END";
		else dimensionShort = path.toUpperCase(Locale.ROOT);

		if (path.equals("the_nether")) {
			netherX = Mth.floor(x);
			netherZ = Mth.floor(z);
		} else {
			netherX = Mth.floor(x / 8.0);
			netherZ = Mth.floor(z / 8.0);
		}

		BlockPos pos = player.blockPosition();
		chunkX = pos.getX() >> 4;
		chunkZ = pos.getZ() >> 4;
		raining = level.isRaining();
		thundering = level.isThundering();

		Holder<Biome> biomeHolder = level.getBiome(pos);
		Optional<ResourceKey<Biome>> bKey = biomeHolder.unwrapKey();
		if (bKey.isPresent()) {
			String raw = bKey.get().identifier().getPath();
			biomeName = prettyName(raw);
		} else {
			biomeName = "Unknown";
		}

		skyLight = level.getLightEngine().getLayerListener(LightLayer.SKY).getLightValue(pos);
		blockLight = level.getLightEngine().getLayerListener(LightLayer.BLOCK).getLightValue(pos);

		long clock = Math.floorMod(level.getDefaultClockTime(), 24000L);
		int hours = (int) ((clock / 1000L + 6) % 24);
		int minutes = (int) (((clock % 1000L) * 60L) / 1000L);
		clockText = String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
		if (clock < 12000L) dayPhase = "DAY";
		else if (clock < 13800L) dayPhase = "DUSK";
		else if (clock < 22200L) dayPhase = "NIGHT";
		else dayPhase = "DAWN";

		if (y >= 256) altitudeBand = "STRAT";
		else if (y >= 192) altitudeBand = "CLOUD";
		else if (y >= 115) altitudeBand = "HIGH";
		else if (y >= 55) altitudeBand = "LOW";
		else altitudeBand = "DEEP";
	}

	private void updateGroundClearance(ClientLevel level) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		if (level.hasChunkAt(bx, bz)) {
			int minY = level.getMinY();
			int startY = Math.min(level.getMinY() + level.getHeight() - 1, Mth.floor(y));
			BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos(bx, startY, bz);
			int found = minY;
			overWater = false;
			overLava = false;
			for (int sy = startY; sy >= minY; sy--) {
				mpos.setY(sy);
				FluidState fs = level.getFluidState(mpos);
				if (!fs.isEmpty()) {
					found = sy + 1;
					overWater = fs.isSourceOfType(Fluids.WATER) || fs.getType() == Fluids.FLOWING_WATER || fs.getType() == Fluids.WATER;
					overLava = fs.isSourceOfType(Fluids.LAVA) || fs.getType() == Fluids.FLOWING_LAVA || fs.getType() == Fluids.LAVA;
					break;
				}
				if (!level.getBlockState(mpos).isAir() && level.getBlockState(mpos).isSolid()) {
					found = sy + 1;
					break;
				}
			}
			surfaceY = found;
			aglBlocks = Math.max(0, Mth.floor(y) - surfaceY);
		} else {
			aglBlocks = Math.max(0, Mth.floor(y) - 64);
		}
	}

	private void updateTerrainRadar(ClientLevel level) {
		double rad = Math.toRadians(yawDeg);
		double fwdX = -Math.sin(rad);
		double fwdZ = Math.cos(rad);
		double step = RADAR_RANGE_BLOCKS / (double) RADAR_SAMPLES;
		int minY = level.getMinY();
		int maxY = minY + level.getHeight() - 1;
		boolean isNether = dimensionId.endsWith("the_nether");

		radarImpactSample = -1;
		radarImpactDist = -1;
		radarImpactSec = -1;

		double effHSpeed = Math.max(1.0, groundSpeedBps);
		double slopePerBlock = flying ? (verticalSpeedBps / effHSpeed) : 0.0;

		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < RADAR_SAMPLES; i++) {
			double dist = (i + 1) * step;
			int sx = Mth.floor(x + fwdX * dist);
			int sz = Mth.floor(z + fwdZ * dist);
			if (!level.hasChunkAt(sx, sz)) {
				radarHeights[i] = minY;
				radarSurfaceType[i] = 3; // unloaded
				continue;
			}

			int hy;
			if (isNether) {
				// Scan down from slightly above player in Nether so we don't just hit the roof
				int start = Math.min(maxY - 2, Mth.floor(y) + 28);
				hy = minY;
				mpos.set(sx, start, sz);
				for (int sy = start; sy >= minY; sy--) {
					mpos.setY(sy);
					if (!level.getBlockState(mpos).isAir()) {
						hy = sy + 1;
						break;
					}
				}
			} else {
				hy = level.getHeight(Heightmap.Types.MOTION_BLOCKING, sx, sz);
			}

			mpos.set(sx, Math.max(minY, Math.min(maxY, hy - 1)), sz);
			FluidState fs = level.getFluidState(mpos);
			byte type = 0;
			if (fs.getType() == Fluids.LAVA || fs.getType() == Fluids.FLOWING_LAVA) {
				type = 2;
			} else if (fs.getType() == Fluids.WATER || fs.getType() == Fluids.FLOWING_WATER) {
				type = 1;
			}
			radarHeights[i] = hy;
			radarSurfaceType[i] = type;

			if (flying && radarImpactSample < 0) {
				double projY = y + slopePerBlock * dist;
				if (projY <= hy + 1.0) {
					radarImpactSample = i;
					radarImpactDist = dist;
					radarImpactSec = dist / effHSpeed;
				}
			}
		}
	}

	private void updateWaypointNav(Minecraft mc, PilotConfig cfg) {
		activeWaypoint = cfg.getActiveWaypoint(dimensionId);
		if (activeWaypoint == null) {
			wpDistance = 0;
			wpEtaSec = -1;
			wpCanGlide = false;
			prevWaypointNotified = false;
			return;
		}
		double dx = activeWaypoint.x - x;
		double dy = activeWaypoint.y - y;
		double dz = activeWaypoint.z - z;
		double horiz = Math.hypot(dx, dz);
		wpDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		wpAltDelta = dy;

		// Compute bearing (0=N, 90=E, 180=S, 270=W)
		double mcYawToWp = Math.toDegrees(Math.atan2(-dx, dz));
		wpBearingDeg = wrap360((float) mcYawToWp + 180.0f);
		wpRelativeDeg = wrap180(wpBearingDeg - headingDeg);

		if (groundSpeedBps > 2.0) {
			wpEtaSec = horiz / groundSpeedBps;
		} else {
			wpEtaSec = -1;
		}

		if (dy < -1.0) {
			wpRequiredGlide = horiz / Math.abs(dy);
			wpCanGlide = flying && glideRatio >= wpRequiredGlide * 0.92;
		} else {
			wpRequiredGlide = 999.0;
			wpCanGlide = false;
		}

		// Arrival ping
		if (wpDistance < 18.0 && !prevWaypointNotified) {
			prevWaypointNotified = true;
			PilotSounds.playWaypointReached(mc);
			if (mc.player != null) {
				mc.player.sendOverlayMessage(Component.literal("§b[PILOT] §fArrived at waypoint §e" + activeWaypoint.name));
			}
		} else if (wpDistance > 30.0) {
			prevWaypointNotified = false;
		}
	}

	private void updateWarnings(Minecraft mc, PilotConfig cfg) {
		stallWarning = false;
		terrainWarning = false;
		sinkRateWarning = false;
		lowDurabilityWarning = false;
		bingoFuelWarning = false;
		collisionWarning = false;
		warningLevel = WarningLevel.NONE;
		warningText = "";
		cautionText = "";

		if (!flying) return;

		// Tesla LiDAR Forward Collision Warning (Buildings, walls, towers, cliffs)
		if (cfg.lidarCollisionAlerts && lidar.risk == LidarScanner.CollisionRisk.CRITICAL) {
			collisionWarning = true;
		}

		if (!cfg.gpwsWarnings && !cfg.lidarCollisionAlerts) return;

		// Terrain ahead / ground closure warning
		if (cfg.gpwsWarnings) {
			if ((radarImpactSec > 0 && radarImpactSec < 2.2 && aglBlocks < 55) || (aglBlocks < 14 && verticalSpeedBps < -8.0)) {
				terrainWarning = true;
			} else if (aglBlocks < 24 && verticalSpeedBps < -11.5) {
				sinkRateWarning = true;
			}
			// Stall warning (climbing too steeply at low airspeed)
			if (speedBps < 9.5 && pitchDeg > 12.0f && !boostActive && aglBlocks > 6) {
				stallWarning = true;
			}
		}

		// Durability / fuel cautions
		if (wearingElytra && elytraPct <= 12.0f) {
			lowDurabilityWarning = true;
		}
		if (totalRockets <= 3) {
			bingoFuelWarning = true;
		}

		if (collisionWarning) {
			warningLevel = WarningLevel.WARNING;
			String kind = lidar.threatKind.shortName;
			warningText = String.format(Locale.ROOT, "CRASH! %s %.0fm (%.1fs)", kind, lidar.frontCenterDist, lidar.ttcSec);
			if (audioFcwCooldown <= 0) {
				audioFcwCooldown = 8; // rapid Tesla FCW chime
				PilotSounds.playCollisionFcw(mc);
			}
		} else if (terrainWarning) {
			warningLevel = WarningLevel.WARNING;
			warningText = "PULL UP! TERRAIN";
			if (audioTerrainCooldown <= 0) {
				audioTerrainCooldown = 14;
				PilotSounds.playTerrainWarning(mc);
			}
		} else if (stallWarning) {
			warningLevel = WarningLevel.WARNING;
			warningText = "STALL — NOSE DOWN";
			if (audioStallCooldown <= 0) {
				audioStallCooldown = 18;
				PilotSounds.playStallWarning(mc);
			}
		} else if (sinkRateWarning) {
			warningLevel = WarningLevel.WARNING;
			warningText = "SINK RATE — FLARE";
			if (audioTerrainCooldown <= 0) {
				audioTerrainCooldown = 20;
				PilotSounds.playStallWarning(mc);
			}
		}

		if (cfg.lidarCollisionAlerts && !collisionWarning && lidar.risk == LidarScanner.CollisionRisk.CAUTION) {
			if (warningLevel == WarningLevel.NONE) warningLevel = WarningLevel.CAUTION;
			cautionText = String.format(Locale.ROOT, "%s AHEAD %.0fm", lidar.threatKind.shortName, lidar.frontCenterDist);
			if (audioCautionCooldown <= 0) {
				audioCautionCooldown = 36;
				PilotSounds.playCaution(mc);
			}
		} else if (lowDurabilityWarning) {
			if (warningLevel == WarningLevel.NONE) warningLevel = WarningLevel.CAUTION;
			cautionText = "ELYTRA LOW (" + elytraRemaining + ")";
			if (audioCautionCooldown <= 0) {
				audioCautionCooldown = 120;
				PilotSounds.playCaution(mc);
			}
		} else if (bingoFuelWarning) {
			if (warningLevel == WarningLevel.NONE) warningLevel = WarningLevel.CAUTION;
			cautionText = totalRockets == 0 ? "NO ROCKETS" : "LOW FUEL (" + totalRockets + ")";
		} else if (overLava && aglBlocks < 32) {
			if (warningLevel == WarningLevel.NONE) warningLevel = WarningLevel.CAUTION;
			cautionText = "LAVA BELOW";
		}
	}

	private void updateFlightMode(boolean autoLevelOn, boolean waypointNavOn, boolean fsdOn, boolean evading) {
		if (!flying) {
			mode = FlightMode.STANDBY;
		} else if (fsdOn && evading) {
			mode = FlightMode.EVADE;
		} else if (collisionWarning) {
			mode = FlightMode.COLLISION;
		} else if (terrainWarning) {
			mode = FlightMode.TERRAIN;
		} else if (stallWarning) {
			mode = FlightMode.STALL;
		} else if (fsdOn) {
			mode = FlightMode.TESLA_FSD;
		} else if (autoLevelOn && waypointNavOn && activeWaypoint != null) {
			mode = FlightMode.AP_DUAL;
		} else if (waypointNavOn && activeWaypoint != null) {
			mode = FlightMode.WP_NAV;
		} else if (autoLevelOn) {
			mode = FlightMode.AUTO_LVL;
		} else if (boostActive) {
			mode = FlightMode.BOOST;
		} else if (aglBlocks <= 12 && verticalSpeedBps < -1.0) {
			mode = FlightMode.FLARE;
		} else if (verticalSpeedBps > 4.0) {
			mode = FlightMode.CLIMB;
		} else if (verticalSpeedBps < -12.0) {
			mode = FlightMode.DIVE;
		} else if (speedBps > 24.0) {
			mode = FlightMode.CRUISE;
		} else {
			mode = FlightMode.GLIDE;
		}
	}

	public float getInterpolatedBank(float partialTick) {
		return Mth.lerp(partialTick, prevBankDeg, bankDeg);
	}

	public static float wrap360(float deg) {
		deg %= 360.0f;
		if (deg < 0f) deg += 360.0f;
		return deg;
	}

	public static float wrap180(float deg) {
		deg %= 360.0f;
		if (deg >= 180.0f) deg -= 360.0f;
		if (deg < -180.0f) deg += 360.0f;
		return deg;
	}

	public static String cardinal(float heading) {
		String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
		int idx = Math.round(wrap360(heading) / 45.0f) % 8;
		return dirs[idx];
	}

	public static String formatTime(double seconds) {
		if (seconds < 0 || Double.isNaN(seconds) || Double.isInfinite(seconds)) return "--:--";
		int s = (int) Math.round(seconds);
		int m = s / 60;
		s %= 60;
		if (m >= 60) {
			int h = m / 60;
			m %= 60;
			return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
		}
		return String.format(Locale.ROOT, "%02d:%02d", m, s);
	}

	private static String prettyName(String raw) {
		String[] parts = raw.split("_");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (p.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(p.charAt(0)));
			if (p.length() > 1) sb.append(p.substring(1));
		}
		return sb.toString();
	}
}
