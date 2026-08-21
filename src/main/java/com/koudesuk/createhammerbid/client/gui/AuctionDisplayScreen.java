package com.koudesuk.createhammerbid.client.gui;

import com.koudesuk.createhammerbid.menu.AuctionDisplayMenu;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Display-case screen on the mod's own showcase panel: title plaque on top, one gold-framed
 * display slot in the showcase window, confirm button on the silver footer strip, vanilla player
 * inventory below.
 */
public class AuctionDisplayScreen extends AbstractSimiContainerScreen<AuctionDisplayMenu> {

    /** Dark brown, readable on the tan title plaque. */
    static final int TITLE_COLOR = 0x4A2D12;

    public AuctionDisplayScreen(AuctionDisplayMenu container, Inventory inv, Component title) {
        super(container, inv, title);
    }

    private IconButton confirmButton;

    @Override
    protected void init() {
        int bgWidth = ModGuiTextures.AUCTION_DISPLAY.width;
        int bgHeight = ModGuiTextures.AUCTION_DISPLAY.height;
        setWindowSize(bgWidth, bgHeight + 2 + com.simibubi.create.foundation.gui.AllGuiTextures.PLAYER_INVENTORY.getHeight());
        super.init();
        clearWidgets();
        int x = getGuiLeft();
        int y = getGuiTop();

        // Confirm sits on the silver footer strip (local y 100-121)
        confirmButton = new IconButton(x + 206, y + 102, AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();

        ModGuiTextures.AUCTION_DISPLAY.render(graphics, x, y);
        renderPlayerInventory(graphics, x + 28, y + 128);

        // Title text centered on the tan plaque: its field is local x27-204 / y15-29, i.e.
        // horizontally centered on the panel, with the 8px font block at 15 + (15-8)/2.
        Component titleComp = Component.translatable("gui.create_hammer_bid.display.title");
        graphics.drawString(font, titleComp,
                x + ModGuiTextures.AUCTION_DISPLAY.width / 2 - font.width(titleComp) / 2, y + 18,
                TITLE_COLOR, false);
    }
}
