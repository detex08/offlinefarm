package com.offlinefarm.client;

import com.offlinefarm.FarmPayloads;
import com.offlinefarm.FarmState;
import com.offlinefarm.FarmType;
import com.offlinefarm.FarmZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * Scrollable Mod Menu configuration screen for managing OfflineFarm V2 zones,
 * arming duration, and banked XP claims.
 */
public class OfflineFarmConfigScreen extends Screen {
	private static final int COLOR_WHITE = 0xFFFFFFFF;
	private static final int COLOR_GRAY = 0xFFAAAAAA;
	private static final int COLOR_GOLD = 0xFFFFD166;
	private static final int COLOR_CYAN = 0xFF64DFDF;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_YELLOW = 0xFFFFFF55;
	private static final int COLOR_RED = 0xFFFF5555;

	private final Screen parent;
	private ZoneList zoneList;
	private ArmedHoursSlider armedSlider;
	private Button claimXpButton;
	private float selectedArmedHours;
	private boolean initializedHours;

	public OfflineFarmConfigScreen(Screen parent) {
		super(Component.literal("OfflineFarm V2 Configuration"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ClientFarmStateCache.setListener(() -> {
			if (this.minecraft != null) {
				this.minecraft.execute(this::refreshFromCache);
			}
		});

		addRenderableWidget(Button.builder(Component.literal("?"), btn -> {
			if (this.minecraft != null) {
				this.minecraft.setScreenAndShow(new OfflineFarmWelcomeScreen(this));
			}
		})
			.bounds(this.width - 28, 6, 20, 20)
			.build());

		if (!ClientFarmStateCache.isConnected()) {
			addRenderableWidget(Button.builder(Component.literal("Done"), btn -> onClose())
				.bounds(this.width / 2 - 60, this.height / 2 + 28, 120, 20)
				.build());
			return;
		}

		FarmState state = ClientFarmStateCache.getState();
		if (!initializedHours) {
			selectedArmedHours = snapToHalfHour(state.armedDurationSeconds / 3600.0f);
			initializedHours = true;
			OfflineFarmClientMod.sendAction(FarmPayloads.FarmActionPayload.Action.REQUEST_SYNC, "", 0.0f);
		}

		int topBarWidth = Math.min(this.width - 20, 480);
		int startX = (this.width - topBarWidth) / 2;
		int sliderWidth = Math.max(130, topBarWidth - 224);
		int armWidth = 74;
		int xpWidth = 140;

		armedSlider = addRenderableWidget(new ArmedHoursSlider(
			startX,
			32,
			sliderWidth,
			20,
			selectedArmedHours,
			hours -> selectedArmedHours = hours
		));

		addRenderableWidget(Button.builder(Component.literal("Arm / Save"), btn -> {
			OfflineFarmClientMod.sendAction(
				FarmPayloads.FarmActionPayload.Action.SET_ARMED_HOURS,
				"",
				selectedArmedHours
			);
			onClose();
		})
			.bounds(startX + sliderWidth + 5, 32, armWidth, 20)
			.build());

		long bankedXp = state.bankedXpPoints;
		claimXpButton = addRenderableWidget(Button.builder(
			Component.literal("Claim XP (" + bankedXp + " pts)"),
			btn -> OfflineFarmClientMod.sendAction(FarmPayloads.FarmActionPayload.Action.CLAIM_XP, "", 0.0f)
		)
			.bounds(startX + sliderWidth + 5 + armWidth + 5, 32, xpWidth, 20)
			.build());
		claimXpButton.active = bankedXp > 0L;

		int listTop = 60;
		int listHeight = Math.max(60, this.height - 96);
		zoneList = addRenderableWidget(new ZoneList(this.minecraft, this.width, listHeight, listTop, 42));
		populateZoneEntries(state);

		int bottomY = this.height - 28;
		addRenderableWidget(Button.builder(
			Component.literal("Refresh"),
			btn -> OfflineFarmClientMod.sendAction(FarmPayloads.FarmActionPayload.Action.REQUEST_SYNC, "", 0.0f)
		)
			.bounds(this.width / 2 - 115, bottomY, 100, 20)
			.build());

		addRenderableWidget(Button.builder(Component.literal("Done"), btn -> onClose())
			.bounds(this.width / 2 + 15, bottomY, 100, 20)
			.build());
	}

	private void refreshFromCache() {
		if (!ClientFarmStateCache.isConnected()) {
			rebuildWidgets();
			return;
		}
		FarmState state = ClientFarmStateCache.getState();
		selectedArmedHours = snapToHalfHour(state.armedDurationSeconds / 3600.0f);
		if (armedSlider != null) {
			armedSlider.syncHours(selectedArmedHours);
		}
		if (claimXpButton != null) {
			claimXpButton.setMessage(Component.literal("Claim XP (" + state.bankedXpPoints + " pts)"));
			claimXpButton.active = state.bankedXpPoints > 0L;
		}
		if (zoneList != null) {
			populateZoneEntries(state);
		}
	}

	private void populateZoneEntries(FarmState state) {
		zoneList.clearAll();
		if (state.zones == null) {
			return;
		}
		for (FarmZone zone : state.zones) {
			FarmPayloads.ZonePreview preview = ClientFarmStateCache.getPreview(zone.name);
			zoneList.addZoneEntry(new ZoneEntry(zone, preview));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
		guiGraphics.centeredText(this.font, this.title, this.width / 2, 12, COLOR_WHITE);

		if (!ClientFarmStateCache.isConnected()) {
			guiGraphics.centeredText(
				this.font,
				"Join a world or server to manage active farms",
				this.width / 2,
				this.height / 2 - 12,
				COLOR_GOLD
			);
			guiGraphics.centeredText(
				this.font,
				"Use /offlinefarm pos1, pos2, and /offlinefarm add <name> <type> in-game.",
				this.width / 2,
				this.height / 2 + 4,
				COLOR_GRAY
			);
			return;
		}

		FarmState state = ClientFarmStateCache.getState();
		if (state.zones == null || state.zones.isEmpty()) {
			guiGraphics.centeredText(
				this.font,
				"No zones configured. Use /offlinefarm pos1, pos2, then /offlinefarm add <name> <type>.",
				this.width / 2,
				this.height / 2,
				COLOR_GRAY
			);
		}
	}

	@Override
	public void removed() {
		ClientFarmStateCache.setListener(null);
		super.removed();
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(parent);
		}
	}

	private static float snapToHalfHour(float hours) {
		float clamped = Math.max(0.0f, Math.min(24.0f, hours));
		return Math.round(clamped * 2.0f) / 2.0f;
	}

	private static String shortenDimension(String dimension) {
		if (dimension == null) {
			return "unknown";
		}
		return dimension.startsWith("minecraft:") ? dimension.substring("minecraft:".length()) : dimension;
	}

	private static int computeProjectedSlots(FarmZone zone, double itemsPerHour, float sliderHours) {
		FarmType type = zone.resolveType().orElse(FarmType.SUGARCANE);
		if (type.isBlockScanned()) {
			return (int) Math.ceil((itemsPerHour * sliderHours) / 64.0);
		}
		int totalSlots = 0;
		for (FarmType.DropRate drop : type.getDrops()) {
			double projectedDropItems = drop.ratePerHour() * sliderHours;
			int stackSize = Math.max(1, drop.item().getDefaultMaxStackSize());
			totalSlots += (int) Math.ceil(projectedDropItems / stackSize);
		}
		return totalSlots;
	}

	private static final class ArmedHoursSlider extends AbstractSliderButton {
		private final java.util.function.Consumer<Float> onChange;
		private float hours;

		ArmedHoursSlider(int x, int y, int width, int height, float initialHours, java.util.function.Consumer<Float> onChange) {
			super(x, y, width, height, Component.empty(), initialHours / 24.0);
			this.onChange = onChange;
			this.hours = snapToHalfHour(initialHours);
			updateMessage();
		}

		void syncHours(float newHours) {
			this.hours = snapToHalfHour(newHours);
			this.value = this.hours / 24.0;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			String text = hours <= 0.0f
				? "Armed Cap: OFF (0.0h)"
				: String.format(Locale.ROOT, "Armed Cap: %.1fh", hours);
			setMessage(Component.literal(text));
		}

		@Override
		protected void applyValue() {
			this.hours = snapToHalfHour((float) (this.value * 24.0));
			this.value = this.hours / 24.0;
			updateMessage();
			onChange.accept(this.hours);
		}
	}

	private static final class ZoneList extends ContainerObjectSelectionList<ZoneEntry> {
		ZoneList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
			super(minecraft, width, height, y, itemHeight);
		}

		void clearAll() {
			clearEntries();
		}

		void addZoneEntry(ZoneEntry entry) {
			addEntry(entry);
		}

		@Override
		public int getRowWidth() {
			return Math.min(this.width - 20, 480);
		}
	}

	private final class ZoneEntry extends ContainerObjectSelectionList.Entry<ZoneEntry> {
		private final FarmZone zone;
		private final FarmPayloads.ZonePreview preview;
		private final Button toggleButton;
		private final Button deleteButton;
		private final List<Button> buttons;

		ZoneEntry(FarmZone zone, FarmPayloads.ZonePreview preview) {
			this.zone = zone;
			this.preview = preview;

			Component toggleLabel = zone.enabled
				? Component.literal("ON").withColor(COLOR_GREEN)
				: Component.literal("OFF").withColor(COLOR_RED);

			this.toggleButton = Button.builder(toggleLabel, btn ->
				OfflineFarmClientMod.sendAction(
					FarmPayloads.FarmActionPayload.Action.TOGGLE_ZONE,
					zone.name,
					0.0f
				))
				.bounds(0, 0, 42, 20)
				.build();

			this.deleteButton = Button.builder(Component.literal("Delete"), btn ->
				OfflineFarmClientMod.sendAction(
					FarmPayloads.FarmActionPayload.Action.DELETE_ZONE,
					zone.name,
					0.0f
				))
				.bounds(0, 0, 52, 20)
				.build();

			this.buttons = List.of(toggleButton, deleteButton);
		}

		@Override
		public void extractContent(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, boolean isHovering, float partialTick) {
			int left = getContentX();
			int top = getContentY();
			int rowWidth = getContentWidth();
			int rowHeight = getContentHeight();

			int bgColor = isHovering ? 0x66303846 : 0x441A1D24;
			guiGraphics.fill(left, top, left + rowWidth, top + rowHeight, bgColor);

			String badge = "[" + zone.resolveType().map(FarmType::getDisplayName).orElse(String.valueOf(zone.type)) + "]";
			String dim = shortenDimension(zone.dimension);

			int x = left + 6;
			int line1Y = top + 5;
			String nameText = zone.name != null ? zone.name : "unnamed";
			guiGraphics.text(OfflineFarmConfigScreen.this.font, nameText, x, line1Y, COLOR_WHITE);

			int badgeX = x + OfflineFarmConfigScreen.this.font.width(nameText) + 6;
			guiGraphics.text(OfflineFarmConfigScreen.this.font, badge, badgeX, line1Y, COLOR_CYAN);

			int dimX = badgeX + OfflineFarmConfigScreen.this.font.width(badge) + 6;
			guiGraphics.text(OfflineFarmConfigScreen.this.font, dim, dimX, line1Y, COLOR_GRAY);

			int subY = top + 21;
			if (preview == null) {
				guiGraphics.text(OfflineFarmConfigScreen.this.font, "Waiting for server metrics...", x, subY, COLOR_GOLD);
			} else if (!zone.enabled || selectedArmedHours <= 0.0f) {
				String xpPart = preview.xpPerHour() > 0.0
					? String.format(Locale.ROOT, " (+%.0f XP/hr)", preview.xpPerHour())
					: "";
				String capPart = preview.itemsPerHour() > 0.0
					? String.format(Locale.ROOT, ", ~%.1fh", preview.maxHoursBeforeFull())
					: "";
				String metricsLine = String.format(
					Locale.ROOT,
					"~%.0f items/hr%s | %d free slots (%d cont.%s)",
					preview.itemsPerHour(),
					xpPart,
					preview.freeSlots(),
					preview.containerCount(),
					capPart
				);
				guiGraphics.text(OfflineFarmConfigScreen.this.font, metricsLine, x, subY, COLOR_GOLD);
			} else {
				String prefix = String.format(Locale.ROOT, "~%.0f items/hr | ", preview.itemsPerHour());
				guiGraphics.text(OfflineFarmConfigScreen.this.font, prefix, x, subY, COLOR_GOLD);

				long projectedItems = Math.round(preview.itemsPerHour() * selectedArmedHours);
				int projectedSlots = computeProjectedSlots(zone, preview.itemsPerHour(), selectedArmedHours);
				int freeSlots = preview.freeSlots();

				int slotColor;
				String suffix = "";
				if (projectedSlots > freeSlots) {
					slotColor = COLOR_RED;
					suffix = " (FULL - overflow)";
				} else if (projectedSlots >= freeSlots * 0.8) {
					slotColor = COLOR_YELLOW;
				} else {
					slotColor = COLOR_GREEN;
				}

				String estLine = String.format(
					Locale.ROOT,
					"Est. %d / %d slots (~%d items)%s",
					projectedSlots,
					freeSlots,
					projectedItems,
					suffix
				);
				int estX = x + OfflineFarmConfigScreen.this.font.width(prefix);
				guiGraphics.text(OfflineFarmConfigScreen.this.font, estLine, estX, subY, slotColor);
			}

			int btnY = top + (rowHeight - 20) / 2;
			int deleteX = left + rowWidth - 54;
			int toggleX = deleteX - 44;

			toggleButton.setX(toggleX);
			toggleButton.setY(btnY);
			deleteButton.setX(deleteX);
			deleteButton.setY(btnY);

			toggleButton.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
			deleteButton.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return buttons;
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return buttons;
		}
	}
}
