package com.koudesuk.createhammerbid.client.gui;

import com.koudesuk.createhammerbid.client.ClientAuctionInfo;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.network.AuctionActionPayload;
import com.koudesuk.createhammerbid.network.AuctionInfoPayload;
import com.koudesuk.createhammerbid.network.SubmitAuctionConfigPayload;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.Label;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Seller-side screen on the mod's own ledger panel. Layout (local coords of the texture): title
 * plaque y15-28, two tan input rows (x17-178, y50-63 and y81-95), the big gold square (x192-214,
 * y45-67) showcasing the auctioned item, the small gold square (x195-210, y80-95) holding the
 * payment ghost slot and the silver footer strip (y107-128) hosting the duration input. Monitor
 * mode reuses the rows for live info.
 */
public class AuctioneerControlScreen extends AbstractSimiContainerScreen<AuctioneerControlMenu> {

    /** Dark brown for text on tan plaques/rows; slightly lighter for the silver footer. */
    static final int TITLE_COLOR = 0x4A2D12;
    static final int ROW_COLOR = 0x3F2A14;
    static final int FOOTER_COLOR = 0x424242;

    private int startPrice = 64;
    private int minIncrement = 8;
    private int durationMinutes = 5;
    private boolean lockedMode;

    public AuctioneerControlScreen(AuctioneerControlMenu container, Inventory inv, Component title) {
        super(container, inv, title);
    }

    @Override
    protected void init() {
        int bgWidth = ModGuiTextures.AUCTIONEER_LEDGER.width;
        int bgHeight = ModGuiTextures.AUCTIONEER_LEDGER.height;
        setWindowSize(bgWidth, bgHeight + 2 + AllGuiTextures.PLAYER_INVENTORY.getHeight());
        super.init();
        clearWidgets();

        lockedMode = computeLocked();
        if (lockedMode)
            initMonitorWidgets();
        else
            initConfigWidgets();
    }

    /**
     * Remote opens (via a bound ledger) may hand the menu a detached stand-in block entity that
     * carries no auction link, so the synced snapshot decides too.
     */
    private boolean computeLocked() {
        if (menu.isLocked())
            return true;
        AuctionInfoPayload info = ClientAuctionInfo.get(menu.contentHolder.getBlockPos());
        return info != null && info.isActive();
    }

    private void initConfigWidgets() {
        int x = getGuiLeft();
        int y = getGuiTop();

        // Row 1 (y48-64): starting price - label text left, scrollable value right
        Label priceLabel = new Label(x + 104, y + 53, Component.empty()).colored(ROW_COLOR);
        ScrollInput priceInput = new ScrollInput(x + 100, y + 48, 78, 17)
                .withRange(1, 1_000_001)
                .withShiftStep(64)
                .titled(Component.translatable("gui.create_hammer_bid.auctioneer.start_price"))
                .writingTo(priceLabel)
                .calling(value -> startPrice = value)
                .setState(startPrice);

        // Row 2 (y80-95): minimum increment
        Label incrementLabel = new Label(x + 104, y + 84, Component.empty()).colored(ROW_COLOR);
        ScrollInput incrementInput = new ScrollInput(x + 100, y + 80, 78, 16)
                .withRange(1, 100_001)
                .withShiftStep(16)
                .titled(Component.translatable("gui.create_hammer_bid.auctioneer.min_increment"))
                .writingTo(incrementLabel)
                .calling(value -> minIncrement = value)
                .setState(minIncrement);

        // Footer strip (y108-130): duration
        Label durationLabel = new Label(x + 104, y + 115, Component.empty()).colored(FOOTER_COLOR);
        ScrollInput durationInput = new ScrollInput(x + 100, y + 110, 78, 18)
                .withRange(1, 121)
                .withShiftStep(5)
                .titled(Component.translatable("gui.create_hammer_bid.auctioneer.duration"))
                .format(value -> Component.translatable(
                        "gui.create_hammer_bid.auctioneer.duration_minutes", value))
                .writingTo(durationLabel)
                .calling(value -> durationMinutes = value)
                .setState(durationMinutes);

        // Start button on the footer strip, right of the duration input
        IconButton startButton = new IconButton(x + 206, y + 110, AllIcons.I_PLAY);
        startButton.setToolTip(Component.translatable("gui.create_hammer_bid.auctioneer.start"));
        startButton.withCallback(() -> PacketDistributor.sendToServer(new SubmitAuctionConfigPayload(
                menu.contentHolder.getBlockPos(), startPrice, minIncrement, durationMinutes * 1200L)));

        addRenderableWidget(priceInput);
        addRenderableWidget(priceLabel);
        addRenderableWidget(incrementInput);
        addRenderableWidget(incrementLabel);
        addRenderableWidget(durationInput);
        addRenderableWidget(durationLabel);
        addRenderableWidget(startButton);
    }

    private void initMonitorWidgets() {
        int x = getGuiLeft();
        int y = getGuiTop();

        // End-early and cancel side by side on the footer's right end
        IconButton endEarlyButton = new IconButton(x + 184, y + 110, AllIcons.I_STOP);
        endEarlyButton.setToolTip(Component.translatable("gui.create_hammer_bid.auctioneer.end_early"));
        endEarlyButton.withCallback(() -> PacketDistributor.sendToServer(new AuctionActionPayload(
                menu.contentHolder.getBlockPos(), AuctionActionPayload.END_EARLY)));

        IconButton cancelButton = new IconButton(x + 206, y + 110, AllIcons.I_TRASH);
        cancelButton.setToolTip(Component.translatable("gui.create_hammer_bid.auctioneer.cancel"));
        cancelButton.withCallback(() -> PacketDistributor.sendToServer(new AuctionActionPayload(
                menu.contentHolder.getBlockPos(), AuctionActionPayload.CANCEL)));

        addRenderableWidget(endEarlyButton);
        addRenderableWidget(cancelButton);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (computeLocked() != lockedMode)
            init(minecraft, width, height);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();

        ModGuiTextures.AUCTIONEER_LEDGER.render(graphics, x, y);
        renderPlayerInventory(graphics, x + 28, y + 137);

        // Title centered on the tan plaque: its field is local x30-201 / y15-28, i.e. horizontally
        // centered on the panel and 14px tall, so the 8px-tall font block starts at 15 + (14-8)/2.
        Component title = Component.translatable("gui.create_hammer_bid.auctioneer.title");
        graphics.drawString(font, title, x + ModGuiTextures.AUCTIONEER_LEDGER.width / 2 - font.width(title) / 2,
                y + 18, TITLE_COLOR, false);

        // Showcase the displayed (auctioned) item spinning in the big gold square (interior local
        // 192-214 / 43-65, center at 203,56), same vibe as the display case block itself.
        ItemStack displayed = menu.contentHolder != null
                ? menu.contentHolder.getDisplayedItem() : ItemStack.EMPTY;
        if (!displayed.isEmpty()) {
            float angle = (minecraft.level.getGameTime() + partialTick) * 2 % 360;
            // The item builder centers the model at (8,-8,100) in pre-rotation space (the +100 is
            // the GUI depth shift); the pivot must sit exactly there or the item orbits sideways.
            GuiGameElement.of(displayed)
                    .<GuiGameElement.GuiRenderBuilder>at(x + 191, y + 44, 0)
                    .scale(1.5)
                    .rotate(0, angle, 0)
                    .withRotationOffset(new Vec3(8, -8, 100))
                    .render(graphics);
        }

        if (lockedMode) {
            AuctionInfoPayload info = ClientAuctionInfo.get(menu.contentHolder.getBlockPos());
            if (info == null) {
                graphics.drawString(font, Component.translatable("gui.create_hammer_bid.loading"),
                        x + 22, y + 53, ROW_COLOR, false);
                return;
            }
            // Live info on the two rows + remaining time on the footer
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.payment_item",
                    info.paymentItem().getHoverName()), x + 22, y + 53, ROW_COLOR, false);
            Component bidLine = info.currentBid() == 0
                    ? Component.translatable("gui.create_hammer_bid.no_bids_yet", info.startPrice())
                    : Component.translatable("gui.create_hammer_bid.current_bid",
                            info.currentBid(), info.highestBidderName());
            graphics.drawString(font, bidLine, x + 22, y + 84, ROW_COLOR, false);
            long remaining = info.endGameTime() - minecraft.level.getGameTime();
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.remaining",
                    formatTicks(remaining)), x + 10, y + 115, FOOTER_COLOR, false);
        } else {
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.auctioneer.start_price"),
                    x + 22, y + 53, ROW_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.auctioneer.min_increment"),
                    x + 22, y + 84, ROW_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.auctioneer.duration"),
                    x + 10, y + 115, FOOTER_COLOR, false);
        }
    }

    static String formatTicks(long ticks) {
        long seconds = Math.max(0, ticks) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
