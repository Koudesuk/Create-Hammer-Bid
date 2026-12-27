package com.koudesuk.createhammerbid.auction;

import net.minecraft.world.item.ItemStack;

/**
 * What an amount of "money" looks like for one auction: {@code count} items identical to
 * {@code template}, components included. A Healing price takes no water bottles, and a filled
 * shulker box never passes for an empty one - in either direction.
 */
public record PriceSpec(ItemStack template, long count) {

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, template);
    }
}
