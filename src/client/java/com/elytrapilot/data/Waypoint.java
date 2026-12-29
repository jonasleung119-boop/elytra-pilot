package com.elytrapilot.data;

public class Waypoint {
	public String name;
	public double x;
	public double y;
	public double z;
	public String dimension;
	public int color;

	public Waypoint() {
		this("WP", 0, 64, 0, "minecraft:overworld", 0xFF38F5D4);
	}

	public Waypoint(String name, double x, double y, double z, String dimension, int color) {
		this.name = name;
		this.x = x;
		this.y = y;
		this.z = z;
		this.dimension = dimension;
		this.color = color;
	}
}
