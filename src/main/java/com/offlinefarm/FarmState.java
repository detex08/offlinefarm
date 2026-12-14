package com.offlinefarm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/**
 * Multi-zone OfflineFarm persistence stored in {@code <world_dir>/data/offline_farm.json}.
 */
public class FarmState {
	public static final long MAX_BANKED_XP = 50_000L;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "offline_farm.json";

	public long armedDurationSeconds;
	public long offlineStartEpochMillis;
	public long bankedXpPoints;
	public List<FarmZone> zones = new ArrayList<>();

	public void resetArming() {
		this.armedDurationSeconds = 0L;
		this.offlineStartEpochMillis = 0L;
	}

	public void addBankedXp(long points) {
		if (points <= 0L) {
			return;
		}
		this.bankedXpPoints = Math.min(MAX_BANKED_XP, Math.max(0L, this.bankedXpPoints) + points);
	}

	public Optional<FarmZone> findZone(String name) {
		if (name == null || name.isBlank() || zones == null) {
			return Optional.empty();
		}
		for (FarmZone zone : zones) {
			if (zone.name != null && zone.name.equalsIgnoreCase(name)) {
				return Optional.of(zone);
			}
		}
		return Optional.empty();
	}

	public boolean putOrReplaceZone(FarmZone newZone) {
		ensureZonesList();
		for (int i = 0; i < zones.size(); i++) {
			FarmZone existing = zones.get(i);
			if (existing.name != null && existing.name.equalsIgnoreCase(newZone.name)) {
				zones.set(i, newZone);
				return true;
			}
		}
		zones.add(newZone);
		return false;
	}

	public boolean removeZone(String name) {
		if (name == null || name.isBlank() || zones == null) {
			return false;
		}
		Iterator<FarmZone> iterator = zones.iterator();
		while (iterator.hasNext()) {
			FarmZone zone = iterator.next();
			if (zone.name != null && zone.name.equalsIgnoreCase(name)) {
				iterator.remove();
				return true;
			}
		}
		return false;
	}

	public String toJson() {
		ensureZonesList();
		return GSON.toJson(this);
	}

	public static FarmState fromJson(String json) {
		if (json == null || json.isBlank()) {
			return new FarmState();
		}
		try {
			FarmState parsed = GSON.fromJson(json, FarmState.class);
			if (parsed == null) {
				return new FarmState();
			}
			parsed.sanitize();
			return parsed;
		} catch (JsonParseException e) {
			return new FarmState();
		}
	}

	public static FarmState load(MinecraftServer server) {
		Path path = getSavePath(server);
		if (!Files.exists(path)) {
			return new FarmState();
		}

		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			FarmState loaded = GSON.fromJson(reader, FarmState.class);
			if (loaded == null) {
				return new FarmState();
			}
			loaded.sanitize();
			return loaded;
		} catch (IOException | JsonParseException e) {
			OfflineFarmMod.LOGGER.error("Failed to read OfflineFarm V2 state from {}", path, e);
			return new FarmState();
		}
	}

	public void save(MinecraftServer server) {
		sanitize();
		Path path = getSavePath(server);
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			OfflineFarmMod.LOGGER.error("Failed to save OfflineFarm V2 state to {}", path, e);
		}
	}

	private void ensureZonesList() {
		if (zones == null) {
			zones = new ArrayList<>();
		}
	}

	private void sanitize() {
		ensureZonesList();
		if (armedDurationSeconds < 0L) {
			armedDurationSeconds = 0L;
		}
		if (offlineStartEpochMillis < 0L) {
			offlineStartEpochMillis = 0L;
		}
		bankedXpPoints = Math.max(0L, Math.min(MAX_BANKED_XP, bankedXpPoints));
	}

	private static Path getSavePath(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATA).resolve(FILE_NAME);
	}
}
