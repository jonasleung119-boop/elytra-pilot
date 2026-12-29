package com.elytrapilot.control;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public class AutopilotController {
	public boolean autoLevelEnabled = false;
	public boolean waypointNavEnabled = false;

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

	public void tick(Minecraft mc, FlightTelemetry telemetry) {
		LocalPlayer player = mc.player;
		PilotConfig cfg = PilotConfig.get();
		if (player == null || !telemetry.flying) {
			currentCameraRollRad = 0f;
			return;
		}

		// Smooth Auto-Level / Best-Glide pitch stabilizer
		if (autoLevelEnabled) {
			float targetPitchAviation = cfg.autoLevelTargetPitch;
			// Stall protection: gently nose down if speed drops too low
			if (telemetry.speedBps < 11.5 && !telemetry.boostActive) {
				targetPitchAviation = -18.0f;
			} else if (telemetry.terrainWarning) {
				// Terrain pull-up cue
				targetPitchAviation = 18.0f;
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

		// Smooth Waypoint Heading Hold yaw steering
		if (waypointNavEnabled) {
			Waypoint wp = telemetry.activeWaypoint;
			if (wp != null && telemetry.wpDistance > 14.0) {
				float yawDiff = FlightTelemetry.wrap180(telemetry.wpRelativeDeg);
				float maxTurn = cfg.autopilotTurnRate;
				if (Math.abs(yawDiff) > 0.25f) {
					float step = Mth.clamp(yawDiff * 0.12f, -maxTurn, maxTurn);
					player.setYRot(player.getYRot() + step);
				}
			}
		}
	}

	public void updateCameraRoll(FlightTelemetry telemetry, float partialTick) {
		PilotConfig cfg = PilotConfig.get();
		if (!cfg.cameraBankEnabled || !telemetry.flying) {
			currentCameraRollRad = 0f;
			return;
		}
		// Right turn (+bankDeg) -> tilt camera right wing down (-Z rotation)
		float deg = telemetry.getInterpolatedBank(partialTick);
		currentCameraRollRad = (float) Math.toRadians(-deg);
	}
}
