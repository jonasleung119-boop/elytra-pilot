package com.elytrapilot.render;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.control.AutopilotController;
import com.elytrapilot.control.PilotSounds;
import com.elytrapilot.data.FlightLogEntry;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

import static com.elytrapilot.render.HudDrawUtils.*;

public class PilotConsoleScreen extends Screen {
	private enum Tab { BOARDS, WAYPOINTS, LOG }

	private final FlightTelemetry telemetry;
	private final AutopilotController autopilot;
	private Tab tab = Tab.BOARDS;
	private EditBox wpNameBox;

	private int panelX, panelY, panelW, panelH;

	public PilotConsoleScreen(FlightTelemetry telemetry, AutopilotController autopilot) {
		super(Component.literal("Elytra Pilot Console"));
		this.telemetry = telemetry;
		this.autopilot = autopilot;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		super.init();
		panelW = Math.min(436, this.width - 20);
		panelH = Math.min(266, this.height - 14);
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		PilotConfig cfg = PilotConfig.get();

		// Tab bar
		int tabW = 92;
		int ty = panelY + 20;
		addRenderableWidget(Button.builder(
			Component.literal((tab == Tab.BOARDS ? "▶ " : "") + "BOARDS & HUD"),
			b -> switchTab(Tab.BOARDS)
		).bounds(panelX + 10, ty, tabW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal((tab == Tab.WAYPOINTS ? "▶ " : "") + "WAYPOINTS"),
			b -> switchTab(Tab.WAYPOINTS)
		).bounds(panelX + 106, ty, tabW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal((tab == Tab.LOG ? "▶ " : "") + "FLIGHT LOG"),
			b -> switchTab(Tab.LOG)
		).bounds(panelX + 202, ty, tabW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("CLOSE"),
			b -> onClose()
		).bounds(panelX + panelW - 58, ty, 48, 18).build());

		int contentY = panelY + 46;
		if (tab == Tab.BOARDS) {
			initBoardsTab(cfg, contentY);
		} else if (tab == Tab.WAYPOINTS) {
			initWaypointsTab(cfg, contentY);
		} else {
			initLogTab(cfg, contentY);
		}
	}

	private void switchTab(Tab next) {
		this.tab = next;
		if (this.minecraft != null) PilotSounds.playClick(this.minecraft);
		this.clearWidgets();
		this.init();
	}

	private void initBoardsTab(PilotConfig cfg, int y) {
		int colW = (panelW - 28) / 3;
		int x0 = panelX + 10;
		int x1 = x0 + colW + 4;
		int x2 = x1 + colW + 4;

		// Row 1: General mode controls
		addRenderableWidget(Button.builder(
			Component.literal("Layout: " + cfg.layoutMode.label),
			b -> { cfg.layoutMode = cfg.layoutMode.next(); cfg.save(); rebuildKeepTab(); }
		).bounds(x0, y, colW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("Units: " + cfg.speedUnit.label),
			b -> { cfg.speedUnit = cfg.speedUnit.next(); cfg.save(); rebuildKeepTab(); }
		).bounds(x1, y, colW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("Preview: " + onOff(cfg.groundPreview)),
			b -> { cfg.groundPreview = !cfg.groundPreview; cfg.save(); rebuildKeepTab(); }
		).bounds(x2, y, colW, 18).build());

		// Row 2: Camera & Autopilot
		int y2 = y + 22;
		addRenderableWidget(Button.builder(
			Component.literal("Opacity: " + Math.round(cfg.panelOpacity * 100) + "%"),
			b -> {
				cfg.panelOpacity += 0.15f;
				if (cfg.panelOpacity > 0.92f) cfg.panelOpacity = 0.25f;
				cfg.save();
				rebuildKeepTab();
			}
		).bounds(x0, y2, colW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("Bank Cam: " + (cfg.cameraBankEnabled ? String.format(Locale.ROOT, "%.1fx", cfg.cameraBankStrength) : "OFF")),
			b -> {
				if (!cfg.cameraBankEnabled) { cfg.cameraBankEnabled = true; cfg.cameraBankStrength = 0.6f; }
				else if (cfg.cameraBankStrength < 0.9f) cfg.cameraBankStrength = 1.0f;
				else if (cfg.cameraBankStrength < 1.3f) cfg.cameraBankStrength = 1.5f;
				else cfg.cameraBankEnabled = false;
				cfg.save();
				rebuildKeepTab();
			}
		).bounds(x1, y2, colW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal(String.format(Locale.ROOT, "Lvl Pitch: %+.1f°", cfg.autoLevelTargetPitch)),
			b -> {
				cfg.autoLevelTargetPitch -= 2.5f;
				if (cfg.autoLevelTargetPitch < -15.0f) cfg.autoLevelTargetPitch = 2.5f;
				cfg.save();
				rebuildKeepTab();
			}
		).bounds(x2, y2, colW, 18).build());

		// Row 3-6: Individual Data Board Toggles (12 boards + Tesla LiDAR!)
		int by = y + 50;
		addToggle(x0, by, colW, "Tesla LiDAR", cfg.showTeslaLidar, () -> cfg.showTeslaLidar = !cfg.showTeslaLidar);
		addToggle(x1, by, colW, "Horizon/Ladder", cfg.showArtificialHorizon, () -> cfg.showArtificialHorizon = !cfg.showArtificialHorizon);
		addToggle(x2, by, colW, "Compass Tape", cfg.showCompass, () -> cfg.showCompass = !cfg.showCompass);

		by += 19;
		addToggle(x0, by, colW, "Speed Tape", cfg.showSpeedTape, () -> cfg.showSpeedTape = !cfg.showSpeedTape);
		addToggle(x1, by, colW, "Altitude Tape", cfg.showAltitudeTape, () -> cfg.showAltitudeTape = !cfg.showAltitudeTape);
		addToggle(x2, by, colW, "Sparkline Board", cfg.showTelemetryGraphs, () -> cfg.showTelemetryGraphs = !cfg.showTelemetryGraphs);

		by += 19;
		addToggle(x0, by, colW, "Nav / FMC Board", cfg.showNavBoard, () -> cfg.showNavBoard = !cfg.showNavBoard);
		addToggle(x1, by, colW, "Airframe / Eng", cfg.showAirframeBoard, () -> cfg.showAirframeBoard = !cfg.showAirframeBoard);
		addToggle(x2, by, colW, "Terrain Radar", cfg.showTerrainRadar, () -> cfg.showTerrainRadar = !cfg.showTerrainRadar);

		by += 19;
		addToggle(x0, by, colW, "FPV Reticle", cfg.showFpvReticle, () -> cfg.showFpvReticle = !cfg.showFpvReticle);
		addToggle(x1, by, colW, "Flight Director", cfg.showFlightDirector, () -> cfg.showFlightDirector = !cfg.showFlightDirector);
		addToggle(x2, by, colW, "Quick Bar", cfg.showCrosshairInfo, () -> cfg.showCrosshairInfo = !cfg.showCrosshairInfo);

		// Safety & Tesla FSD Auto-Avoidance Row
		int sy = y + 136;
		addToggle(x0, sy, colW, "Crash Alerts", cfg.lidarCollisionAlerts, () -> cfg.lidarCollisionAlerts = !cfg.lidarCollisionAlerts);
		addToggle(x1, sy, colW, "FSD Auto-Evade", cfg.teslaAutoEvade, () -> cfg.teslaAutoEvade = !cfg.teslaAutoEvade);
		addToggle(x2, sy, colW, "FSD Auto-Boost", cfg.teslaAutoBoost, () -> cfg.teslaAutoBoost = !cfg.teslaAutoBoost);

		int sy2 = sy + 19;
		addToggle(x0, sy2, colW, "GPWS Warnings", cfg.gpwsWarnings, () -> cfg.gpwsWarnings = !cfg.gpwsWarnings);
		addToggle(x1, sy2, colW, "Audio Alerts", cfg.audioAlerts, () -> cfg.audioAlerts = !cfg.audioAlerts);
		addToggle(x2, sy2, colW, "Debrief Toast", cfg.showDebriefToast, () -> cfg.showDebriefToast = !cfg.showDebriefToast);

		int ay = sy2 + 21;
		addRenderableWidget(Button.builder(
			Component.literal("⚡ Tesla FSD [B]: " + onOff(autopilot.teslaFsdEnabled)),
			b -> { autopilot.toggleTeslaFsd(this.minecraft, telemetry); rebuildKeepTab(); }
		).bounds(x0, ay, colW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("Auto-Level [J]: " + onOff(autopilot.autoLevelEnabled)),
			b -> { autopilot.toggleAutoLevel(this.minecraft); rebuildKeepTab(); }
		).bounds(x1, ay, colW, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("Waypoint [K]: " + onOff(autopilot.waypointNavEnabled)),
			b -> { autopilot.toggleWaypointNav(this.minecraft); rebuildKeepTab(); }
		).bounds(x2, ay, colW, 18).build());
	}

	private void initWaypointsTab(PilotConfig cfg, int y) {
		int x0 = panelX + 10;
		wpNameBox = new EditBox(this.font, x0, y, 160, 18, Component.literal("Waypoint Name"));
		wpNameBox.setMaxLength(20);
		wpNameBox.setHint(Component.literal("Enter name (e.g. Base)"));
		addRenderableWidget(wpNameBox);

		addRenderableWidget(Button.builder(
			Component.literal("+ SAVE HERE"),
			b -> {
				String name = wpNameBox.getValue().trim();
				if (name.isEmpty()) name = "WP" + (cfg.waypoints.size() + 1);
				saveWaypointAtPlayer(cfg, name, 0xFF38F5D4, true);
				rebuildKeepTab();
			}
		).bounds(x0 + 164, y, 78, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("SET HOME"),
			b -> {
				saveWaypointAtPlayer(cfg, "HOME", 0xFFFFB020, true);
				rebuildKeepTab();
			}
		).bounds(x0 + 246, y, 68, 18).build());

		addRenderableWidget(Button.builder(
			Component.literal("NAV: " + onOff(autopilot.waypointNavEnabled)),
			b -> { autopilot.toggleWaypointNav(this.minecraft); rebuildKeepTab(); }
		).bounds(x0 + 318, y, panelW - 20 - 318, 18).build());

		// List up to 7 waypoints neatly
		int ly = y + 30;
		int maxShow = Math.min(7, cfg.waypoints.size());
		for (int i = 0; i < maxShow; i++) {
			Waypoint wp = cfg.waypoints.get(i);
			boolean isActive = wp.name.equalsIgnoreCase(cfg.activeWaypointName);
			String wpName = wp.name;
			addRenderableWidget(Button.builder(
				Component.literal(isActive ? "ACTIVE" : "SELECT"),
				b -> {
					cfg.activeWaypointName = wpName;
					cfg.save();
					rebuildKeepTab();
				}
			).bounds(panelX + panelW - 102, ly + i * 22, 52, 17).build());

			addRenderableWidget(Button.builder(
				Component.literal("DEL"),
				b -> {
					cfg.removeWaypoint(wpName);
					rebuildKeepTab();
				}
			).bounds(panelX + panelW - 46, ly + i * 22, 36, 17).build());
		}

		if (!cfg.activeWaypointName.isEmpty()) {
			addRenderableWidget(Button.builder(
				Component.literal("CLEAR ACTIVE TARGET"),
				b -> { cfg.activeWaypointName = ""; cfg.save(); rebuildKeepTab(); }
			).bounds(x0, panelY + panelH - 26, 140, 18).build());
		}
	}

	private void initLogTab(PilotConfig cfg, int y) {
		addRenderableWidget(Button.builder(
			Component.literal("CLEAR FLIGHT LOG"),
			b -> { cfg.flightLogs.clear(); cfg.save(); rebuildKeepTab(); }
		).bounds(panelX + panelW - 122, panelY + panelH - 26, 112, 18).build());
	}

	private void addToggle(int x, int y, int w, String label, boolean state, Runnable toggle) {
		addRenderableWidget(Button.builder(
			Component.literal((state ? "● " : "○ ") + label),
			b -> {
				toggle.run();
				PilotConfig.get().save();
				rebuildKeepTab();
			}
		).bounds(x, y, w, 17).build());
	}

	private void rebuildKeepTab() {
		this.clearWidgets();
		this.init();
	}

	private void saveWaypointAtPlayer(PilotConfig cfg, String name, int color, boolean activate) {
		if (this.minecraft == null || this.minecraft.player == null || this.minecraft.level == null) return;
		Waypoint wp = new Waypoint(
			name,
			Math.round(this.minecraft.player.getX()),
			Math.round(this.minecraft.player.getY()),
			Math.round(this.minecraft.player.getZ()),
			this.minecraft.level.dimension().identifier().toString(),
			color
		);
		cfg.setOrUpdateWaypoint(wp);
		if (activate) {
			cfg.activeWaypointName = name;
			cfg.save();
		}
		PilotSounds.playWaypointReached(this.minecraft);
	}

	private static String onOff(boolean b) {
		return b ? "ON" : "OFF";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		this.extractTransparentBackground(g);
		Font font = this.font;
		drawPanel(g, panelX, panelY, panelW, panelH, 0.90f, autopilot.teslaFsdEnabled ? TeslaFsdRenderer.TESLA_BLUE : COLOR_CYAN);
		drawPanelHeader(g, font, panelX, panelY, panelW, "ELYTRA PILOT CONSOLE", "v1.1.1 TESLA FSD  •  MC 26.2",
			autopilot.teslaFsdEnabled ? TeslaFsdRenderer.TESLA_BLUE : COLOR_CYAN);

		PilotConfig cfg = PilotConfig.get();
		if (tab == Tab.BOARDS) {
			drawScaledText(g, font, "DATA BOARDS & TESLA LIDAR", panelX + 12, panelY + 88, 0.64f, COLOR_LABEL, false);
			drawScaledText(g, font, "TESLA FSD SAFETY, AVOIDANCE & AUTOPILOT", panelX + 12, panelY + 174, 0.64f, TeslaFsdRenderer.TESLA_BLUE, false);
		} else if (tab == Tab.WAYPOINTS) {
			int ly = panelY + 78;
			if (cfg.waypoints.isEmpty()) {
				drawScaledCenteredText(g, font, "No waypoints saved yet. Enter a name above or press [N] while flying!",
					panelX + panelW * 0.5f, ly + 40, 0.78f, COLOR_LABEL, false);
			} else {
				int maxShow = Math.min(7, cfg.waypoints.size());
				for (int i = 0; i < maxShow; i++) {
					Waypoint wp = cfg.waypoints.get(i);
					boolean isActive = wp.name.equalsIgnoreCase(cfg.activeWaypointName);
					int rowY = ly + i * 22;
					g.fill(panelX + 10, rowY, panelX + panelW - 106, rowY + 17, isActive ? 0x5538F5D4 : 0x550C1B26);
					g.outline(panelX + 10, rowY, panelW - 116, 17, isActive ? COLOR_CYAN : 0x4438F5D4);
					double dist = Math.hypot(wp.x - telemetry.x, wp.z - telemetry.z);
					String dimTag = wp.dimension != null && wp.dimension.endsWith("the_nether") ? "NTH"
						: (wp.dimension != null && wp.dimension.endsWith("the_end") ? "END" : "OW");
					String info = String.format(Locale.ROOT, "%s  [%s]  %d, %d, %d  (%.0fm)",
						wp.name, dimTag, Math.round(wp.x), Math.round(wp.y), Math.round(wp.z), dist);
					drawScaledText(g, font, info, panelX + 16, rowY + 5, 0.72f, isActive ? COLOR_CYAN : COLOR_WHITE, false);
				}
				if (cfg.waypoints.size() > 7) {
					drawScaledText(g, font, "+" + (cfg.waypoints.size() - 7) + " more (use /pilot wp list)",
						panelX + 12, ly + 7 * 22 + 2, 0.65f, COLOR_DIM, false);
				}
			}
		} else {
			drawLogTable(g, font, cfg, panelX + 12, panelY + 50, panelW - 24);
		}

		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	private void drawLogTable(GuiGraphicsExtractor g, Font font, PilotConfig cfg, int x, int y, int w) {
		List<FlightLogEntry> logs = cfg.flightLogs;
		g.fill(x, y, x + w, y + 13, 0x70163042);
		drawScaledText(g, font, "RATING", x + 4, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "DIM", x + 58, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "TIME", x + 114, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "DIST", x + 158, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "MAX SPD", x + 206, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "MAX ALT", x + 266, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "PEAK G", x + 318, y + 3, 0.66f, COLOR_CYAN, false);
		drawScaledText(g, font, "RKT", x + 364, y + 3, 0.66f, COLOR_CYAN, false);

		if (logs.isEmpty()) {
			drawScaledCenteredText(g, font, "No flights logged yet. Take off with an Elytra to record flights!",
				x + w * 0.5f, y + 66, 0.78f, COLOR_LABEL, false);
			return;
		}

		int maxRows = Math.min(10, logs.size());
		for (int i = 0; i < maxRows; i++) {
			FlightLogEntry e = logs.get(i);
			int ry = y + 15 + i * 16;
			g.fill(x, ry, x + w, ry + 14, i % 2 == 0 ? 0x440D1B26 : 0x220D1B26);
			int rCol = e.rating.startsWith("BUTTER") || e.rating.equals("SMOOTH") ? COLOR_GREEN
				: (e.rating.equals("FIRM") ? COLOR_AMBER : COLOR_RED);
			drawScaledText(g, font, e.rating, x + 4, ry + 4, 0.64f, rCol, false);
			drawScaledText(g, font, e.dimension, x + 58, ry + 4, 0.64f, COLOR_LABEL, false);
			drawScaledText(g, font, FlightTelemetry.formatTime(e.durationSec), x + 114, ry + 4, 0.64f, COLOR_WHITE, false);
			drawScaledText(g, font, String.format(Locale.ROOT, "%.0fm", e.distance), x + 158, ry + 4, 0.64f, COLOR_WHITE, false);
			drawScaledText(g, font, String.format(Locale.ROOT, "%.1f %s", e.maxSpeedBps * cfg.speedUnit.factor, cfg.speedUnit.shortLabel),
				x + 206, ry + 4, 0.64f, COLOR_CYAN, false);
			drawScaledText(g, font, String.format(Locale.ROOT, "%.0fm", e.maxAltitude), x + 266, ry + 4, 0.64f, COLOR_WHITE, false);
			drawScaledText(g, font, String.format(Locale.ROOT, "%.1fG", e.maxG), x + 318, ry + 4, 0.64f, COLOR_AMBER, false);
			drawScaledText(g, font, String.valueOf(e.rocketsUsed), x + 364, ry + 4, 0.64f, COLOR_WHITE, false);
		}
	}
}
