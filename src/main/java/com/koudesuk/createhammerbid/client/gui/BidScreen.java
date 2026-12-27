package com.koudesuk.createhammerbid.client.gui;

import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.client.ClientAuctionInfo;
import com.koudesuk.createhammerbid.item.VaultAccountCardItem;
import com.koudesuk.createhammerbid.menu.BidMenu;
import com.koudesuk.createhammerbid.network.AuctionInfoPayload;
import com.koudesuk.createhammerbid.network.PlaceBidPayload;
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
 * status row y65-76, two split rows (y82-96: buyout price | reserve status, y100-114: bid amount
 * input | remaining time) and the silver footer (y120-141) with all buttons.
 */
public class BidScreen extends AbstractSimiContainerScreen<BidMenu> {

    private static final int WARNING_COLOR = 0xB02020;

    private static final int FOOTER_Y = 122;
    /** Text columns: every row starts at the left one, split rows use both. */
    private static final int LEFT_X = 20;
    private static final int RIGHT_X = 126;

    private ScrollInput amountInput;
    private IconButton sourceButton;
    private IconButton confirmButton;
    private PaymentSourceType source = PaymentSourceType.PLAYER_INVENTORY;
    private IconButton buyoutButton;
    /** Snapshot the widgets were last updated from. */
    private AuctionInfoPayload synced;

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

        // Second split row, left half (local x13-116 y101-115): custom bid amount
        Label amountLabel = new Label(x + LEFT_X, y + 104, Component.empty())
                .colored(AuctioneerControlScreen.ROW_COLOR);
        amountInput = new ScrollInput(x + 16, y + 100, 98, 16)
                .withRange(1, Integer.MAX_VALUE)
                .withShiftStep(64)
                .titled(Component.translatable("gui.create_hammer_bid.bid.amount"))
                .writingTo(amountLabel);

        // Footer strip: quick increments, payment source toggle, buyout and confirm
        IconButton plus1 = incrementButton(x + 14, y + FOOTER_Y, 1, AllIcons.I_ADD);
        IconButton plus5 = incrementButton(x + 36, y + FOOTER_Y, 5, AllIcons.I_PRIORITY_HIGH);
        IconButton plus10 = incrementButton(x + 58, y + FOOTER_Y, 10, AllIcons.I_PRIORITY_VERY_HIGH);

        sourceButton = new IconButton(x + 84, y + FOOTER_Y, AllIcons.I_TOOLBOX);
        updateSourceButton();
        sourceButton.withCallback(() -> {
            source = source == PaymentSourceType.PLAYER_INVENTORY
                    ? PaymentSourceType.VAULT_CARD : PaymentSourceType.PLAYER_INVENTORY;
            updateSourceButton();
        });

        buyoutButton = new IconButton(x + 184, y + FOOTER_Y, AllIcons.I_FX_SURFACE_ON);
        buyoutButton.withCallback(() -> {
            AuctionInfoPayload info = info();
            if (info != null)
                PacketDistributor.sendToServer(new PlaceBidPayload(
                        menu.contentHolder.getBlockPos(), info.terms().buyoutPrice(), source));
        });
        buyoutButton.visible = false; // until an auction with a buyout price is known

        confirmButton = new IconButton(x + 206, y + FOOTER_Y, AllIcons.I_CONFIRM);
        confirmButton.setToolTip(Component.translatable("gui.create_hammer_bid.bid.confirm"));
        confirmButton.withCallback(() -> PacketDistributor.sendToServer(new PlaceBidPayload(
                menu.contentHolder.getBlockPos(), amountInput.getState(), source)));

        addRenderableWidget(plus1);
        addRenderableWidget(plus5);
        addRenderableWidget(plus10);
        addRenderableWidget(amountInput);
        addRenderableWidget(amountLabel);
        addRenderableWidget(sourceButton);
        addRenderableWidget(buyoutButton);
        addRenderableWidget(confirmButton);
        synced = null; // a resize replaced all widgets
        syncWithInfo();
    }

    private IconButton incrementButton(int x, int y, int multiplier, AllIcons icon) {
        IconButton button = new IconButton(x, y, icon);
        button.setToolTip(Component.translatable("gui.create_hammer_bid.bid.plus", multiplier));
        button.withCallback(() -> {
            AuctionInfoPayload info = info();
            if (info != null)
                amountInput.setState(clampToInt(info.terms().capToBuyout(
                        info.nextMinBid() + (multiplier - 1) * info.terms().minIncrement())));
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

    /** Keeps the amount input between the live next-min-bid and the buyout price as others outbid us. */
    private void syncWithInfo() {
        AuctionInfoPayload info = info();
        if (info == null || info == synced)
            return;
        synced = info;
        AuctionTerms terms = info.terms();
        // The upper bound is exclusive; setState pulls the current amount back into the new range.
        amountInput.withRange(clampToInt(info.nextMinBid()),
                terms.hasBuyout() ? clampToInt(terms.buyoutPrice() + 1) : Integer.MAX_VALUE);
        amountInput.setState(amountInput.getState());
        boolean active = info.isActive();
        confirmButton.active = active;
        amountInput.active = active;
        buyoutButton.visible = active && terms.hasBuyout();
        buyoutButton.setToolTip(Component.translatable("gui.create_hammer_bid.bid.buyout",
                terms.buyoutPrice(), info.paymentItem().getHoverName()));
    }

    private AuctionInfoPayload info() {
        return menu.contentHolder == null ? null : ClientAuctionInfo.get(menu.contentHolder.getBlockPos());
    }

    private static int clampToInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1, value));
    }

    private ItemStack displayedItem() {
        return menu.contentHolder == null ? ItemStack.EMPTY : menu.contentHolder.getDisplayedItem();
    }

    /**
     * Neither item sits in a real slot, so both need their own tooltip: the item on sale in the gold
     * square, and the payment row - only exact matches count as payment, so it shows what is asked for.
     */
    @Override
    protected void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.renderForeground(graphics, mouseX, mouseY, partialTicks);
        AuctionInfoPayload info = info();
        if (info == null)
            return;
        ItemStack displayed = displayedItem();
        if (!displayed.isEmpty() && isHovering(207, 40, 16, 16, mouseX, mouseY))
            graphics.renderTooltip(font, displayed, mouseX, mouseY);
        if (isHovering(14, 40, 180, 17, mouseX, mouseY))
            graphics.renderTooltip(font, info.paymentItem(), mouseX, mouseY);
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
        if (info == null) {
            drawText(graphics, LEFT_X, 44, Component.translatable("gui.create_hammer_bid.loading"));
            return;
        }

        // Displayed item in the gold square at the info row's right end: the field inside the frame
        // is exactly this 16x16 box (ContentGameTests checks it).
        ItemStack displayed = displayedItem();
        if (!displayed.isEmpty())
            graphics.renderItem(displayed, x + 207, y + 40);

        // Row 1 (local y41-54): payment item
        drawText(graphics, LEFT_X, 44, Component.translatable("gui.create_hammer_bid.payment_item",
                info.paymentItem().getHoverName()));

        // Row 2 (local y65-76): current bid
        drawText(graphics, LEFT_X, 67, info.currentBid() == 0
                ? Component.translatable("gui.create_hammer_bid.no_bids_yet", info.terms().startPrice())
                : Component.translatable("gui.create_hammer_bid.current_bid",
                        info.currentBid(), info.highestBidderName()));

        // Row 3 (local y83-95): buyout price and whether the hidden reserve price is met
        drawText(graphics, LEFT_X, 86, Component.translatable("gui.create_hammer_bid.buyout",
                AuctioneerControlScreen.formatPrice(info.terms().buyoutPrice())));
        drawText(graphics, RIGHT_X, 86, Component.translatable(switch (info.reserve()) {
            case NONE -> "gui.create_hammer_bid.bid.reserve_none";
            case NOT_MET -> "gui.create_hammer_bid.bid.reserve_not_met";
            case MET -> "gui.create_hammer_bid.bid.reserve_met";
        }));

        // Row 4, right half (local x122-226 y101-113): remaining time / status, right of the bid
        // amount; the no-card warning takes priority over it
        Component status;
        if (source == PaymentSourceType.VAULT_CARD && VaultAccountCardItem.ownedCards(minecraft.player).isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.bid.no_card_warning"),
                    x + RIGHT_X, y + 104, WARNING_COLOR, false);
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
        drawText(graphics, RIGHT_X, 104, status);
    }

    /** All row texts share one color and position rule; {@code localX}/{@code localY} are panel coords. */
    private void drawText(GuiGraphics graphics, int localX, int localY, Component text) {
        graphics.drawString(font, text, getGuiLeft() + localX, getGuiTop() + localY,
                AuctioneerControlScreen.ROW_COLOR, false);
    }
}
