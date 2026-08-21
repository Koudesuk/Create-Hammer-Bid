package com.koudesuk.createhammerbid.containment;

/**
 * Material tiers of Specimen Capsules. Capture Power = |RPM| × {@link #powerMultiplier};
 * only {@link #bossCapable} capsules may hold boss-tagged entities.
 */
public enum CapsuleTier {
    ANDESITE("andesite", 1.0f, false),
    BRASS("brass", 1.5f, false),
    STURDY("sturdy", 2.0f, false),
    NETHERITE("netherite", 3.0f, true);

    /** Item id is {@code <tierName>_specimen_capsule}. */
    public final String tierName;
    public final float powerMultiplier;
    public final boolean bossCapable;

    CapsuleTier(String tierName, float powerMultiplier, boolean bossCapable) {
        this.tierName = tierName;
        this.powerMultiplier = powerMultiplier;
        this.bossCapable = bossCapable;
    }
}
