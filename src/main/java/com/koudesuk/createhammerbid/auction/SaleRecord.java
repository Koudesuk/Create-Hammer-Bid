package com.koudesuk.createhammerbid.auction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.item.ItemStack;

/**
 * One finished sale: {@code item} (with its real count) went for {@code price} times
 * {@code payment}, at the given overworld game time.
 */
public record SaleRecord(ItemStack item, long price, ItemStack payment, long gameTime) {

    public static final Codec<SaleRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.CODEC.fieldOf("item").forGetter(SaleRecord::item),
            Codec.LONG.fieldOf("price").forGetter(SaleRecord::price),
            ItemStack.CODEC.fieldOf("payment").forGetter(SaleRecord::payment),
            Codec.LONG.fieldOf("time").forGetter(SaleRecord::gameTime)
    ).apply(instance, SaleRecord::new));
}
