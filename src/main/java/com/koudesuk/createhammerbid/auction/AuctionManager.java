package com.koudesuk.createhammerbid.auction;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.payment.BoundVaultPaymentSource;
import com.koudesuk.createhammerbid.auction.payment.PaymentReservation;
import com.koudesuk.createhammerbid.auction.payment.PaymentSource;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.auction.payment.PlayerInventoryPaymentSource;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.item.AuctionPackageItem;
import com.koudesuk.createhammerbid.item.AuctionTicketItem;
import com.koudesuk.createhammerbid.item.VaultAccountCardItem;
import com.koudesuk.createhammerbid.item.data.AuctionPackageData;
import com.koudesuk.createhammerbid.item.data.VaultCardData;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.network.AuctionNetwork;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModTriggers;
import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Server-side single source of truth for every auction, escrow reservation and pending claim
 * (design doc 6.2). Stored as one global {@link SavedData} on the overworld - the same pattern as
 * Create's {@code RailwaySavedData} - because claims and tickets are dimension-agnostic and the
 * overworld is never unloaded.
 *
 * <p>Bid handling needs no locking: payload handlers and the server tick all run on the server
 * main thread, so bids on the same auction are naturally serialized (design doc 6.12).</p>
 */
public class AuctionManager extends SavedData {
    private static final String NAME = "create_hammer_bid_auctions";

    public static final long MIN_DURATION_TICKS = 10 * 20;            // 10 seconds
    public static final long MAX_DURATION_TICKS = 24L * 60 * 60 * 20; // 24 hours

    private static final Codec<Map<UUID, List<ItemStack>>> CLAIMS_CODEC =
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, ItemStack.CODEC.listOf());
    private static final Codec<Map<UUID, List<Component>>> NOTICES_CODEC =
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, ComponentSerialization.CODEC.listOf());

    private final Map<UUID, Auction> auctions = new HashMap<>();
    private final Map<UUID, PaymentReservation> reservations = new HashMap<>();
    /** Items owed to offline players: refunds, seller payouts, tickets, anything undeliverable. */
    private final Map<UUID, List<ItemStack>> pendingClaims = new HashMap<>();
    /** What offline players have to know about their {@link #pendingClaims}, told on delivery. */
    private final Map<UUID, List<Component>> pendingNotices = new HashMap<>();
    /** Exclusive vault bindings: a vault controller may only serve one player's cards/ledgers. */
    private final Map<GlobalPos, VaultClaim> vaultClaims = new HashMap<>();
    /**
     * Finished Auction Packages a settlement could not deliver (no station, station full or the
     * case's chunk unloaded), keyed by display case controller. While a case has an entry here its
     * SOLD record keeps the case locked; the case's tick retries delivery once a second.
     */
    private final Map<GlobalPos, List<ItemStack>> pendingPackages = new HashMap<>();
    private SaleHistory saleHistory = new SaleHistory();
    private int tickCounter;
    /** One-shot upgrade of pre-packing-station SOLD records, run on the first server tick. */
    private boolean legacyMigrated;

    /** Persistence shape for one {@link #pendingPackages} entry. */
    private record PendingPackageEntry(GlobalPos pos, List<ItemStack> stacks) {
        static final Codec<PendingPackageEntry> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(
                instance -> instance.group(
                        GlobalPos.CODEC.fieldOf("pos").forGetter(PendingPackageEntry::pos),
                        ItemStack.CODEC.listOf().fieldOf("stacks").forGetter(PendingPackageEntry::stacks)
                ).apply(instance, PendingPackageEntry::new));
    }

    /** One exclusive claim on an Item Vault controller position. */
    public record VaultClaim(GlobalPos pos, UUID owner, String ownerName) {
        public static final Codec<VaultClaim> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(
                instance -> instance.group(
                        GlobalPos.CODEC.fieldOf("pos").forGetter(VaultClaim::pos),
                        UUIDUtil.CODEC.fieldOf("owner").forGetter(VaultClaim::owner),
                        Codec.STRING.fieldOf("owner_name").forGetter(VaultClaim::ownerName)
                ).apply(instance, VaultClaim::new));
    }

    public static AuctionManager get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), NAME);
    }

    private static SavedData.Factory<AuctionManager> factory() {
        return new SavedData.Factory<>(AuctionManager::new, AuctionManager::load);
    }

    // ------------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------------

    @Nullable
    public Auction getAuction(@Nullable UUID auctionId) {
        return auctionId == null ? null : auctions.get(auctionId);
    }

    /** Read-only for everyone else: only a settlement adds sales. */
    public SaleHistory getSaleHistory() {
        return saleHistory;
    }

    // ------------------------------------------------------------------------
    // Vault claims (exclusive vault binding)
    // ------------------------------------------------------------------------

    /**
     * Claims a vault for {@code player}, or reports who already owns it.
     *
     * @return null on success, otherwise the name of the player the vault is bound to
     */
    @Nullable
    public String tryClaimVault(GlobalPos vaultPos, ServerPlayer player) {
        return claimVault(vaultPos, player.getUUID(), player.getName().getString());
    }

    /**
     * Registers a claim unless another player already holds one. Also used by the items'
     * inventory ticks to backfill claims for bindings that predate this registry - the registry
     * is the single authority, and stale bindings that lose the race unbind themselves.
     *
     * @return null if {@code owner} holds (or now holds) the claim, otherwise the holder's name
     */
    @Nullable
    public String claimVault(GlobalPos vaultPos, UUID owner, String ownerName) {
        VaultClaim existing = vaultClaims.get(vaultPos);
        if (existing != null)
            return existing.owner().equals(owner) ? null : existing.ownerName();
        vaultClaims.put(vaultPos, new VaultClaim(vaultPos, owner, ownerName));
        setDirty();
        return null;
    }

    /** Releases a vault claim; only its owner can release it. */
    public void releaseVault(GlobalPos vaultPos, UUID owner) {
        VaultClaim claim = vaultClaims.get(vaultPos);
        if (claim != null && claim.owner().equals(owner)) {
            vaultClaims.remove(vaultPos);
            setDirty();
        }
    }

    // ------------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------------

    public Auction createAuction(ServerPlayer seller, AuctionDisplayBE controller, ItemStack paymentTemplate,
            AuctionTerms terms, long durationTicks, Optional<GlobalPos> receivingVault) {
        ServerLevel level = (ServerLevel) controller.getLevel();
        long now = seller.server.overworld().getGameTime();
        Auction auction = new Auction(UUID.randomUUID(),
                GlobalPos.of(level.dimension(), controller.getBlockPos().immutable()),
                seller.getUUID(), seller.getName().getString(),
                controller.getDisplayedItem().copy(), paymentTemplate.copyWithCount(1),
                terms, receivingVault,
                now, now + durationTicks, AuctionState.ACTIVE, false, 1, List.of());
        auctions.put(auction.auctionId, auction);
        controller.setAuction(auction.auctionId);
        setDirty();
        broadcastAuctionStarted(seller.server, auction, durationTicks);
        ModTriggers.STARTED_AUCTION.get().trigger(seller);
        return auction;
    }

    /** Announces a freshly started auction to everyone online (design request #5). */
    private static void broadcastAuctionStarted(MinecraftServer server, Auction auction, long durationTicks) {
        if (!Config.BROADCAST_AUCTION_START.get())
            return;
        var pos = auction.displayCasePos.pos();
        String dimension = prettify(auction.displayCasePos.dimension().location().getPath());
        long seconds = durationTicks / 20;
        String duration = String.format("%d:%02d", seconds / 60, seconds % 60);

        Component divider = Component.literal("═".repeat(26)).withStyle(net.minecraft.ChatFormatting.GOLD);
        MutableComponent message = Component.empty()
                .append(divider).append("\n")
                .append(Component.translatable("broadcast.create_hammer_bid.title")
                        .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD))
                .append("\n")
                .append(Component.translatable("broadcast.create_hammer_bid.item",
                        auction.displayItem.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.AQUA),
                        auction.sellerName).withStyle(net.minecraft.ChatFormatting.YELLOW))
                .append("\n")
                .append(Component.translatable("broadcast.create_hammer_bid.price",
                        auction.terms.startPrice(),
                        auction.paymentItem.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.AQUA),
                        auction.terms.minIncrement()).withStyle(net.minecraft.ChatFormatting.YELLOW));
        if (auction.terms.hasBuyout())
            message.append("\n").append(Component.translatable("broadcast.create_hammer_bid.buyout",
                    auction.terms.buyoutPrice(),
                    auction.paymentItem.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.AQUA))
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        message.append("\n")
                .append(Component.translatable("broadcast.create_hammer_bid.place",
                        dimension, pos.getX(), pos.getY(), pos.getZ())
                        .withStyle(net.minecraft.ChatFormatting.GRAY))
                .append("\n")
                .append(Component.translatable("broadcast.create_hammer_bid.time", duration)
                        .withStyle(net.minecraft.ChatFormatting.GRAY))
                .append("\n")
                .append(Component.translatable("broadcast.create_hammer_bid.hint")
                        .withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC))
                .append("\n")
                .append(divider);
        server.getPlayerList().broadcastSystemMessage(message, false);
    }

    private static String prettify(String dimensionPath) {
        String name = dimensionPath.replace('_', ' ');
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** Runs the given advancement award only if the target player is currently online. */
    private static void awardOnline(MinecraftServer server, UUID uuid, java.util.function.Consumer<ServerPlayer> award) {
        ServerPlayer player = server.getPlayerList().getPlayer(uuid);
        if (player != null)
            award.accept(player);
    }

    public BidResult tryPlaceBid(ServerPlayer bidder, @Nullable Auction auction, long amount,
            PaymentSourceType sourceType) {
        MinecraftServer server = bidder.server;
        if (auction == null || auction.state != AuctionState.ACTIVE)
            return BidResult.NOT_ACTIVE;
        long now = server.overworld().getGameTime();
        if (now >= auction.endGameTime)
            return BidResult.ENDED;
        if (bidder.getUUID().equals(auction.sellerUuid))
            return BidResult.SELLER_CANNOT_BID;
        // Re-read the current bid right here: an earlier bid in the same tick already updated it,
        // so concurrent bidders are serialized correctly.
        if (amount < auction.nextMinBid() || amount > AuctionTerms.MAX_PRICE)
            return BidResult.TOO_LOW;
        amount = auction.terms.capToBuyout(amount);

        // Escrow-on-bid: actually deduct the money right now (design doc 6.3). Raising one's own bid
        // only costs the difference, the rest is held already.
        UUID previousBidder = auction.getHighestBidder();
        boolean raising = bidder.getUUID().equals(previousBidder);
        PriceSpec due = new PriceSpec(auction.paymentItem, raising ? amount - auction.getCurrentBid() : amount);
        List<PaymentSource> sources = paymentSources(bidder, sourceType);
        List<PaymentReservation> paid = collect(bidder, auction, sourceType, sources, due);
        if (paid.isEmpty())
            return whyUnpaid(sources);

        if (previousBidder != null && !raising) {
            notify(server, previousBidder, Component.translatable(
                    "message.create_hammer_bid.notify.outbid", amount, auction.paymentItem.getHoverName()));
            refund(server, auction, takeEscrow(auction));
            awardOnline(server, previousBidder, p -> ModTriggers.OUTBID.get().trigger(p));
        }
        for (PaymentReservation reservation : paid)
            reservations.put(reservation.reservationId(), reservation);
        auction.pushBid(new Bid(bidder.getUUID(), bidder.getName().getString(), amount, now));

        setDirty();
        ModTriggers.PLACED_BID.get().trigger(bidder);
        if (auction.terms.isBuyout(amount)) {
            endAuction(server, auction);
            return BidResult.SUCCESS;
        }

        // Anti-sniping: a last-second bid always leaves the others time to answer.
        long snipeWindow = Config.ANTI_SNIPE_SECONDS.get() * 20L;
        if (auction.endGameTime - now < snipeWindow)
            auction.endGameTime += snipeWindow;
        AuctionNetwork.sendInfo(server, auction);
        return BidResult.SUCCESS;
    }

    /**
     * Cancels an auction (seller action, no-bid expiry or destroyed case) and refunds the escrow. A
     * sale is final: "cancelling" one that still waits for a station sends its package straight to
     * the winner instead, and nobody is told about a refund that never happened.
     */
    public void cancelAuction(MinecraftServer server, Auction auction) {
        if (auction.state == AuctionState.SOLD) {
            notify(server, auction.getHighestBidder(),
                    Component.translatable("message.create_hammer_bid.notify.package_handed_over"));
            removeAuction(server, auction);
            return;
        }
        cancelAuction(server, auction, "endmsg.create_hammer_bid.cancelled_title");
    }

    private void cancelAuction(MinecraftServer server, Auction auction, String titleKey) {
        Set<UUID> bidders = participants(auction);
        Component itemName = auction.displayItem.getHoverName();
        for (UUID bidder : bidders)
            notifyPretty(server, bidder, List.of(
                    Component.translatable(titleKey)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.translatable("endmsg.create_hammer_bid.item", itemName)
                            .withStyle(ChatFormatting.YELLOW),
                    Component.translatable("endmsg.create_hammer_bid.cancelled_line")
                            .withStyle(ChatFormatting.GRAY)));
        refund(server, auction, takeEscrow(auction));
        auction.state = AuctionState.CANCELLED;
        removeAuction(server, auction);
    }

    /** Drops a finished record and unlocks its case. Packages still held go to their winners. */
    private void removeAuction(MinecraftServer server, Auction auction) {
        auctions.remove(auction.auctionId);
        reroutePendingPackages(server, auction.displayCasePos);
        AuctionDisplayBE controller = loadedController(server, auction);
        // A case that merged into a bigger one may already show the auction of its new controller.
        if (controller != null && auction.auctionId.equals(controller.getAuctionId()))
            controller.clearAuction();
        setDirty();
        AuctionNetwork.sendRemoved(server, auction.displayCasePos);
        closeAuctioneerMenus(server, auction.displayCasePos);
    }

    public void cancelAuctionById(MinecraftServer server, @Nullable UUID auctionId) {
        Auction auction = getAuction(auctionId);
        if (auction != null)
            cancelAuction(server, auction);
    }

    /**
     * Ends an auction now: settles if the highest bid buys the item. Without any bid, or below the
     * reserve price, it cancels instead so the bidder is refunded and the seller can retrieve.
     */
    public void endAuction(MinecraftServer server, Auction auction) {
        // A sold auction lingers while its package waits for a station. Settling it again would
        // hand out a second ticket and package and count the sale twice.
        if (auction.state != AuctionState.ACTIVE)
            return;

        boolean noBids = auction.bidHistory.isEmpty();
        if (noBids || auction.reserveStatus() == ReserveStatus.NOT_MET) {
            String reason = "endmsg.create_hammer_bid." + (noBids ? "no_bids" : "reserve_not_met");
            Component itemName = auction.displayItem.getHoverName();
            cancelAuction(server, auction, reason + "_title");
            notifyPretty(server, auction.sellerUuid, List.of(
                    Component.translatable(reason + "_title")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.translatable("endmsg.create_hammer_bid.item", itemName)
                            .withStyle(ChatFormatting.YELLOW),
                    Component.translatable(reason + "_line", auction.getCurrentBid(),
                            auction.paymentItem.getHoverName()).withStyle(ChatFormatting.GRAY)));
            return;
        }

        auction.state = AuctionState.ENDED;
        saleHistory.add(new SaleRecord(auction.displayItem.copy(), auction.getCurrentBid(),
                auction.paymentItem.copy(), server.overworld().getGameTime()));

        // Ticket, end messages and the package all read displayItem - build them all before the
        // prize is moved out of the record.
        ItemStack ticket = AuctionTicketItem.create(auction);
        sendEndMessages(server, auction);
        transfer(server, auction, auction.sellerUuid, auction.sellerReceivingVault,
                stacksOf(takeEscrow(auction)), "payout");
        ItemStack box = AuctionPackageItem.create(auction, auction.displayItem);
        auction.displayItem = ItemStack.EMPTY;
        deliverOrQueue(server, auction.getHighestBidder(), List.of(ticket));

        AuctionDisplayBE controller = loadedController(server, auction);
        boolean delivered = false;
        if (controller != null) {
            controller.clearDisplaySlot();
            auction.displayCleared = true;
            AuctionPackingStationBE station = controller.findStationWithSpace();
            if (station != null)
                delivered = station.tryEnqueue(box);
        }

        auction.state = AuctionState.SOLD;
        // Award settlement advancements to whoever is online right now. bidHistory and the final price
        // stay valid here even though displayItem was cleared above. Offline winners/sellers simply miss
        // the toast - acceptable for a cosmetic milestone.
        long finalPrice = auction.getCurrentBid();
        awardOnline(server, auction.getHighestBidder(), p -> ModTriggers.WON_AUCTION.get().trigger(p, finalPrice));
        awardOnline(server, auction.sellerUuid, p -> ModTriggers.SOLD_ITEM.get().trigger(p, finalPrice));
        if (delivered) {
            controller.clearAuction();
            auctions.remove(auction.auctionId);
            AuctionNetwork.sendRemoved(server, auction.displayCasePos);
        } else {
            // No station, every station full, or the case's chunk is unloaded: hold the package
            // and keep the case locked (the SOLD record stays) until a station can take it.
            pendingPackages.computeIfAbsent(auction.displayCasePos, key -> new ArrayList<>()).add(box);
            AuctionNetwork.sendInfo(server, auction);
        }
        setDirty();
        closeAuctioneerMenus(server, auction.displayCasePos);
    }

    /** Structured end-of-auction messages: winner, seller and every outbid participant. */
    private void sendEndMessages(MinecraftServer server, Auction auction) {
        UUID winner = auction.getHighestBidder();
        String winnerName = auction.getHighestBidderName();
        long finalPrice = auction.getCurrentBid();
        Component itemName = auction.displayItem.getHoverName();
        Component paymentName = auction.paymentItem.getHoverName();
        Component itemLine = Component.translatable("endmsg.create_hammer_bid.item", itemName)
                .withStyle(ChatFormatting.YELLOW);
        Component priceLine = Component.translatable("endmsg.create_hammer_bid.final_price",
                finalPrice, paymentName).withStyle(ChatFormatting.YELLOW);

        notifyPretty(server, winner, List.of(
                Component.translatable("endmsg.create_hammer_bid.won_title")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                itemLine, priceLine,
                Component.translatable("endmsg.create_hammer_bid.claim_hint")
                        .withStyle(ChatFormatting.GRAY)));
        notifyPretty(server, auction.sellerUuid, List.of(
                Component.translatable("endmsg.create_hammer_bid.sold_title")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                itemLine, priceLine,
                Component.translatable("endmsg.create_hammer_bid.winner", winnerName)
                        .withStyle(ChatFormatting.GRAY)));
        for (UUID participant : participants(auction)) {
            if (participant.equals(winner))
                continue;
            notifyPretty(server, participant, List.of(
                    Component.translatable("endmsg.create_hammer_bid.ended_title")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    itemLine,
                    Component.translatable("endmsg.create_hammer_bid.outbid_line",
                            winnerName, finalPrice, paymentName).withStyle(ChatFormatting.GRAY),
                    Component.translatable("endmsg.create_hammer_bid.refunded")
                            .withStyle(ChatFormatting.GRAY)));
        }
    }

    /** Throttled to one pass per second; expires ACTIVE auctions by overworld game time. */
    public void serverTick(MinecraftServer server) {
        if (++tickCounter < 20)
            return;
        tickCounter = 0;
        if (!legacyMigrated) {
            legacyMigrated = true;
            migrateLegacyRecords(server);
        }
        long now = server.overworld().getGameTime();
        for (Auction auction : List.copyOf(auctions.values()))
            if (auction.state == AuctionState.ACTIVE && now >= auction.endGameTime)
                endAuction(server, auction);
    }

    /**
     * Saves from before the Packing Station kept SOLD/CLAIMED records around for ticket-based
     * claiming, which no longer exists. Unclaimed prizes are wrapped into Auction Packages and
     * owed to their winners directly; spent records are dropped.
     */
    private void migrateLegacyRecords(MinecraftServer server) {
        boolean changed = false;
        for (Auction auction : List.copyOf(auctions.values())) {
            if (auction.state == AuctionState.SOLD && !auction.displayItem.isEmpty()) {
                ItemStack box = AuctionPackageItem.create(auction, auction.displayItem);
                auction.displayItem = ItemStack.EMPTY;
                deliverOrQueue(server, auction.getHighestBidder(), List.of(box));
                if (auction.displayCleared)
                    auctions.remove(auction.auctionId);
                changed = true;
            } else if (auction.state == AuctionState.CLAIMED && auction.displayCleared) {
                auctions.remove(auction.auctionId);
                changed = true;
            }
        }
        if (changed)
            setDirty();
    }

    // ------------------------------------------------------------------------
    // Package delivery (packing stations)
    // ------------------------------------------------------------------------

    public boolean hasPendingPackages(GlobalPos casePos) {
        return pendingPackages.containsKey(casePos);
    }

    /**
     * Moves this case's held packages into attached stations with space. Once nothing is left
     * waiting, the settlement lock (the lingering SOLD record) is released.
     */
    public void flushPendingPackages(MinecraftServer server, AuctionDisplayBE controller) {
        if (controller.getLevel() == null)
            return;
        GlobalPos casePos = GlobalPos.of(controller.getLevel().dimension(),
                controller.getBlockPos().immutable());
        List<ItemStack> waiting = pendingPackages.get(casePos);
        boolean changed = false;
        if (waiting != null) {
            while (!waiting.isEmpty()) {
                AuctionPackingStationBE station = controller.findStationWithSpace();
                if (station == null || !station.tryEnqueue(waiting.get(0)))
                    break;
                waiting.remove(0);
                changed = true;
            }
            if (waiting.isEmpty()) {
                pendingPackages.remove(casePos);
                waiting = null;
            }
        }
        if (waiting == null) {
            Auction auction = getAuction(controller.getAuctionId());
            if (auction != null && auction.state == AuctionState.SOLD && auction.displayItem.isEmpty()) {
                controller.clearAuction();
                auctions.remove(auction.auctionId);
                AuctionNetwork.sendRemoved(server, casePos);
                changed = true;
            }
        }
        if (changed)
            setDirty();
    }

    /**
     * A case with held packages is gone (broken, or its sale was force-cancelled by a multiblock
     * merge): owe each package to its winner directly so nothing is ever lost.
     */
    private void reroutePendingPackages(MinecraftServer server, GlobalPos casePos) {
        List<ItemStack> waiting = pendingPackages.remove(casePos);
        if (waiting == null)
            return;
        for (ItemStack box : waiting) {
            AuctionPackageData data = box.get(ModDataComponents.AUCTION_PACKAGE_DATA.get());
            if (data != null)
                deliverOrQueue(server, data.winner(), List.of(box));
            else
                CreateHammerBid.LOGGER.error(
                        "Pending auction package at {} without package data was discarded", casePos);
        }
        setDirty();
    }

    // ------------------------------------------------------------------------
    // Claims & delivery
    // ------------------------------------------------------------------------

    /** Hands every queued item to a (now online) player; called on login and on paddle use. */
    public void deliverPending(ServerPlayer player) {
        List<ItemStack> queued = pendingClaims.remove(player.getUUID());
        if (queued == null || queued.isEmpty())
            return;
        for (ItemStack stack : queued)
            player.getInventory().placeItemBackInInventory(stack);
        player.displayClientMessage(
                Component.translatable("message.create_hammer_bid.notify.pending_delivered"), false);
        List<Component> notices = pendingNotices.remove(player.getUUID());
        if (notices != null)
            for (Component notice : notices)
                player.displayClientMessage(notice, false);
        setDirty();
    }

    // ------------------------------------------------------------------------
    // Display case hooks
    // ------------------------------------------------------------------------

    /**
     * Called when a display case block holding an auction is broken.
     *
     * @return true if the block should drop its displayed item as usual
     */
    public boolean onDisplayCaseRemoved(MinecraftServer server, @Nullable UUID auctionId) {
        Auction auction = getAuction(auctionId);
        if (auction == null)
            return true;
        if (auction.state == AuctionState.SOLD || auction.state == AuctionState.CLAIMED) {
            // The displayed item already belongs to the winner; never drop it into the world.
            // Packages this case was still holding go straight to their winners instead.
            reroutePendingPackages(server, auction.displayCasePos);
            auctions.remove(auction.auctionId);
            setDirty();
            return false;
        }
        cancelAuction(server, auction);
        notify(server, auction.sellerUuid,
                Component.translatable("message.create_hammer_bid.notify.case_destroyed"));
        return true;
    }

    /** Multiblock re-tiling moved an auction's controller to a new position. */
    public void onControllerMoved(UUID auctionId, GlobalPos newPos) {
        Auction auction = auctions.get(auctionId);
        if (auction != null) {
            List<ItemStack> held = pendingPackages.remove(auction.displayCasePos);
            if (held != null)
                pendingPackages.computeIfAbsent(newPos, key -> new ArrayList<>()).addAll(held);
            auction.displayCasePos = newPos;
            setDirty();
        }
    }

    /**
     * Re-syncs a freshly loaded display case with the auction it references; the settlement may
     * have happened while the case's chunk was unloaded.
     */
    public void reconcileDisplay(AuctionDisplayBE controller) {
        Auction auction = getAuction(controller.getAuctionId());
        if (auction == null) {
            // Auction was cancelled while unloaded; the item stays for the seller to retrieve.
            controller.clearAuction();
            return;
        }
        switch (auction.state) {
            case SOLD -> {
                // The prize was packaged at settlement; the slot copy is stale. Keep the lock
                // (auctionId) until the held package actually reaches a station.
                controller.clearDisplaySlot();
                auction.displayCleared = true;
                setDirty();
                if (controller.getLevel() instanceof ServerLevel serverLevel)
                    flushPendingPackages(serverLevel.getServer(), controller);
            }
            case CLAIMED -> {
                controller.clearDisplaySlot();
                controller.clearAuction();
                auctions.remove(auction.auctionId);
                setDirty();
            }
            default -> {} // ACTIVE: lock stays in place
        }
    }

    // ------------------------------------------------------------------------
    // Money movement
    // ------------------------------------------------------------------------

    /** Takes all the money held for an auction out of escrow. It always belongs to the highest bidder. */
    private List<PaymentReservation> takeEscrow(Auction auction) {
        List<PaymentReservation> escrow = reservations.values().stream()
                .filter(reservation -> reservation.auctionId().equals(auction.auctionId))
                .toList();
        for (PaymentReservation reservation : escrow)
            reservations.remove(reservation.reservationId());
        return escrow;
    }

    private static List<ItemStack> stacksOf(List<PaymentReservation> escrow) {
        return escrow.stream().flatMap(reservation -> reservation.reservedStacks().stream()).toList();
    }

    /** Returns every part of the escrow to where it came from, all parts from one vault at once. */
    private void refund(MinecraftServer server, Auction auction, List<PaymentReservation> escrow) {
        escrow.stream().collect(Collectors.groupingBy(PaymentReservation::vaultPos))
                .forEach((vaultPos, parts) -> transfer(server, auction, parts.getFirst().bidder(), vaultPos,
                        stacksOf(parts), "refund"));
    }

    /**
     * Hands money to a player: into their vault if it is meant to go there, then the inventory, then
     * the claim queue (doc 5.4). Whoever expects it in the vault is told why it is not there.
     *
     * @param kind which messages explain it: "payout" for sellers, "refund" for bidders
     */
    private void transfer(MinecraftServer server, Auction auction, UUID player, Optional<GlobalPos> vaultPos,
            List<ItemStack> money, String kind) {
        List<ItemStack> remaining = money;
        if (vaultPos.isPresent()) {
            BoundVaultPaymentSource vault = new BoundVaultPaymentSource(server, vaultPos.get());
            PaymentSource.Status status = vault.status();
            if (status == PaymentSource.Status.ONLINE)
                remaining = vault.insert(money);
            if (!remaining.isEmpty())
                notifyOrQueue(server, player, vaultSkipped(kind, status, auction, remaining));
        }
        deliverOrQueue(server, player, remaining);
    }

    private static Component vaultSkipped(String kind, PaymentSource.Status status, Auction auction,
            List<ItemStack> money) {
        String reason = switch (status) {
            case OFFLINE -> "unloaded";
            case BROKEN -> "missing";
            case ONLINE -> "full";
        };
        return Component.translatable("message.create_hammer_bid.notify." + kind + "_vault_" + reason,
                money.stream().mapToLong(ItemStack::getCount).sum(), auction.paymentItem.getHoverName())
                .withStyle(ChatFormatting.RED);
    }

    private void deliverOrQueue(MinecraftServer server, @Nullable UUID playerUuid, List<ItemStack> stacks) {
        if (playerUuid == null || stacks.isEmpty())
            return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player != null) {
            for (ItemStack stack : stacks)
                player.getInventory().placeItemBackInInventory(stack);
        } else {
            pendingClaims.computeIfAbsent(playerUuid, key -> new ArrayList<>()).addAll(stacks);
            setDirty();
        }
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    /** Everything a payment of this type may come from, in the order it is asked. */
    private static List<PaymentSource> paymentSources(ServerPlayer bidder, PaymentSourceType type) {
        if (type == PaymentSourceType.PLAYER_INVENTORY)
            return List.of(new PlayerInventoryPaymentSource(bidder));
        // The server looks for the cards itself instead of trusting any client-supplied position.
        List<PaymentSource> vaults = new ArrayList<>();
        for (VaultCardData card : VaultAccountCardItem.ownedCards(bidder))
            vaults.add(new BoundVaultPaymentSource(bidder.server, card.vaultController()));
        return vaults;
    }

    /**
     * Takes {@code due} out of all sources together: each gives what it has, in their order, until it
     * is paid. One reservation per source, so every part knows where it has to go back to. Empty if
     * the sources cannot pay all of it.
     */
    private List<PaymentReservation> collect(ServerPlayer bidder, Auction auction, PaymentSourceType type,
            List<PaymentSource> sources, PriceSpec due) {
        if (sources.stream().mapToLong(source -> source.countAvailable(due)).sum() < due.count())
            return List.of();
        List<PaymentReservation> paid = new ArrayList<>();
        long missing = due.count();
        for (PaymentSource source : sources) {
            long share = Math.min(missing, source.countAvailable(due));
            List<ItemStack> taken = source.extract(new PriceSpec(due.template(), share));
            if (taken.isEmpty())
                continue;
            paid.add(new PaymentReservation(UUID.randomUUID(), auction.auctionId, bidder.getUUID(),
                    bidder.getName().getString(), type, source.vaultPos(), share, taken));
            missing -= share;
        }
        if (missing == 0)
            return paid;
        // Two cards of the same vault count its content twice, so the sum above can promise too much.
        refund(bidder.server, auction, paid);
        return List.of();
    }

    /**
     * Why {@code sources} could not pay. An unloaded vault is named first: the money may well be
     * in there, so "not enough items" would only be a guess.
     */
    private static BidResult whyUnpaid(List<PaymentSource> sources) {
        Set<PaymentSource.Status> found = EnumSet.noneOf(PaymentSource.Status.class);
        for (PaymentSource source : sources)
            found.add(source.status());
        if (found.isEmpty())
            return BidResult.NO_CARD;
        if (found.contains(PaymentSource.Status.OFFLINE))
            return BidResult.VAULT_OFFLINE;
        return found.contains(PaymentSource.Status.ONLINE) ? BidResult.INSUFFICIENT_FUNDS : BidResult.VAULT_BROKEN;
    }

    @Nullable
    private AuctionDisplayBE loadedController(MinecraftServer server, Auction auction) {
        ServerLevel level = server.getLevel(auction.displayCasePos.dimension());
        if (level == null || !level.isLoaded(auction.displayCasePos.pos()))
            return null;
        return level.getBlockEntity(auction.displayCasePos.pos()) instanceof AuctionDisplayBE be
                ? be.getControllerBE() : null;
    }

    private static void notify(MinecraftServer server, @Nullable UUID playerUuid, Component message) {
        if (playerUuid == null)
            return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player != null)
            player.displayClientMessage(message, false);
    }

    /** For messages about items in {@link #pendingClaims}: offline players read them on delivery. */
    private void notifyOrQueue(MinecraftServer server, UUID playerUuid, Component message) {
        if (server.getPlayerList().getPlayer(playerUuid) != null) {
            notify(server, playerUuid, message);
            return;
        }
        pendingNotices.computeIfAbsent(playerUuid, key -> new ArrayList<>()).add(message);
        setDirty();
    }

    /** Distinct bidders of an auction (capped by the bid-history limit). */
    private static Set<UUID> participants(Auction auction) {
        Set<UUID> bidders = new HashSet<>();
        for (Bid bid : auction.bidHistory)
            bidders.add(bid.bidder());
        return bidders;
    }

    /** Sends a divider-framed multi-line message to one (online) player. */
    private static void notifyPretty(MinecraftServer server, @Nullable UUID playerUuid, List<Component> lines) {
        if (playerUuid == null)
            return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null)
            return;
        MutableComponent message = Component.empty().append(divider());
        for (Component line : lines)
            message.append("\n").append(line);
        message.append("\n").append(divider());
        player.displayClientMessage(message, false);
    }

    private static Component divider() {
        return Component.literal("═".repeat(26)).withStyle(ChatFormatting.GOLD);
    }

    /** Force-closes every open Auctioneer Control Menu watching this case (auction is over). */
    private static void closeAuctioneerMenus(MinecraftServer server, GlobalPos pos) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof AuctioneerControlMenu menu && menu.contentHolder != null
                    && menu.contentHolder.getBlockPos().equals(pos.pos())
                    && menu.contentHolder.getLevel() != null
                    && menu.contentHolder.getLevel().dimension().equals(pos.dimension()))
                player.closeContainer();
        }
    }

    private static List<ItemStack> copyStacks(List<ItemStack> stacks) {
        List<ItemStack> copy = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks)
            copy.add(stack.copy());
        return copy;
    }

    // ------------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------------

    private AuctionManager() {}

    @Override
    public CompoundTag save(CompoundTag nbt, HolderLookup.Provider registries) {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        Auction.CODEC.listOf().encodeStart(ops, List.copyOf(auctions.values()))
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("Auctions", tag));
        PaymentReservation.CODEC.listOf().encodeStart(ops, List.copyOf(reservations.values()))
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("Reservations", tag));
        CLAIMS_CODEC.encodeStart(ops, pendingClaims)
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("PendingClaims", tag));
        NOTICES_CODEC.encodeStart(ops, pendingNotices)
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("PendingNotices", tag));
        VaultClaim.CODEC.listOf().encodeStart(ops, List.copyOf(vaultClaims.values()))
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("VaultClaims", tag));
        List<PendingPackageEntry> packageEntries = new ArrayList<>();
        pendingPackages.forEach((pos, stacks) -> packageEntries.add(new PendingPackageEntry(pos, stacks)));
        PendingPackageEntry.CODEC.listOf().encodeStart(ops, packageEntries)
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("PendingPackages", tag));
        SaleHistory.CODEC.encodeStart(ops, saleHistory)
                .resultOrPartial(CreateHammerBid.LOGGER::error)
                .ifPresent(tag -> nbt.put("Sales", tag));
        return nbt;
    }

    /** Reads the state back from {@link #save}; for the live instance use {@link #get}. */
    public static AuctionManager load(CompoundTag nbt, HolderLookup.Provider registries) {
        AuctionManager manager = new AuctionManager();
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        if (nbt.contains("Auctions"))
            Auction.CODEC.listOf().parse(ops, nbt.get("Auctions"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(list -> list.forEach(a -> manager.auctions.put(a.auctionId, a)));
        if (nbt.contains("Reservations"))
            PaymentReservation.CODEC.listOf().parse(ops, nbt.get("Reservations"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(list -> list.forEach(r -> manager.reservations.put(r.reservationId(), r)));
        if (nbt.contains("PendingClaims"))
            CLAIMS_CODEC.parse(ops, nbt.get("PendingClaims"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(map -> map.forEach(
                            (uuid, stacks) -> manager.pendingClaims.put(uuid, new ArrayList<>(stacks))));
        if (nbt.contains("PendingNotices"))
            NOTICES_CODEC.parse(ops, nbt.get("PendingNotices"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(map -> map.forEach(
                            (uuid, notices) -> manager.pendingNotices.put(uuid, new ArrayList<>(notices))));
        if (nbt.contains("VaultClaims"))
            VaultClaim.CODEC.listOf().parse(ops, nbt.get("VaultClaims"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(list -> list.forEach(claim -> manager.vaultClaims.put(claim.pos(), claim)));
        if (nbt.contains("PendingPackages"))
            PendingPackageEntry.CODEC.listOf().parse(ops, nbt.get("PendingPackages"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(list -> list.forEach(entry -> manager.pendingPackages
                            .computeIfAbsent(entry.pos(), key -> new ArrayList<>())
                            .addAll(copyStacks(entry.stacks()))));
        if (nbt.contains("Sales"))
            SaleHistory.CODEC.parse(ops, nbt.get("Sales"))
                    .resultOrPartial(CreateHammerBid.LOGGER::error)
                    .ifPresent(history -> manager.saleHistory = history);
        return manager;
    }
}
