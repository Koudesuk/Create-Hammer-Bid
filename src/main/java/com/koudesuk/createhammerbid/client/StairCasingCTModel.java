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
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelData.Builder;
import net.neoforged.neoforge.client.model.data.ModelProperty;

public class StairCasingCTModel extends BakedModelWrapperWithData {
    private static final ModelProperty<CTData> CT_PROPERTY = new ModelProperty<>();

    private final ConnectedTextureBehaviour behaviour;
    private final CTSpriteShiftEntry riserShift;

    public StairCasingCTModel(BakedModel originalModel, ConnectedTextureBehaviour behaviour,
            CTSpriteShiftEntry riserShift) {
        super(originalModel);
        this.behaviour = behaviour;
        this.riserShift = riserShift;
    }

    @Override
    protected Builder gatherModelData(Builder builder, BlockAndTintGetter world, BlockPos pos, BlockState state,
            ModelData blockEntityData) {
        return builder.with(CT_PROPERTY, createCTData(world, pos, state));
    }

    private CTData createCTData(BlockAndTintGetter world, BlockPos pos, BlockState state) {
        CTData data = new CTData();

        // A stair "front" is made of two coplanar quads facing the same direction: the
        // exposed riser (no cullface) and the lower band below it (cullface). The "back"
        // is the full wall on the opposite side. Both the front and the back should
        // receive the connected texture, while the lateral side faces must not.
        // The exposed riser quads are exactly the no-cull quads (the null side bucket),
        // so any horizontal direction appearing there marks a connectable direction,
        // together with its opposite (the back wall behind the steps).
        RandomSource rand = RandomSource.create();
        for (BakedQuad quad : super.getQuads(state, null, rand, ModelData.EMPTY, null)) {
            Direction dir = quad.getDirection();
            if (dir.getAxis().isHorizontal()) {
                data.markConnected(dir);
                data.markConnected(dir.getOpposite());
            }
        }

        MutableBlockPos mutablePos = new MutableBlockPos();
        for (Direction face : Iterate.directions) {
            BlockState actualState = world.getBlockState(pos);
            if (!behaviour.buildContextForOccludedDirections()
                    && !Block.shouldRenderFace(state, world, pos, face, mutablePos.setWithOffset(pos, face))
                    && !(actualState.getBlock() instanceof CopycatBlock copycatBlock
                            && !copycatBlock.canFaceBeOccluded(actualState, face)))
                continue;

            CTType dataType = face.getAxis().isHorizontal()
                    ? riserShift.getType()
                    : behaviour.getDataType(world, pos, state, face);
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
            Direction face = quad.getDirection();
            CTSpriteShiftEntry spriteShift = shiftForQuad(state, rand, quad, data);
            if (spriteShift == null)
                continue;
            if (quad.getSprite() != spriteShift.getOriginal())
                continue;

            int index = data.get(face);
            if (index == -1)
                continue;

            quads.set(i, shiftQuad(quad, spriteShift, index));
        }

        return quads;
    }

    private CTSpriteShiftEntry shiftForQuad(BlockState state, RandomSource rand, BakedQuad quad, CTData data) {
        Direction face = quad.getDirection();
        if (face.getAxis().isVertical())
            return behaviour.getShift(state, rand, face, quad.getSprite());
        // Front (riser + lower band) and back (the opposite wall) connect; sides do not.
        if (data.isConnected(face))
            return riserShift;
        return null;
    }

    private static BakedQuad shiftQuad(BakedQuad quad, CTSpriteShiftEntry spriteShift, int index) {
        BakedQuad newQuad = BakedQuadHelper.clone(quad);
        int[] vertexData = newQuad.getVertices();

        for (int vertex = 0; vertex < 4; vertex++) {
            float u = BakedQuadHelper.getU(vertexData, vertex);
            float v = BakedQuadHelper.getV(vertexData, vertex);
            BakedQuadHelper.setU(vertexData, vertex, spriteShift.getTargetU(u, index));
            BakedQuadHelper.setV(vertexData, vertex, spriteShift.getTargetV(v, index));
        }

        return newQuad;
    }

    private static class CTData {
        private final int[] indices;
        private final boolean[] connected;

        private CTData() {
            indices = new int[6];
            connected = new boolean[6];
            Arrays.fill(indices, -1);
        }

        private void put(Direction face, int texture) {
            indices[face.get3DDataValue()] = texture;
        }

        private int get(Direction face) {
            return indices[face.get3DDataValue()];
        }

        private void markConnected(Direction face) {
            connected[face.get3DDataValue()] = true;
        }

        private boolean isConnected(Direction face) {
            return connected[face.get3DDataValue()];
        }
    }
}
