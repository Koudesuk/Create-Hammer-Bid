package com.koudesuk.createhammerbid.client.gui;

import java.util.Optional;
import java.util.function.Consumer;

import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.client.ClientAuctionInfo;
import com.koudesuk.createhammerbid.item.AuctioneerLedgerItem;
import com.koudesuk.createhammerbid.item.data.LedgerData;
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
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Seller-side screen on the mod's own ledger panel. Layout (local coords of the texture): title
 * plaque y15-28, four tan input rows (x17-178, 15px tall, see {@link #rowY}), the big gold square
 * (field x192-213, y52-73) showcasing the auctioned item, the small gold square (x195-210, y91-106)
 * holding the payment ghost slot and the silver footer strip (y124-145) hosting the duration input.
 * Monitor mode reuses the rows for live info.
 */
public class AuctioneerControlScreen extends AbstractSimiContainerScreen<AuctioneerControlMenu> {

    /** Dark brown for text on tan plaques/rows; slightly lighter for the silver footer. */
    static final int TITLE_COLOR = 0x4A2D12;
    static final int ROW_COLOR = 0x3F2A14;
    static final int FOOTER_COLOR = 0x424242;

    private static final int FOOTER_Y = 126;
    private static final int FOOTER_TEXT_Y = 132;

    private int startPrice = 64;
    private int minIncrement = 8;
    /** 0 = not used, same for the reserve price. */
    private int buyoutPrice;
    private int reservePrice;
    private int durationMinutes = 5;
    /** Where the proceeds go. A ledger with a receiving vault starts with the vault. */
    private boolean payToVault;
    private IconButton payoutButton;
    private boolean lockedMode;

    public AuctioneerControlScreen(AuctioneerControlMenu container, Inventory inv, Component title) {
        super(container, inv, title);
        payToVault = receivingVault(inv.player).isPresent();
    }

    private static Optional<GlobalPos> receivingVault(Player player) {
        LedgerData ledger = AuctioneerLedgerItem.heldLedgerOf(player);
        return ledger == null ? Optional.empty() : ledger.receivingVault();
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

        addPriceInput(0, "start_price", 1, 1_000_001, 64, startPrice, value -> startPrice = value);
        addPriceInput(1, "min_increment", 1, 100_001, 16, minIncrement, value -> minIncrement = value);
        addPriceInput(2, "buyout_price", 0, 1_000_001, 64, buyoutPrice, value -> buyoutPrice = value);
        addPriceInput(3, "reserve_price", 0, 1_000_001, 64, reservePrice, value -> reservePrice = value)
                .addHint(Component.translatable("gui.create_hammer_bid.auctioneer.reserve_price.hint"));

        // Footer strip: duration
        Label durationLabel = new Label(x + 104, y + FOOTER_TEXT_Y, Component.empty()).colored(FOOTER_COLOR);
        ScrollInput durationInput = new ScrollInput(x + 100, y + FOOTER_Y, 78, 18)
                .withRange(1, 121)
                .withShiftStep(5)
                .titled(Component.translatable("gui.create_hammer_bid.auctioneer.duration"))
                .format(value -> Component.translatable(
                        "gui.create_hammer_bid.auctioneer.duration_minutes", value))
                .writingTo(durationLabel)
                .calling(value -> durationMinutes = value)
                .setState(durationMinutes);

        // Payout toggle and start button, right of the duration input
        payoutButton = new IconButton(x + 184, y + FOOTER_Y, AllIcons.I_TOOLBOX);
        updatePayoutButton();
        payoutButton.withCallback(() -> {
            payToVault = !payToVault;
            updatePayoutButton();
        });

        IconButton startButton = new IconButton(x + 206, y + FOOTER_Y, AllIcons.I_PLAY);
        startButton.setToolTip(Component.translatable("gui.create_hammer_bid.auctioneer.start"));
        startButton.withCallback(() -> PacketDistributor.sendToServer(new SubmitAuctionConfigPayload(
                menu.contentHolder.getBlockPos(),
                new AuctionTerms(startPrice, minIncrement, buyoutPrice, reservePrice),
                durationMinutes * 1200L, payToVault)));

        addRenderableWidget(durationInput);
        addRenderableWidget(durationLabel);
        addRenderableWidget(payoutButton);
        addRenderableWidget(startButton);
    }

    /** Same icons as the payment source on the paddle. The vault line says which vault, or how to set one. */
    private void updatePayoutButton() {
        payoutButton.setIcon(payToVault ? AllIcons.I_FILL : AllIcons.I_TOOLBOX);
        payoutButton.setToolTip(Component.translatable(payToVault
                ? "gui.create_hammer_bid.auctioneer.payout.vault"
                : "gui.create_hammer_bid.auctioneer.payout.inventory"));
        if (payToVault)
            payoutButton.getToolTip().add(receivingVault(minecraft.player)
                    .map(vault -> Component.translatable("tooltip.create_hammer_bid.ledger.receiving_vault",
                            vault.pos().getX(), vault.pos().getY(), vault.pos().getZ())
                            .withStyle(ChatFormatting.GRAY))
                    .orElseGet(() -> Component.translatable(
                            "message.create_hammer_bid.config.no_receiving_vault").withStyle(ChatFormatting.RED)));
    }

    /** One price row: the name on the left is drawn in {@link #renderBg}, the value scrolls on the right. */
    private ScrollInput addPriceInput(int row, String name, int min, int max, int shiftStep, int value,
            Consumer<Integer> setter) {
        int x = getGuiLeft() + 100;
        int y = getGuiTop() + rowY(row);
        Label label = new Label(x + 4, y + 3, Component.empty()).colored(ROW_COLOR);
        ScrollInput input = new ScrollInput(x, y, 78, 15)
                .withRange(min, max)
                .withShiftStep(shiftStep)
                .titled(Component.translatable("gui.create_hammer_bid.auctioneer." + name))
                .format(AuctioneerControlScreen::formatPrice)
                .writingTo(label)
                .calling(setter)
                .setState(value);
        addRenderableWidget(input);
        addRenderableWidget(label);
        return input;
    }

    /** Local y of an input row's top border. */
    private static int rowY(int row) {
        return 46 + row * 18;
    }

    static Component formatPrice(long price) {
        return price == 0 ? Component.translatable("gui.create_hammer_bid.auctioneer.price_unused")
                : Component.literal(String.valueOf(price));
    }

    private void drawRow(GuiGraphics graphics, int row, Component text) {
        graphics.drawString(font, text, getGuiLeft() + 22, getGuiTop() + rowY(row) + 3, ROW_COLOR, false);
    }

    private void initMonitorWidgets() {
        int x = getGuiLeft();
        int y = getGuiTop();

        // End-early and cancel side by side on the footer's right end
        IconButton endEarlyButton = new IconButton(x + 184, y + FOOTER_Y, AllIcons.I_STOP);
        endEarlyButton.setToolTip(Component.translatable("gui.create_hammer_bid.auctioneer.end_early"));
        endEarlyButton.withCallback(() -> PacketDistributor.sendToServer(new AuctionActionPayload(
                menu.contentHolder.getBlockPos(), AuctionActionPayload.END_EARLY)));

        IconButton cancelButton = new IconButton(x + 206, y + FOOTER_Y, AllIcons.I_TRASH);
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

    private ItemStack displayedItem() {
        return menu.contentHolder != null ? menu.contentHolder.getDisplayedItem() : ItemStack.EMPTY;
    }

    /** The spinning item in the big gold square is no slot, so it needs its own tooltip. */
    @Override
    protected void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.renderForeground(graphics, mouseX, mouseY, partialTicks);
        ItemStack displayed = displayedItem();
        if (!displayed.isEmpty() && isHovering(192, 52, 22, 22, mouseX, mouseY))
            graphics.renderTooltip(font, displayed, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();

        ModGuiTextures.AUCTIONEER_LEDGER.render(graphics, x, y);
        renderPlayerInventory(graphics, x + 28, y + ModGuiTextures.AUCTIONEER_LEDGER.height + 2);

        // Title centered on the tan plaque: its field is local x30-201 / y15-28, i.e. horizontally
        // centered on the panel and 14px tall, so the 8px-tall font block starts at 15 + (14-8)/2.
        Component title = Component.translatable("gui.create_hammer_bid.auctioneer.title");
        graphics.drawString(font, title, x + ModGuiTextures.AUCTIONEER_LEDGER.width / 2 - font.width(title) / 2,
                y + 18, TITLE_COLOR, false);

        // Showcase the displayed (auctioned) item spinning in the big gold square, same vibe as the
        // display case block itself. The field is local x192-213 / y52-73, so the 16x16 item has 3px
        // around it; a turning block gets wider than its icon and needs that room.
        ItemStack displayed = displayedItem();
        if (!displayed.isEmpty()) {
            float angle = (minecraft.level.getGameTime() + partialTick) * 2 % 360;
            // The item builder centers the model at (8,-8,100) in pre-rotation space (the +100 is
            // the GUI depth shift); the pivot must sit exactly there or the item orbits sideways.
            GuiGameElement.of(displayed)
                    .<GuiGameElement.GuiRenderBuilder>at(x + 195, y + 55, 0)
                    .rotate(0, angle, 0)
                    .withRotationOffset(new Vec3(8, -8, 100))
                    .render(graphics);
        }

        if (lockedMode) {
            AuctionInfoPayload info = ClientAuctionInfo.get(menu.contentHolder.getBlockPos());
            if (info == null) {
                drawRow(graphics, 0, Component.translatable("gui.create_hammer_bid.loading"));
                return;
            }
            // Live info on the rows + remaining time on the footer
            AuctionTerms terms = info.terms();
            drawRow(graphics, 0, Component.translatable("gui.create_hammer_bid.payment_item",
                    info.paymentItem().getHoverName()));
            drawRow(graphics, 1, info.currentBid() == 0
                    ? Component.translatable("gui.create_hammer_bid.no_bids_yet", terms.startPrice())
                    : Component.translatable("gui.create_hammer_bid.current_bid",
                            info.currentBid(), info.highestBidderName()));
            drawRow(graphics, 2, Component.translatable("gui.create_hammer_bid.buyout",
                    formatPrice(terms.buyoutPrice())));
            drawRow(graphics, 3, Component.translatable(switch (info.reserve()) {
                case NONE -> "gui.create_hammer_bid.auctioneer.reserve";
                case NOT_MET -> "gui.create_hammer_bid.auctioneer.reserve.not_met";
                case MET -> "gui.create_hammer_bid.auctioneer.reserve.met";
            }, formatPrice(terms.reservePrice())));
            long remaining = info.endGameTime() - minecraft.level.getGameTime();
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.remaining",
                    formatTicks(remaining)), x + 10, y + FOOTER_TEXT_Y, FOOTER_COLOR, false);
        } else {
            drawRow(graphics, 0, Component.translatable("gui.create_hammer_bid.auctioneer.start_price"));
            drawRow(graphics, 1, Component.translatable("gui.create_hammer_bid.auctioneer.min_increment"));
            drawRow(graphics, 2, Component.translatable("gui.create_hammer_bid.auctioneer.buyout_price"));
            drawRow(graphics, 3, Component.translatable("gui.create_hammer_bid.auctioneer.reserve_price"));
            graphics.drawString(font, Component.translatable("gui.create_hammer_bid.auctioneer.duration"),
                    x + 10, y + FOOTER_TEXT_Y, FOOTER_COLOR, false);
        }
    }

    static String formatTicks(long ticks) {
        long seconds = Math.max(0, ticks) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
