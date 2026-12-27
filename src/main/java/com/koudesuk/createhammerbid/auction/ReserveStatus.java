package com.koudesuk.createhammerbid.auction;

/** All that bidders get to know about the reserve price; the amount itself stays on the server. */
public enum ReserveStatus {
    /** The seller set no reserve price. */
    NONE,
    NOT_MET,
    MET
}
