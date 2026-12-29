package com.elytrapilot.gametest;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.data.Waypoint;
import com.elytrapilot.render.PilotConsoleScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ElytraPilotClientGameTest implements FabricClientGameTest {
	private static final Path OUT_DIR = Path.of("screenshots");

	@Override
	public void runTest(ClientGameTestContext context) {
		try {
			Files.createDirectories(OUT_DIR);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}

		// 1280x720 window with GUI Scale 2 (640x360 scaled GUI)
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			mc.options.renderDistance().set(6);
			mc.options.simulationDistance().set(5);
			mc.options.cloudStatus().set(CloudStatus.FAST);
			mc.options.fov().set(82);
		});

		try (TestSingleplayerContext singleplayer = context.worldBuilder()
			.setUseConsistentSettings(true)
			.adjustSettings(settings -> {
				List<WorldCreationUiState.WorldTypeEntry> presets = settings.getNormalPresetList();
				if (!presets.isEmpty()) {
					settings.setWorldType(presets.get(0));
				}
				settings.setSeed("20260626");
				settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
				settings.setAllowCommands(true);
			})
			.create()) {

			singleplayer.getConnection().waitForChunksDownload(1500);
			singleplayer.getConnection().waitForChunksRender(false, 1500);

			// Clear bright morning sky and keep chat clean
			singleplayer.getServer().runCommand("time set 2200");
			singleplayer.getServer().runCommand("weather clear");
			context.waitTicks(4);

			// Equip Elytra (lightly worn) + Firework Rockets (Flight Duration 2) & launch over scenic hilly coast
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = singleplayer.getConnection().getServerPlayer();
				player.setInvulnerable(true);

				ItemStack elytra = new ItemStack(Items.ELYTRA);
				elytra.setDamageValue(64); // 368/432 (~85%)
				player.setItemSlot(EquipmentSlot.CHEST, elytra);

				ItemStack rocketsMain = new ItemStack(Items.FIREWORK_ROCKET, 48);
				rocketsMain.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
				player.getInventory().setItem(0, rocketsMain);

				ItemStack rocketsReserve = new ItemStack(Items.FIREWORK_ROCKET, 32);
				rocketsReserve.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
				player.getInventory().setItem(9, rocketsReserve);

				double px = player.getX();
				double pz = player.getZ();
				// Cruise at scenic altitude ~124 over hills & ocean (AGL ~40-60m)
				player.teleportTo(px, 126.0, pz);
				player.setYRot(-35.0f);
				player.setXRot(12.0f);
				player.setDeltaMovement(new Vec3(0.0, -0.15, 0.0));
			});

			singleplayer.getConnection().waitForClientboundPackets();
			context.waitTicks(3);

			// Select hotbar slot 1 & deploy Elytra properly on client+server
			context.getInput().pressKey(InputConstants.KEY_1);
			context.runOnClient(mc -> {
				if (mc.player != null) {
					mc.player.setYRot(-35.0f);
					mc.player.setXRot(10.0f);
					if (mc.player.tryToStartFallFlying()) {
						mc.player.connection.send(new ServerboundPlayerCommandPacket(
							mc.player,
							ServerboundPlayerCommandPacket.Action.START_FALL_FLYING
						));
					}
				}
			});
			singleplayer.getConnection().waitForServerboundPackets();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitTicks(2);

			// Configure waypoints & FULL HUD
			context.runOnClient(mc -> {
				PilotConfig cfg = PilotConfig.get();
				cfg.hudEnabled = true;
				cfg.layoutMode = PilotConfig.LayoutMode.FULL;
				cfg.speedUnit = PilotConfig.SpeedUnit.BPS;
				cfg.cameraBankEnabled = true;
				cfg.cameraBankStrength = 1.0f;
				cfg.groundPreview = false;

				double px = mc.player != null ? mc.player.getX() : 0;
				double pz = mc.player != null ? mc.player.getZ() : 0;
				String dim = mc.level != null ? mc.level.dimension().identifier().toString() : "minecraft:overworld";
				cfg.waypoints.clear();
				cfg.setOrUpdateWaypoint(new Waypoint("Skyport Base", Math.round(px + 260), 96, Math.round(pz + 320), dim, 0xFFFFB020));
				cfg.setOrUpdateWaypoint(new Waypoint("HOME", Math.round(px - 180), 74, Math.round(pz - 140), dim, 0xFF38F5D4));
				cfg.setOrUpdateWaypoint(new Waypoint("Nether Hub", 48, 118, -64, "minecraft:the_nether", 0xFFFF5555));
				cfg.activeWaypointName = "Skyport Base";
				cfg.save();

				// Clear setup command chat lines so HUD screenshots are crystal clean
				mc.gui.hud.getChat().clearMessages(false);
			});

			// Fire initial firework rocket to accelerate!
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);

			// Fly 50 ticks with smooth scenic banking over hills/ocean so sparklines, bank, and radar populate!
			for (int t = 0; t < 50; t++) {
				final int step = t;
				context.runOnClient(mc -> {
					if (mc.player != null) {
						if (!mc.player.isFallFlying() && mc.player.tryToStartFallFlying()) {
							mc.player.connection.send(new ServerboundPlayerCommandPacket(
								mc.player,
								ServerboundPlayerCommandPacket.Action.START_FALL_FLYING
							));
						}
						float yawDelta = step < 22 ? -0.5f : 1.15f;
						// Gentle scenic pitch looking slightly across landscape + sky horizon
						float pitchTarget = step < 18 ? 10.0f : (step < 34 ? -2.0f : 7.5f);
						mc.player.setYRot(mc.player.getYRot() + yawDelta);
						mc.player.setXRot(mc.player.getXRot() + (pitchTarget - mc.player.getXRot()) * 0.16f);
					}
				});
				if (step == 42) {
					// Fresh firework rocket right before screenshot so active THRUST ON burn bar is blazing!
					context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
				}
				context.waitTick();
			}

			// Clear any advancement/system chat lines right before cockpit capture
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));

			Boolean isFlying = context.computeOnClient(mc -> mc.player != null && mc.player.isFallFlying());
			System.out.println("[ElytraPilotGameTest] Mid-flight check isFallFlying=" + isFlying);
			if (!Boolean.TRUE.equals(isFlying)) {
				throw new AssertionError("Expected player to be actively Elytra gliding (isFallFlying=true)");
			}

			// Screenshot 1: FULL Glass-Cockpit HUD in mid-air flight (all 8 data boards + active boost + bank + terrain radar!)
			context.takeScreenshot(TestScreenshotOptions.of("01_full_cockpit_hud")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Engage Auto-Level [J] + Waypoint Nav [K] -> AP-DUAL mode!
			context.getInput().pressKey(InputConstants.KEY_J);
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitTicks(8);

			// Screenshot 2: Autopilot Engaged (AP-DUAL)
			context.takeScreenshot(TestScreenshotOptions.of("02_autopilot_dual_hud")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Cycle to COMPACT HUD via [H]
			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("03_compact_hud")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Cycle back to FULL (H -> MINIMAL, H -> OFF, H -> FULL)
			context.getInput().pressKey(InputConstants.KEY_H);
			context.getInput().pressKey(InputConstants.KEY_H);
			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitTicks(2);

			// Smooth touchdown -> generates real Flight Log entry & Touchdown Debrief Toast!
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = singleplayer.getConnection().getServerPlayer();
				player.stopFallFlying();
				int groundY = player.level().getHeight(
					Heightmap.Types.MOTION_BLOCKING,
					player.blockPosition().getX(),
					player.blockPosition().getZ()
				);
				player.teleportTo(player.getX(), groundY + 0.1, player.getZ());
				player.setDeltaMovement(Vec3.ZERO);
				player.setOnGround(true);
			});
			context.runOnClient(mc -> {
				if (mc.player != null) {
					mc.player.stopFallFlying();
					mc.player.setDeltaMovement(Vec3.ZERO);
				}
			});
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitTicks(5);

			// Screenshot 4: Touchdown Debrief Toast
			context.takeScreenshot(TestScreenshotOptions.of("04_touchdown_debrief")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Open Pilot Console via [M] keybind (100% conflict-free in Minecraft 26.2!)
			context.getInput().pressKey(InputConstants.KEY_M);
			context.waitForScreen(PilotConsoleScreen.class);
			context.waitTicks(3);

			// Screenshot 5: Pilot Console - BOARDS & HUD tab
			context.takeScreenshot(TestScreenshotOptions.of("05_console_boards")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Click WAYPOINTS tab
			context.clickScreenButton("WAYPOINTS");
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("06_console_waypoints")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Click FLIGHT LOG tab
			context.clickScreenButton("FLIGHT LOG");
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("07_console_flightlog")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Close Pilot Console cleanly
			context.clickScreenButton("CLOSE");
			context.waitTicks(2);
		}
	}
}
