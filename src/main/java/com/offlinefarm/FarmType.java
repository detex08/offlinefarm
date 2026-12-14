package com.offlinefarm;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Supported V2 farm types and their deterministic vanilla yield rates.
 */
public enum FarmType {
	SUGARCANE(
		"sugarcane",
		"Sugarcane",
		true,
		0.0,
		List.of(new DropRate(Items.SUGAR_CANE, 3.3336))
	),
	IRON(
		"iron",
		"Iron Golem",
		false,
		0.0,
		List.of(
			new DropRate(Items.IRON_INGOT, 320.0),
			new DropRate(Items.POPPY, 80.0)
		)
	),
	GUNPOWDER(
		"gunpowder",
		"Creeper / Gunpowder",
		false,
		0.0,
		List.of(new DropRate(Items.GUNPOWDER, 600.0))
	),
	TRIDENT(
		"trident",
		"Drowned / Trident",
		false,
		0.0,
		List.of(
			new DropRate(Items.ROTTEN_FLESH, 450.0),
			new DropRate(Items.COPPER_INGOT, 55.0),
			new DropRate(Items.NAUTILUS_SHELL, 12.0),
			new DropRate(Items.TRIDENT, 3.0)
		)
	),
	GOLD(
		"gold",
		"Zombified Piglin / Gold",
		false,
		2400.0,
		List.of(
			new DropRate(Items.GOLD_NUGGET, 1800.0),
			new DropRate(Items.ROTTEN_FLESH, 900.0),
			new DropRate(Items.GOLD_INGOT, 45.0)
		)
	),
	ENDERMAN(
		"enderman",
		"Enderman",
		false,
		3600.0,
		List.of(new DropRate(Items.ENDER_PEARL, 1400.0))
	),
	CLAY(
		"clay",
		"Clay",
		false,
		0.0,
		List.of(new DropRate(Items.CLAY_BALL, 480.0))
	),
	SLIME(
		"slime",
		"Slime",
		false,
		0.0,
		List.of(new DropRate(Items.SLIME_BALL, 720.0))
	),
	RAID(
		"raid",
		"Raid",
		false,
		0.0,
		List.of(
			new DropRate(Items.EMERALD, 360.0),
			new DropRate(Items.REDSTONE, 240.0),
			new DropRate(Items.GLOWSTONE_DUST, 180.0),
			new DropRate(Items.GUNPOWDER, 180.0),
			new DropRate(Items.SUGAR, 180.0),
			new DropRate(Items.TOTEM_OF_UNDYING, 6.0)
		)
	),
	GUARDIAN(
		"guardian",
		"Guardian",
		false,
		2800.0,
		List.of(
			new DropRate(Items.PRISMARINE_SHARD, 1200.0),
			new DropRate(Items.PRISMARINE_CRYSTALS, 600.0),
			new DropRate(Items.COD, 450.0)
		)
	);

	public static final double SUGARCANE_ITEMS_PER_SECOND_PER_PLANT = 0.000926;

	public record DropRate(Item item, double ratePerHour) {
	}

	private final String id;
	private final String displayName;
	private final boolean blockScanned;
	private final double xpPerHour;
	private final List<DropRate> drops;

	FarmType(String id, String displayName, boolean blockScanned, double xpPerHour, List<DropRate> drops) {
		this.id = id;
		this.displayName = displayName;
		this.blockScanned = blockScanned;
		this.xpPerHour = xpPerHour;
		this.drops = drops;
	}

	public String getId() {
		return id;
	}

	public String getDisplayName() {
		return displayName;
	}

	public boolean isBlockScanned() {
		return blockScanned;
	}

	public double getXpPerHour() {
		return xpPerHour;
	}

	public List<DropRate> getDrops() {
		return drops;
	}

	public double getFixedItemsPerHour() {
		if (blockScanned) {
			return 0.0;
		}
		double sum = 0.0;
		for (DropRate drop : drops) {
			sum += drop.ratePerHour();
		}
		return sum;
	}

	public static Optional<FarmType> fromString(String raw) {
		if (raw == null || raw.isBlank()) {
			return Optional.empty();
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (FarmType type : values()) {
			if (type.id.equals(normalized) || type.name().toLowerCase(Locale.ROOT).equals(normalized)) {
				return Optional.of(type);
			}
		}
		return Optional.empty();
	}
}
