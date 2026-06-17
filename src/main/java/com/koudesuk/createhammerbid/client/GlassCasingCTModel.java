package com.koudesuk.createhammerbid.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.simibubi.create.content.decoration.copycat.CopycatBlock;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTType;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour.CTContext;
import com.simibubi.create.foundation.model.BakedModelWrapperWithData;
import com.simibubi.create.foundation.model.BakedQuadHelper;

import net.createmod.catnip.data.Iterate;
import net.createmod.catnip.render.SpriteShiftEntry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelData.Builder;
import net.neoforged.neoforge.client.model.data.ModelProperty;

public class GlassCasingCTModel extends BakedModelWrapperWithData {
    private static final ModelProperty<CTData> CT_PROPERTY = new ModelProperty<>();

    private final ConnectedTextureBehaviour behaviour;

    public GlassCasingCTModel(BakedModel originalModel, ConnectedTextureBehaviour behaviour) {
        super(originalModel);
        this.behaviour = behaviour;
    }

    @Override
    protected Builder gatherModelData(Builder builder, BlockAndTintGetter world, BlockPos pos, BlockState state,
            ModelData blockEntityData) {
        return builder.with(CT_PROPERTY, createCTData(world, pos, state));
    }

    private CTData createCTData(BlockAndTintGetter world, BlockPos pos, BlockState state) {
        CTData data = new CTData();
        MutableBlockPos mutablePos = new MutableBlockPos();
        for (Direction face : Iterate.directions) {
            BlockState actualState = world.getBlockState(pos);
            if (!behaviour.buildContextForOccludedDirections()
                    && !Block.shouldRenderFace(state, world, pos, face, mutablePos.setWithOffset(pos, face))
                    && !(actualState.getBlock() instanceof CopycatBlock copycatBlock
                            && !copycatBlock.canFaceBeOccluded(actualState, face)))
                continue;

            CTType dataType = behaviour.getDataType(world, pos, state, face);
            if (dataType == null)
                continue;

            CTContext context = behaviour.buildContext(world, pos, state, face, dataType.getContextRequirement());
            data.put(face, dataType.getTextureIndex(context));
        }
        return data;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData extraData,
            RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, extraData, renderType);
        if (!extraData.has(CT_PROPERTY))
            return quads;

        CTData data = extraData.get(CT_PROPERTY);
        quads = new ArrayList<>(quads);

        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            Direction ctFace = side == null ? quad.getDirection() : side;
            boolean backFace = side != null && side != quad.getDirection();

            int index = data.get(ctFace);
            if (index == -1)
                continue;

            CTSpriteShiftEntry spriteShift = behaviour.getShift(state, rand, ctFace, quad.getSprite());
            if (spriteShift == null)
                continue;
            if (quad.getSprite() != spriteShift.getOriginal())
                continue;

            BakedQuad newQuad = BakedQuadHelper.clone(quad);
            int[] vertexData = newQuad.getVertices();

            for (int vertex = 0; vertex < 4; vertex++) {
                float u = BakedQuadHelper.getU(vertexData, vertex);
                float v = BakedQuadHelper.getV(vertexData, vertex);
                if (backFace) {
                    if (ctFace.getAxis() == Axis.Y)
                        v = flipV(spriteShift, v);
                    else
                        u = flipU(spriteShift, u);
                }
                BakedQuadHelper.setU(vertexData, vertex, spriteShift.getTargetU(u, index));
                BakedQuadHelper.setV(vertexData, vertex, spriteShift.getTargetV(v, index));
            }

            quads.set(i, newQuad);
        }

        return quads;
    }

    private static float flipU(CTSpriteShiftEntry spriteShift, float u) {
        TextureAtlasSprite original = spriteShift.getOriginal();
        return original.getU(1.0F - SpriteShiftEntry.getUnInterpolatedU(original, u));
    }

    private static float flipV(CTSpriteShiftEntry spriteShift, float v) {
        TextureAtlasSprite original = spriteShift.getOriginal();
        return original.getV(1.0F - SpriteShiftEntry.getUnInterpolatedV(original, v));
    }

    private static class CTData {
        private final int[] indices;

        private CTData() {
            indices = new int[6];
            Arrays.fill(indices, -1);
        }

        private void put(Direction face, int texture) {
            indices[face.get3DDataValue()] = texture;
        }

        private int get(Direction face) {
            return indices[face.get3DDataValue()];
        }
    }
}
