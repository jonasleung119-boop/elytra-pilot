package com.elytrapilot.command;

import com.elytrapilot.PilotConfig;
import com.elytrapilot.control.AutopilotController;
import com.elytrapilot.data.FlightLogEntry;
import com.elytrapilot.data.FlightTelemetry;
import com.elytrapilot.data.Waypoint;
import com.elytrapilot.render.PilotConsoleScreen;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class PilotCommands {
	private PilotCommands() {
	}

	public static void register(
		CommandDispatcher<FabricClientCommandSource> dispatcher,
		FlightTelemetry telemetry,
		AutopilotController autopilot
	) {
		dispatcher.register(ClientCommands.literal("pilot")
			.executes(ctx -> {
				sendHelp(ctx.getSource());
				return 1;
			})
			.then(ClientCommands.literal("ui").executes(ctx -> {
				Minecraft mc = ctx.getSource().getClient();
				mc.execute(() -> mc.gui.setScreen(new PilotConsoleScreen(telemetry, autopilot)));
				return 1;
			}))
			.then(ClientCommands.literal("help").executes(ctx -> {
				sendHelp(ctx.getSource());
				return 1;
			}))
			.then(ClientCommands.literal("preview").executes(ctx -> {
				PilotConfig cfg = PilotConfig.get();
				cfg.groundPreview = !cfg.groundPreview;
				cfg.save();
				ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fGround HUD preview: " + (cfg.groundPreview ? "§aON" : "§cOFF")));
				return 1;
			}))
			.then(ClientCommands.literal("hud")
				.then(ClientCommands.literal("full").executes(ctx -> setLayout(ctx.getSource(), PilotConfig.LayoutMode.FULL)))
				.then(ClientCommands.literal("tesla").executes(ctx -> setLayout(ctx.getSource(), PilotConfig.LayoutMode.TESLA)))
				.then(ClientCommands.literal("compact").executes(ctx -> setLayout(ctx.getSource(), PilotConfig.LayoutMode.COMPACT)))
				.then(ClientCommands.literal("minimal").executes(ctx -> setLayout(ctx.getSource(), PilotConfig.LayoutMode.MINIMAL)))
				.then(ClientCommands.literal("off").executes(ctx -> setLayout(ctx.getSource(), PilotConfig.LayoutMode.OFF)))
				.executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					cfg.layoutMode = cfg.layoutMode.next();
					cfg.hudEnabled = cfg.layoutMode != PilotConfig.LayoutMode.OFF;
					cfg.save();
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fHUD Layout: §e" + cfg.layoutMode.label));
					return 1;
				}))
			.then(ClientCommands.literal("fsd")
				.executes(ctx -> {
					autopilot.toggleTeslaFsd(ctx.getSource().getClient(), telemetry);
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fAutopilot: " + (autopilot.teslaFsdEnabled ? "§9ENGAGED" : "§cDISENGAGED")));
					return 1;
				})
				.then(ClientCommands.literal("on").executes(ctx -> {
					if (!autopilot.teslaFsdEnabled) autopilot.toggleTeslaFsd(ctx.getSource().getClient(), telemetry);
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fAutopilot: §9ENGAGED"));
					return 1;
				}))
				.then(ClientCommands.literal("off").executes(ctx -> {
					autopilot.disengageAll(ctx.getSource().getClient());
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fAutopilot: §cDISENGAGED"));
					return 1;
				})))
			.then(ClientCommands.literal("evade")
				.then(ClientCommands.literal("on").executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					cfg.teslaAutoEvade = true;
					cfg.save();
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fLiDAR Building Auto-Evade: §aON"));
					return 1;
				}))
				.then(ClientCommands.literal("off").executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					cfg.teslaAutoEvade = false;
					cfg.save();
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fLiDAR Building Auto-Evade: §cOFF"));
					return 1;
				})))
			.then(ClientCommands.literal("autoboost")
				.then(ClientCommands.literal("on").executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					cfg.teslaAutoBoost = true;
					cfg.save();
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fAuto-Boost Cruise: §aON"));
					return 1;
				}))
				.then(ClientCommands.literal("off").executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					cfg.teslaAutoBoost = false;
					cfg.save();
					ctx.getSource().sendFeedback(Component.literal("§b[Tesla FSD] §fAuto-Boost Cruise: §cOFF"));
					return 1;
				})))
			.then(ClientCommands.literal("units")
				.then(ClientCommands.literal("ms").executes(ctx -> setUnit(ctx.getSource(), PilotConfig.SpeedUnit.BPS)))
				.then(ClientCommands.literal("kmh").executes(ctx -> setUnit(ctx.getSource(), PilotConfig.SpeedUnit.KMH)))
				.then(ClientCommands.literal("kt").executes(ctx -> setUnit(ctx.getSource(), PilotConfig.SpeedUnit.KNOTS))))
			.then(ClientCommands.literal("ap")
				.then(ClientCommands.literal("level").executes(ctx -> {
					autopilot.toggleAutoLevel(ctx.getSource().getClient());
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fAuto-Level Glide: " + (autopilot.autoLevelEnabled ? "§aON" : "§cOFF")));
					return 1;
				}))
				.then(ClientCommands.literal("off").executes(ctx -> {
					autopilot.disengageAll(ctx.getSource().getClient());
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fAll autopilot modes §cDISENGAGED"));
					return 1;
				})))
			.then(ClientCommands.literal("nav")
				.then(ClientCommands.literal("on").executes(ctx -> {
					autopilot.waypointNavEnabled = true;
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fWaypoint Heading Hold: §aON"));
					return 1;
				}))
				.then(ClientCommands.literal("off").executes(ctx -> {
					autopilot.waypointNavEnabled = false;
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fWaypoint Heading Hold: §cOFF"));
					return 1;
				})))
			.then(ClientCommands.literal("wp")
				.then(ClientCommands.literal("home").executes(ctx -> addWaypoint(ctx.getSource(), "HOME", 0xFFFFB020)))
				.then(ClientCommands.literal("add")
					.then(ClientCommands.argument("name", StringArgumentType.word())
						.executes(ctx -> addWaypoint(ctx.getSource(), StringArgumentType.getString(ctx, "name"), 0xFF38F5D4))))
				.then(ClientCommands.literal("go")
					.then(ClientCommands.argument("name", StringArgumentType.word())
						.executes(ctx -> {
							String name = StringArgumentType.getString(ctx, "name");
							PilotConfig cfg = PilotConfig.get();
							Waypoint wp = cfg.findWaypoint(name);
							if (wp == null) {
								ctx.getSource().sendError(Component.literal("§c[Pilot] Waypoint not found: " + name));
								return 0;
							}
							cfg.activeWaypointName = wp.name;
							cfg.save();
							ctx.getSource().sendFeedback(Component.literal(String.format(Locale.ROOT,
								"§b[Pilot] §fNavigating to §e%s §7(%.0f, %.0f, %.0f)", wp.name, wp.x, wp.y, wp.z)));
							return 1;
						})))
				.then(ClientCommands.literal("rm")
					.then(ClientCommands.argument("name", StringArgumentType.word())
						.executes(ctx -> {
							String name = StringArgumentType.getString(ctx, "name");
							boolean removed = PilotConfig.get().removeWaypoint(name);
							if (!removed) {
								ctx.getSource().sendError(Component.literal("§c[Pilot] Waypoint not found: " + name));
								return 0;
							}
							ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fRemoved waypoint §e" + name));
							return 1;
						})))
				.then(ClientCommands.literal("clear").executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					cfg.activeWaypointName = "";
					cfg.save();
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fCleared active waypoint target."));
					return 1;
				}))
				.then(ClientCommands.literal("list").executes(ctx -> {
					PilotConfig cfg = PilotConfig.get();
					if (cfg.waypoints.isEmpty()) {
						ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §7No waypoints saved."));
						return 1;
					}
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fSaved Waypoints (" + cfg.waypoints.size() + "):"));
					for (Waypoint wp : cfg.waypoints) {
						boolean active = wp.name.equalsIgnoreCase(cfg.activeWaypointName);
						ctx.getSource().sendFeedback(Component.literal(String.format(Locale.ROOT,
							"  %s§e%s §7(%.0f, %.0f, %.0f) [%s]",
							active ? "§a★ " : "§7- ", wp.name, wp.x, wp.y, wp.z, wp.dimension)));
					}
					return 1;
				})))
			.then(ClientCommands.literal("log").executes(ctx -> {
				PilotConfig cfg = PilotConfig.get();
				if (cfg.flightLogs.isEmpty()) {
					ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §7No flights recorded yet."));
					return 1;
				}
				ctx.getSource().sendFeedback(Component.literal("§b[Pilot] §fRecent Flights:"));
				int n = Math.min(5, cfg.flightLogs.size());
				for (int i = 0; i < n; i++) {
					FlightLogEntry e = cfg.flightLogs.get(i);
					ctx.getSource().sendFeedback(Component.literal(String.format(Locale.ROOT,
						"  §e%s §f| %s | %.0fm | Max %.1f %s | RKT %d",
						e.rating, FlightTelemetry.formatTime(e.durationSec), e.distance,
						e.maxSpeedBps * cfg.speedUnit.factor, cfg.speedUnit.shortLabel, e.rocketsUsed)));
				}
				return 1;
			}))
		);
	}

	private static int setLayout(FabricClientCommandSource src, PilotConfig.LayoutMode mode) {
		PilotConfig cfg = PilotConfig.get();
		cfg.layoutMode = mode;
		cfg.hudEnabled = mode != PilotConfig.LayoutMode.OFF;
		cfg.save();
		src.sendFeedback(Component.literal("§b[Pilot] §fHUD Layout: §e" + mode.label));
		return 1;
	}

	private static int setUnit(FabricClientCommandSource src, PilotConfig.SpeedUnit unit) {
		PilotConfig cfg = PilotConfig.get();
		cfg.speedUnit = unit;
		cfg.save();
		src.sendFeedback(Component.literal("§b[Pilot] §fSpeed Unit: §e" + unit.label));
		return 1;
	}

	private static int addWaypoint(FabricClientCommandSource src, String name, int color) {
		PilotConfig cfg = PilotConfig.get();
		var pos = src.getPosition();
		String dim = src.getLevel().dimension().identifier().toString();
		Waypoint wp = new Waypoint(name, Math.round(pos.x), Math.round(pos.y), Math.round(pos.z), dim, color);
		cfg.setOrUpdateWaypoint(wp);
		cfg.activeWaypointName = name;
		cfg.save();
		src.sendFeedback(Component.literal(String.format(Locale.ROOT,
			"§b[Pilot] §fSaved & activated waypoint §e%s §7(%.0f, %.0f, %.0f)", name, wp.x, wp.y, wp.z)));
		return 1;
	}

	private static void sendHelp(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("§b=== Elytra Pilot (Tesla FSD) Commands ==="));
		src.sendFeedback(Component.literal("§e/pilot ui §7- Open Pilot Console"));
		src.sendFeedback(Component.literal("§e/pilot fsd [on|off] §7- Toggle Tesla FSD Autopilot + Building Avoidance"));
		src.sendFeedback(Component.literal("§e/pilot hud <full|tesla|compact|minimal|off> §7- Switch HUD layout"));
		src.sendFeedback(Component.literal("§e/pilot evade <on|off> §7- Toggle LiDAR Auto-Evade around buildings"));
		src.sendFeedback(Component.literal("§e/pilot autoboost <on|off> §7- Toggle FSD Auto-Boost rockets"));
		src.sendFeedback(Component.literal("§e/pilot preview §7- Toggle HUD while on ground"));
		src.sendFeedback(Component.literal("§e/pilot wp <add|go|rm|list|home|clear> §7- Manage waypoints"));
		src.sendFeedback(Component.literal("§e/pilot units <ms|kmh|kt> §7- Switch speed units"));
		src.sendFeedback(Component.literal("§e/pilot log §7- Show recent flights"));
	}
}
