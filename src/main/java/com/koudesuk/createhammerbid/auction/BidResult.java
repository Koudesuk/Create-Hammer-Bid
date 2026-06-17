package com.koudesuk.createhammerbid.auction;

import java.util.Locale;

/** Outcome of {@link AuctionManager#tryPlaceBid}; each value maps to a player-facing message. */
public enum BidResult {
    SUCCESS,
    NOT_ACTIVE,
    ENDED,
    SELLER_CANNOT_BID,
    TOO_LOW,
    INSUFFICIENT_FUNDS,
    NO_CARD,
    VAULT_OFFLINE,
    VAULT_BROKEN;

    public String translationKey() {
        return "message.create_hammer_bid.bid." + name().toLowerCase(Locale.ROOT);
    }
}
