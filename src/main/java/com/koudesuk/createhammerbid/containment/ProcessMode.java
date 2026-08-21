package com.koudesuk.createhammerbid.containment;

import com.koudesuk.createhammerbid.registry.ModDataComponents;

import net.minecraft.world.item.ItemStack;

/**
 * What the chamber is doing with the inserted capsule. Capture and release share one state
 * machine; the mode only matters in the terminal finish step.
 */
public enum ProcessMode {
    CAPTURE, RELEASE;

    /** An empty capsule starts a capture, a filled one a release. */
    public static ProcessMode forCapsule(ItemStack capsule) {
        return capsule.has(ModDataComponents.SPECIMEN_DATA.get()) ? RELEASE : CAPTURE;
    }

    public static ProcessMode byName(String name) {
        return "RELEASE".equals(name) ? RELEASE : CAPTURE;
    }
}
