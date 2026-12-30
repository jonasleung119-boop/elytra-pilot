package com.elytrapilot;

import com.elytrapilot.data.FlightLogEntry;
import com.elytrapilot.data.Waypoint;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class PilotConfig {
	public enum LayoutMode {
		FULL("FULL"),
		TESLA("TESLA FSD"),
		COMPACT("COMPACT"),
		MINIMAL("MINIMAL"),
		OFF("OFF");

		public final String label;

		LayoutMode(String label) {
			this.label = label;
		}

		public LayoutMode next() {
			LayoutMode[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public enum SpeedUnit {
		BPS("m/s", 1.0, "b/s"),
		KMH("km/h", 3.6, "km/h"),
		KNOTS("kt", 1.94384, "kt");

		public final String label;
		public final double factor;
		public final String shortLabel;

		SpeedUnit(String label, double factor, String shortLabel) {
			this.label = label;
			this.factor = factor;
			this.shortLabel = shortLabel;
		}

		public SpeedUnit next() {
			SpeedUnit[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("elytrapilot.json");
	private static PilotConfig instance;

	// General
	public boolean hudEnabled = true;
	public LayoutMode layoutMode = LayoutMode.FULL;
	public SpeedUnit speedUnit = SpeedUnit.BPS;
	public boolean groundPreview = false;
	public float panelOpacity = 0.72f;
	public float hudScale = 1.0f;
	public boolean audioAlerts = true;
	public boolean gpwsWarnings = true;
	public boolean showDebriefToast = true;

	// Camera & flight feel
	public boolean cameraBankEnabled = true;
	public float cameraBankStrength = 1.0f;
	public float autoLevelTargetPitch = -2.5f; // optimal cruise glide slightly nose-down
	public float autopilotTurnRate = 3.2f;
	public float autopilotPitchRate = 2.6f;

	// Tesla FSD & LiDAR Safety Suite
	public boolean showTeslaLidar = true;
	public boolean lidarCollisionAlerts = true;
	public boolean teslaAutoEvade = true;
	public boolean teslaAutoBoost = true;
	public float teslaCruiseSpeedBps = 28.0f;

	// Individual Data Boards
	public boolean showCompass = true;
	public boolean showArtificialHorizon = true;
	public boolean showSpeedTape = true;
	public boolean showAltitudeTape = true;
	public boolean showTelemetryGraphs = true;
	public boolean showNavBoard = true;
	public boolean showAirframeBoard = true;
	public boolean showTerrainRadar = true;
	public boolean showEnvironmentStrip = true;
	public boolean showFlightDirector = true;
	public boolean showFpvReticle = true;
	public boolean showCrosshairInfo = true;

	// Waypoints & Navigation
	public List<Waypoint> waypoints = new ArrayList<>();
	public String activeWaypointName = "";

	// Recent Flight Logs (max 15)
	public List<FlightLogEntry> flightLogs = new ArrayList<>();

	public static PilotConfig get() {
		if (instance == null) {
			instance = load();
		}
		return instance;
	}

	public static PilotConfig load() {
		if (Files.exists(CONFIG_PATH)) {
			try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
				PilotConfig cfg = GSON.fromJson(reader, PilotConfig.class);
				if (cfg != null) {
					cfg.sanitize();
					return cfg;
				}
			} catch (Exception e) {
				System.err.println("[ElytraPilot] Failed to load config, using defaults: " + e.getMessage());
			}
		}
		PilotConfig defaults = new PilotConfig();
		defaults.save();
		return defaults;
	}

	private void sanitize() {
		if (layoutMode == null) layoutMode = LayoutMode.FULL;
		if (speedUnit == null) speedUnit = SpeedUnit.BPS;
		if (waypoints == null) waypoints = new ArrayList<>();
		if (flightLogs == null) flightLogs = new ArrayList<>();
		if (activeWaypointName == null) activeWaypointName = "";
		panelOpacity = Math.max(0.15f, Math.min(0.95f, panelOpacity));
		hudScale = Math.max(0.75f, Math.min(1.25f, hudScale));
		cameraBankStrength = Math.max(0.0f, Math.min(2.0f, cameraBankStrength));
		autoLevelTargetPitch = Math.max(-45.0f, Math.min(45.0f, autoLevelTargetPitch));
		autopilotTurnRate = Math.max(0.5f, Math.min(10.0f, autopilotTurnRate));
		autopilotPitchRate = Math.max(0.5f, Math.min(10.0f, autopilotPitchRate));
	}

	public void save() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			System.err.println("[ElytraPilot] Failed to save config: " + e.getMessage());
		}
	}

	public Waypoint getActiveWaypoint(String currentDim) {
		if (activeWaypointName == null || activeWaypointName.isEmpty()) return null;
		for (Waypoint wp : waypoints) {
			if (wp.name.equalsIgnoreCase(activeWaypointName)) {
				if (currentDim == null || wp.dimension == null || wp.dimension.equals(currentDim)) {
					return wp;
				}
			}
		}
		// Fallback match ignoring dimension so user can still see target exists
		return null;
	}

	public Waypoint findWaypoint(String name) {
		for (Waypoint wp : waypoints) {
			if (wp.name.equalsIgnoreCase(name)) return wp;
		}
		return null;
	}

	public void setOrUpdateWaypoint(Waypoint wp) {
		Waypoint existing = findWaypoint(wp.name);
		if (existing != null) {
			existing.x = wp.x;
			existing.y = wp.y;
			existing.z = wp.z;
			existing.dimension = wp.dimension;
			existing.color = wp.color;
		} else {
			waypoints.add(wp);
		}
		save();
	}

	public boolean removeWaypoint(String name) {
		boolean removed = waypoints.removeIf(wp -> wp.name.equalsIgnoreCase(name));
		if (removed && activeWaypointName.equalsIgnoreCase(name)) {
			activeWaypointName = "";
		}
		if (removed) save();
		return removed;
	}

	public void addFlightLog(FlightLogEntry entry) {
		flightLogs.add(0, entry);
		while (flightLogs.size() > 15) {
			flightLogs.remove(flightLogs.size() - 1);
		}
		save();
	}
}
