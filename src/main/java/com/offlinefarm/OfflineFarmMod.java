package com.offlinefarm;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Main server/common Fabric entrypoint for OfflineFarm V2.
 */
public class OfflineFarmMod implements ModInitializer {
	public static final String MOD_ID = "offlinefarm";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static FarmState state = new FarmState();

	public static FarmState getState() {
		return state;
	}

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().register(
			FarmPayloads.SyncFarmStatePayload.TYPE,
			FarmPayloads.SyncFarmStatePayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			FarmPayloads.FarmActionPayload.TYPE,
			FarmPayloads.FarmActionPayload.CODEC
		);

		registerServerActionReceiver();
		FarmCommands.register();

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			FarmCommands.clearSelections();
			state = FarmState.load(server);
			LOGGER.info("OfflineFarm V2 loaded ({} zone(s), armedDurationSeconds={}, bankedXpPoints={}).",
				state.zones.size(), state.armedDurationSeconds, state.bankedXpPoints);
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			if (server.getPlayerCount() <= 1) {
				markOfflineWindowStart(server);
			}
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(OfflineFarmMod::markOfflineWindowStart);

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			handlePlayerJoin(player, server);
			sendSyncToPlayer(player, server);
		});
	}

	private static void registerServerActionReceiver() {
		ServerPlayNetworking.registerGlobalReceiver(FarmPayloads.FarmActionPayload.TYPE, (payload, context) -> {
			MinecraftServer server = context.server();
			ServerPlayer player = context.player();

			server.execute(() -> {
				if (player == null || player.hasDisconnected()) {
					return;
				}
				try {
					handleClientAction(payload, player, server);
				} catch (Exception e) {
					LOGGER.error("Failed to process OfflineFarm action {} from {}", payload.action(), player.getScoreboardName(), e);
				}
			});
		});
	}

	private static void handleClientAction(FarmPayloads.FarmActionPayload payload, ServerPlayer player, MinecraftServer server) {
		switch (payload.action()) {
			case TOGGLE_ZONE -> {
				Optional<FarmZone> found = state.findZone(payload.zoneName());
				if (found.isPresent()) {
					FarmZone zone = found.get();
					zone.enabled = !zone.enabled;
					state.save(server);
					syncToAllClients(server);
				}
			}
			case DELETE_ZONE -> {
				if (state.removeZone(payload.zoneName())) {
					state.save(server);
					syncToAllClients(server);
				}
			}
			case SET_ARMED_HOURS -> {
				float hours = payload.value();
				if (!Float.isFinite(hours)) {
					return;
				}
				float clamped = Math.max(0.0f, Math.min(24.0f, hours));
				if (clamped <= 0.0f) {
					state.resetArming();
					state.save(server);
					player.sendSystemMessage(
						Component.literal("[OfflineFarm] Offline farm disarmed (0.0 hours).")
							.withStyle(ChatFormatting.GREEN)
					);
				} else {
					state.armedDurationSeconds = Math.round(clamped * 3600.0);
					state.offlineStartEpochMillis = 0L;
					state.save(server);
					player.sendSystemMessage(
						Component.literal(String.format(Locale.ROOT, "[OfflineFarm] OfflineFarm armed for %.1f hour(s)!", clamped))
							.withStyle(ChatFormatting.GREEN)
					);
				}
				syncToAllClients(server);
			}
			case CLAIM_XP -> {
				long xp = state.bankedXpPoints;
				if (xp > 0L) {
					player.giveExperiencePoints((int) xp);
					state.bankedXpPoints = 0L;
					state.save(server);
					player.sendSystemMessage(Component.literal(
						"[OfflineFarm] Claimed " + xp + " banked XP point(s)!"
					));
					syncToAllClients(server);
				}
			}
			case REQUEST_SYNC -> sendSyncToPlayer(player, server);
		}
	}

	private static void markOfflineWindowStart(MinecraftServer server) {
		if (state.armedDurationSeconds > 0L) {
			if (state.offlineStartEpochMillis == 0L) {
				state.offlineStartEpochMillis = System.currentTimeMillis();
				state.save(server);
			}
		} else {
			state.offlineStartEpochMillis = 0L;
			state.save(server);
		}
	}

	private static void handlePlayerJoin(ServerPlayer joiningPlayer, MinecraftServer server) {
		if (state.armedDurationSeconds <= 0L || state.offlineStartEpochMillis <= 0L) {
			return;
		}

		long now = System.currentTimeMillis();
		long rawElapsedSeconds = Math.max(0L, (now - state.offlineStartEpochMillis) / 1000L);
		long effectiveSeconds = Math.min(rawElapsedSeconds, state.armedDurationSeconds);

		int totalInserted = 0;
		int totalCalculated = 0;
		long totalXpEarned = 0L;
		int zonesProcessed = 0;
		List<String> zoneSummaries = new ArrayList<>();

		for (FarmZone zone : state.zones) {
			if (!zone.enabled || !zone.hasValidBox()) {
				continue;
			}
			ServerLevel world = zone.resolveWorld(server);
			if (world == null) {
				continue;
			}

			FarmCalculator.ZoneRunResult result = FarmCalculator.executeZoneCatchup(zone, world, effectiveSeconds);
			zonesProcessed++;
			totalCalculated += result.calculatedItems();
			totalInserted += result.insertedItems();
			totalXpEarned += result.earnedXp();

			if (result.earnedXp() > 0L) {
				zoneSummaries.add(result.zoneName() + ": +" + result.insertedItems() + " items, +" + result.earnedXp() + " XP");
			} else {
				zoneSummaries.add(result.zoneName() + ": +" + result.insertedItems() + " items");
			}
		}

		state.addBankedXp(totalXpEarned);
		state.resetArming();
		state.save(server);

		String durationText = FarmCalculator.formatDuration(effectiveSeconds);
		if (zonesProcessed == 0) {
			joiningPlayer.sendSystemMessage(Component.literal(
				"[OfflineFarm] Offline session finished (" + durationText + " effective), but no enabled zones were active."
			));
		} else {
			int discarded = Math.max(0, totalCalculated - totalInserted);
			String overflowNote = discarded > 0 ? " (" + discarded + " discarded due to full storage)" : "";
			String xpNote = totalXpEarned > 0L
				? " | +" + totalXpEarned + " XP banked (total: " + state.bankedXpPoints + " pts, use /offlinefarm claimxp)"
				: "";

			joiningPlayer.sendSystemMessage(Component.literal(
				"[OfflineFarm] Offline session finished (" + durationText + " effective) across "
					+ zonesProcessed + " zone(s): inserted " + totalInserted + " item(s)"
					+ overflowNote + xpNote + "."
			));
			for (String summary : zoneSummaries) {
				joiningPlayer.sendSystemMessage(Component.literal("  - " + summary));
			}
		}

		syncToAllClients(server);
	}

	public static FarmPayloads.SyncFarmStatePayload buildSyncPayload(MinecraftServer server) {
		List<FarmPayloads.ZonePreview> previews = new ArrayList<>();
		for (FarmZone zone : state.zones) {
			previews.add(FarmCalculator.computeZonePreview(zone, server));
		}
		return new FarmPayloads.SyncFarmStatePayload(state.toJson(), previews);
	}

	public static void syncToAllClients(MinecraftServer server) {
		if (server == null) {
			return;
		}
		FarmPayloads.SyncFarmStatePayload payload = buildSyncPayload(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(player, FarmPayloads.SyncFarmStatePayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	public static void sendSyncToPlayer(ServerPlayer player, MinecraftServer server) {
		if (player == null || server == null) {
			return;
		}
		if (ServerPlayNetworking.canSend(player, FarmPayloads.SyncFarmStatePayload.TYPE)) {
			ServerPlayNetworking.send(player, buildSyncPayload(server));
		}
	}
}
