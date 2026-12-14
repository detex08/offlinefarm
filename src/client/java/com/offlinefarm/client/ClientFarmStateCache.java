package com.offlinefarm.client;

import com.offlinefarm.FarmPayloads;
import com.offlinefarm.FarmState;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Client-side cache of the server's latest {@link FarmState} and computed zone previews.
 */
public final class ClientFarmStateCache {
	private static boolean connected;
	private static FarmState state = new FarmState();
	private static Map<String, FarmPayloads.ZonePreview> previews = Collections.emptyMap();
	private static Runnable listener;

	private ClientFarmStateCache() {
	}

	public static synchronized void update(FarmPayloads.SyncFarmStatePayload payload) {
		connected = true;
		state = FarmState.fromJson(payload.stateJson());
		Map<String, FarmPayloads.ZonePreview> map = new LinkedHashMap<>();
		for (FarmPayloads.ZonePreview preview : payload.previews()) {
			if (preview.name() != null) {
				map.put(preview.name().toLowerCase(Locale.ROOT), preview);
			}
		}
		previews = Collections.unmodifiableMap(map);
		if (listener != null) {
			listener.run();
		}
	}

	public static synchronized void clear() {
		connected = false;
		state = new FarmState();
		previews = Collections.emptyMap();
		if (listener != null) {
			listener.run();
		}
	}

	public static synchronized boolean isConnected() {
		return connected;
	}

	public static synchronized FarmState getState() {
		return state;
	}

	public static synchronized FarmPayloads.ZonePreview getPreview(String zoneName) {
		if (zoneName == null) {
			return null;
		}
		return previews.get(zoneName.toLowerCase(Locale.ROOT));
	}

	public static synchronized void setListener(Runnable onUpdate) {
		listener = onUpdate;
	}
}
