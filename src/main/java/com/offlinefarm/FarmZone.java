package com.offlinefarm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Serializable configuration for a single named farm zone.
 */
public class FarmZone {
	public String name;
	public String type;
	public boolean enabled = true;
	public String dimension;
	public int[] pos1;
	public int[] pos2;

	public FarmZone() {
	}

	public FarmZone(String name, FarmType farmType, String dimension, BlockPos corner1, BlockPos corner2) {
		this.name = name;
		this.type = farmType.getId();
		this.enabled = true;
		this.dimension = dimension;
		this.pos1 = new int[]{corner1.getX(), corner1.getY(), corner1.getZ()};
		this.pos2 = new int[]{corner2.getX(), corner2.getY(), corner2.getZ()};
	}

	public Optional<FarmType> resolveType() {
		return FarmType.fromString(type);
	}

	public boolean hasValidBox() {
		return dimension != null && !dimension.isBlank()
			&& pos1 != null && pos1.length == 3
			&& pos2 != null && pos2.length == 3;
	}

	public ServerLevel resolveWorld(MinecraftServer server) {
		if (server == null || dimension == null || dimension.isBlank()) {
			return null;
		}
		Identifier id = Identifier.tryParse(dimension);
		if (id == null) {
			return null;
		}
		ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
		return server.getLevel(key);
	}
}
