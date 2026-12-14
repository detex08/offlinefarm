package com.offlinefarm.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.offlinefarm.FarmPayloads;
import com.offlinefarm.OfflineFarmMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client entrypoint for OfflineFarm V2 networking, UI state sync, and one-time welcome screen.
 */
public class OfflineFarmClientMod implements ClientModInitializer {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String CLIENT_CONFIG_FILE = "offlinefarm_client.json";

	private static boolean pendingWelcomeOpen;

	private static final class ClientConfig {
		boolean seenWelcome;
	}

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(FarmPayloads.SyncFarmStatePayload.TYPE, (payload, context) ->
			context.client().execute(() -> ClientFarmStateCache.update(payload))
		);

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			if (!hasSeenWelcome()) {
				markSeenWelcome();
				pendingWelcomeOpen = true;
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (pendingWelcomeOpen && client.player != null && client.gui.screen() == null) {
				pendingWelcomeOpen = false;
				client.gui.setScreen(new OfflineFarmWelcomeScreen(null));
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			pendingWelcomeOpen = false;
			ClientFarmStateCache.clear();
		});
	}

	public static void sendAction(FarmPayloads.FarmActionPayload.Action action, String zoneName, float value) {
		if (ClientPlayNetworking.canSend(FarmPayloads.FarmActionPayload.TYPE)) {
			ClientPlayNetworking.send(new FarmPayloads.FarmActionPayload(action, zoneName, value));
		}
	}

	private static Path getConfigPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(CLIENT_CONFIG_FILE);
	}

	private static boolean hasSeenWelcome() {
		Path path = getConfigPath();
		if (!Files.exists(path)) {
			return false;
		}
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			ClientConfig config = GSON.fromJson(reader, ClientConfig.class);
			return config != null && config.seenWelcome;
		} catch (IOException | JsonParseException e) {
			OfflineFarmMod.LOGGER.warn("Failed to read {}", path, e);
			return false;
		}
	}

	private static void markSeenWelcome() {
		Path path = getConfigPath();
		ClientConfig config = new ClientConfig();
		config.seenWelcome = true;
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException e) {
			OfflineFarmMod.LOGGER.warn("Failed to save {}", path, e);
		}
	}
}
