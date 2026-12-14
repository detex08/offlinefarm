package com.offlinefarm;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Fabric networking payloads for syncing multi-zone farm state and Mod Menu actions.
 */
public final class FarmPayloads {
	private FarmPayloads() {
	}

	public record ZonePreview(
		String name,
		double itemsPerHour,
		double xpPerHour,
		int freeSlots,
		int containerCount,
		double maxHoursBeforeFull
	) {
		public static final StreamCodec<RegistryFriendlyByteBuf, ZonePreview> STREAM_CODEC = StreamCodec.of(
			(buf, value) -> {
				buf.writeUtf(value.name() != null ? value.name() : "", 256);
				buf.writeDouble(value.itemsPerHour());
				buf.writeDouble(value.xpPerHour());
				buf.writeVarInt(value.freeSlots());
				buf.writeVarInt(value.containerCount());
				buf.writeDouble(value.maxHoursBeforeFull());
			},
			buf -> new ZonePreview(
				buf.readUtf(256),
				buf.readDouble(),
				buf.readDouble(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readDouble()
			)
		);
	}

	public record SyncFarmStatePayload(String stateJson, List<ZonePreview> previews) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SyncFarmStatePayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(OfflineFarmMod.MOD_ID, "sync_farm_state"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SyncFarmStatePayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				buf.writeUtf(payload.stateJson() != null ? payload.stateJson() : "{}", 262144);
				List<ZonePreview> list = payload.previews() != null ? payload.previews() : List.of();
				buf.writeVarInt(list.size());
				for (ZonePreview preview : list) {
					ZonePreview.STREAM_CODEC.encode(buf, preview);
				}
			},
			buf -> {
				String json = buf.readUtf(262144);
				int size = Math.max(0, Math.min(buf.readVarInt(), 1024));
				List<ZonePreview> list = new ArrayList<>(size);
				for (int i = 0; i < size; i++) {
					list.add(ZonePreview.STREAM_CODEC.decode(buf));
				}
				return new SyncFarmStatePayload(json, list);
			}
		);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record FarmActionPayload(Action action, String zoneName, float value) implements CustomPacketPayload {
		public enum Action {
			TOGGLE_ZONE,
			DELETE_ZONE,
			SET_ARMED_HOURS,
			CLAIM_XP,
			REQUEST_SYNC
		}

		public static final CustomPacketPayload.Type<FarmActionPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(OfflineFarmMod.MOD_ID, "farm_action"));

		public static final StreamCodec<RegistryFriendlyByteBuf, FarmActionPayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				buf.writeEnum(payload.action());
				buf.writeUtf(payload.zoneName() != null ? payload.zoneName() : "", 256);
				buf.writeFloat(payload.value());
			},
			buf -> new FarmActionPayload(
				buf.readEnum(Action.class),
				buf.readUtf(256),
				buf.readFloat()
			)
		);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
