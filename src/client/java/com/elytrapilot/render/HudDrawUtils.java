package com.elytrapilot.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

public final class HudDrawUtils {
	private HudDrawUtils() {
	}

	public static final int COLOR_CYAN = 0xFF38F5D4;
	public static final int COLOR_BLUE = 0xFF56C2FF;
	public static final int COLOR_GREEN = 0xFF4CD964;
	public static final int COLOR_AMBER = 0xFFFFB020;
	public static final int COLOR_RED = 0xFFFF3A3A;
	public static final int COLOR_PURPLE = 0xFFB088FF;
	public static final int COLOR_WHITE = 0xFFEAF7FF;
	public static final int COLOR_LABEL = 0xFF7CA5B8;
	public static final int COLOR_DIM = 0xFF4A6678;

	public static int bg(float opacity) {
		int a = Math.max(20, Math.min(245, Math.round(opacity * 255.0f)));
		return (a << 24) | 0x09131C;
	}

	public static int borderColor(int accent, int alpha) {
		return ((alpha & 0xFF) << 24) | (accent & 0x00FFFFFF);
	}

	/**
	 * Draws a sleek avionics glass-cockpit panel with translucent slate background,
	 * subtle outer border, corner bracket ticks, and an accent top header strip.
	 */
	public static void drawPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity, int accent) {
		// Translucent body
		g.fill(x, y, x + w, y + h, bg(opacity));
		// Subtle border
		g.outline(x, y, w, h, borderColor(accent, 95));
		// Top accent hairline
		g.fill(x, y, x + w, y + 1, borderColor(accent, 210));
		// Subtle corner ticks (avionics bezel look)
		int b = 4;
		int c = borderColor(accent, 240);
		g.fill(x, y, x + b, y + 1, c);
		g.fill(x, y, x + 1, y + b, c);
		g.fill(x + w - b, y, x + w, y + 1, c);
		g.fill(x + w - 1, y, x + w, y + b, c);
		g.fill(x, y + h - 1, x + b, y + h, c);
		g.fill(x, y + h - b, x + 1, y + h, c);
		g.fill(x + w - b, y + h - 1, x + w, y + h, c);
		g.fill(x + w - 1, y + h - b, x + w, y + h, c);
	}

	/**
	 * Draws a small header title strip inside a panel.
	 */
	public static void drawPanelHeader(GuiGraphicsExtractor g, Font font, int x, int y, int w, String title, String badge, int accent) {
		g.fill(x + 1, y + 1, x + w - 1, y + 11, borderColor(accent, 32));
		g.fill(x + 1, y + 11, x + w - 1, y + 12, borderColor(accent, 80));
		drawScaledText(g, font, title, x + 4, y + 3, 0.72f, accent, false);
		if (badge != null && !badge.isEmpty()) {
			int bw = Math.round(font.width(badge) * 0.70f);
			drawScaledText(g, font, badge, x + w - bw - 4, y + 3, 0.70f, COLOR_WHITE, false);
		}
	}

	public static void drawScaledText(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, boolean shadow) {
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		g.text(font, text, 0, 0, color, shadow);
		pose.popMatrix();
	}

	public static void drawScaledRightText(GuiGraphicsExtractor g, Font font, String text, float rightX, float y, float scale, int color, boolean shadow) {
		float w = font.width(text) * scale;
		drawScaledText(g, font, text, rightX - w, y, scale, color, shadow);
	}

	public static void drawScaledCenteredText(GuiGraphicsExtractor g, Font font, String text, float centerX, float y, float scale, int color, boolean shadow) {
		float w = font.width(text) * scale;
		drawScaledText(g, font, text, centerX - w * 0.5f, y, scale, color, shadow);
	}

	public static void drawPill(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label, int color, boolean active) {
		int fill = active ? borderColor(color, 180) : 0x60101E28;
		int border = active ? color : borderColor(color, 100);
		int textCol = active ? 0xFF041016 : color;
		g.fill(x, y, x + w, y + h, fill);
		g.outline(x, y, w, h, border);
		drawScaledCenteredText(g, font, label, x + w * 0.5f, y + (h - 5.5f) * 0.5f, 0.66f, textCol, false);
	}

	public static void drawBar(GuiGraphicsExtractor g, int x, int y, int w, int h, float pct, int fillColor, int bgColor) {
		pct = Math.max(0f, Math.min(1f, pct));
		g.fill(x, y, x + w, y + h, bgColor);
		int fillW = Math.round(w * pct);
		if (fillW > 0) {
			g.fill(x, y, x + fillW, y + h, fillColor);
		}
		g.outline(x, y, w, h, 0x55FFFFFF);
	}

	/**
	 * Draws a rolling sparkline graph from a circular buffer.
	 */
	public static void drawSparkline(
		GuiGraphicsExtractor g,
		Font font,
		int x,
		int y,
		int w,
		int h,
		float[] buffer,
		int head,
		float minVal,
		float maxVal,
		int lineColor,
		String label,
		String curValText,
		boolean zeroLine
	) {
		g.fill(x, y, x + w, y + h, 0x70061018);
		g.outline(x, y, w, h, 0x4538F5D4);

		float range = Math.max(0.01f, maxVal - minVal);
		if (zeroLine && minVal < 0f && maxVal > 0f) {
			int zy = y + h - 1 - Math.round((0f - minVal) / range * (h - 2));
			g.fill(x + 1, zy, x + w - 1, zy + 1, 0x44FFFFFF);
		}

		int n = buffer.length;
		int prevPy = -1;
		for (int i = 0; i < w - 2; i++) {
			int idxOffset = (i * n) / Math.max(1, w - 2);
			int idx = (head + idxOffset) % n;
			float v = Math.max(minVal, Math.min(maxVal, buffer[idx]));
			float norm = (v - minVal) / range;
			int px = x + 1 + i;
			int py = y + h - 2 - Math.round(norm * (h - 4));
			// Soft fill underneath
			g.fill(px, py, px + 1, y + h - 1, borderColor(lineColor, 48));
			// Bright sparkline pixel
			if (prevPy >= 0 && Math.abs(py - prevPy) > 1) {
				int y0 = Math.min(py, prevPy);
				int y1 = Math.max(py, prevPy);
				g.fill(px, y0, px + 1, y1 + 1, lineColor);
			} else {
				g.fill(px, py, px + 1, py + 1, lineColor);
			}
			prevPy = py;
		}

		drawScaledText(g, font, label, x + 2, y + 2, 0.58f, COLOR_LABEL, false);
		drawScaledRightText(g, font, curValText, x + w - 2, y + 2, 0.58f, COLOR_WHITE, false);
	}

	/**
	 * Draws a crisp rotated line segment using Blaze3D matrix transform (Vulkan + OpenGL safe).
	 */
	public static void drawLine(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float thickness, int color) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float len = (float) Math.hypot(dx, dy);
		if (len < 0.25f) return;
		float angle = (float) Math.atan2(dy, dx);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(x0, y0);
		pose.rotate(angle);
		g.fill(0, Math.round(-thickness * 0.5f), Math.max(1, Math.round(len)), Math.max(1, Math.round(thickness * 0.5f)), color);
		pose.popMatrix();
	}

	/**
	 * Draws a crisp dashed line between two points using the active Matrix3x2fStack transform.
	 */
	public static void drawDashedHLine(GuiGraphicsExtractor g, int x0, int x1, int y, int dash, int gap, int color) {
		int step = dash + gap;
		for (int x = x0; x < x1; x += step) {
			g.fill(x, y, Math.min(x1, x + dash), y + 1, color);
		}
	}

	/**
	 * Draws a single row label (left muted) + value (right crisp).
	 */
	public static void drawKV(GuiGraphicsExtractor g, Font font, int x, int rightX, int y, String key, String val, float scale, int valColor) {
		drawScaledText(g, font, key, x, y, scale, COLOR_LABEL, false);
		drawScaledRightText(g, font, val, rightX, y, scale, valColor, false);
	}
}
