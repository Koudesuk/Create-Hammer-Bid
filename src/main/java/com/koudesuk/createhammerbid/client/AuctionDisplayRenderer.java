package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ModelEvent;

public class AuctionDisplayRenderer implements BlockEntityRenderer<AuctionDisplayBE> {

    public AuctionDisplayRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
    }

    @Override
    public void render(AuctionDisplayBE blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        
        // 1. Only Controller displays the item
        if (!blockEntity.isController()) {
            return;
        }

        ItemStack stack = blockEntity.getDisplayedItem();
        if (stack.isEmpty()) {
            return;
        }

        poseStack.pushPose();

        // 2. Translate to the center of the multiblock display case, slightly lower
        int size = blockEntity.getWidth();
        float xzOffset = size / 2.0f;
        float yOffset = size * 0.38f;
        poseStack.translate(xzOffset, yOffset, xzOffset);

        // 3. Floating (bobbing) effect using game time
        Level level = blockEntity.getLevel();
        float ticks = level != null ? (float) level.getGameTime() + partialTick : 0.0f;
        float bobbing = Mth.sin(ticks * 0.1f) * 0.12f;
        poseStack.translate(0, bobbing, 0);

        // 4. Spinning effect
        float angle = ticks * 2.0f; // 2 degrees per tick
        poseStack.mulPose(Axis.YP.rotationDegrees(angle));

        // 5. Scaling based on multiblock size and 3D/2D item type (scaled larger for better visibility)
        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        BakedModel bakedModel = itemRenderer.getModel(stack, null, null, 0);
        boolean blockItem = bakedModel.isGui3d();

        if (blockItem) {
            poseStack.scale(1.05f * size, 1.05f * size, 1.05f * size);
        } else {
            poseStack.scale(0.85f * size, 0.85f * size, 0.85f * size);
        }

        // 6. Render the item with GROUND display context
        itemRenderer.render(stack, ItemDisplayContext.GROUND, false, poseStack, bufferSource, packedLight, packedOverlay, bakedModel);

        poseStack.popPose();
    }
}
