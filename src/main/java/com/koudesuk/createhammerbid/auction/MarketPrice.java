package com.koudesuk.createhammerbid.auction;

import java.math.BigDecimal;
import java.math.RoundingMode;

import net.minecraft.world.item.ItemStack;

/**
 * What a single {@code item} currently trades for, in units of {@code payment}: the average over
 * the last {@code sales} sales and the price of the latest one.
 */
public record MarketPrice(ItemStack item, ItemStack payment, double average, double latest, int sales) {

    /** At most two decimals, none for whole numbers. */
    public static String format(double price) {
        return BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
