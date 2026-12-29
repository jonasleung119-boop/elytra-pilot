package com.elytrapilot.data;

public class FlightLogEntry {
	public String dimension;
	public double durationSec;
	public double distance;
	public double maxSpeedBps;
	public double maxAltitude;
	public double maxG;
	public int rocketsUsed;
	public double landingVsi;
	public String rating;

	public FlightLogEntry() {
	}

	public FlightLogEntry(
		String dimension,
		double durationSec,
		double distance,
		double maxSpeedBps,
		double maxAltitude,
		double maxG,
		int rocketsUsed,
		double landingVsi,
		String rating
	) {
		this.dimension = dimension;
		this.durationSec = durationSec;
		this.distance = distance;
		this.maxSpeedBps = maxSpeedBps;
		this.maxAltitude = maxAltitude;
		this.maxG = maxG;
		this.rocketsUsed = rocketsUsed;
		this.landingVsi = landingVsi;
		this.rating = rating;
	}
}
