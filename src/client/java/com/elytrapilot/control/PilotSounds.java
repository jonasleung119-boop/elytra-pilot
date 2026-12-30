package com.elytrapilot.control;

import com.elytrapilot.PilotConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

public final class PilotSounds {
	private PilotSounds() {
	}

	public static void playTerrainWarning(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), 1.85f, 0.55f));
	}

	public static void playStallWarning(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.72f, 0.50f));
	}

	public static void playCaution(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.3f, 0.35f));
	}

	public static void playAutopilotToggle(Minecraft mc, boolean enabled) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(
			SoundEvents.NOTE_BLOCK_PLING.value(),
			enabled ? 1.55f : 0.92f,
			0.35f
		));
	}

	public static void playWaypointReached(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.35f, 0.45f));
	}

	public static void playLandingRating(Minecraft mc, boolean smooth) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(
			smooth ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value(),
			smooth ? 1.65f : 0.85f,
			0.40f
		));
	}

	public static void playClick(Minecraft mc) {
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.30f));
	}

	/** Iconic Tesla Autopilot engage chime (clean rising chime). */
	public static void playTeslaEngage(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.18f, 0.48f));
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.50f, 0.38f));
	}

	/** Tesla Autopilot disengage chime (gentle falling tone). */
	public static void playTeslaDisengage(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.85f, 0.45f));
	}

	/** Urgent Tesla Forward Collision Warning (FCW) rapid high beep. */
	public static void playCollisionFcw(Minecraft mc) {
		if (!PilotConfig.get().audioAlerts) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), 1.98f, 0.62f));
	}
}
