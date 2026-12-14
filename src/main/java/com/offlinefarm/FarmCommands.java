package com.offlinefarm;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registers the V2 {@code /offlinefarm} Brigadier command tree.
 */
public final class FarmCommands {
	private static final class PlayerSelection {
		String dim1;
		BlockPos pos1;
		String dim2;
		BlockPos pos2;
	}

	private static final Map<UUID, PlayerSelection> SELECTIONS = new ConcurrentHashMap<>();

	private static final SuggestionProvider<CommandSourceStack> FARM_TYPE_SUGGESTIONS = (context, builder) -> {
		List<String> ids = new ArrayList<>();
		for (FarmType type : FarmType.values()) {
			ids.add(type.getId());
		}
		return SharedSuggestionProvider.suggest(ids, builder);
	};

	private static final SuggestionProvider<CommandSourceStack> ZONE_NAME_SUGGESTIONS = (context, builder) -> {
		List<String> names = new ArrayList<>();
		for (FarmZone zone : OfflineFarmMod.getState().zones) {
			if (zone.name != null && !zone.name.isBlank()) {
				names.add(zone.name);
			}
		}
		return SharedSuggestionProvider.suggest(names, builder);
	};

	private FarmCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("offlinefarm")
				.requires(source -> true)
				.then(Commands.literal("pos1")
					.executes(FarmCommands::handlePos1))
				.then(Commands.literal("pos2")
					.executes(FarmCommands::handlePos2))
				.then(Commands.literal("add")
					.then(Commands.argument("name", StringArgumentType.word())
						.then(Commands.argument("type", StringArgumentType.word())
							.suggests(FARM_TYPE_SUGGESTIONS)
							.executes(FarmCommands::handleAdd))))
				.then(Commands.literal("remove")
					.then(Commands.argument("name", StringArgumentType.word())
						.suggests(ZONE_NAME_SUGGESTIONS)
						.executes(FarmCommands::handleRemove)))
				.then(Commands.literal("toggle")
					.then(Commands.argument("name", StringArgumentType.word())
						.suggests(ZONE_NAME_SUGGESTIONS)
						.executes(FarmCommands::handleToggle)))
				.then(Commands.literal("run")
					.then(Commands.argument("hours", FloatArgumentType.floatArg(0.5f, 24.0f))
						.executes(FarmCommands::handleRun)))
				.then(Commands.literal("cancel")
					.executes(FarmCommands::handleCancel))
				.then(Commands.literal("claimxp")
					.executes(FarmCommands::handleClaimXp))
				.then(Commands.literal("status")
					.executes(FarmCommands::handleStatus))
			)
		);
	}

	public static void clearSelections() {
		SELECTIONS.clear();
	}

	private static int handlePos1(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = source.getPlayerOrException();
		MinecraftServer server = source.getServer();

		BlockPos pos = player.blockPosition();
		String dim = player.level().dimension().identifier().toString();
		PlayerSelection sel = SELECTIONS.computeIfAbsent(player.getUUID(), id -> new PlayerSelection());
		sel.pos1 = pos;
		sel.dim1 = dim;

		OfflineFarmMod.getState().save(server);

		source.sendSuccess(() -> Component.literal(
			"[OfflineFarm] Corner 1 set to [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] in " + dim + "."
		), false);
		return 1;
	}

	private static int handlePos2(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = source.getPlayerOrException();
		MinecraftServer server = source.getServer();

		BlockPos pos = player.blockPosition();
		String dim = player.level().dimension().identifier().toString();
		PlayerSelection sel = SELECTIONS.computeIfAbsent(player.getUUID(), id -> new PlayerSelection());
		sel.pos2 = pos;
		sel.dim2 = dim;

		OfflineFarmMod.getState().save(server);

		if (sel.pos1 == null) {
			source.sendSuccess(() -> Component.literal(
				"[OfflineFarm] Corner 2 set to [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
					+ "] in " + dim + ". Set Corner 1 with /offlinefarm pos1."
			), false);
			return 1;
		}

		if (!dim.equals(sel.dim1)) {
			source.sendFailure(Component.literal(
				"[OfflineFarm] Corner 2 is in " + dim + ", but Corner 1 is in " + sel.dim1
					+ ". Set both corners in the same dimension."
			));
			return 0;
		}

		int width = Math.abs(sel.pos2.getX() - sel.pos1.getX()) + 1;
		int length = Math.abs(sel.pos2.getZ() - sel.pos1.getZ()) + 1;
		int area = width * length;

		source.sendSuccess(() -> Component.literal(
			"[OfflineFarm] Corner 2 set to [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
				+ "]. 2D footprint: " + width + "x" + length + " (" + area + " blocks, full Y column). "
				+ "Run /offlinefarm add <name> <type> to save this zone."
		), false);
		return 1;
	}

	private static int handleAdd(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = source.getPlayerOrException();
		MinecraftServer server = source.getServer();

		String name = StringArgumentType.getString(context, "name");
		String rawType = StringArgumentType.getString(context, "type");
		Optional<FarmType> parsedType = FarmType.fromString(rawType);
		if (parsedType.isEmpty()) {
			source.sendFailure(Component.literal(
				"[OfflineFarm] Unknown farm type '" + rawType + "'. Valid types: "
					+ "sugarcane, iron, gunpowder, trident, gold, enderman, clay, slime, raid, guardian."
			));
			return 0;
		}

		PlayerSelection sel = SELECTIONS.get(player.getUUID());
		if (sel == null || sel.pos1 == null || sel.pos2 == null) {
			source.sendFailure(Component.literal(
				"[OfflineFarm] Set both corners first with /offlinefarm pos1 and /offlinefarm pos2."
			));
			return 0;
		}
		if (!sel.dim1.equals(sel.dim2)) {
			source.sendFailure(Component.literal(
				"[OfflineFarm] Corner 1 (" + sel.dim1 + ") and Corner 2 (" + sel.dim2
					+ ") must be in the same dimension."
			));
			return 0;
		}

		FarmType farmType = parsedType.get();
		FarmZone zone = new FarmZone(name, farmType, sel.dim1, sel.pos1, sel.pos2);
		FarmState state = OfflineFarmMod.getState();
		boolean replaced = state.putOrReplaceZone(zone);
		state.save(server);
		OfflineFarmMod.syncToAllClients(server);

		ServerLevel world = zone.resolveWorld(server);
		if (world == null) {
			source.sendFailure(Component.literal("[OfflineFarm] Saved zone '" + name + "', but could not resolve dimension " + sel.dim1));
			return 1;
		}

		FarmCalculator.StorageScan scan = FarmCalculator.scanZoneStorage(world, zone.pos1, zone.pos2, farmType.isBlockScanned());
		double itemsPerHour = FarmCalculator.computeItemsPerHour(farmType, scan.plantCount());
		String verb = replaced ? "Updated" : "Added";

		String extra = farmType.isBlockScanned()
			? scan.plantCount() + " base sugarcane plant(s), "
			: "";

		source.sendSuccess(() -> Component.literal(
			String.format(
				Locale.ROOT,
				"[OfflineFarm] %s zone '%s' (%s in %s): %s%d container(s) (%d free slots) | Rate: ~%.0f items/hr (+%.0f XP/hr).",
				verb,
				zone.name,
				farmType.getId(),
				zone.dimension,
				extra,
				scan.physicalContainerCount(),
				scan.freeSlots(),
				itemsPerHour,
				farmType.getXpPerHour()
			)
		), false);
		return 1;
	}

	private static int handleRemove(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		String name = StringArgumentType.getString(context, "name");
		FarmState state = OfflineFarmMod.getState();

		if (!state.removeZone(name)) {
			source.sendFailure(Component.literal("[OfflineFarm] No zone found named '" + name + "'."));
			return 0;
		}

		state.save(server);
		OfflineFarmMod.syncToAllClients(server);
		source.sendSuccess(() -> Component.literal("[OfflineFarm] Removed zone '" + name + "'."), false);
		return 1;
	}

	private static int handleToggle(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		String name = StringArgumentType.getString(context, "name");
		FarmState state = OfflineFarmMod.getState();

		Optional<FarmZone> found = state.findZone(name);
		if (found.isEmpty()) {
			source.sendFailure(Component.literal("[OfflineFarm] No zone found named '" + name + "'."));
			return 0;
		}

		FarmZone zone = found.get();
		zone.enabled = !zone.enabled;
		state.save(server);
		OfflineFarmMod.syncToAllClients(server);

		String stateLabel = zone.enabled ? "ON" : "OFF";
		source.sendSuccess(() -> Component.literal(
			"[OfflineFarm] Zone '" + zone.name + "' is now [" + stateLabel + "]."
		), false);
		return 1;
	}

	private static int handleRun(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		FarmState state = OfflineFarmMod.getState();

		float hours = FloatArgumentType.getFloat(context, "hours");
		state.armedDurationSeconds = Math.round(hours * 3600.0);
		state.offlineStartEpochMillis = 0L;
		state.save(server);
		OfflineFarmMod.syncToAllClients(server);

		long enabledCount = state.zones.stream().filter(z -> z.enabled).count();
		String hoursStr = String.format(Locale.ROOT, "%.2f", hours);
		String warning = enabledCount == 0
			? " (Note: no enabled zones configured yet—add one with /offlinefarm add.)"
			: " Covering " + enabledCount + " enabled zone(s).";

		source.sendSuccess(() -> Component.literal(
			"[OfflineFarm] Armed for " + hoursStr + " hour(s) ("
				+ FarmCalculator.formatDuration(state.armedDurationSeconds)
				+ ") for the next offline session." + warning
		), false);
		return 1;
	}

	private static int handleCancel(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		FarmState state = OfflineFarmMod.getState();

		state.resetArming();
		state.save(server);
		OfflineFarmMod.syncToAllClients(server);

		source.sendSuccess(() -> Component.literal(
			"[OfflineFarm] Offline farm arming cancelled and reset to 0."
		), false);
		return 1;
	}

	private static int handleClaimXp(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = source.getPlayerOrException();
		MinecraftServer server = source.getServer();
		FarmState state = OfflineFarmMod.getState();

		long xp = state.bankedXpPoints;
		if (xp <= 0L) {
			source.sendSuccess(() -> Component.literal("[OfflineFarm] No banked XP available to claim."), false);
			return 0;
		}

		player.giveExperiencePoints((int) xp);
		state.bankedXpPoints = 0L;
		state.save(server);
		OfflineFarmMod.syncToAllClients(server);

		source.sendSuccess(() -> Component.literal(
			"[OfflineFarm] Claimed " + xp + " banked XP point(s)!"
		), false);
		return 1;
	}

	private static int handleStatus(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		FarmState state = OfflineFarmMod.getState();

		double armedHours = state.armedDurationSeconds / 3600.0;
		source.sendSuccess(() -> Component.literal(
			String.format(
				Locale.ROOT,
				"[OfflineFarm] Armed: %.2f h (%s) | Banked XP: %d / %d pts | Zones: %d",
				armedHours,
				FarmCalculator.formatDuration(state.armedDurationSeconds),
				state.bankedXpPoints,
				FarmState.MAX_BANKED_XP,
				state.zones.size()
			)
		), false);

		if (state.zones.isEmpty()) {
			source.sendSuccess(() -> Component.literal(
				"  No zones configured. Use /offlinefarm pos1, pos2, then /offlinefarm add <name> <type>."
			), false);
			return 1;
		}

		for (FarmZone zone : state.zones) {
			FarmPayloads.ZonePreview preview = FarmCalculator.computeZonePreview(zone, server);
			String onOff = zone.enabled ? "ON" : "OFF";
			String typeId = zone.resolveType().map(FarmType::getId).orElse(String.valueOf(zone.type));
			String capacityText = preview.itemsPerHour() > 0.0
				? String.format(Locale.ROOT, "~%.1fh capacity", preview.maxHoursBeforeFull())
				: "0.0h capacity";

			String line = String.format(
				Locale.ROOT,
				"  [%s] %s (%s, %s) | Rate: ~%.0f items/hr (+%.0f XP/hr) | Storage: %d containers (%d free slots, %s)",
				onOff,
				zone.name,
				typeId,
				zone.dimension,
				preview.itemsPerHour(),
				preview.xpPerHour(),
				preview.containerCount(),
				preview.freeSlots(),
				capacityText
			);
			source.sendSuccess(() -> Component.literal(line), false);
		}
		return 1;
	}
}
