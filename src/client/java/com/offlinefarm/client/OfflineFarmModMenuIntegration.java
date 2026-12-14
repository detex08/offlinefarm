package com.offlinefarm.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu entrypoint providing the OfflineFarm V2 configuration screen.
 */
public class OfflineFarmModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return OfflineFarmConfigScreen::new;
	}
}
