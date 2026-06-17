package com.koudesuk.createhammerbid.auction;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * What an amount of "money" looks like for one auction: {@code count} items matching
 * {@code template}. First version intentionally matches by item type only - no component or tag
 * matching (see design doc 6.9).
 */
public record PriceSpec(ItemStack template, long count) {

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && stack.is(template.getItem());
    }

    /** Splits {@code total} items of {@code template} into legal stacks (each &le; max stack size). */
    public static List<ItemStack> splitIntoStacks(ItemStack template, long total) {
        List<ItemStack> stacks = new ArrayList<>();
        int maxSize = Math.max(1, template.getMaxStackSize());
        long remaining = total;
        while (remaining > 0) {
            int take = (int) Math.min(remaining, maxSize);
            stacks.add(template.copyWithCount(take));
            remaining -= take;
        }
        return stacks;
    }
}
