package com.elytrapilot.render;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.control.AutopilotController;
import com.elytrapilot.data.FlightLogEntry;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.Waypoint;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.Locale;

import static com.elytrapilot.render.HudDrawUtils.*;

public class PilotHudRenderer {
	private ItemStack elytraIcon;
	private ItemStack rocketIcon;

	private ItemStack getElytraIcon() {
		if (elytraIcon == null) elytraIcon = new ItemStack(Items.ELYTRA);
		return elytraIcon;
	}

	private ItemStack getRocketIcon() {
		if (rocketIcon == null) rocketIcon = new ItemStack(Items.FIREWORK_ROCKET);
		return rocketIcon;
	}

	private final FlightTelemetry telemetry;
	private final AutopilotController autopilot;
	private int pulseTick = 0;

	public PilotHudRenderer(FlightTelemetry telemetry, AutopilotController autopilot) {
		this.telemetry = telemetry;
		this.autopilot = autopilot;
	}

	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		if (mc.gui.hud.isHidden()) return;
		// Hide HUD while another GUI screen is open (e.g. Pilot Console manages its own visuals)
		if (mc.gui.screen() != null) return;

		PilotConfig cfg = PilotConfig.get();
		if (!cfg.hudEnabled || cfg.layoutMode == PilotConfig.LayoutMode.OFF) return;

		// Keep camera roll updated every rendered frame
		float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
		autopilot.updateCameraRoll(telemetry, partialTick);

		pulseTick++;
		Font font = mc.font;
		int sw = g.guiWidth();
		int sh = g.guiHeight();

		// Always draw debrief toast after touchdown if active
		if (cfg.showDebriefToast && telemetry.debriefTicksLeft > 0 && telemetry.lastDebrief != null) {
			drawDebriefToast(g, font, sw, sh, telemetry.lastDebrief, cfg.panelOpacity);
		}

		// Show flight HUD only while gliding OR when groundPreview is toggled on
		if (!telemetry.flying && !cfg.groundPreview) return;

		int cx = sw / 2;
		int cy = sh / 2;

		switch (cfg.layoutMode) {
			case MINIMAL -> renderMinimal(g, font, sw, sh, cx, cy, cfg);
			case COMPACT -> renderCompact(g, font, sw, sh, cx, cy, cfg, partialTick);
			case TESLA -> renderTeslaMode(g, font, sw, sh, cx, cy, cfg, partialTick);
			case FULL -> renderFull(g, font, sw, sh, cx, cy, cfg, partialTick);
			case OFF -> { }
		}
	}

	private void renderMinimal(GuiGraphicsExtractor g, Font font, int sw, int sh, int cx, int cy, PilotConfig cfg) {
		if (cfg.showArtificialHorizon) {
			drawArtificialHorizon(g, font, cx, cy, 56, cfg, 0f, false);
		}
		if (cfg.showCompass) {
			drawCompassTape(g, font, cx, 8, 150, cfg);
		}
		TeslaFsdRenderer.drawForwardCollisionOverlay(g, font, sw, sh, telemetry, autopilot, cfg, pulseTick);
		drawMiniStrip(g, font, cx, sh - 49, cfg);
		drawWarningBanner(g, font, cx, cy + 56, cfg);
	}

	private void renderCompact(GuiGraphicsExtractor g, Font font, int sw, int sh, int cx, int cy, PilotConfig cfg, float partialTick) {
		float bank = cfg.cameraBankEnabled ? telemetry.getInterpolatedBank(partialTick) : 0f;
		if (cfg.showCompass) drawCompassTape(g, font, cx, 6, 176, cfg);
		if (cfg.showArtificialHorizon) drawArtificialHorizon(g, font, cx, cy, 66, cfg, bank, true);
		if (cfg.showSpeedTape) drawSpeedTape(g, font, cx - 96, cy - 52, 42, 104, cfg);
		if (cfg.showAltitudeTape) drawAltitudeTape(g, font, cx + 54, cy - 52, 44, 104, cfg);
		if (cfg.showAirframeBoard) drawAirframeBoard(g, font, 6, sh - 78, 114, 72, cfg);
		if (cfg.showTerrainRadar) drawTerrainRadarBoard(g, font, sw - 128, sh - 78, 122, 72, cfg);
		TeslaFsdRenderer.drawForwardCollisionOverlay(g, font, sw, sh, telemetry, autopilot, cfg, pulseTick);
		drawWarningBanner(g, font, cx, cy + 62, cfg);
		if (cfg.showCrosshairInfo) drawBottomQuickTelemetry(g, font, cx, sh - 49, cfg);
	}

	private void renderTeslaMode(GuiGraphicsExtractor g, Font font, int sw, int sh, int cx, int cy, PilotConfig cfg, float partialTick) {
		float bank = cfg.cameraBankEnabled ? telemetry.getInterpolatedBank(partialTick) : 0f;

		// Left: Full-height Tesla FSD 3D Corridor & LiDAR Building Detection Touchscreen
		int fsdW = Math.min(156, Math.max(128, sw / 4));
		int fsdH = Math.min(254, sh - 16);
		int fsdY = Math.max(6, (sh - fsdH) / 2);
		TeslaFsdRenderer.drawTeslaLidarBoard(g, font, 6, fsdY, fsdW, fsdH, telemetry, autopilot, cfg, pulseTick, true);

		// Top-Center: Sleek Tesla Navigation & Autopilot Card
		int navW = Math.min(212, sw - fsdW - 148);
		if (navW >= 130) {
			TeslaFsdRenderer.drawTeslaNavCard(g, font, cx + 12, 6, navW, telemetry, autopilot, cfg);
		}

		// Center: Clean Horizon + FPV + Forward Collision Building Lock Bracket
		if (cfg.showArtificialHorizon) {
			drawArtificialHorizon(g, font, cx, cy, 62, cfg, bank, true);
		}
		if (cfg.showAltitudeTape) {
			drawAltitudeTape(g, font, cx + 64, cy - 52, 44, 104, cfg);
		}

		// Right Column: Compact Flight Computer (top) + Terrain Radar (bottom)
		if (cfg.showNavBoard) {
			drawNavBoard(g, font, sw - 134, 6, 128, Math.min(134, sh / 2 + 4), cfg);
		}
		if (cfg.showTerrainRadar) {
			drawTerrainRadarBoard(g, font, sw - 134, sh - 86, 128, 80, cfg);
		}

		// Forward Collision Warning screen glow, target bracket & EVADE banner
		TeslaFsdRenderer.drawForwardCollisionOverlay(g, font, sw, sh, telemetry, autopilot, cfg, pulseTick);
		drawWarningBanner(g, font, cx, cy + 66, cfg);
		if (cfg.showCrosshairInfo) {
			drawBottomQuickTelemetry(g, font, cx, sh - 49, cfg);
		}
	}

	private void renderFull(GuiGraphicsExtractor g, Font font, int sw, int sh, int cx, int cy, PilotConfig cfg, float partialTick) {
		float bank = cfg.cameraBankEnabled ? telemetry.getInterpolatedBank(partialTick) : 0f;

		// 1. Heading / Compass Tape (Top-Center)
		if (cfg.showCompass) {
			drawCompassTape(g, font, cx, 6, Math.min(200, sw - 260), cfg);
		}

		// 2. Center Primary Flight Display: Artificial Horizon, Pitch Ladder, FPV, Flight Director
		if (cfg.showArtificialHorizon) {
			drawArtificialHorizon(g, font, cx, cy, 74, cfg, bank, true);
		}

		// 3. Airspeed Tape (Left of PFD)
		if (cfg.showSpeedTape) {
			drawSpeedTape(g, font, cx - 108, cy - 58, 44, 116, cfg);
		}

		// 4. Altitude Tape + VSI + Glide Ratio (Right of PFD)
		if (cfg.showAltitudeTape) {
			drawAltitudeTape(g, font, cx + 64, cy - 58, 46, 116, cfg);
		}

		// 5. Top-Left Board: Flight Mode, Autopilot & Rolling Sparklines
		int topLeftH = Math.min(122, sh / 2 - 4);
		if (cfg.showTelemetryGraphs) {
			drawTelemetryBoard(g, font, 6, 6, 124, topLeftH, cfg);
		}

		// 5b. Mid-Left Board: Tesla FSD 3D LiDAR Building Detector (fits cleanly between Top-Left and Bottom-Left!)
		if (cfg.showTeslaLidar) {
			int lidarTop = cfg.showTelemetryGraphs ? (6 + topLeftH + 4) : 6;
			int lidarBottom = cfg.showAirframeBoard ? (sh - 86 - 4) : (sh - 6);
			int lidarH = lidarBottom - lidarTop;
			if (lidarH >= 90) {
				TeslaFsdRenderer.drawTeslaLidarBoard(g, font, 6, lidarTop, 124, lidarH, telemetry, autopilot, cfg, pulseTick, false);
			}
		}

		// 6. Top-Right Board: Navigation, Flight Computer & Waypoint Tracker
		if (cfg.showNavBoard) {
			drawNavBoard(g, font, sw - 134, 6, 128, Math.min(138, sh / 2 + 8), cfg);
		}

		// 7. Bottom-Left Board: Airframe, Elytra HP, Rockets, Active Boost, G-Force
		if (cfg.showAirframeBoard) {
			drawAirframeBoard(g, font, 6, sh - 86, 124, 80, cfg);
		}

		// 8. Bottom-Right Board: Forward Terrain Profile Radar & Environment Strip
		if (cfg.showTerrainRadar) {
			drawTerrainRadarBoard(g, font, sw - 134, sh - 86, 128, 80, cfg);
		} else if (cfg.showEnvironmentStrip) {
			drawEnvironmentOnlyBoard(g, font, sw - 134, sh - 42, 128, 36, cfg);
		}

		// Tesla Forward Collision Warning (FCW) screen-edge glow, target bracket & EVADE banner
		TeslaFsdRenderer.drawForwardCollisionOverlay(g, font, sw, sh, telemetry, autopilot, cfg, pulseTick);

		// Warning / Caution Banner & Center Quick Info
		drawWarningBanner(g, font, cx, cy + 68, cfg);
		if (cfg.showCrosshairInfo) {
			drawBottomQuickTelemetry(g, font, cx, sh - 49, cfg);
		}
	}

	// =========================================================================
	// BOARD 1: HEADING / COMPASS TAPE
	// =========================================================================
	private void drawCompassTape(GuiGraphicsExtractor g, Font font, int cx, int y, int width, PilotConfig cfg) {
		width = Math.max(120, width);
		int x = cx - width / 2;
		int h = 24;
		drawPanel(g, x, y, width, h, cfg.panelOpacity * 0.85f, COLOR_CYAN);

		g.enableScissor(x + 2, y + 1, x + width - 2, y + h - 1);
		float pxPerDeg = 1.9f;
		int hdgInt = Math.round(telemetry.headingDeg);
		int startDeg = hdgInt - Math.round(width / (2f * pxPerDeg)) - 10;
		int endDeg = hdgInt + Math.round(width / (2f * pxPerDeg)) + 10;

		for (int d = (startDeg / 5) * 5; d <= endDeg; d += 5) {
			float delta = d - telemetry.headingDeg;
			int tx = Math.round(cx + delta * pxPerDeg);
			if (tx < x || tx > x + width) continue;
			int norm = Math.floorMod(d, 360);
			if (norm % 45 == 0) {
				g.fill(tx, y + h - 8, tx + 1, y + h - 1, COLOR_CYAN);
				String lbl = FlightTelemetry.cardinal(norm);
				drawScaledCenteredText(g, font, lbl, tx + 0.5f, y + 4, 0.72f,
					norm == 0 ? COLOR_AMBER : COLOR_WHITE, false);
			} else if (norm % 15 == 0) {
				g.fill(tx, y + h - 6, tx + 1, y + h - 1, 0xAA8EC8D8);
				drawScaledCenteredText(g, font, String.valueOf(norm), tx + 0.5f, y + 5, 0.58f, COLOR_LABEL, false);
			} else {
				g.fill(tx, y + h - 4, tx + 1, y + h - 1, 0x557CA5B8);
			}
		}

		// Waypoint Bearing Bug
		if (telemetry.activeWaypoint != null) {
			float rel = FlightTelemetry.wrap180(telemetry.wpBearingDeg - telemetry.headingDeg);
			int bx = Math.round(cx + rel * pxPerDeg);
			int clampedBx = Mth.clamp(bx, x + 6, x + width - 6);
			int bugCol = telemetry.activeWaypoint.color != 0 ? telemetry.activeWaypoint.color : COLOR_AMBER;
			g.fill(clampedBx - 3, y + h - 5, clampedBx + 3, y + h - 1, bugCol);
			drawScaledCenteredText(g, font, "▼", clampedBx, y + 1, 0.62f, bugCol, false);
		}
		g.disableScissor();

		// Center lubber line & boxed heading readout
		g.fill(cx - 14, y + h, cx + 14, y + h + 10, 0xE6061018);
		g.outline(cx - 14, y + h, 28, 10, COLOR_CYAN);
		String hdgStr = String.format(Locale.ROOT, "%03d°", Math.floorMod(Math.round(telemetry.headingDeg), 360));
		drawScaledCenteredText(g, font, hdgStr, cx + 0.5f, y + h + 2.5f, 0.68f, COLOR_WHITE, false);
		g.fill(cx, y + h - 5, cx + 1, y + h, COLOR_AMBER);
	}

	// =========================================================================
	// BOARD 2: ARTIFICIAL HORIZON / PITCH LADDER / FPV / FLIGHT DIRECTOR
	// =========================================================================
	private void drawArtificialHorizon(GuiGraphicsExtractor g, Font font, int cx, int cy, int halfSize, PilotConfig cfg, float bankDeg, boolean fullDetails) {
		int pad = halfSize;
		int left = cx - pad;
		int top = cy - pad + 8;
		int right = cx + pad;
		int bottom = cy + pad - 8;

		g.enableScissor(left, top, right, bottom);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		// Horizon rotates opposite to camera bank
		pose.rotate((float) Math.toRadians(-bankDeg));

		float pxPerDeg = 1.65f;
		// Pitch ladder lines (aviation pitch: + is UP, so positive pitch pushes horizon DOWN!)
		for (int p = -80; p <= 80; p += 10) {
			float dy = (telemetry.pitchDeg - p) * pxPerDeg;
			if (Math.abs(dy) > pad + 18) continue;
			int iy = Math.round(dy);

			if (p == 0) {
				// Horizon line
				g.fill(-pad, iy, -14, iy + 1, 0xCC38F5D4);
				g.fill(14, iy, pad, iy + 1, 0xCC38F5D4);
				drawScaledText(g, font, "0", -pad + 4, iy - 6, 0.55f, COLOR_CYAN, false);
				drawScaledRightText(g, font, "0", pad - 4, iy - 6, 0.55f, COLOR_CYAN, false);
			} else if (p > 0) {
				// Positive climb rungs (solid cyan)
				int w = (p % 20 == 0) ? 30 : 22;
				int col = 0xAA38F5D4;
				g.fill(-w, iy, -10, iy + 1, col);
				g.fill(10, iy, w, iy + 1, col);
				g.fill(-w, iy, -w + 1, iy + 4, col);
				g.fill(w - 1, iy, w, iy + 4, col);
				if (fullDetails) {
					drawScaledRightText(g, font, "+" + p, -w - 2, iy - 2, 0.52f, 0xCC38F5D4, false);
					drawScaledText(g, font, "+" + p, w + 2, iy - 2, 0.52f, 0xCC38F5D4, false);
				}
			} else {
				// Negative dive rungs (dashed amber)
				int w = (p % 20 == 0) ? 30 : 22;
				int col = 0xAAFFB020;
				drawDashedHLine(g, -w, -10, iy, 4, 2, col);
				drawDashedHLine(g, 10, w, iy, 4, 2, col);
				g.fill(-w, iy - 3, -w + 1, iy + 1, col);
				g.fill(w - 1, iy - 3, w, iy + 1, col);
				if (fullDetails) {
					drawScaledRightText(g, font, String.valueOf(p), -w - 2, iy - 2, 0.52f, 0xCCFFB020, false);
					drawScaledText(g, font, String.valueOf(p), w + 2, iy - 2, 0.52f, 0xCCFFB020, false);
				}
			}
		}

		// Optimal glide pitch reference dashed line (-2.5°)
		if (fullDetails && (autopilot.autoLevelEnabled || telemetry.flying)) {
			int optY = Math.round((telemetry.pitchDeg - cfg.autoLevelTargetPitch) * pxPerDeg);
			if (Math.abs(optY) < pad - 6) {
				drawDashedHLine(g, -18, 18, optY, 3, 3, 0x664CD964);
			}
		}

		pose.popMatrix();
		g.disableScissor();

		// Fixed aircraft nose reference symbol (W-wings)
		g.fill(cx - 16, cy, cx - 6, cy + 1, COLOR_AMBER);
		g.fill(cx + 6, cy, cx + 16, cy + 1, COLOR_AMBER);
		g.fill(cx - 6, cy, cx - 5, cy + 3, COLOR_AMBER);
		g.fill(cx + 5, cy, cx + 6, cy + 3, COLOR_AMBER);
		g.fill(cx - 1, cy - 1, cx + 1, cy + 1, COLOR_AMBER);

		// Flight Path Vector (FPV) reticle — shows actual direction of velocity!
		if (cfg.showFpvReticle && telemetry.speedBps > 2.5) {
			float fpvX = cx + Mth.clamp(telemetry.flightPathYawDeltaDeg * 1.4f, -pad + 12, pad - 12);
			float fpvY = cy + Mth.clamp((telemetry.pitchDeg - telemetry.flightPathPitchDeg) * pxPerDeg, -pad + 14, pad - 14);
			int ix = Math.round(fpvX);
			int iy = Math.round(fpvY);
			int fcol = telemetry.stallWarning ? COLOR_RED : COLOR_GREEN;
			g.outline(ix - 3, iy - 3, 6, 6, fcol);
			g.fill(ix - 7, iy, ix - 3, iy + 1, fcol);
			g.fill(ix + 3, iy, ix + 7, iy + 1, fcol);
			g.fill(ix, iy - 6, ix + 1, iy - 3, fcol);
		}

		// Flight Director Cue toward active waypoint
		if (cfg.showFlightDirector && telemetry.activeWaypoint != null) {
			float fdYawErr = FlightTelemetry.wrap180(telemetry.wpRelativeDeg);
			float fdX = cx + Mth.clamp(fdYawErr * 1.1f, -pad + 8, pad - 8);
			double horiz = Math.max(1.0, Math.hypot(telemetry.activeWaypoint.x - telemetry.x, telemetry.activeWaypoint.z - telemetry.z));
			float targetPitch = (float) Math.toDegrees(Math.atan2(telemetry.wpAltDelta, horiz));
			float fdY = cy + Mth.clamp((telemetry.pitchDeg - targetPitch) * pxPerDeg, -pad + 12, pad - 12);
			int fdCol = 0xCCFF66FF;
			int ix = Math.round(fdX);
			int iy = Math.round(fdY);
			g.fill(ix - 6, iy, ix + 6, iy + 1, fdCol);
			g.fill(ix, iy - 6, ix + 1, iy + 6, fdCol);
		}

		// Bank angle indicator arc & numeric at top of horizon
		if (fullDetails && Math.abs(bankDeg) > 1.2f) {
			String bankStr = String.format(Locale.ROOT, "%s%.0f°", bankDeg > 0 ? "R" : "L", Math.abs(bankDeg));
			drawScaledCenteredText(g, font, bankStr, cx, top - 1, 0.58f, Math.abs(bankDeg) > 35 ? COLOR_AMBER : COLOR_CYAN, true);
		}
		// Subtle pitch angle pill just below PFD
		if (fullDetails) {
			String pitchStr = String.format(Locale.ROOT, "PITCH %+.1f°", telemetry.pitchDeg);
			drawScaledCenteredText(g, font, pitchStr, cx, bottom + 2, 0.56f, COLOR_LABEL, true);
		}
	}

	// =========================================================================
	// BOARD 3: AIRSPEED TAPE (LEFT)
	// =========================================================================
	private void drawSpeedTape(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		drawPanel(g, x, y, w, h, cfg.panelOpacity * 0.85f, COLOR_CYAN);
		drawScaledCenteredText(g, font, "SPD " + cfg.speedUnit.shortLabel, x + w * 0.5f, y + 3, 0.56f, COLOR_CYAN, false);

		int tapeTop = y + 11;
		int tapeBot = y + h - 22;
		int tapeMid = (tapeTop + tapeBot) / 2;
		double factor = cfg.speedUnit.factor;
		double curSpd = telemetry.speedBps * factor;
		double pxPerUnit = (cfg.speedUnit == PilotConfig.SpeedUnit.KMH) ? 1.15 : (cfg.speedUnit == PilotConfig.SpeedUnit.KNOTS ? 1.85 : 2.8);
		int majorStep = (cfg.speedUnit == PilotConfig.SpeedUnit.KMH) ? 20 : (cfg.speedUnit == PilotConfig.SpeedUnit.KNOTS ? 10 : 5);
		int minorStep = majorStep / 5;
		if (minorStep < 1) minorStep = 1;

		// Stall & Overspeed color strip along right edge of tape
		g.enableScissor(x + 1, tapeTop, x + w - 1, tapeBot);
		double stallVal = 9.5 * factor;
		double overVal = 38.0 * factor;
		int stallY = Mth.clamp(tapeMid + (int) Math.round((curSpd - stallVal) * pxPerUnit), tapeTop, tapeBot);
		int overY = Mth.clamp(tapeMid + (int) Math.round((curSpd - overVal) * pxPerUnit), tapeTop, tapeBot);
		if (stallY < tapeBot) {
			g.fill(x + w - 3, stallY, x + w - 1, tapeBot, 0xCCFF3A3A);
		}
		if (overY > tapeTop) {
			g.fill(x + w - 3, tapeTop, x + w - 1, overY, 0xCCFFB020);
		}
		if (overY < stallY) {
			g.fill(x + w - 3, overY, x + w - 1, stallY, 0xAA4CD964);
		}

		int minTick = Math.max(0, (int) Math.floor((curSpd - 80) / minorStep) * minorStep);
		int maxTick = (int) Math.ceil((curSpd + 80) / minorStep) * minorStep;
		for (int v = minTick; v <= maxTick; v += minorStep) {
			int ty = tapeMid + (int) Math.round((curSpd - v) * pxPerUnit);
			if (ty < tapeTop - 4 || ty > tapeBot + 4) continue;
			if (v % majorStep == 0) {
				g.fill(x + w - 8, ty, x + w - 3, ty + 1, COLOR_WHITE);
				drawScaledRightText(g, font, String.valueOf(v), x + w - 10, ty - 2, 0.56f, COLOR_LABEL, false);
			} else {
				g.fill(x + w - 6, ty, x + w - 3, ty + 1, 0x66FFFFFF);
			}
		}
		g.disableScissor();

		// Boxed current speed readout
		int spdCol = telemetry.stallWarning ? COLOR_RED : (telemetry.speedBps > 38.0 ? COLOR_AMBER : COLOR_WHITE);
		g.fill(x - 2, tapeMid - 7, x + w - 2, tapeMid + 7, 0xEE061018);
		g.outline(x - 2, tapeMid - 7, w, 14, telemetry.stallWarning ? COLOR_RED : COLOR_CYAN);
		drawScaledCenteredText(g, font, String.format(Locale.ROOT, "%.1f", curSpd), x + w * 0.5f - 2, tapeMid - 2.5f, 0.72f, spdCol, false);

		// Bottom strip: Mach, GS, AoA
		g.fill(x + 1, tapeBot, x + w - 1, tapeBot + 1, borderColor(COLOR_CYAN, 70));
		drawKV(g, font, x + 3, x + w - 3, tapeBot + 3, "M", String.format(Locale.ROOT, "%.2f", telemetry.mach), 0.55f, COLOR_BLUE);
		drawKV(g, font, x + 3, x + w - 3, tapeBot + 9, "GS", String.format(Locale.ROOT, "%.0f", telemetry.groundSpeedBps * factor), 0.55f, COLOR_WHITE);
		int aoaCol = Math.abs(telemetry.aoaDeg) > 25 ? COLOR_AMBER : COLOR_CYAN;
		drawKV(g, font, x + 3, x + w - 3, tapeBot + 15, "AOA", String.format(Locale.ROOT, "%+.0f°", telemetry.aoaDeg), 0.55f, aoaCol);
	}

	// =========================================================================
	// BOARD 4: ALTITUDE TAPE + VSI + AGL + GLIDE RATIO (RIGHT)
	// =========================================================================
	private void drawAltitudeTape(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		int accent = telemetry.terrainWarning ? COLOR_RED : COLOR_CYAN;
		drawPanel(g, x, y, w, h, cfg.panelOpacity * 0.85f, accent);
		drawScaledCenteredText(g, font, "ALT MSL", x + w * 0.5f, y + 3, 0.56f, accent, false);

		int tapeTop = y + 11;
		int tapeBot = y + h - 22;
		int tapeMid = (tapeTop + tapeBot) / 2;
		double curAlt = telemetry.y;
		double pxPerBlock = 1.6;

		g.enableScissor(x + 1, tapeTop, x + w - 1, tapeBot);
		// Ground surface hatch marker on tape
		int surfY = tapeMid + (int) Math.round((curAlt - telemetry.surfaceY) * pxPerBlock);
		if (surfY < tapeBot) {
			g.fill(x + 1, Math.max(tapeTop, surfY), x + 5, tapeBot, telemetry.overLava ? 0xCCFF5B1F : (telemetry.overWater ? 0xCC2D7EE0 : 0xAA3CB371));
		}

		int minTick = (int) Math.floor((curAlt - 60) / 5.0) * 5;
		int maxTick = (int) Math.ceil((curAlt + 60) / 5.0) * 5;
		for (int v = minTick; v <= maxTick; v += 5) {
			int ty = tapeMid + (int) Math.round((curAlt - v) * pxPerBlock);
			if (ty < tapeTop - 4 || ty > tapeBot + 4) continue;
			if (v % 20 == 0) {
				g.fill(x + 3, ty, x + 9, ty + 1, COLOR_WHITE);
				drawScaledText(g, font, String.valueOf(v), x + 11, ty - 2, 0.56f, COLOR_LABEL, false);
			} else if (v % 10 == 0) {
				g.fill(x + 3, ty, x + 7, ty + 1, 0xAAFFFFFF);
			} else {
				g.fill(x + 3, ty, x + 5, ty + 1, 0x55FFFFFF);
			}
		}
		g.disableScissor();

		// Vertical Speed micro-bar along right edge
		float vsiNorm = Mth.clamp((float) telemetry.verticalSpeedBps / 25.0f, -1f, 1f);
		int vsiLen = Math.round(vsiNorm * ((tapeBot - tapeTop) * 0.46f));
		int vsiCol = telemetry.verticalSpeedBps < -12 ? COLOR_RED : (telemetry.verticalSpeedBps > 0 ? COLOR_GREEN : COLOR_CYAN);
		g.fill(x + w - 3, tapeMid, x + w - 1, tapeMid - vsiLen, vsiCol);

		// Boxed current altitude readout
		g.fill(x + 2, tapeMid - 7, x + w + 2, tapeMid + 7, 0xEE061018);
		g.outline(x + 2, tapeMid - 7, w, 14, accent);
		drawScaledCenteredText(g, font, String.format(Locale.ROOT, "%.0f", curAlt), x + w * 0.5f + 2, tapeMid - 2.5f, 0.72f, COLOR_WHITE, false);

		// Bottom strip: AGL, VSI, Glide Ratio L:D
		g.fill(x + 1, tapeBot, x + w - 1, tapeBot + 1, borderColor(accent, 70));
		int aglCol = telemetry.aglBlocks < 15 ? COLOR_RED : (telemetry.aglBlocks < 35 ? COLOR_AMBER : COLOR_GREEN);
		drawKV(g, font, x + 3, x + w - 3, tapeBot + 3, "AGL", telemetry.aglBlocks + "m", 0.55f, aglCol);
		drawKV(g, font, x + 3, x + w - 3, tapeBot + 9, "VS", String.format(Locale.ROOT, "%+.1f", telemetry.verticalSpeedBps), 0.55f, vsiCol);
		String ldStr = telemetry.glideRatio >= 99.0 ? "INF" : String.format(Locale.ROOT, "%.1f", telemetry.glideRatio);
		drawKV(g, font, x + 3, x + w - 3, tapeBot + 15, "L:D", ldStr, 0.55f, COLOR_CYAN);
	}

	// =========================================================================
	// BOARD 5: FLIGHT MODE, AUTOPILOT & LIVE SPARKLINE GRAPHS (TOP-LEFT)
	// =========================================================================
	private void drawTelemetryBoard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		int accent = telemetry.mode.color;
		drawPanel(g, x, y, w, h, cfg.panelOpacity, accent);
		drawPanelHeader(g, font, x, y, w, "FLT TELEMETRY", telemetry.mode.label, accent);

		// Autopilot & Tesla FSD toggle pills
		int py = y + 15;
		int pw = (w - 14) / 3;
		drawPill(g, font, x + 4, py, pw, 10, "FSD[B]", TeslaFsdRenderer.TESLA_BLUE, autopilot.teslaFsdEnabled);
		drawPill(g, font, x + 7 + pw, py, pw, 10, "LVL[J]", COLOR_GREEN, autopilot.autoLevelEnabled);
		drawPill(g, font, x + 10 + pw * 2, py, pw, 10, "NAV[K]", COLOR_BLUE, autopilot.waypointNavEnabled);

		// Quick key hints & energy alt
		int ry = py + 13;
		drawKV(g, font, x + 4, x + w - 4, ry, "ENERGY ALT", String.format(Locale.ROOT, "%.0fm", telemetry.energyAlt), 0.60f, COLOR_WHITE);
		ry += 8;
		drawKV(g, font, x + 4, x + w - 4, ry, "TURN RATE", String.format(Locale.ROOT, "%+.0f°/s", telemetry.yawRateDps), 0.60f, COLOR_CYAN);
		ry += 9;

		// 3 Live Rolling Sparklines (Speed, Altitude, VSI)
		int availH = (y + h - 4) - ry;
		int graphH = Math.max(18, (availH - 6) / 3);
		float spdMax = 50.0f;
		float altMin = Math.min(telemetry.surfaceY - 10, (float) telemetry.y - 30);
		float altMax = Math.max(altMin + 60f, (float) telemetry.y + 30);

		double factor = cfg.speedUnit.factor;
		drawSparkline(
			g, font, x + 4, ry, w - 8, graphH,
			telemetry.speedHistory, telemetry.historyHead,
			0f, spdMax, COLOR_CYAN,
			"SPEED", String.format(Locale.ROOT, "%.1f %s", telemetry.speedBps * factor, cfg.speedUnit.shortLabel),
			false
		);
		ry += graphH + 3;
		drawSparkline(
			g, font, x + 4, ry, w - 8, graphH,
			telemetry.altHistory, telemetry.historyHead,
			altMin, altMax, COLOR_GREEN,
			"ALT", String.format(Locale.ROOT, "%.0fm", telemetry.y),
			false
		);
		ry += graphH + 3;
		if (ry + 14 <= y + h) {
			drawSparkline(
				g, font, x + 4, ry, w - 8, Math.max(14, (y + h - 4) - ry),
				telemetry.vsiHistory, telemetry.historyHead,
				-25f, 25f, COLOR_AMBER,
				"VSI", String.format(Locale.ROOT, "%+.1f", telemetry.verticalSpeedBps),
				true
			);
		}
	}

	// =========================================================================
	// BOARD 6: NAVIGATION, FLIGHT COMPUTER & WAYPOINT TRACKER (TOP-RIGHT)
	// =========================================================================
	private void drawNavBoard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		drawPanel(g, x, y, w, h, cfg.panelOpacity, COLOR_BLUE);
		drawPanelHeader(g, font, x, y, w, "NAV / FMC", telemetry.dimensionShort, COLOR_BLUE);

		int ry = y + 15;
		// Coordinates
		drawKV(g, font, x + 4, x + w - 4, ry, "POS",
			String.format(Locale.ROOT, "%d / %d / %d", Math.round(telemetry.x), Math.round(telemetry.y), Math.round(telemetry.z)),
			0.62f, COLOR_WHITE);
		ry += 8;
		String dimRatioLbl = telemetry.dimensionId.endsWith("the_nether") ? "OW X/Z" : "NTH X/Z";
		String ratioVal = telemetry.dimensionId.endsWith("the_nether")
			? String.format(Locale.ROOT, "%d / %d", Math.round(telemetry.x * 8), Math.round(telemetry.z * 8))
			: String.format(Locale.ROOT, "%d / %d", telemetry.netherX, telemetry.netherZ);
		drawKV(g, font, x + 4, x + w - 4, ry, dimRatioLbl, ratioVal, 0.58f, COLOR_PURPLE);
		ry += 8;
		drawKV(g, font, x + 4, x + w - 4, ry, "BIOME", trim(telemetry.biomeName, 17), 0.58f, COLOR_CYAN);
		ry += 8;
		drawKV(g, font, x + 4, x + w - 4, ry, "HDG",
			String.format(Locale.ROOT, "%03d° %s", Math.floorMod(Math.round(telemetry.headingDeg), 360), FlightTelemetry.cardinal(telemetry.headingDeg)),
			0.60f, COLOR_WHITE);
		ry += 9;

		// Divider: Trip Flight Computer
		g.fill(x + 3, ry, x + w - 3, ry + 1, borderColor(COLOR_BLUE, 75));
		ry += 3;
		drawScaledText(g, font, "FLIGHT COMPUTER", x + 4, ry, 0.55f, COLOR_BLUE, false);
		drawScaledRightText(g, font, FlightTelemetry.formatTime(telemetry.sessionTicks / 20.0), x + w - 4, ry, 0.55f, COLOR_WHITE, false);
		ry += 7;
		double factor = cfg.speedUnit.factor;
		drawKV(g, font, x + 4, x + w - 4, ry, "DIST", String.format(Locale.ROOT, "%.0f m", telemetry.sessionDistance), 0.58f, COLOR_WHITE);
		ry += 7;
		double avgSpd = telemetry.sessionTicks > 10 ? (telemetry.sessionDistance / (telemetry.sessionTicks / 20.0)) * factor : 0;
		drawKV(g, font, x + 4, x + w - 4, ry, "AVG / MAX",
			String.format(Locale.ROOT, "%.0f / %.0f %s", avgSpd, telemetry.sessionMaxSpeed * factor, cfg.speedUnit.shortLabel),
			0.58f, COLOR_GREEN);
		ry += 7;
		drawKV(g, font, x + 4, x + w - 4, ry, "MAX ALT", String.format(Locale.ROOT, "%.0f m", telemetry.sessionMaxAlt < -900 ? telemetry.y : telemetry.sessionMaxAlt), 0.58f, COLOR_WHITE);
		ry += 7;
		drawKV(g, font, x + 4, x + w - 4, ry, "RKT / EFF",
			telemetry.sessionRocketsUsed + " / " + String.format(Locale.ROOT, "%.0fm", telemetry.sessionEfficiency),
			0.58f, COLOR_AMBER);
		ry += 9;

		// Divider: Waypoint Nav Computer
		g.fill(x + 3, ry, x + w - 3, ry + 1, borderColor(COLOR_AMBER, 85));
		ry += 3;
		Waypoint wp = telemetry.activeWaypoint;
		if (wp == null) {
			drawScaledText(g, font, "WAYPOINT: NONE", x + 4, ry, 0.56f, COLOR_LABEL, false);
			ry += 8;
			drawScaledText(g, font, "[N] Quick-save  [M] Manage", x + 4, ry, 0.54f, COLOR_DIM, false);
		} else {
			String arrow = Math.abs(telemetry.wpRelativeDeg) < 12 ? "▲" : (telemetry.wpRelativeDeg > 0 ? "▶" : "◀");
			drawScaledText(g, font, "WP: " + trim(wp.name, 12), x + 4, ry, 0.60f, wp.color != 0 ? wp.color : COLOR_AMBER, false);
			drawScaledRightText(g, font, arrow + " " + String.format(Locale.ROOT, "%+.0f°", telemetry.wpRelativeDeg), x + w - 4, ry, 0.60f, COLOR_AMBER, false);
			ry += 8;
			drawKV(g, font, x + 4, x + w - 4, ry, "DIST / BRG",
				String.format(Locale.ROOT, "%.0fm / %03d°", telemetry.wpDistance, Math.floorMod(Math.round(telemetry.wpBearingDeg), 360)),
				0.58f, COLOR_WHITE);
			ry += 7;
			drawKV(g, font, x + 4, x + w - 4, ry, "ALT Δ / ETA",
				String.format(Locale.ROOT, "%+.0fm / %s", telemetry.wpAltDelta, FlightTelemetry.formatTime(telemetry.wpEtaSec)),
				0.58f, COLOR_CYAN);
			ry += 7;
			String glideCheck = telemetry.wpAltDelta >= 0 ? "CLIMB REQ" : (telemetry.wpCanGlide ? "GLIDE OK" : "BOOST REQ");
			int gcCol = telemetry.wpCanGlide ? COLOR_GREEN : COLOR_AMBER;
			drawKV(g, font, x + 4, x + w - 4, ry, "SLOPE CHK", glideCheck, 0.58f, gcCol);
		}
	}

	// =========================================================================
	// BOARD 7: AIRFRAME, PROPULSION & G-FORCE (BOTTOM-LEFT)
	// =========================================================================
	private void drawAirframeBoard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		int accent = telemetry.lowDurabilityWarning ? COLOR_RED : (telemetry.boostActive ? COLOR_AMBER : COLOR_CYAN);
		drawPanel(g, x, y, w, h, cfg.panelOpacity, accent);
		drawPanelHeader(g, font, x, y, w, "AIRFRAME / ENG", telemetry.boostActive ? "THRUST ON" : "IDLE", accent);

		// Elytra durability section with real item icon
		g.item(getElytraIcon(), x + 3, y + 14);
		int ex = x + 22;
		int ew = w - 26;
		int elyCol = telemetry.elytraPct <= 15 ? COLOR_RED : (telemetry.elytraPct <= 35 ? COLOR_AMBER : COLOR_GREEN);
		String elyTxt = telemetry.wearingElytra
			? String.format(Locale.ROOT, "%d/%d (%.0f%%)", telemetry.elytraRemaining, telemetry.elytraMax, telemetry.elytraPct)
			: "NO ELYTRA";
		drawKV(g, font, ex, x + w - 4, y + 16, "ELYTRA", elyTxt, 0.56f, telemetry.wearingElytra ? elyCol : COLOR_RED);
		drawBar(g, ex, y + 23, ew, 5, telemetry.wearingElytra ? telemetry.elytraPct / 100f : 0f, elyCol, 0x80081018);

		// Firework rockets section with real item icon
		g.item(getRocketIcon(), x + 3, y + 32);
		int rktCol = telemetry.totalRockets == 0 ? COLOR_RED : (telemetry.totalRockets <= 5 ? COLOR_AMBER : COLOR_WHITE);
		drawKV(g, font, ex, x + w - 4, y + 34, "ROCKETS",
			telemetry.totalRockets + " (HB:" + telemetry.hotbarRockets + ") D" + Math.max(1, telemetry.activeRocketDuration),
			0.56f, rktCol);

		// Active boost burn gauge
		String boostLbl = telemetry.boostActive
			? String.format(Locale.ROOT, "BOOST T%d  %.1fs", telemetry.boostBurnTier, telemetry.boostTicksLeft / 20.0)
			: (telemetry.boostCooldownHint > 0 ? "BOOST RECOMMENDED" : "STANDBY");
		int boostCol = telemetry.boostActive ? COLOR_AMBER : (telemetry.boostCooldownHint > 0 ? COLOR_CYAN : COLOR_DIM);
		drawBar(g, ex, y + 41, ew, 5, telemetry.boostActive ? telemetry.boostProgress : 0f, COLOR_AMBER, 0x80081018);
		drawScaledText(g, font, boostLbl, ex, y + 48, 0.52f, boostCol, false);

		// G-Force load meter
		if (y + 57 < y + h - 4) {
			g.fill(x + 3, y + 55, x + w - 3, y + 56, borderColor(COLOR_CYAN, 70));
			int gCol = telemetry.gForce > 4.0 ? COLOR_RED : (telemetry.gForce > 2.2 ? COLOR_AMBER : COLOR_GREEN);
			drawKV(g, font, x + 4, x + w - 4, y + 58, "G-LOAD / PEAK",
				String.format(Locale.ROOT, "%.1fG / %.1fG", telemetry.gForce, telemetry.maxG),
				0.58f, gCol);
			drawBar(g, x + 4, y + 66, w - 8, 5, (float) Mth.clamp(telemetry.gForce / 6.0, 0.0, 1.0), gCol, 0x80081018);
		}
	}

	// =========================================================================
	// BOARD 8: FORWARD TERRAIN PROFILE RADAR & ENVIRONMENT (BOTTOM-RIGHT)
	// =========================================================================
	private void drawTerrainRadarBoard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		int accent = telemetry.terrainWarning ? COLOR_RED : COLOR_CYAN;
		String badge = telemetry.radarImpactSample >= 0
			? String.format(Locale.ROOT, "IMP %.1fs", telemetry.radarImpactSec)
			: FlightTelemetry.RADAR_RANGE_BLOCKS + "m";
		drawPanel(g, x, y, w, h, cfg.panelOpacity, accent);
		drawPanelHeader(g, font, x, y, w, "TERRAIN RADAR", badge, accent);

		int rx = x + 4;
		int ry = y + 14;
		int rw = w - 8;
		int rh = cfg.showEnvironmentStrip ? (h - 32) : (h - 18);
		g.fill(rx, ry, rx + rw, ry + rh, 0x90040C14);
		g.outline(rx, ry, rw, rh, borderColor(accent, 90));

		// Adaptive elevation range: always frames both player altitude and terrain below
		int minTerrain = Integer.MAX_VALUE;
		int maxTerrain = Integer.MIN_VALUE;
		for (int i = 0; i < FlightTelemetry.RADAR_SAMPLES; i++) {
			if (telemetry.radarSurfaceType[i] != 3) {
				if (telemetry.radarHeights[i] < minTerrain) minTerrain = telemetry.radarHeights[i];
				if (telemetry.radarHeights[i] > maxTerrain) maxTerrain = telemetry.radarHeights[i];
			}
		}
		int minElev = Math.round((float) telemetry.y - 60);
		int maxElev = Math.round((float) telemetry.y + 32);
		if (minTerrain != Integer.MAX_VALUE) {
			minElev = Math.min(minElev, minTerrain - 10);
			maxElev = Math.max(maxElev, maxTerrain + 12);
		}
		int elevSpan = Math.max(40, maxElev - minElev);

		// Horizontal elevation gridlines
		for (int frac = 1; frac <= 3; frac++) {
			int gy = ry + (rh * frac) / 4;
			drawDashedHLine(g, rx + 1, rx + rw - 1, gy, 3, 3, 0x2638F5D4);
		}

		// Terrain columns from forward scan
		int n = FlightTelemetry.RADAR_SAMPLES;
		for (int i = 0; i < n; i++) {
			int x0 = rx + 1 + (i * (rw - 2)) / n;
			int x1 = rx + 1 + ((i + 1) * (rw - 2)) / n;
			if (x1 <= x0) x1 = x0 + 1;

			byte type = telemetry.radarSurfaceType[i];
			if (type == 3) {
				// Unloaded chunk column
				g.fill(x0, ry + rh - 4, x1, ry + rh - 1, 0x33778899);
				continue;
			}
			int th = telemetry.radarHeights[i];
			float norm = Mth.clamp((th - minElev) / (float) elevSpan, 0f, 1f);
			int topY = Math.min(ry + rh - 2, ry + rh - 1 - Math.round(norm * (rh - 2)));

			int fillCol = (type == 2) ? 0xC0FF5B1F : ((type == 1) ? 0x952D7EE0 : 0x8525A66B);
			int capCol = (type == 2) ? 0xFFFFB040 : ((type == 1) ? 0xFF66B8FF : 0xFF56FFA8);
			g.fill(x0, topY, x1, ry + rh - 1, fillCol);
			g.fill(x0, topY, x1, topY + 1, capCol);
		}

		// Projected flight path line
		float playerNorm = Mth.clamp(((float) telemetry.y - minElev) / elevSpan, 0.05f, 0.95f);
		int py0 = ry + rh - 1 - Math.round(playerNorm * (rh - 2));
		double slope = telemetry.verticalSpeedBps / Math.max(1.0, telemetry.groundSpeedBps);
		double endAlt = telemetry.y + slope * FlightTelemetry.RADAR_RANGE_BLOCKS;
		float endNorm = Mth.clamp(((float) endAlt - minElev) / elevSpan, 0f, 1f);
		int py1 = ry + rh - 1 - Math.round(endNorm * (rh - 2));
		int lineCol = telemetry.radarImpactSample >= 0 ? 0xDDFF4A4A : 0xDDFFFFFF;
		drawLine(g, rx + 2, py0, rx + rw - 2, py1, 1.0f, lineCol);

		// Aircraft dot at left edge
		g.fill(rx + 1, py0 - 2, rx + 5, py0 + 2, COLOR_AMBER);

		// Impact marker X
		if (telemetry.radarImpactSample >= 0) {
			int ix = rx + 1 + (telemetry.radarImpactSample * (rw - 2)) / n;
			float impNorm = Mth.clamp((telemetry.radarHeights[telemetry.radarImpactSample] - minElev) / (float) elevSpan, 0f, 1f);
			int iy = ry + rh - 1 - Math.round(impNorm * (rh - 2));
			int blink = (pulseTick / 4) % 2 == 0 ? COLOR_RED : COLOR_AMBER;
			g.fill(ix - 2, iy - 2, ix + 3, iy + 3, blink);
		}

		// Environment strip below radar
		if (cfg.showEnvironmentStrip) {
			int ey = ry + rh + 3;
			String wx = telemetry.thundering ? "STRM" : (telemetry.raining ? "RAIN" : "CLR");
			int wxCol = telemetry.thundering ? COLOR_RED : (telemetry.raining ? COLOR_BLUE : COLOR_GREEN);
			drawScaledText(g, font, "WX:" + wx, x + 4, ey, 0.54f, wxCol, false);
			drawScaledCenteredText(g, font, telemetry.clockText + " " + telemetry.dayPhase, x + w * 0.5f, ey, 0.54f, COLOR_WHITE, false);
			drawScaledRightText(g, font, telemetry.altitudeBand, x + w - 4, ey, 0.54f, COLOR_CYAN, false);

			ey += 7;
			drawScaledText(g, font, "L:" + telemetry.skyLight + "/" + telemetry.blockLight, x + 4, ey, 0.54f, COLOR_LABEL, false);
			drawScaledCenteredText(g, font, "CHK " + telemetry.chunkX + "," + telemetry.chunkZ, x + w * 0.5f, ey, 0.54f, COLOR_LABEL, false);
			String sfc = telemetry.overLava ? "LAVA" : (telemetry.overWater ? "WATER" : "SOLID");
			drawScaledRightText(g, font, sfc, x + w - 4, ey, 0.54f, telemetry.overLava ? COLOR_RED : (telemetry.overWater ? COLOR_BLUE : COLOR_GREEN), false);
		}
	}

	private void drawEnvironmentOnlyBoard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, PilotConfig cfg) {
		drawPanel(g, x, y, w, h, cfg.panelOpacity, COLOR_CYAN);
		drawPanelHeader(g, font, x, y, w, "ENVIRONMENT", telemetry.altitudeBand, COLOR_CYAN);
		String wx = telemetry.thundering ? "STORM" : (telemetry.raining ? "RAIN" : "CLEAR");
		drawKV(g, font, x + 4, x + w - 4, y + 15, "WX / TIME", wx + " " + telemetry.clockText, 0.56f, COLOR_WHITE);
		drawKV(g, font, x + 4, x + w - 4, y + 23, "LIGHT / CHK", telemetry.skyLight + "/" + telemetry.blockLight + "  " + telemetry.chunkX + "," + telemetry.chunkZ, 0.56f, COLOR_LABEL);
	}

	// =========================================================================
	// BOTTOM-CENTER QUICK TELEMETRY BAR & WARNINGS
	// =========================================================================
	private void drawBottomQuickTelemetry(GuiGraphicsExtractor g, Font font, int cx, int y, PilotConfig cfg) {
		double f = cfg.speedUnit.factor;
		String line = String.format(Locale.ROOT,
			"SPD %.1f %s  |  ALT %.0f (AGL %d)  |  VS %+.1f  |  ELY %d%%  |  RKT %d",
			telemetry.speedBps * f, cfg.speedUnit.shortLabel,
			telemetry.y, telemetry.aglBlocks,
			telemetry.verticalSpeedBps,
			Math.round(telemetry.elytraPct),
			telemetry.totalRockets
		);
		int bw = Math.round(font.width(line) * 0.60f) + 10;
		g.fill(cx - bw / 2, y - 2, cx + bw / 2, y + 8, bg(cfg.panelOpacity * 0.85f));
		g.outline(cx - bw / 2, y - 2, bw, 10, borderColor(COLOR_CYAN, 110));
		drawScaledCenteredText(g, font, line, cx, y + 0.5f, 0.60f, COLOR_WHITE, false);
	}

	private void drawMiniStrip(GuiGraphicsExtractor g, Font font, int cx, int y, PilotConfig cfg) {
		drawBottomQuickTelemetry(g, font, cx, y, cfg);
	}

	private void drawWarningBanner(GuiGraphicsExtractor g, Font font, int cx, int y, PilotConfig cfg) {
		if (!cfg.gpwsWarnings) return;
		if (!telemetry.warningText.isEmpty()) {
			boolean flash = (pulseTick / 5) % 2 == 0;
			int bgCol = flash ? 0xDDAA1010 : 0xCC2A0606;
			String txt = "▲ " + telemetry.warningText + " ▲";
			int w = Math.max(132, Math.round(font.width(txt) * 0.72f) + 14);
			g.fill(cx - w / 2, y, cx + w / 2, y + 13, bgCol);
			g.outline(cx - w / 2, y, w, 13, COLOR_RED);
			drawScaledCenteredText(g, font, txt, cx, y + 3.5f, 0.72f, COLOR_WHITE, true);
		} else if (!telemetry.cautionText.isEmpty()) {
			String txt = "! " + telemetry.cautionText;
			int w = Math.max(112, Math.round(font.width(txt) * 0.64f) + 12);
			g.fill(cx - w / 2, y, cx + w / 2, y + 11, 0xCC241800);
			g.outline(cx - w / 2, y, w, 11, COLOR_AMBER);
			drawScaledCenteredText(g, font, txt, cx, y + 2.5f, 0.64f, COLOR_AMBER, false);
		}
	}

	private void drawDebriefToast(GuiGraphicsExtractor g, Font font, int sw, int sh, FlightLogEntry entry, float opacity) {
		int w = 186;
		int h = 36;
		int x = (sw - w) / 2;
		int y = 40;
		int accent = entry.rating.startsWith("BUTTER") || entry.rating.equals("SMOOTH") ? COLOR_GREEN
			: (entry.rating.equals("FIRM") ? COLOR_AMBER : COLOR_RED);
		drawPanel(g, x, y, w, h, Math.max(0.75f, opacity), accent);
		drawPanelHeader(g, font, x, y, w, "TOUCHDOWN DEBRIEF", entry.rating, accent);

		PilotConfig cfg = PilotConfig.get();
		String row1 = String.format(Locale.ROOT, "TIME %s   DIST %.0fm   MAX %.1f %s",
			FlightTelemetry.formatTime(entry.durationSec), entry.distance,
			entry.maxSpeedBps * cfg.speedUnit.factor, cfg.speedUnit.shortLabel);
		String row2 = String.format(Locale.ROOT, "ALT %.0fm   PEAK %.1fG   RKT %d   VS %+.1f",
			entry.maxAltitude, entry.maxG, entry.rocketsUsed, entry.landingVsi);
		drawScaledCenteredText(g, font, row1, x + w * 0.5f, y + 15, 0.58f, COLOR_WHITE, false);
		drawScaledCenteredText(g, font, row2, x + w * 0.5f, y + 24, 0.58f, COLOR_LABEL, false);
	}

	private static String trim(String s, int max) {
		if (s == null) return "";
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}
}
