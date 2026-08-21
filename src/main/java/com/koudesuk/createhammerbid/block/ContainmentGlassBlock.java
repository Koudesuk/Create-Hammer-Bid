package com.koudesuk.createhammerbid.block;

import net.minecraft.world.level.block.TransparentBlock;

/** Plain see-through chamber glass; exists only because TransparentBlock's constructor is protected. */
public class ContainmentGlassBlock extends TransparentBlock {
    public ContainmentGlassBlock(Properties properties) {
        super(properties);
    }
}
