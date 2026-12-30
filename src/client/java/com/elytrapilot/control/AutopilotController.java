package com.elytrapilot.control;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.LidarScanner;
import com.elytrapilot.data.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutopilotController {
	public boolean autoLevelEnabled = false;
	public boolean waypointNavEnabled = false;
	public boolean teslaFsdEnabled = false;

	// Tesla FSD live state
	public float lockedHeadingDeg = 0f;
	public boolean evadingObstacle = false;
	public String evadeStatusText = "";
	public float steeringCurve = 0f; // -1 (hard left) .. +1 (hard right) for Tesla blue path rails
	private int evadeHoldTicks = 0;
	private float heldEvadeYawOffset = 0f;
	private float heldEvadePitchOffset = 0f;
	private int autoBoostCooldown = 0;

	private static volatile float currentCameraRollRad = 0f;

	public static float getCameraRollRad() {
		return currentCameraRollRad;
	}

	public static void setCameraRollRad(float rad) {
		currentCameraRollRad = rad;
	}

	public void toggleAutoLevel(Minecraft mc) {
		autoLevelEnabled = !autoLevelEnabled;
		PilotSounds.playAutopilotToggle(mc, autoLevelEnabled);
	}

	public void toggleWaypointNav(Minecraft mc) {
		waypointNavEnabled = !waypointNavEnabled;
		PilotSounds.playAutopilotToggle(mc, waypointNavEnabled);
	}

	public void toggleTeslaFsd(Minecraft mc, FlightTelemetry telemetry) {
		teslaFsdEnabled = !teslaFsdEnabled;
		if (teslaFsdEnabled) {
			lockedHeadingDeg = telemetry.headingDeg;
			evadingObstacle = false;
			evadeHoldTicks = 0;
			PilotSounds.playTeslaEngage(mc);
		} else {
			evadingObstacle = false;
			evadeHoldTicks = 0;
			evadeStatusText = "";
			PilotSounds.playTeslaDisengage(mc);
		}
	}

	public void disengageAll(Minecraft mc) {
		boolean wasFsd = teslaFsdEnabled;
		autoLevelEnabled = false;
		waypointNavEnabled = false;
		teslaFsdEnabled = false;
		evadingObstacle = false;
		evadeHoldTicks = 0;
		evadeStatusText = "";
		if (wasFsd) {
			PilotSounds.playTeslaDisengage(mc);
		}
	}

	public void tick(Minecraft mc, FlightTelemetry telemetry) {
		LocalPlayer player = mc.player;
		PilotConfig cfg = PilotConfig.get();
		if (autoBoostCooldown > 0) autoBoostCooldown--;

		if (player == null || !telemetry.flying) {
			currentCameraRollRad = 0f;
			evadingObstacle = false;
			evadeHoldTicks = 0;
			evadeStatusText = "";
			steeringCurve = Mth.lerp(0.25f, steeringCurve, 0f);
			return;
		}

		// =====================================================================
		// TESLA FSD AUTOPILOT (Autosteer + Waypoint Nav + LiDAR Building Evade + Auto-Boost)
		// =====================================================================
		if (teslaFsdEnabled) {
			LidarScanner lidar = telemetry.lidar;
			float desiredYawDelta = 0f;
			float desiredPitchAviation = cfg.autoLevelTargetPitch;

			// 1. Base lateral guidance: Waypoint Nav or Locked Heading Hold
			Waypoint wp = telemetry.activeWaypoint;
			if (wp != null && telemetry.wpDistance > 16.0) {
				desiredYawDelta = FlightTelemetry.wrap180(telemetry.wpRelativeDeg);
			} else {
				desiredYawDelta = FlightTelemetry.wrap180(lockedHeadingDeg - telemetry.headingDeg);
			}

			// 2. Base vertical guidance: Cruise Glide + Altitude/Stall Floor
			if (telemetry.speedBps < 12.5 && !telemetry.boostActive) {
				desiredPitchAviation = -16.0f; // gather airspeed
			} else if (telemetry.aglBlocks < 18 && !telemetry.stallWarning) {
				desiredPitchAviation = 12.0f; // maintain safe ground floor
			} else if (wp != null && telemetry.wpAltDelta > 18.0 && telemetry.boostActive) {
				desiredPitchAviation = 14.0f; // climb smoothly toward higher waypoint while boosting
			}

			// 3. Active LiDAR Building / Wall / Cliff Avoidance (Tesla AEB / Smart Evade)
			if (cfg.teslaAutoEvade && lidar.needsEvade && lidar.risk != LidarScanner.CollisionRisk.CLEAR) {
				evadingObstacle = true;
				evadeHoldTicks = lidar.risk == LidarScanner.CollisionRisk.CRITICAL ? 18 : 10;
				heldEvadeYawOffset = lidar.evadeYawOffsetDeg;
				heldEvadePitchOffset = lidar.evadePitchOffsetDeg;
				evadeStatusText = lidar.evadeActionLabel;
			} else if (evadeHoldTicks > 0) {
				// Once forward corridor is wide open again, finish clearing in 3 ticks so FSD smoothly rejoins course
				if (lidar.frontCenterDist > 48.0 && evadeHoldTicks > 3) {
					evadeHoldTicks = 3;
				}
				evadeHoldTicks--;
				evadingObstacle = true;
				if (evadeHoldTicks == 0) {
					evadingObstacle = false;
					evadeStatusText = "";
				}
			} else {
				evadingObstacle = false;
				evadeStatusText = "";
			}

			if (evadingObstacle) {
				desiredYawDelta = heldEvadeYawOffset;
				desiredPitchAviation = Mth.clamp(telemetry.pitchDeg + heldEvadePitchOffset * 0.55f, -12.0f, 34.0f);
			} else if (telemetry.terrainWarning) {
				desiredPitchAviation = 22.0f;
			}

			// 4. Apply smooth Tesla-style steering & pitch
			float turnCap = evadingObstacle ? Math.max(5.5f, cfg.autopilotTurnRate * 1.9f) : cfg.autopilotTurnRate;
			float pitchCap = evadingObstacle ? Math.max(4.5f, cfg.autopilotPitchRate * 1.75f) : cfg.autopilotPitchRate;

			float yawStep = 0f;
			if (Math.abs(desiredYawDelta) > 0.2f) {
				float gain = evadingObstacle ? 0.24f : 0.13f;
				yawStep = Mth.clamp(desiredYawDelta * gain, -turnCap, turnCap);
				player.setYRot(player.getYRot() + yawStep);
			}

			float targetXRot = -desiredPitchAviation;
			float curXRot = player.getXRot();
			float pitchDiff = targetXRot - curXRot;
			if (Math.abs(pitchDiff) > 0.08f) {
				float pGain = evadingObstacle ? 0.24f : 0.16f;
				float pStep = Mth.clamp(pitchDiff * pGain, -pitchCap, pitchCap);
				player.setXRot(Mth.clamp(curXRot + pStep, -82.0f, 82.0f));
			}

			// Smoothly drive visual Tesla Blue FSD Path Rails curvature
			float targetCurve = Mth.clamp(desiredYawDelta / 30.0f, -1.0f, 1.0f);
			steeringCurve = Mth.lerp(0.22f, steeringCurve, targetCurve);

			// 5. Optional Tesla Auto-Boost Cruise (uses firework rocket automatically when low energy or climbing over building)
			boolean needClimbThrust = evadingObstacle && heldEvadePitchOffset >= 12f && telemetry.speedBps < 20.0;
			boolean needCruiseThrust = telemetry.speedBps < Math.min(18.5, cfg.teslaCruiseSpeedBps * 0.68) && telemetry.aglBlocks < 180;
			if (cfg.teslaAutoBoost && !telemetry.boostActive && autoBoostCooldown <= 0 && (needClimbThrust || needCruiseThrust)) {
				if (tryFireworkBoost(mc, player)) {
					autoBoostCooldown = 50; // 2.5s safe cooldown
				}
			}
			return;
		}

		// =====================================================================
		// CLASSIC AUTOPILOT MODES (Auto-Level [J] & Waypoint Heading [K])
		// =====================================================================
		evadingObstacle = false;
		evadeStatusText = "";
		float visualCurve = Mth.clamp(telemetry.yawRateDps / 55.0f, -1.0f, 1.0f);

		if (autoLevelEnabled) {
			float targetPitchAviation = cfg.autoLevelTargetPitch;
			if (telemetry.speedBps < 11.5 && !telemetry.boostActive) {
				targetPitchAviation = -18.0f;
			} else if (telemetry.terrainWarning || telemetry.collisionWarning) {
				targetPitchAviation = 20.0f;
			}
			float targetXRot = -targetPitchAviation;
			float curXRot = player.getXRot();
			float diff = targetXRot - curXRot;
			float maxStep = cfg.autopilotPitchRate;
			if (Math.abs(diff) > 0.08f) {
				float step = Mth.clamp(diff * 0.16f, -maxStep, maxStep);
				player.setXRot(Mth.clamp(curXRot + step, -85.0f, 85.0f));
			}
		}

		if (waypointNavEnabled) {
			Waypoint wp = telemetry.activeWaypoint;
			if (wp != null && telemetry.wpDistance > 14.0) {
				float yawDiff = FlightTelemetry.wrap180(telemetry.wpRelativeDeg);
				float maxTurn = cfg.autopilotTurnRate;
				if (Math.abs(yawDiff) > 0.25f) {
					float step = Mth.clamp(yawDiff * 0.12f, -maxTurn, maxTurn);
					player.setYRot(player.getYRot() + step);
				}
				visualCurve = Mth.clamp(yawDiff / 32.0f, -1.0f, 1.0f);
			}
		}

		steeringCurve = Mth.lerp(0.20f, steeringCurve, visualCurve);
	}

	private boolean tryFireworkBoost(Minecraft mc, LocalPlayer player) {
		if (mc.gameMode == null) return false;
		// Check offhand first
		if (player.getOffhandItem().is(Items.FIREWORK_ROCKET)) {
			mc.gameMode.useItem(player, InteractionHand.OFF_HAND);
			return true;
		}
		// Check mainhand
		if (player.getMainHandItem().is(Items.FIREWORK_ROCKET)) {
			mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
			return true;
		}
		// Check hotbar slots 0..8 — switch cleanly, boost, keep slot selected so player sees rocket count
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(Items.FIREWORK_ROCKET)) {
				player.getInventory().setSelectedSlot(slot);
				mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
				return true;
			}
		}
		return false;
	}

	public void updateCameraRoll(FlightTelemetry telemetry, float partialTick) {
		PilotConfig cfg = PilotConfig.get();
		if (!cfg.cameraBankEnabled || !telemetry.flying) {
			currentCameraRollRad = 0f;
			return;
		}
		float deg = telemetry.getInterpolatedBank(partialTick);
		currentCameraRollRad = (float) Math.toRadians(-deg);
	}
}
