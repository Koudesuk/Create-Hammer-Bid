package com.koudesuk.createhammerbid.item;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;

/**
 * The animated rainbow used to mark over-compressed specimens. One hue ramp drives the capsule
 * tooltip, its name line and its tooltip border, so every part of the highlight cycles together.
 * Tooltips are rebuilt every frame while hovered, which is what makes the ramp move.
 */
public final class RainbowText {

    /** A full hue revolution takes this long. */
    private static final long CYCLE_MILLIS = 3200L;
    /** Hue advance per character, so the ramp reads as a wave rather than a flat colour. */
    private static final float HUE_PER_CHAR = 0.035f;

    private RainbowText() {}

    /** Current phase of the shared ramp, in hue turns. */
    public static float phase() {
        return (System.currentTimeMillis() % CYCLE_MILLIS) / (float) CYCLE_MILLIS;
    }

    /** Opaque 0xRRGGBB at the given offset (in hue turns) from the current phase. */
    public static int color(float offset) {
        return Mth.hsvToRgb((phase() + offset) % 1f, 0.72f, 1f);
    }

    /** Same colour with a full alpha channel, for the ARGB ints tooltip borders take. */
    public static int argb(float offset) {
        return 0xFF000000 | color(offset);
    }

    /** Re-colours a component's plain text character by character, keeping its other styling. */
    public static Component of(Component source) {
        return of(source.getString(), source.getStyle());
    }

    public static Component of(String text, Style baseStyle) {
        MutableComponent result = Component.empty();
        for (int i = 0; i < text.length(); i++)
            result.append(Component.literal(String.valueOf(text.charAt(i)))
                    .withStyle(baseStyle.withColor(TextColor.fromRgb(color(i * HUE_PER_CHAR)))));
        return result;
    }
}
