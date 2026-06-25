package com.koudesuk.createhammerbid.block;

import net.minecraft.util.StringRepresentable;

public enum DraperySide implements StringRepresentable {
    LEFT,
    RIGHT;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
