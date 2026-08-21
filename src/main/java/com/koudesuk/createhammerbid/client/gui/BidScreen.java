package com.koudesuk.createhammerbid.client.gui;

import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.client.ClientAuctionInfo;
import com.koudesuk.createhammerbid.menu.BidMenu;
import com.koudesuk.createhammerbid.network.AuctionInfoPayload;
import com.koudesuk.createhammerbid.network.PlaceBidPayload;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.Label;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Bidder-side screen on the mod's own paddle panel. Layout (local coords of the texture): title
 * plaque y7-30, info row x14-193/y40-63 with the displayed item in the gold square at (206,40),
 * status row y65-76, split row y82-100 (left: bid amount input, right: quick-increment buttons and
 * the payment-source toggle), and the silver footer (y104-125) with the confirm button.
 */
public class BidScreen extends AbstractSimiContainerScreen<BidMenu> {

    private static final int WARNING_COLOR = 0xB02020;

    private ScrollInput amountInput;
    private IconButton sourceButton;
    private IconButton confirmButton;
    private PaymentSourceType source = PaymentSourceType.PLAYER_INVENTORY;
    private long lastSyncedMin = -1;

    public BidScreen(BidMenu container, Inventory inv, Component title) {
        super(container, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(ModGuiTextures.BIDDER_PADDLE.width, ModGuiTextures.BIDDER_PADDLE.height);
        super.init();
        clearWidgets();
        int x = getGuiLeft();
        int y = getGuiTop();

        // Split row, left half (local x13-116 y83-97): custom bid amount
        Label amountLabel = new Label(x + 22, y + 86, Component.empty())
                .colored(AuctioneerControlScreen.ROW_COLOR);
        amountInput = new ScrollInput(x + 16, y + 82, 98, 16)
                .withRange(1, Integer.MAX_VALUE)
                .withShiftStep(64)
                .titled(Component.translatable("gui.create_hammer_bid.bid.amount"))
                .writingTo(amountLabel);

        // Footer strip (local y104-125): quick increments + payment source toggle + confirm
        IconButton plus1 = incrementButton(x + 14, y + 106, 1, AllIcons.I_ADD);
        IconButton plus5 = incrementButton(x + 36, y + 106, 5, AllIcons.I_PRIORITY_HIGH);
        IconButton plus10 = incrementButton(x + 58, y + 106, 10, AllIcons.I_PRIORITY_VERY_HIGH);

        sourceButton = new IconButton(x + 84, y + 106, AllIcons.I_TOOLBOX);
        updateSourceButton();
        sourceButton.withCallback(() -> {
            source = source == PaymentSourceType.PLAYER_INVENTORY
                    ? PaymentSourceType.VAULT_CARD : PaymentSourceType.PLAYER_INVENTORY;
            updateSourceButton();
        });

        confirmButton = new IconButton(x + 206, y + 106, AllIcons.I_CONFIRM);
        confirmButton.setToolTip(Component.translatable("gui.create_hammer_bid.bid.confirm"));
        confirmButton.withCallback(() -> PacketDistributor.sendToServer(new PlaceBidPayload(
                menu.contentHolder.getBlockPos(), amountInput.getState(), source)));

        addRenderableWidget(plus1);
        addRenderableWidget(plus5);
        addRenderableWidget(plus10);
        addRenderableWidget(amountInput);
        addRenderableWidget(amountLabel);
        addRenderableWidget(sourceButton);
        addRenderableWidget(confirmButton);
        syncWithInfo();
    }

    private IconButton incrementButton(int x, int y, int multiplier, AllIcons icon) {
        IconButton button = new IconButton(x, y, icon);
        button.setToolTip(Component.translatable("gui.create_hammer_bid.bid.plus", multiplier));
        button.withCallback(() -> {
            AuctionInfoPayload info = info();
            if (info != null)
                amountInput.setState(clampToInt(info.currentBid() == 0
                        ? info.startPrice() + (multiplier - 1) * info.minIncrement()
                        : info.currentBid() + multiplier * info.minIncrement()));
        });
        return button;
    }

    private void updateSourceButton() {
        boolean vault = source == PaymentSourceType.VAULT_CARD;
        sourceButton.setIcon(vault ? AllIcons.I_FILL : AllIcons.I_TOOLBOX);
        sourceButton.setToolTip(Component.translatable(vault
                ? "gui.create_hammer_bid.bid.source.vault"
                : "gui.create_hammer_bid.bid.source.inventory"));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        syncWithInfo();
    }

    /** Keeps the amount input's lower bound on the live next-min-bid as others outbid us. */
    private void syncWithInfo() {
        AuctionInfoPayload info = info();
        if (info == null)
            return;
        long nextMin = info.nextMinBid();
        if (nextMin != lastSyncedMin) {
            int min = clampToInt(nextMin);
            amountInput.withRange(min, Integer.MAX_VALUE);
            if (amountInput.getState() < min)
                amountInput.setState(min);
            lastSyncedMin = nextMin;
        }
        boolean active = info.isActive();
        confirmButton.active = active;
        amountInput.active = active;
    }

    private AuctionInfoPayload info() {
        return menu.contentHolder == null ? null : ClientAuctionInfo.get(menu.contentHolder.getBlockPos());
    }

    private static int clampToInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1, value));
    }

    private boolean hasOwnedCard() {
        var player = minecraft.player;
        for (ItemStack stack : player.getInventory().items) {
            var data = stack.get(ModDataComponents.VAULT_CARD_DATA.get());
            if (data != null && data.owner().equals(player.getUUID()))
                return true;
        }
        return false;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();

        ModGuiTextures.BIDDER_PADDLE.render(graphics, x, y);

        // Title centered on the tan plaque: its field is local x31-206 / y14-27, i.e. horizontally
        // centered on the panel, with the 8px font block at 14 + (14-8)/2.
        Component title = Component.translatable("gui.create_hammer_bid.bid.title");
        graphics.drawString(font, title,
                x + ModGuiTextures.BIDDER_PADDLE.width / 2 - font.width(title) / 2, y + 17,
                AuctioneerControlScreen.TITLE_COLOR, false);

        AuctionInfoPayload info = info();
        int textX = x + 20;
        if (info == null) {
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.loading"),
                    textX, y + 44, AuctioneerControlScreen.ROW_COLOR, false);
            return;
        }

        // Displayed item in the gold square at the info row's right end: the recess is local
        // x204-225 / y38-57 - both spans even, so this 16x16 item sits dead center (3px margin
        // left/right, 2px top/bottom); keep the recess even if the texture is redrawn.
        ItemStack displayed = menu.contentHolder != null
                ? menu.contentHolder.getDisplayedItem() : ItemStack.EMPTY;
        if (!displayed.isEmpty())
            graphics.renderItem(displayed, x + 207, y + 40);

        // Row 1 (local y41-54): payment item
        graphics.drawString(font, Component.translatable("gui.create_hammer_bid.payment_item",
                info.paymentItem().getHoverName()), textX, y + 44, AuctioneerControlScreen.ROW_COLOR, false);

        // Row 2 (local y65-76): current bid
        Component bidLine = info.currentBid() == 0
                ? Component.translatable("gui.create_hammer_bid.no_bids_yet", info.startPrice())
                : Component.translatable("gui.create_hammer_bid.current_bid",
                        info.currentBid(), info.highestBidderName());
        graphics.drawString(font, bidLine, textX, y + 67, AuctioneerControlScreen.ROW_COLOR, false);

        // Split row, right half (local x122-226 y83-97): remaining time / status, right of the
        // bid amount; the no-card warning takes priority over it
        Component status;
        if (source == PaymentSourceType.VAULT_CARD && !hasOwnedCard()) {
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.bid.no_card_warning"),
                    x + 126, y + 86, WARNING_COLOR, false);
            return;
        }
        if (!info.isActive())
            status = Component.translatable("gui.create_hammer_bid.bid.inactive");
        else if (info.youAreHighest())
            status = Component.translatable("gui.create_hammer_bid.bid.you_are_highest",
                    AuctioneerControlScreen.formatTicks(info.endGameTime() - minecraft.level.getGameTime()));
        else
            status = Component.translatable("gui.create_hammer_bid.remaining",
                    AuctioneerControlScreen.formatTicks(info.endGameTime() - minecraft.level.getGameTime()));
        graphics.drawString(font, status, x + 126, y + 86, AuctioneerControlScreen.ROW_COLOR, false);
    }
}
