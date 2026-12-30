package com.elytrapilot;

import com.elytrapilot.command.PilotCommands;
import com.elytrapilot.control.AutopilotController;
import com.elytrapilot.control.PilotSounds;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.Waypoint;
import com.elytrapilot.render.PilotConsoleScreen;
import com.elytrapilot.render.PilotHudRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

public class ElytraPilotClient implements ClientModInitializer {
	public static final String MOD_ID = "elytrapilot";

	private final FlightTelemetry telemetry = new FlightTelemetry();
	private final AutopilotController autopilot = new AutopilotController();
	private final PilotHudRenderer hudRenderer = new PilotHudRenderer(telemetry, autopilot);

	private KeyMapping keyCycleMode;
	private KeyMapping keyToggleHud;
	private KeyMapping keyOpenScreen;
	private KeyMapping keyToggleFsd;
	private KeyMapping keyToggleAutopilot;
	private KeyMapping keyToggleWaypointNav;
	private KeyMapping keyQuickWaypoint;
	private KeyMapping keyTogglePreview;

	@Override
	public void onInitializeClient() {
		// Initialize config on startup
		PilotConfig.get();

		// Register custom keybind category (26.2 KeyMapping.Category record)
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

		keyCycleMode = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.cycle_mode", InputConstants.Type.KEYSYM, InputConstants.KEY_H, category));
		keyOpenScreen = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.open_screen", InputConstants.Type.KEYSYM, InputConstants.KEY_M, category));
		keyToggleFsd = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.toggle_fsd", InputConstants.Type.KEYSYM, InputConstants.KEY_B, category));
		keyToggleAutopilot = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.toggle_autopilot", InputConstants.Type.KEYSYM, InputConstants.KEY_J, category));
		keyToggleWaypointNav = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.toggle_waypoint_nav", InputConstants.Type.KEYSYM, InputConstants.KEY_K, category));
		keyQuickWaypoint = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.quick_waypoint", InputConstants.Type.KEYSYM, InputConstants.KEY_N, category));
		keyTogglePreview = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.toggle_preview", InputConstants.Type.KEYSYM, InputConstants.KEY_V, category));
		keyToggleHud = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.elytrapilot.toggle_hud", InputConstants.Type.KEYSYM, InputConstants.KEY_U, category));

		// Register HUD overlay element cleanly before Chat so chat/toasts never fight panels
		HudElementRegistry.attachElementBefore(
			net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CHAT,
			Identifier.fromNamespaceAndPath(MOD_ID, "pilot_hud"),
			hudRenderer::extractRenderState
		);

		// Register client commands under /pilot
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
			PilotCommands.register(dispatcher, telemetry, autopilot)
		);

		// Register per-tick telemetry, autopilot, and keybind handling
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || mc.level == null) {
				AutopilotController.setCameraRollRad(0f);
				return;
			}

			PilotConfig cfg = PilotConfig.get();

			while (keyCycleMode.consumeClick()) {
				cfg.layoutMode = cfg.layoutMode.next();
				cfg.hudEnabled = cfg.layoutMode != PilotConfig.LayoutMode.OFF;
				cfg.save();
				PilotSounds.playClick(mc);
				mc.player.sendOverlayMessage(Component.literal("§b[PILOT] §fHUD Layout: §e" + cfg.layoutMode.label));
			}

			while (keyToggleHud.consumeClick()) {
				cfg.hudEnabled = !cfg.hudEnabled;
				cfg.save();
				PilotSounds.playClick(mc);
				mc.player.sendOverlayMessage(Component.literal("§b[PILOT] §fHUD: " + (cfg.hudEnabled ? "§aON" : "§cOFF")));
			}

			while (keyTogglePreview.consumeClick()) {
				cfg.groundPreview = !cfg.groundPreview;
				cfg.save();
				PilotSounds.playClick(mc);
				mc.player.sendOverlayMessage(Component.literal("§b[PILOT] §fGround Preview: " + (cfg.groundPreview ? "§aON" : "§cOFF")));
			}

			while (keyOpenScreen.consumeClick()) {
				mc.gui.setScreen(new PilotConsoleScreen(telemetry, autopilot));
			}

			while (keyToggleFsd.consumeClick()) {
				autopilot.toggleTeslaFsd(mc, telemetry);
				mc.player.sendOverlayMessage(Component.literal("§9[TESLA FSD] §fAutopilot: "
					+ (autopilot.teslaFsdEnabled ? "§bENGAGED (LiDAR Evade " + (cfg.teslaAutoEvade ? "ON" : "OFF") + ")" : "§cDISENGAGED")));
			}

			while (keyToggleAutopilot.consumeClick()) {
				autopilot.toggleAutoLevel(mc);
				mc.player.sendOverlayMessage(Component.literal("§b[PILOT] §fAuto-Level Glide: " + (autopilot.autoLevelEnabled ? "§aON" : "§cOFF")));
			}

			while (keyToggleWaypointNav.consumeClick()) {
				autopilot.toggleWaypointNav(mc);
				mc.player.sendOverlayMessage(Component.literal("§b[PILOT] §fWaypoint Nav Hold: " + (autopilot.waypointNavEnabled ? "§aON" : "§cOFF")));
			}

			while (keyQuickWaypoint.consumeClick()) {
				String name = "WP" + (cfg.waypoints.size() + 1);
				Waypoint wp = new Waypoint(
					name,
					Math.round(mc.player.getX()),
					Math.round(mc.player.getY()),
					Math.round(mc.player.getZ()),
					mc.level.dimension().identifier().toString(),
					0xFF38F5D4
				);
				cfg.setOrUpdateWaypoint(wp);
				cfg.activeWaypointName = name;
				cfg.save();
				PilotSounds.playWaypointReached(mc);
				mc.player.sendOverlayMessage(Component.literal(String.format(Locale.ROOT,
					"§b[PILOT] §fSaved & targeting §e%s §7(%.0f, %.0f, %.0f)", name, wp.x, wp.y, wp.z)));
			}

			telemetry.tick(mc, autopilot.autoLevelEnabled, autopilot.waypointNavEnabled, autopilot.teslaFsdEnabled, autopilot.evadingObstacle);
			autopilot.tick(mc, telemetry);
		});
	}
}
