package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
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

        // Filled Specimen Capsules show their living occupant instead of the item model.
        // Any failure falls straight through to the unchanged item rendering below.
        SpecimenData specimen = stack.get(ModDataComponents.SPECIMEN_DATA.get());
        if (specimen != null
                && renderSpecimen(blockEntity, specimen, partialTick, poseStack, bufferSource, packedLight)) {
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

    /**
     * Draws the capsule's stored entity with the same float/spin presentation as items.
     * Compressed specimens animate in slow motion. Returns false so the caller can fall back
     * to the item model whenever the dummy cannot be created or its renderer throws.
     */
    private boolean renderSpecimen(AuctionDisplayBE blockEntity, SpecimenData specimen, float partialTick,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        Level level = blockEntity.getLevel();
        if (level == null)
            return false;

        Entity dummy = SpecimenDummyCache.get(specimen, level);
        if (dummy == null)
            return false;

        poseStack.pushPose();
        try {
            int size = blockEntity.getWidth();
            float xzOffset = size / 2.0f;

            // The generated case models have a 2px-per-size base slab and a paper-thin lid,
            // so the usable interior runs from floorY up to the top of the multiblock.
            float floorY = 0.125f * size;
            float innerHeight = size - floorY;

            // Size the specimen by its render (culling) box where it is bigger than the
            // collision box - dragons' wings and similar overhangs would clip the glass
            // otherwise. Fit to ~55% of the width so legs and tails keep their margin.
            AABB visual = dummy.getBoundingBoxForCulling();
            float visWidth = (float) Math.max(Math.max(visual.getXsize(), visual.getZsize()),
                    Math.max(dummy.getBbWidth(), 0.1f));
            float visHeight = (float) Math.max(visual.getYsize(), Math.max(dummy.getBbHeight(), 0.1f));
            float belowFeet = (float) Math.max(0, dummy.getY() - visual.minY);

            float bobRange = 0.1f * size;
            float scale = Math.min(Math.min(size * 0.55f / visWidth,
                    (innerHeight - bobRange) * 0.8f / visHeight), 3.5f);

            // Same float + spin as items, but Compressed Specimens run at 35% speed. The bob
            // only swings upward from the resting height, so feet can never dip into the base.
            float ticks = (float) level.getGameTime() + partialTick;
            float animTicks = specimen.compressed() ? ticks * 0.35f : ticks;
            float bob = (Mth.sin(animTicks * 0.1f) + 1f) * 0.5f * bobRange;
            float gap = Math.max((innerHeight - bobRange - visHeight * scale) / 2f, 0.02f * size);

            // The entity's origin is at its feet; place them directly above the case floor.
            poseStack.translate(xzOffset, floorY + gap + belowFeet * scale + bob, xzOffset);
            poseStack.mulPose(Axis.YP.rotationDegrees(animTicks * 2.0f));
            poseStack.scale(scale, scale, scale);

            EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            try {
                dispatcher.render(dummy, 0, 0, 0, 0f, partialTick, poseStack, bufferSource, packedLight);
            } finally {
                dispatcher.setRenderShadow(true);
            }
            return true;
        } catch (Exception e) {
            // Modded entity renderers may assume live level state; show the capsule item instead.
            return false;
        } finally {
            poseStack.popPose();
        }
    }
}
