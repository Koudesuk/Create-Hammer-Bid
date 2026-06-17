package com.koudesuk.createhammerbid.client;

import com.simibubi.create.content.decoration.encasing.EncasedCTBehaviour;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.data.CreateRegistrate;

import net.minecraft.world.level.block.Block;

public final class ModConnectedTextures {
    private ModConnectedTextures() {}

    public static void registerCasing(Block block, CTSpriteShiftEntry spriteShift) {
        CreateRegistrate.connectedTextures(() -> new EncasedCTBehaviour(spriteShift))
                .accept(block);
        CreateRegistrate.casingConnectivity((entry, casingConnectivity) ->
                        casingConnectivity.makeCasing(entry, spriteShift))
                .accept(block);
    }

    public static void registerStairCasing(Block block, CTSpriteShiftEntry spriteShift) {
        CreateRegistrate.blockModel(() -> {
                    StairCasingCTBehaviour behaviour = new StairCasingCTBehaviour(spriteShift);
                    return model -> new StairCasingCTModel(model, behaviour, spriteShift);
                })
                .accept(block);
        CreateRegistrate.casingConnectivity((entry, casingConnectivity) ->
                        casingConnectivity.makeCasing(entry, spriteShift))
                .accept(block);
    }

    public static void registerSlabCasing(Block block, CTSpriteShiftEntry spriteShift) {
        CreateRegistrate.connectedTextures(() -> new SlabCasingCTBehaviour(spriteShift))
                .accept(block);
        CreateRegistrate.casingConnectivity((entry, casingConnectivity) ->
                        casingConnectivity.makeCasing(entry, spriteShift))
                .accept(block);
    }

    public static void registerGlassCasing(Block block, CTSpriteShiftEntry spriteShift) {
        CreateRegistrate.blockModel(() ->
                        model -> new GlassCasingCTModel(model, new GlassCasingCTBehaviour(spriteShift)))
                .accept(block);
        CreateRegistrate.casingConnectivity((entry, casingConnectivity) ->
                        casingConnectivity.makeCasing(entry, spriteShift))
                .accept(block);
    }

    public static void registerColumnCasing(Block block, CTSpriteShiftEntry sideShift, CTSpriteShiftEntry endShift) {
        CreateRegistrate.connectedTextures(() -> new CasingColumnCTBehaviour(sideShift, endShift))
                .accept(block);
        CreateRegistrate.casingConnectivity((entry, casingConnectivity) ->
                        casingConnectivity.makeCasing(entry, sideShift))
                .accept(block);
    }
}
