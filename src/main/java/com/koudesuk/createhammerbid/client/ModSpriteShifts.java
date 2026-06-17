package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;

import net.minecraft.resources.ResourceLocation;

public final class ModSpriteShifts {
    public static final CTSpriteShiftEntry BRASS_FRAMED_WOOD = omni("brass_framed_wood");
    public static final CTSpriteShiftEntry BRASS_FRAMED_PLANKS = omni("brass_framed_planks");
    public static final CTSpriteShiftEntry BRASS_FRAMED_TRIM =
            omni("brass_framed_trim_side", "brass_framed_trim_connected");
    public static final CTSpriteShiftEntry BRASS_FRAMED_TRIM_TOP =
            omni("brass_framed_trim_top", "brass_framed_trim_top_connected");
    public static final CTSpriteShiftEntry BRASS_FRAMED_PILLAR =
            omni("brass_framed_pillar_side", "brass_framed_pillar_connected");
    public static final CTSpriteShiftEntry BRASS_FRAMED_PILLAR_TOP =
            omni("brass_framed_pillar_top", "brass_framed_pillar_top_connected");
    public static final CTSpriteShiftEntry BRASS_FRAMED_GLASS = omni("brass_framed_glass");
    public static final CTSpriteShiftEntry BRASS_FRAMED_STAIRS = omni("brass_framed_stairs");
    public static final CTSpriteShiftEntry BRASS_FRAMED_SLAB = omni("brass_framed_slab");

    private ModSpriteShifts() {}

    public static CTSpriteShiftEntry omni(String name) {
        return omni(name, name + "_connected");
    }

    public static CTSpriteShiftEntry omni(String originalTexture, String connectedTexture) {
        return CTSpriteShifter.getCT(
                AllCTTypes.OMNIDIRECTIONAL,
                blockTexture(originalTexture),
                blockTexture(connectedTexture)
        );
    }

    private static ResourceLocation blockTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "block/" + name);
    }
}
