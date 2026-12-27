package com.koudesuk.createhammerbid.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.auction.BidResult;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.item.data.VaultCardData;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * One display case holding a netherite ingot, plus the players around it. Closing it cancels
 * whatever is still running.
 */
final class Scene extends TestPlayers {
    static final BlockPos CASE = new BlockPos(1, 1, 1);
    static final BlockPos STATION = new BlockPos(2, 1, 1);
    static final BlockPos VAULT = new BlockPos(3, 1, 3);
    static final BlockPos LINK = new BlockPos(1, 2, 1);
    /** Absolute position in a chunk nobody ever loads. */
    static final BlockPos UNLOADED = new BlockPos(20_000_000, 64, 20_000_000);
    static final long DURATION = 5 * 60 * 20;

    private final List<Auction> started = new ArrayList<>();

    Scene(GameTestHelper helper) {
        super(helper);
        helper.setBlock(CASE, ModBlocks.AUCTION_DISPLAY_CASE.get());
        displayCase().getInventory().setStackInSlot(0, new ItemStack(Items.NETHERITE_INGOT));
    }

    // ------------------------------------------------------------------------
    // Blocks
    // ------------------------------------------------------------------------

    AuctionDisplayBE displayCase() {
        return displayCase(CASE);
    }

    AuctionDisplayBE displayCase(BlockPos pos) {
        return helper.getBlockEntity(pos);
    }

    /** Swaps in an item no other test sells, because all of them share one sale history. */
    ItemStack displayUniqueItem() {
        ItemStack stack = new ItemStack(Items.GOLD_INGOT);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(UUID.randomUUID().toString()));
        displayCase().getInventory().setStackInSlot(0, stack.copy());
        return stack;
    }

    /** Makes {@code player} the one who put the displayed item into the case. */
    void own(ServerPlayer player) {
        displayCase().setOwner(player.getUUID(), player.getGameProfile().getName());
    }

    /** One second in the life of the case: re-tiling, reconciling and handing over held packages. */
    void tickCase() {
        for (int tick = 0; tick < 20; tick++)
            AuctionDisplayBE.tick(level, helper.absolutePos(CASE), helper.getBlockState(CASE), displayCase());
    }

    AuctionPackingStationBE placeStation() {
        helper.setBlock(STATION, ModBlocks.AUCTION_PACKING_STATION.get());
        return helper.getBlockEntity(STATION);
    }

    GlobalPos vaultPos() {
        return GlobalPos.of(level.dimension(), helper.absolutePos(VAULT));
    }

    IItemHandler placeVault(ItemStack contents) {
        return placeVault(VAULT, contents);
    }

    IItemHandler placeVault(BlockPos pos, ItemStack contents) {
        helper.setBlock(pos, AllBlocks.ITEM_VAULT.get());
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), null);
        helper.assertTrue(handler != null, "the item vault must expose its inventory");
        ItemHandlerHelper.insertItemStacked(handler, contents, false);
        return handler;
    }

    void giveCard(ServerPlayer player) {
        player.getInventory().add(cardOf(player, helper.absolutePos(VAULT)));
    }

    /** A card {@code owner} has bound to the vault at an absolute position. */
    ItemStack cardOf(ServerPlayer owner, BlockPos vault) {
        ItemStack card = new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get());
        card.set(ModDataComponents.VAULT_CARD_DATA.get(), new VaultCardData(owner.getUUID(),
                owner.getName().getString(), GlobalPos.of(level.dimension(), vault), level.getGameTime()));
        return card;
    }

    // ------------------------------------------------------------------------
    // Auctions
    // ------------------------------------------------------------------------

    Auction start(ServerPlayer seller, ItemStack payment, long startPrice, long minIncrement) {
        return start(seller, payment, new AuctionTerms(startPrice, minIncrement, 0, 0));
    }

    Auction start(ServerPlayer seller, ItemStack payment, AuctionTerms terms) {
        return start(seller, displayCase(), payment, terms, Optional.empty());
    }

    Auction start(ServerPlayer seller, AuctionDisplayBE displayCase, ItemStack payment, AuctionTerms terms,
            Optional<GlobalPos> receivingVault) {
        Auction auction = manager.createAuction(seller, displayCase, payment, terms, DURATION, receivingVault);
        started.add(auction);
        return auction;
    }

    BidResult bid(ServerPlayer bidder, Auction auction, long amount) {
        return manager.tryPlaceBid(bidder, auction, amount, PaymentSourceType.PLAYER_INVENTORY);
    }

    /** The clock auctions run on. */
    long now() {
        return server.overworld().getGameTime();
    }

    void assertItemReturned(Auction auction) {
        helper.assertTrue(displayCase().getDisplayedItem().is(Items.NETHERITE_INGOT), "the item must stay in the case");
        helper.assertTrue(displayCase().getAuctionId() == null, "the case must be unlocked");
        assertGone(auction);
    }

    void assertGone(Auction auction) {
        helper.assertTrue(manager.getAuction(auction.auctionId) == null, "the auction record must be gone");
    }

    /** What a server restart would read back from the current save data. */
    AuctionManager reloadManager() {
        return AuctionManager.load(manager.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
    }

    @Override
    public void close() {
        for (Auction auction : started)
            manager.cancelAuctionById(server, auction.auctionId);
        // The next test in this place needs the vault for its own players.
        for (ServerPlayer player : players())
            manager.releaseVault(vaultPos(), player.getUUID());
        for (BlockPos pos : List.of(LINK, CASE, STATION, VAULT))
            helper.setBlock(pos, Blocks.AIR);
        super.close();
    }
}
