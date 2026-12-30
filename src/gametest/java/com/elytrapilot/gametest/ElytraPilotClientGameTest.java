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
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.Blocks;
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

			singleplayer.getServer().runCommand("time set 2400");
			singleplayer.getServer().runCommand("weather clear");
			context.waitTicks(3);

			// Build a real skyline of skyscrapers right along the +Z flight corridor so Tesla LiDAR detects buildings!
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = singleplayer.getConnection().getServerPlayer();
				ServerLevel lvl = player.level();
				player.setInvulnerable(true);

				int bx = (int) Math.floor(player.getX());
				int bz = (int) Math.floor(player.getZ());

				// Main central skyscraper right in the flight corridor at Z + 62
				buildSkyscraper(lvl, bx - 6, bz + 58, 12, 12, 62, 152, true);
				// Left flanking building at X - 20, Z + 42
				buildSkyscraper(lvl, bx - 26, bz + 38, 10, 10, 62, 146, false);
				// Right flanking building at X + 18, Z + 48
				buildSkyscraper(lvl, bx + 16, bz + 44, 10, 10, 62, 140, false);

				// Equip worn Elytra + Firework Rockets
				ItemStack elytra = new ItemStack(Items.ELYTRA);
				elytra.setDamageValue(60);
				player.setItemSlot(EquipmentSlot.CHEST, elytra);

				ItemStack rocketsMain = new ItemStack(Items.FIREWORK_ROCKET, 48);
				rocketsMain.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
				player.getInventory().setItem(0, rocketsMain);

				ItemStack rocketsReserve = new ItemStack(Items.FIREWORK_ROCKET, 32);
				rocketsReserve.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
				player.getInventory().setItem(9, rocketsReserve);

				// Launch facing straight toward the central skyscraper (+Z, yaw=0) from 52 blocks away!
				player.teleportTo(bx + 0.5, 124.0, bz + 4.0);
				player.setYRot(0.0f);
				player.setXRot(2.0f);
				player.setDeltaMovement(new Vec3(0.0, -0.1, 0.0));
			});

			singleplayer.getConnection().waitForClientboundPackets();
			context.waitTicks(3);

			// Select rockets & deploy Elytra
			context.getInput().pressKey(InputConstants.KEY_1);
			context.runOnClient(mc -> {
				if (mc.player != null) {
					mc.player.setYRot(0.0f);
					mc.player.setXRot(2.0f);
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

			// Configure TESLA FSD layout & active waypoint past the skyline
			context.runOnClient(mc -> {
				PilotConfig cfg = PilotConfig.get();
				cfg.hudEnabled = true;
				cfg.layoutMode = PilotConfig.LayoutMode.TESLA;
				cfg.speedUnit = PilotConfig.SpeedUnit.BPS;
				cfg.cameraBankEnabled = true;
				cfg.cameraBankStrength = 1.0f;
				cfg.showTeslaLidar = true;
				cfg.lidarCollisionAlerts = true;
				cfg.teslaAutoEvade = true;
				cfg.teslaAutoBoost = true;
				cfg.groundPreview = false;

				double px = mc.player != null ? mc.player.getX() : 0;
				double pz = mc.player != null ? mc.player.getZ() : 0;
				String dim = mc.level != null ? mc.level.dimension().identifier().toString() : "minecraft:overworld";
				cfg.waypoints.clear();
				cfg.setOrUpdateWaypoint(new Waypoint("Skyport Tower", Math.round(px + 20), 115, Math.round(pz + 340), dim, 0xFF3E9BFF));
				cfg.setOrUpdateWaypoint(new Waypoint("HOME", Math.round(px - 150), 76, Math.round(pz - 120), dim, 0xFF38F5D4));
				cfg.activeWaypointName = "Skyport Tower";
				cfg.save();
				mc.gui.hud.getChat().clearMessages(false);
			});

			// Fire boost and fly straight toward the central skyscraper for ~16 ticks so we approach ~22-26m out!
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			for (int t = 0; t < 16; t++) {
				context.runOnClient(mc -> {
					if (mc.player != null) {
						if (!mc.player.isFallFlying() && mc.player.tryToStartFallFlying()) {
							mc.player.connection.send(new ServerboundPlayerCommandPacket(
								mc.player,
								ServerboundPlayerCommandPacket.Action.START_FALL_FLYING
							));
						}
						mc.player.setYRot(0.0f);
						mc.player.setXRot(1.0f);
					}
				});
				context.waitTick();
			}

			// Engage Tesla FSD Autopilot via [B]! Right as we face the skyscraper ~18-24m away, FSD detects BLDG & starts evading!
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(4);
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));

			// Screenshot 1: TESLA FSD MODE — Imminent Building Crash Detection + Active FSD Auto-Evade!
			context.takeScreenshot(TestScreenshotOptions.of("01_tesla_lidar_crash_evade")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Let Tesla FSD Autopilot actively dodge the skyscraper and smoothly rejoin its glowing Tesla Blue cruise course!
			for (int t = 0; t < 22; t++) {
				context.waitTick();
			}

			// Screenshot 2: TESLA FSD MODE — Smooth Autopilot Cruise & Banking after clearing the building!
			context.takeScreenshot(TestScreenshotOptions.of("02_tesla_fsd_cruise")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Switch to FULL mode via /pilot hud full (or config) to show all 9 boards including mid-left TESLA LIDAR!
			context.runOnClient(mc -> {
				PilotConfig cfg = PilotConfig.get();
				cfg.layoutMode = PilotConfig.LayoutMode.FULL;
				cfg.save();
				mc.gui.hud.getChat().clearMessages(false);
			});
			context.waitTicks(4);

			// Screenshot 3: FULL Glass-Cockpit Mode with ALL 9 Boards (including Tesla LiDAR mid-left + FSD active!)
			context.takeScreenshot(TestScreenshotOptions.of("03_full_mode_with_tesla_lidar")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			// Land smoothly & open Pilot Console [M] to verify updated v1.1 Tesla FSD controls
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
			context.waitTicks(4);

			context.getInput().pressKey(InputConstants.KEY_M);
			context.waitForScreen(PilotConsoleScreen.class);
			context.waitTicks(3);

			// Screenshot 4: Pilot Console v1.1 Tesla FSD tab
			context.takeScreenshot(TestScreenshotOptions.of("04_console_tesla_fsd")
				.disableCounterPrefix()
				.withDestinationDir(OUT_DIR));

			context.clickScreenButton("CLOSE");
			context.waitTicks(2);
		}
	}

	private static void buildSkyscraper(ServerLevel lvl, int minX, int minZ, int w, int d, int minY, int maxY, boolean glassFacade) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = minY; y <= maxY; y++) {
			boolean floorBand = (y % 5 == 0);
			for (int x = minX; x < minX + w; x++) {
				for (int z = minZ; z < minZ + d; z++) {
					boolean edgeX = (x == minX || x == minX + w - 1);
					boolean edgeZ = (z == minZ || z == minZ + d - 1);
					if (!edgeX && !edgeZ && y != maxY) continue; // hollow shell for fast generation
					pos.set(x, y, z);
					if (y == maxY) {
						lvl.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
					} else if (edgeX && edgeZ) {
						lvl.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
					} else if (floorBand) {
						lvl.setBlock(pos, Blocks.POLISHED_ANDESITE.defaultBlockState(), 2);
					} else if (glassFacade) {
						lvl.setBlock(pos, Blocks.GLASS.defaultBlockState(), 2);
					} else {
						lvl.setBlock(pos, Blocks.QUARTZ_BLOCK.defaultBlockState(), 2);
					}
				}
			}
		}
	}
}
