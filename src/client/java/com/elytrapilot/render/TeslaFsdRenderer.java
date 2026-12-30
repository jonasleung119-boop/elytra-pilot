package com.elytrapilot.render;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.control.AutopilotController;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.LidarScanner;
import com.elytrapilot.data.Waypoint;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.Locale;

import static com.elytrapilot.render.HudDrawUtils.*;

/**
 * Renders the Tesla-style FSD / Autopilot 3D LiDAR corridor visualization,
 * Tesla steering-wheel indicator, dynamic curved autopilot rails,
 * extruded building/wall collision blocks, and Forward Collision Warning (FCW) overlays.
 */
public final class TeslaFsdRenderer {
	public static final int TESLA_BLUE = 0xFF3E9BFF;
	public static final int TESLA_BLUE_GLOW = 0x663E9BFF;
	public static final int TESLA_BLUE_RIBBON = 0x333E9BFF;
	public static final int TESLA_DARK = 0xDD0B1018;
	public static final int TESLA_SLATE = 0xFF8FA4BA;

	private TeslaFsdRenderer() {
	}

	/**
	 * Draws the Tesla FSD 3D LiDAR Corridor Board (works both as a full-size left Tesla touchscreen
	 * in TESLA layout mode and as a mid-left avionics LiDAR board in FULL layout mode).
	 */
	public static void drawTeslaLidarBoard(
		GuiGraphicsExtractor g,
		Font font,
		int x,
		int y,
		int w,
		int h,
		FlightTelemetry telemetry,
		AutopilotController autopilot,
		PilotConfig cfg,
		int pulseTick,
		boolean expandedTeslaMode
	) {
		LidarScanner lidar = telemetry.lidar;
		boolean critical = lidar.risk == LidarScanner.CollisionRisk.CRITICAL;
		boolean caution = lidar.risk == LidarScanner.CollisionRisk.CAUTION;
		boolean fsdOn = autopilot.teslaFsdEnabled;
		boolean evading = autopilot.evadingObstacle;

		int accent;
		if (critical) {
			accent = (pulseTick / 4) % 2 == 0 ? COLOR_RED : COLOR_AMBER;
		} else if (evading) {
			accent = COLOR_AMBER;
		} else if (fsdOn) {
			accent = TESLA_BLUE;
		} else if (caution) {
			accent = COLOR_AMBER;
		} else {
			accent = COLOR_CYAN;
		}

		// Sleek Tesla dark glass card
		int bgAlpha = Math.max(150, Math.min(242, Math.round((cfg.panelOpacity + 0.14f) * 255f)));
		g.fill(x, y, x + w, y + h, (bgAlpha << 24) | 0x0A0F17);
		g.outline(x, y, w, h, borderColor(accent, critical ? 230 : 120));
		g.fill(x, y, x + w, y + (fsdOn || critical ? 2 : 1), accent);

		int curY = y + 4;

		if (expandedTeslaMode) {
			// Full Tesla Model 3/Y/Cybertruck Top Header: Big Speed + Blue Steering Wheel + MAX pill + Battery bar
			double spdVal = telemetry.speedBps * cfg.speedUnit.factor;
			drawScaledText(g, font, String.format(Locale.ROOT, "%.0f", spdVal), x + 8, curY, 1.85f, COLOR_WHITE, false);
			drawScaledText(g, font, cfg.speedUnit.shortLabel, x + 8, curY + 17, 0.62f, TESLA_SLATE, false);

			// Iconic Tesla Autopilot Steering Wheel icon + MAX Cruise pill on the right
			int wheelCx = x + w - 42;
			int wheelCy = curY + 9;
			drawTeslaWheelIcon(g, wheelCx, wheelCy, 8, fsdOn ? TESLA_BLUE : (critical ? COLOR_RED : 0xFF5A6B7D), fsdOn || evading);

			// MAX speed boxed pill
			int mx = x + w - 28;
			g.fill(mx, curY + 1, mx + 22, curY + 17, 0xCC111924);
			g.outline(mx, curY + 1, 22, 16, fsdOn ? TESLA_BLUE : 0x667CA5B8);
			drawScaledCenteredText(g, font, "MAX", mx + 11, curY + 3, 0.48f, fsdOn ? TESLA_BLUE : TESLA_SLATE, false);
			double maxSpd = cfg.teslaCruiseSpeedBps * cfg.speedUnit.factor;
			drawScaledCenteredText(g, font, String.format(Locale.ROOT, "%.0f", maxSpd), mx + 11, curY + 9, 0.64f, COLOR_WHITE, false);

			// Mode status pill under speed
			String statusTag = evading ? ("⚡ " + autopilot.evadeStatusText)
				: (critical ? "⚠ CRASH ALERT" : (fsdOn ? "TESLA FSD ACTIVE" : "FSD STANDBY [B]"));
			int statusCol = evading ? COLOR_AMBER : (critical ? COLOR_RED : (fsdOn ? TESLA_BLUE : TESLA_SLATE));
			drawScaledText(g, font, statusTag, x + 8, curY + 25, 0.62f, statusCol, false);

			// Subtle Tesla Battery (Elytra) & Rocket Charge bar
			int batY = curY + 34;
			int elyCol = telemetry.elytraPct <= 15 ? COLOR_RED : (telemetry.elytraPct <= 35 ? COLOR_AMBER : COLOR_GREEN);
			drawBar(g, x + 8, batY, w - 58, 4, telemetry.wearingElytra ? telemetry.elytraPct / 100f : 0f, elyCol, 0x80121B26);
			drawScaledRightText(g, font, Math.round(telemetry.elytraPct) + "% • " + telemetry.totalRockets + "R", x + w - 6, batY - 1, 0.56f, COLOR_WHITE, false);

			curY = batY + 8;
		} else {
			// Compact header for FULL mode left avionics stack
			g.fill(x + 1, y + 1, x + w - 1, y + 12, borderColor(accent, 38));
			g.fill(x + 1, y + 12, x + w - 1, y + 13, borderColor(accent, 90));
			drawTeslaWheelIcon(g, x + 8, y + 6, 4, fsdOn ? TESLA_BLUE : (critical ? COLOR_RED : 0xFF6B8094), fsdOn);
			drawScaledText(g, font, "TESLA LIDAR", x + 15, y + 3.5f, 0.66f, accent, false);
			String badge = evading ? "EVADE!" : (critical ? "CRASH!" : (fsdOn ? "FSD ON" : "SCAN"));
			drawScaledRightText(g, font, badge, x + w - 4, y + 3.5f, 0.64f, critical ? COLOR_RED : (fsdOn ? TESLA_BLUE : COLOR_WHITE), false);
			curY = y + 15;
		}

		// =====================================================================
		// 3D PERSPECTIVE LIDAR FLIGHT CORRIDOR VIEWPORT
		// =====================================================================
		int footerH = expandedTeslaMode ? 28 : 22;
		int vx = x + 4;
		int vy = curY;
		int vw = w - 8;
		int vh = Math.max(48, (y + h - footerH) - vy - 2);

		g.fill(vx, vy, vx + vw, vy + vh, 0xE0060A10);
		g.outline(vx, vy, vw, vh, borderColor(accent, 80));

		g.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);

		float centerX = vx + vw * 0.5f;
		float horizonY = vy + vh * 0.14f;
		float shipY = vy + vh * 0.80f;
		float corridorSpanY = shipY - horizonY;

		// Subtle range arcs / distance gridlines (15m, 30m, 50m)
		int[] rings = {15, 30, 50};
		for (int distM : rings) {
			float py = projectForwardY(distM, horizonY, shipY);
			drawDashedHLine(g, vx + 3, vx + vw - 3, Math.round(py), 3, 4, 0x227090B0);
			drawScaledText(g, font, distM + "m", vx + 3, py - 5, 0.45f, 0x557CA5B8, false);
		}

		// Draw Tesla Dual Curved Autopilot Path Rails!
		float curve = autopilot.steeringCurve;
		int railColor;
		int ribbonColor;
		if (critical) {
			boolean flash = (pulseTick / 3) % 2 == 0;
			railColor = flash ? COLOR_RED : 0xFFFF6655;
			ribbonColor = flash ? 0x44FF2233 : 0x22FF2233;
		} else if (evading) {
			railColor = COLOR_AMBER;
			ribbonColor = 0x33FFB020;
		} else if (caution) {
			railColor = COLOR_AMBER;
			ribbonColor = 0x28FFB020;
		} else if (fsdOn) {
			railColor = TESLA_BLUE;
			ribbonColor = TESLA_BLUE_RIBBON;
		} else {
			railColor = 0x993E9BFF;
			ribbonColor = 0x1E3E9BFF;
		}

		int segments = 16;
		float maxRailDist = critical ? (float) Math.min(55.0, Math.max(8.0, lidar.frontCenterDist)) : 58.0f;
		float prevLx = 0, prevRx = 0, prevY = 0;
		for (int i = 0; i <= segments; i++) {
			float t = i / (float) segments;
			float dist = t * maxRailDist;
			float py = projectForwardY(dist, horizonY, shipY);
			float persp = perspectiveScale(dist);
			float halfLanePx = (expandedTeslaMode ? 18.0f : 14.0f) * persp;
			// Smooth quadratic curve like Tesla FSD path visualization
			float bendPx = curve * (t * t) * (vw * 0.36f);
			float lx = centerX + bendPx - halfLanePx;
			float rx = centerX + bendPx + halfLanePx;

			if (i > 0) {
				// Soft translucent FSD ribbon fill between rails
				int yTop = Math.round(Math.min(prevY, py));
				int yBot = Math.round(Math.max(prevY, py));
				int xL = Math.round(Math.min(lx, prevLx));
				int xR = Math.round(Math.max(rx, prevRx));
				if (yBot > yTop && xR > xL) {
					g.fill(xL, yTop, xR, yBot, ribbonColor);
				}
				// Crisp left & right glowing Tesla Autopilot rails
				drawLine(g, prevLx, prevY, lx, py, fsdOn || critical ? 1.8f : 1.2f, railColor);
				drawLine(g, prevRx, prevY, rx, py, fsdOn || critical ? 1.8f : 1.2f, railColor);
			}
			prevLx = lx;
			prevRx = rx;
			prevY = py;
		}

		// If imminent obstacle blocks path, draw glowing RED impact wall line right across the FSD rails!
		if (critical && lidar.frontCenterDist < 55.0) {
			float impY = projectForwardY((float) lidar.frontCenterDist, horizonY, shipY);
			float persp = perspectiveScale((float) lidar.frontCenterDist);
			float halfW = (expandedTeslaMode ? 24.0f : 18.0f) * persp;
			int barCol = (pulseTick / 3) % 2 == 0 ? COLOR_RED : 0xFFFFFFFF;
			g.fill(Math.round(centerX - halfW), Math.round(impY) - 1, Math.round(centerX + halfW), Math.round(impY) + 2, barCol);
		}

		// Project & render all 3D LiDAR obstacle & building points (back-to-front look)
		float lateralScale = expandedTeslaMode ? 2.8f : 2.2f;
		for (LidarScanner.LidarPoint pt : lidar.points) {
			if (pt.forward < -10f || pt.forward > 68f) continue;
			float py = projectForwardY(pt.forward, horizonY, shipY);
			float persp = perspectiveScale(Math.max(0f, pt.forward));
			float px = centerX + pt.right * lateralScale * persp;

			int blockW = Math.max(2, Math.round((pt.verticalWall ? 6.5f : 3.5f) * persp));
			int blockH = pt.verticalWall
				? Math.max(4, Math.round((pt.kind == LidarScanner.ObstacleKind.BUILDING ? 15.0f : 10.0f) * persp))
				: Math.max(2, Math.round(3.0f * persp));

			int fillCol;
			int topCol;
			if (pt.inPath && pt.dist < 24.0f) {
				// Imminent crash obstacle — bright pulsing Tesla red!
				fillCol = 0xDDFF2233;
				topCol = 0xFFFFB0B0;
			} else if (pt.inPath && pt.dist < 42.0f) {
				// Approaching caution obstacle — glowing amber!
				fillCol = 0xCCFF9F1C;
				topCol = 0xFFFFE08A;
			} else if (pt.kind == LidarScanner.ObstacleKind.BUILDING) {
				// Scanned nearby building/structure — Tesla FSD crisp icy-cyan block!
				fillCol = 0x994CC9F0;
				topCol = 0xFFD0F6FF;
			} else if (pt.kind == LidarScanner.ObstacleKind.WALL) {
				fillCol = 0x885899B8;
				topCol = 0xBBAAD4E8;
			} else if (pt.kind == LidarScanner.ObstacleKind.TREE) {
				fillCol = 0x8838B068;
				topCol = 0xAA80F0AA;
			} else {
				fillCol = 0x66406078;
				topCol = 0x887098B4;
			}

			int bx = Math.round(px - blockW * 0.5f);
			int by = Math.round(py - blockH);
			g.fill(bx, by, bx + blockW, Math.round(py), fillCol);
			g.fill(bx, by, bx + blockW, by + 1, topCol);
		}

		// Render nearby Living Entities / Players as bright Tesla radar blips
		for (LidarScanner.EntityBlip blip : lidar.entityBlips) {
			if (blip.forward < -8f || blip.forward > 46f) continue;
			float py = projectForwardY(blip.forward, horizonY, shipY);
			float persp = perspectiveScale(Math.max(0f, blip.forward));
			float px = centerX + blip.right * lateralScale * persp;
			int ix = Math.round(px);
			int iy = Math.round(py);
			int col = blip.hostileOrPlayer ? COLOR_AMBER : 0xFFE0F8FF;
			g.fill(ix - 1, iy - 1, ix + 2, iy + 2, col);
		}

		// Centered Player Elytra Delta-Wing Vehicle Icon (glowing Tesla white/blue)
		drawPlayerJetIcon(g, Math.round(centerX), Math.round(shipY), fsdOn ? TESLA_BLUE : COLOR_CYAN);

		// Floating Threat Distance Callout directly inside LiDAR viewport when danger detected
		if (lidar.hasThreatTarget && lidar.risk != LidarScanner.CollisionRisk.CLEAR) {
			String tag = String.format(Locale.ROOT, "%s %.0fm", lidar.threatKind.shortName, lidar.frontCenterDist);
			int tagCol = critical ? COLOR_RED : COLOR_AMBER;
			int tw = Math.round(font.width(tag) * 0.62f) + 8;
			int tx = Math.round(centerX - tw * 0.5f);
			int ty = vy + 4;
			g.fill(tx, ty, tx + tw, ty + 10, critical ? 0xDD600810 : 0xCC3B2600);
			g.outline(tx, ty, tw, 10, tagCol);
			drawScaledCenteredText(g, font, tag, centerX, ty + 2.5f, 0.62f, COLOR_WHITE, false);
		}

		g.disableScissor();

		// =====================================================================
		// BOTTOM LIDAR CLEARANCE & AEB STATUS STRIP
		// =====================================================================
		int fy = vy + vh + 3;
		String fwdStr = lidar.frontCenterDist >= LidarScanner.FORWARD_RANGE - 1 ? ">75m"
			: String.format(Locale.ROOT, "%.0fm", lidar.frontCenterDist);
		String ttcStr = lidar.ttcSec >= 20.0 ? "--" : String.format(Locale.ROOT, "%.1fs", lidar.ttcSec);
		int fwdCol = critical ? COLOR_RED : (caution ? COLOR_AMBER : COLOR_GREEN);

		drawScaledText(g, font, "FWD:" + fwdStr, x + 5, fy, 0.56f, fwdCol, false);
		drawScaledRightText(g, font, "TTC:" + ttcStr, x + w - 5, fy, 0.56f, fwdCol, false);

		fy += 8;
		String sideStr = String.format(Locale.ROOT, "L:%.0f  U:%.0f  R:%.0f",
			Math.min(99, lidar.leftClearDist), Math.min(99, lidar.upClearDist), Math.min(99, lidar.rightClearDist));
		drawScaledText(g, font, sideStr, x + 5, fy, 0.52f, COLOR_LABEL, false);

		String aebStr = evading ? "AEB:EVADE" : (cfg.teslaAutoEvade && fsdOn ? "AEB:ON" : "AEB:WARN");
		int aebCol = evading ? COLOR_AMBER : (cfg.teslaAutoEvade && fsdOn ? TESLA_BLUE : COLOR_DIM);
		drawScaledRightText(g, font, aebStr, x + w - 5, fy, 0.52f, aebCol, false);

		if (expandedTeslaMode) {
			fy += 8;
			String boostTag = cfg.teslaAutoBoost && fsdOn ? "AUTO-BOOST: ON" : "AUTO-BOOST: OFF";
			drawScaledText(g, font, boostTag, x + 5, fy, 0.50f, cfg.teslaAutoBoost && fsdOn ? COLOR_GREEN : COLOR_DIM, false);
			drawScaledRightText(g, font, "[B] FSD  [H] VIEW", x + w - 5, fy, 0.50f, COLOR_DIM, false);
		}
	}

	/**
	 * Draws Tesla-style Forward Collision Warning (FCW) screen-edge red glow,
	 * 3D on-screen Target Lock Bracket over the building/wall ahead, and Take-Over / Evading banner.
	 */
	public static void drawForwardCollisionOverlay(
		GuiGraphicsExtractor g,
		Font font,
		int sw,
		int sh,
		FlightTelemetry telemetry,
		AutopilotController autopilot,
		PilotConfig cfg,
		int pulseTick
	) {
		if (!cfg.lidarCollisionAlerts) return;
		LidarScanner lidar = telemetry.lidar;
		if (!telemetry.flying && !cfg.groundPreview) return;

		boolean critical = lidar.risk == LidarScanner.CollisionRisk.CRITICAL;
		boolean caution = lidar.risk == LidarScanner.CollisionRisk.CAUTION;
		boolean evading = autopilot.teslaFsdEnabled && autopilot.evadingObstacle;

		// 1. Pulsing red outer edge FCW glow when imminent building crash detected
		if (critical) {
			boolean flash = (pulseTick / 3) % 2 == 0;
			int edgeCol = flash ? 0x99FF1A2A : 0x44FF1A2A;
			int thick = 3;
			g.fill(0, 0, sw, thick, edgeCol);
			g.fill(0, sh - thick, sw, sh, edgeCol);
			g.fill(0, thick, thick, sh - thick, edgeCol);
			g.fill(sw - thick, thick, sw, sh - thick, edgeCol);
		}

		// 2. Projected 3D HUD Target Lock Bracket right over the approaching building/wall!
		if (lidar.hasThreatTarget && (critical || caution)) {
			int cx = sw / 2;
			int cy = sh / 2;
			int tx = cx + Math.round(Mth.clamp(lidar.threatYawDeltaDeg * 3.0f, -95f, 95f));
			int ty = cy - Math.round(Mth.clamp(lidar.threatPitchDeltaDeg * 2.4f, -65f, 65f));
			int boxR = critical ? 16 : 12;
			int col = critical ? ((pulseTick / 3) % 2 == 0 ? COLOR_RED : 0xFFFF8888) : COLOR_AMBER;
			int corner = 5;

			// 4 crisp corner brackets
			g.fill(tx - boxR, ty - boxR, tx - boxR + corner, ty - boxR + 1, col);
			g.fill(tx - boxR, ty - boxR, tx - boxR + 1, ty - boxR + corner, col);
			g.fill(tx + boxR - corner, ty - boxR, tx + boxR, ty - boxR + 1, col);
			g.fill(tx + boxR - 1, ty - boxR, tx + boxR, ty - boxR + corner, col);
			g.fill(tx - boxR, ty + boxR - 1, tx - boxR + corner, ty + boxR, col);
			g.fill(tx - boxR, ty + boxR - corner, tx - boxR + 1, ty + boxR, col);
			g.fill(tx + boxR - corner, ty + boxR - 1, tx + boxR, ty + boxR, col);
			g.fill(tx + boxR - 1, ty + boxR - corner, tx + boxR, ty + boxR, col);

			String lbl = String.format(Locale.ROOT, "%s %.0fm", lidar.threatKind.shortName, lidar.frontCenterDist);
			drawScaledCenteredText(g, font, lbl, tx, ty - boxR - 8, 0.58f, col, true);
		}

		// 3. Tesla FSD Active Evade Banner (takes top-center below compass!)
		if (evading) {
			int bw = 152;
			int bx = sw / 2 - bw / 2;
			int by = 44;
			g.fill(bx, by, bx + bw, by + 13, 0xDD0B1E38);
			g.outline(bx, by, bw, 13, TESLA_BLUE);
			g.fill(bx, by, bx + 3, by + 13, COLOR_AMBER);
			String txt = "⚡ TESLA FSD: " + autopilot.evadeStatusText;
			drawScaledCenteredText(g, font, txt, sw * 0.5f, by + 3.5f, 0.66f, COLOR_WHITE, false);
		}
	}

	/**
	 * Draws the sleek Tesla-style top-center Navigation & Autopilot status card used in TESLA FSD Layout Mode.
	 */
	public static void drawTeslaNavCard(
		GuiGraphicsExtractor g,
		Font font,
		int cx,
		int y,
		int w,
		FlightTelemetry telemetry,
		AutopilotController autopilot,
		PilotConfig cfg
	) {
		int x = cx - w / 2;
		int h = 34;
		int accent = autopilot.evadingObstacle ? COLOR_AMBER : (autopilot.teslaFsdEnabled ? TESLA_BLUE : COLOR_CYAN);
		g.fill(x, y, x + w, y + h, TESLA_DARK);
		g.outline(x, y, w, h, borderColor(accent, 140));
		g.fill(x, y, x + w, y + 2, accent);

		Waypoint wp = telemetry.activeWaypoint;
		String hdgStr = String.format(Locale.ROOT, "%03d° %s", Math.floorMod(Math.round(telemetry.headingDeg), 360), FlightTelemetry.cardinal(telemetry.headingDeg));

		if (wp != null) {
			String arrow = Math.abs(telemetry.wpRelativeDeg) < 12 ? "↑"
				: (telemetry.wpRelativeDeg > 0 ? (telemetry.wpRelativeDeg > 45 ? "↱" : "↗")
				: (telemetry.wpRelativeDeg < -45 ? "↰" : "↖"));
			drawScaledText(g, font, arrow, x + 8, y + 6, 1.35f, TESLA_BLUE, false);
			drawScaledText(g, font, wp.name, x + 26, y + 6, 0.78f, COLOR_WHITE, false);
			drawScaledRightText(g, font, hdgStr, x + w - 7, y + 6, 0.70f, TESLA_SLATE, false);

			String sub = String.format(Locale.ROOT, "%.0fm  •  ETA %s  •  ALT %+.0fm",
				telemetry.wpDistance, FlightTelemetry.formatTime(telemetry.wpEtaSec), telemetry.wpAltDelta);
			drawScaledText(g, font, sub, x + 26, y + 17, 0.60f, TESLA_SLATE, false);

			String slope = telemetry.wpCanGlide ? "GLIDE OK" : "BOOST REQ";
			drawScaledRightText(g, font, slope, x + w - 7, y + 17, 0.60f, telemetry.wpCanGlide ? COLOR_GREEN : COLOR_AMBER, false);
		} else {
			drawTeslaWheelIcon(g, x + 15, y + 17, 7, autopilot.teslaFsdEnabled ? TESLA_BLUE : TESLA_SLATE, autopilot.teslaFsdEnabled);
			String title = autopilot.teslaFsdEnabled ? "TESLA FSD CRUISING" : "NAVIGATE ON AUTOPILOT";
			drawScaledText(g, font, title, x + 28, y + 7, 0.74f, autopilot.teslaFsdEnabled ? TESLA_BLUE : COLOR_WHITE, false);
			drawScaledRightText(g, font, hdgStr, x + w - 7, y + 7, 0.72f, COLOR_WHITE, false);
			String sub = String.format(Locale.ROOT, "POS %d, %d, %d  •  %s  •  [N] Set Waypoint",
				Math.round(telemetry.x), Math.round(telemetry.y), Math.round(telemetry.z), telemetry.biomeName);
			drawScaledText(g, font, sub, x + 28, y + 19, 0.56f, TESLA_SLATE, false);
		}
	}

	/**
	 * Draws the iconic circular Tesla Autopilot steering wheel icon.
	 */
	public static void drawTeslaWheelIcon(GuiGraphicsExtractor g, int cx, int cy, int r, int color, boolean glow) {
		if (glow) {
			g.fill(cx - r - 1, cy - r - 1, cx + r + 2, cy + r + 2, borderColor(color, 45));
		}
		// Outer rim (clean pixelated circle via outline + inner cutout feel)
		g.outline(cx - r, cy - r, r * 2 + 1, r * 2 + 1, color);
		if (r >= 6) {
			g.outline(cx - r + 1, cy - r + 1, r * 2 - 1, r * 2 - 1, borderColor(color, 180));
		}
		// Horizontal steering spoke + vertical lower spoke + center hub
		g.fill(cx - r + 1, cy, cx + r, cy + 1, color);
		g.fill(cx, cy, cx + 1, cy + r, color);
		g.fill(cx - 1, cy - 1, cx + 2, cy + 2, color);
	}

	private static void drawPlayerJetIcon(GuiGraphicsExtractor g, int cx, int cy, int glowColor) {
		// Soft Tesla blue underglow
		g.fill(cx - 7, cy - 3, cx + 8, cy + 5, borderColor(glowColor, 60));
		// Crisp white delta Elytra wings silhouette
		g.fill(cx, cy - 5, cx + 1, cy + 4, COLOR_WHITE);
		g.fill(cx - 2, cy - 2, cx + 3, cy + 2, COLOR_WHITE);
		g.fill(cx - 5, cy, cx + 6, cy + 3, COLOR_WHITE);
		g.fill(cx - 7, cy + 2, cx - 3, cy + 4, glowColor);
		g.fill(cx + 4, cy + 2, cx + 8, cy + 4, glowColor);
	}

	private static float perspectiveScale(float forwardDist) {
		float d = Math.max(0f, forwardDist);
		return 1.0f / (1.0f + d * 0.036f);
	}

	private static float projectForwardY(float forwardDist, float horizonY, float shipY) {
		// Maps forwardDist 0 -> shipY, 65 -> horizonY with realistic perspective compression
		float d = Mth.clamp(forwardDist, -8f, 70f);
		float norm = 1.0f - (1.0f / (1.0f + Math.max(0f, d) * 0.055f));
		if (d < 0f) {
			return shipY + (-d) * 1.4f;
		}
		return shipY - norm * (shipY - horizonY) * 1.25f;
	}
}
