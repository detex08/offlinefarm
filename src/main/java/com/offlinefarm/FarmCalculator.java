package com.offlinefarm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure arithmetic yield/XP calculation, chunk-safe full-column scanning,
 * expanded storage detection (Chests, Barrels, Hoppers), and overflow-safe insertion.
 */
public final class FarmCalculator {
	public record StorageScan(
		int plantCount,
		int physicalContainerCount,
		int freeSlots,
		List<Container> containers
	) {
	}

	public record ZoneRunResult(
		String zoneName,
		FarmType farmType,
		int calculatedItems,
		int insertedItems,
		long earnedXp,
		int containerCount
	) {
	}

	private FarmCalculator() {
	}

	/**
	 * Force-loads intersecting chunks and scans the full vertical column
	 * ({@code world.getMinY()} to {@code world.getMaxY()}) across the X-Z footprint.
	 */
	public static StorageScan scanZoneStorage(ServerLevel world, int[] pos1, int[] pos2, boolean countSugarcane) {
		int minX = Math.min(pos1[0], pos2[0]);
		int maxX = Math.max(pos1[0], pos2[0]);
		int minY = world.getMinY();
		int maxY = world.getMaxY();
		int minZ = Math.min(pos1[2], pos2[2]);
		int maxZ = Math.max(pos1[2], pos2[2]);

		int minChunkX = SectionPos.blockToSectionCoord(minX);
		int maxChunkX = SectionPos.blockToSectionCoord(maxX);
		int minChunkZ = SectionPos.blockToSectionCoord(minZ);
		int maxChunkZ = SectionPos.blockToSectionCoord(maxZ);

		for (int cx = minChunkX; cx <= maxChunkX; cx++) {
			for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
				world.getChunk(cx, cz);
			}
		}

		int plantCount = 0;
		int physicalContainerCount = 0;
		List<Container> containers = new ArrayList<>();
		Set<BlockPos> visitedChestPositions = new HashSet<>();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				for (int y = minY; y <= maxY; y++) {
					cursor.set(x, y, z);
					BlockState state = world.getBlockState(cursor);

					if (countSugarcane && state.is(Blocks.SUGAR_CANE)) {
						if (!world.getBlockState(cursor.below()).is(Blocks.SUGAR_CANE)) {
							plantCount++;
						}
					} else if (state.getBlock() instanceof ChestBlock chestBlock) {
						physicalContainerCount++;
						BlockPos chestPos = cursor.immutable();
						if (!visitedChestPositions.add(chestPos)) {
							continue;
						}
						if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
							visitedChestPositions.add(ChestBlock.getConnectedBlockPos(chestPos, state));
						}
						Container container = ChestBlock.getContainer(chestBlock, state, world, chestPos, true);
						if (container != null) {
							containers.add(container);
						}
					} else if (state.getBlock() instanceof BarrelBlock) {
						if (world.getBlockEntity(cursor) instanceof BarrelBlockEntity barrel) {
							physicalContainerCount++;
							containers.add(barrel);
						}
					} else if (state.getBlock() instanceof HopperBlock) {
						if (world.getBlockEntity(cursor) instanceof HopperBlockEntity hopper) {
							physicalContainerCount++;
							containers.add(hopper);
						}
					}
				}
			}
		}

		int freeSlots = countFreeSlots(containers);
		return new StorageScan(plantCount, physicalContainerCount, freeSlots, containers);
	}

	public static FarmPayloads.ZonePreview computeZonePreview(FarmZone zone, MinecraftServer server) {
		FarmType type = zone.resolveType().orElse(FarmType.SUGARCANE);
		if (!zone.hasValidBox()) {
			return new FarmPayloads.ZonePreview(zone.name, 0.0, 0.0, 0, 0, 0.0);
		}

		ServerLevel world = zone.resolveWorld(server);
		if (world == null) {
			double fallbackItems = type.getFixedItemsPerHour();
			return new FarmPayloads.ZonePreview(zone.name, fallbackItems, type.getXpPerHour(), 0, 0, 0.0);
		}

		StorageScan scan = scanZoneStorage(world, zone.pos1, zone.pos2, type.isBlockScanned());
		double itemsPerHour = computeItemsPerHour(type, scan.plantCount());
		double xpPerHour = type.getXpPerHour();
		double slotsPerHour = computeSlotsPerHour(type, scan.plantCount());
		double maxHoursBeforeFull = slotsPerHour > 0.0
			? scan.freeSlots() / slotsPerHour
			: 0.0;

		return new FarmPayloads.ZonePreview(
			zone.name,
			itemsPerHour,
			xpPerHour,
			scan.freeSlots(),
			scan.physicalContainerCount(),
			maxHoursBeforeFull
		);
	}

	public static ZoneRunResult executeZoneCatchup(FarmZone zone, ServerLevel world, long effectiveSeconds) {
		FarmType type = zone.resolveType().orElse(FarmType.SUGARCANE);
		StorageScan scan = scanZoneStorage(world, zone.pos1, zone.pos2, type.isBlockScanned());

		int totalCalculated = 0;
		int totalInserted = 0;

		if (type.isBlockScanned()) {
			int count = (int) Math.floor(scan.plantCount() * FarmType.SUGARCANE_ITEMS_PER_SECOND_PER_PLANT * effectiveSeconds);
			totalCalculated += count;
			totalInserted += insertItem(scan.containers(), Items.SUGAR_CANE, count);
		} else {
			double hoursElapsed = effectiveSeconds / 3600.0;
			for (FarmType.DropRate drop : type.getDrops()) {
				int count = (int) Math.floor(drop.ratePerHour() * hoursElapsed);
				totalCalculated += count;
				totalInserted += insertItem(scan.containers(), drop.item(), count);
			}
		}

		long earnedXp = (long) Math.floor(type.getXpPerHour() * (effectiveSeconds / 3600.0));
		return new ZoneRunResult(zone.name, type, totalCalculated, totalInserted, earnedXp, scan.physicalContainerCount());
	}

	public static int insertItem(List<Container> containers, Item item, int totalItems) {
		if (totalItems <= 0 || containers.isEmpty()) {
			return 0;
		}

		int remaining = totalItems;
		ItemStack template = new ItemStack(item);
		int itemMaxStack = template.getMaxStackSize();

		// Pass 1: top up partial matching stacks (only relevant when stackable > 1)
		if (itemMaxStack > 1) {
			for (Container container : containers) {
				if (remaining <= 0) {
					break;
				}
				int containerLimit = Math.min(container.getMaxStackSize(), itemMaxStack);
				boolean modified = false;

				for (int slot = 0; slot < container.getContainerSize() && remaining > 0; slot++) {
					ItemStack existing = container.getItem(slot);
					if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, template)) {
						continue;
					}
					int space = containerLimit - existing.getCount();
					if (space > 0) {
						int toAdd = Math.min(space, remaining);
						existing.grow(toAdd);
						container.setItem(slot, existing);
						remaining -= toAdd;
						modified = true;
					}
				}

				if (modified) {
					container.setChanged();
				}
			}
		}

		// Pass 2: fill empty slots (respecting maxStackSize = 1 for Tridents and Totems)
		for (Container container : containers) {
			if (remaining <= 0) {
				break;
			}
			int maxPerSlot = Math.min(container.getMaxStackSize(), itemMaxStack);
			boolean modified = false;

			for (int slot = 0; slot < container.getContainerSize() && remaining > 0; slot++) {
				if (!container.getItem(slot).isEmpty()) {
					continue;
				}
				int toAdd = Math.min(maxPerSlot, remaining);
				container.setItem(slot, new ItemStack(item, toAdd));
				remaining -= toAdd;
				modified = true;
			}

			if (modified) {
				container.setChanged();
			}
		}

		return totalItems - remaining;
	}

	public static double computeItemsPerHour(FarmType type, int plantCount) {
		if (type.isBlockScanned()) {
			return plantCount * FarmType.SUGARCANE_ITEMS_PER_SECOND_PER_PLANT * 3600.0;
		}
		return type.getFixedItemsPerHour();
	}

	private static double computeSlotsPerHour(FarmType type, int plantCount) {
		if (type.isBlockScanned()) {
			return computeItemsPerHour(type, plantCount) / Items.SUGAR_CANE.getDefaultMaxStackSize();
		}
		double slots = 0.0;
		for (FarmType.DropRate drop : type.getDrops()) {
			int stackSize = Math.max(1, drop.item().getDefaultMaxStackSize());
			slots += drop.ratePerHour() / stackSize;
		}
		return slots;
	}

	private static int countFreeSlots(List<Container> containers) {
		int free = 0;
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				if (container.getItem(slot).isEmpty()) {
					free++;
				}
			}
		}
		return free;
	}

	public static String formatDuration(long totalSeconds) {
		long hours = totalSeconds / 3600L;
		long minutes = (totalSeconds % 3600L) / 60L;
		long seconds = totalSeconds % 60L;
		return String.format("%dh %dm %ds", hours, minutes, seconds);
	}
}
