package com.koudesuk.createhammerbid.block;

import com.koudesuk.createhammerbid.blockentity.DraperyHeadBE;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

public class DraperyHeadBlock extends AbstractDraperyBlock implements EntityBlock {
    public static final EnumProperty<DraperySide> SIDE = EnumProperty.create("side", DraperySide.class);

    public DraperyHeadBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SIDE, DraperySide.LEFT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIDE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DraperyHeadBE(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return type == ModBlockEntities.DRAPERY_HEAD.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<DraperyHeadBE>) DraperyHeadBE::tick
                : null;
    }
}
