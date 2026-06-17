package com.koudesuk.createhammerbid.network;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.menu.BidMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Pushes auction snapshots to every player currently watching the auction through a menu. */
public final class AuctionNetwork {

    public static void sendInfo(MinecraftServer server, Auction auction) {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (isWatching(player, auction.displayCasePos))
                PacketDistributor.sendToPlayer(player, AuctionInfoPayload.of(auction, player));
    }

    public static void sendRemoved(MinecraftServer server, GlobalPos pos) {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (isWatching(player, pos))
                PacketDistributor.sendToPlayer(player, AuctionInfoPayload.removed(pos.pos()));
    }

    public static void sendTo(ServerPlayer player, Auction auction) {
        PacketDistributor.sendToPlayer(player, AuctionInfoPayload.of(auction, player));
    }

    public static void sendRemovedTo(ServerPlayer player, BlockPos pos) {
        PacketDistributor.sendToPlayer(player, AuctionInfoPayload.removed(pos));
    }

    /**
     * True if the player has a menu open on this display case. The comparison uses the menu's
     * block entity (its level is the case's level) - never the player's own dimension, because a
     * bound ledger can watch a case from a different dimension entirely.
     */
    private static boolean isWatching(ServerPlayer player, GlobalPos pos) {
        AuctionDisplayBE watched = null;
        if (player.containerMenu instanceof AuctioneerControlMenu menu)
            watched = menu.contentHolder;
        else if (player.containerMenu instanceof BidMenu menu)
            watched = menu.contentHolder;
        return watched != null && watched.getBlockPos().equals(pos.pos())
                && watched.getLevel() != null
                && watched.getLevel().dimension().equals(pos.dimension());
    }

    private AuctionNetwork() {}
}
