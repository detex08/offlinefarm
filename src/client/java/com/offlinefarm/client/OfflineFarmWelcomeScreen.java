package com.offlinefarm.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Vanilla-styled 2-page welcome modal featuring a 2x2 card grid with 1.5x scaled icons.
 */
public class OfflineFarmWelcomeScreen extends Screen {
	private static final int PANEL_W = 350;
	private static final int PANEL_H = 215;

	private static final int CARD_W = 156;
	private static final int CARD_H = 64;
	private static final int CARD_GAP = 10;
	private static final int GRID_OFFSET_X = (PANEL_W - (CARD_W * 2 + CARD_GAP)) / 2;
	private static final int GRID_OFFSET_Y = 34;

	private static final int SLOT_SIZE = 30;

	private static final int COLOR_WHITE = 0xFFFFFFFF;
	private static final int COLOR_GRAY = 0xFFAAAAAA;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_GOLD = 0xFFFFAA00;

	private static final int COLOR_PANEL_BG = 0xD8101014;
	private static final int COLOR_PANEL_BORDER = 0xFF555555;
	private static final int COLOR_DIVIDER = 0xFF3A3A3A;
	private static final int COLOR_CARD_BG = 0xCC181A20;
	private static final int COLOR_CARD_BORDER = 0xFF424652;
	private static final int COLOR_CARD_HOVER_BORDER = 0xFF6B7285;
	private static final int COLOR_SLOT_BG = 0xFF0C0D12;
	private static final int COLOR_SLOT_BORDER = 0xFF353844;

	private record CardData(ItemStack icon, String title, String subtitle) {
	}

	private static final List<CardData> PAGE_ONE_CARDS = List.of(
		new CardData(
			new ItemStack(Items.WOODEN_AXE),
			"1. Mark Footprint",
			"Set two opposite farm corners"
		),
		new CardData(
			new ItemStack(Items.SUGAR_CANE),
			"2. Pick Farm Type",
			"10 farms, full Y-column scan"
		),
		new CardData(
			new ItemStack(Items.CLOCK),
			"3. Arm Away Time",
			"Pick 0.5h\u201324h in Mod Menu"
		),
		new CardData(
			new ItemStack(Items.CHEST),
			"4. Log Off & Loot",
			"Auto-fills chests & XP on join"
		)
	);

	private static final List<CardData> PAGE_TWO_CARDS = List.of(
		new CardData(
			new ItemStack(Items.REDSTONE),
			"Zero Server Lag",
			"Pure math, works while asleep"
		),
		new CardData(
			new ItemStack(Items.ENDER_EYE),
			"All Dimensions",
			"Overworld, Nether & End together"
		),
		new CardData(
			new ItemStack(Items.HOPPER),
			"Smart Capacity",
			"Live slot warnings prevent overflow"
		),
		new CardData(
			new ItemStack(Items.EXPERIENCE_BOTTLE),
			"Shared XP Bank",
			"Claim Gold & Enderman XP anytime"
		)
	);

	private final Screen parent;
	private int pageIndex;
	private Button backButton;
	private Button nextButton;

	public OfflineFarmWelcomeScreen(Screen parent) {
		super(Component.literal("Welcome to OfflineFarm"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int panelLeft = (this.width - PANEL_W) / 2;
		int panelTop = (this.height - PANEL_H) / 2;
		int btnY = panelTop + PANEL_H - 29;

		backButton = addRenderableWidget(Button.builder(Component.literal("Back"), btn -> {
			if (pageIndex > 0) {
				pageIndex--;
				updateNavButtons();
			}
		}).bounds(panelLeft + 14, btnY, 58, 20).build());

		nextButton = addRenderableWidget(Button.builder(Component.literal("Next"), btn -> {
			if (pageIndex < 1) {
				pageIndex++;
				updateNavButtons();
			}
		}).bounds(panelLeft + 78, btnY, 58, 20).build());

		addRenderableWidget(Button.builder(Component.literal("Got It"), btn -> {
			if (this.minecraft != null) {
				this.minecraft.getSoundManager().play(
					SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f, 0.5f)
				);
			}
			onClose();
		}).bounds(panelLeft + PANEL_W - 14 - 76, btnY, 76, 20).build());

		updateNavButtons();
	}

	private void updateNavButtons() {
		if (backButton != null) {
			backButton.active = pageIndex > 0;
		}
		if (nextButton != null) {
			nextButton.active = pageIndex < 1;
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(guiGraphics, mouseX, mouseY, partialTick);

		int panelLeft = (this.width - PANEL_W) / 2;
		int panelTop = (this.height - PANEL_H) / 2;

		// Outer modal panel + vanilla border + header/footer dividers
		guiGraphics.fill(panelLeft - 1, panelTop - 1, panelLeft + PANEL_W + 1, panelTop + PANEL_H + 1, COLOR_PANEL_BORDER);
		guiGraphics.fill(panelLeft, panelTop, panelLeft + PANEL_W, panelTop + PANEL_H, COLOR_PANEL_BG);
		guiGraphics.fill(panelLeft + 10, panelTop + 25, panelLeft + PANEL_W - 10, panelTop + 26, COLOR_DIVIDER);
		guiGraphics.fill(panelLeft + 10, panelTop + PANEL_H - 35, panelLeft + PANEL_W - 10, panelTop + PANEL_H - 34, COLOR_DIVIDER);

		// 2x2 recessed card containers and icon slots
		int gridLeft = panelLeft + GRID_OFFSET_X;
		int gridTop = panelTop + GRID_OFFSET_Y;

		for (int i = 0; i < 4; i++) {
			int col = i % 2;
			int row = i / 2;
			int cardX = gridLeft + col * (CARD_W + CARD_GAP);
			int cardY = gridTop + row * (CARD_H + CARD_GAP);

			boolean hovered = mouseX >= cardX && mouseX < cardX + CARD_W
				&& mouseY >= cardY && mouseY < cardY + CARD_H;
			int cardBorder = hovered ? COLOR_CARD_HOVER_BORDER : COLOR_CARD_BORDER;

			guiGraphics.fill(cardX - 1, cardY - 1, cardX + CARD_W + 1, cardY + CARD_H + 1, cardBorder);
			guiGraphics.fill(cardX, cardY, cardX + CARD_W, cardY + CARD_H, COLOR_CARD_BG);

			int slotX = cardX + 7;
			int slotY = cardY + (CARD_H - SLOT_SIZE) / 2;
			guiGraphics.fill(slotX - 1, slotY - 1, slotX + SLOT_SIZE + 1, slotY + SLOT_SIZE + 1, COLOR_SLOT_BORDER);
			guiGraphics.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, COLOR_SLOT_BG);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);

		int panelLeft = (this.width - PANEL_W) / 2;
		int panelTop = (this.height - PANEL_H) / 2;

		Component header = Component.literal(pageIndex == 0 ? "How It Works" : "Why OfflineFarm")
			.withStyle(ChatFormatting.BOLD);
		guiGraphics.text(this.font, header, panelLeft + 14, panelTop + 10, COLOR_GOLD);

		String pageLabel = "Page " + (pageIndex + 1) + " / 2";
		int pageLabelX = panelLeft + PANEL_W - 14 - this.font.width(pageLabel);
		guiGraphics.text(this.font, pageLabel, pageLabelX, panelTop + 10, COLOR_GRAY);

		List<CardData> cards = pageIndex == 0 ? PAGE_ONE_CARDS : PAGE_TWO_CARDS;
		int gridLeft = panelLeft + GRID_OFFSET_X;
		int gridTop = panelTop + GRID_OFFSET_Y;

		for (int i = 0; i < cards.size(); i++) {
			CardData card = cards.get(i);
			int col = i % 2;
			int row = i / 2;
			int cardX = gridLeft + col * (CARD_W + CARD_GAP);
			int cardY = gridTop + row * (CARD_H + CARD_GAP);

			int slotX = cardX + 7;
			int slotY = cardY + (CARD_H - SLOT_SIZE) / 2;
			int iconX = slotX + (SLOT_SIZE - 24) / 2;
			int iconY = slotY + (SLOT_SIZE - 24) / 2;

			guiGraphics.pose().pushMatrix();
			guiGraphics.pose().translate(iconX, iconY);
			guiGraphics.pose().scale(1.5f, 1.5f);
			guiGraphics.item(card.icon(), 0, 0);
			guiGraphics.pose().popMatrix();

			int textX = slotX + SLOT_SIZE + 7;
			int maxTextWidth = CARD_W - (textX - cardX) - 6;

			Component titleComp = Component.literal(card.title()).withStyle(ChatFormatting.BOLD);
			guiGraphics.text(this.font, titleComp, textX, cardY + 14, COLOR_GREEN);

			List<FormattedCharSequence> lines = this.font.split(Component.literal(card.subtitle()), maxTextWidth);
			for (int lineIdx = 0; lineIdx < lines.size() && lineIdx < 2; lineIdx++) {
				guiGraphics.text(this.font, lines.get(lineIdx), textX, cardY + 28 + lineIdx * 10, COLOR_WHITE);
			}
		}
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(parent);
		}
	}
}
