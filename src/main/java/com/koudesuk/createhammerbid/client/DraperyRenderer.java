package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.block.DraperySide;
import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Lightweight two-panel renderer; Gantry heads define each panel's live inner edge. */
public class DraperyRenderer implements BlockEntityRenderer<DraperyControllerBE> {
    private static final float UV_INSET = 0.001F;
    private static final float HALF_THICKNESS = 1 / 16.0F;

    public DraperyRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(DraperyControllerBE blockEntity) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(DraperyControllerBE controller) {
        BlockPos topLeft = controller.getTopLeft();
        BlockPos bottomRight = topLeft.relative(controller.getRightDirection(), controller.getWidth() - 1)
                .below(controller.getHeight() - 1);
        // The bunch can ride the carriage past the structure, so grow the box to the live head points.
        Vec3 left = controller.getHeadPosition(DraperySide.LEFT, 1);
        Vec3 right = controller.getHeadPosition(DraperySide.RIGHT, 1);
        return new AABB(topLeft).minmax(new AABB(bottomRight))
                .minmax(new AABB(left, left)).minmax(new AABB(right, right))
                .inflate(1);
    }

    @Override
    public void render(DraperyControllerBE controller, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        int width = controller.getWidth();
        BlockPos topLeft = controller.getTopLeft();
        Direction right = controller.getRightDirection();
        Vec3 origin = Vec3.atCenterOf(topLeft);
        Vec3 axis = Vec3.atLowerCornerOf(right.getNormal());

        double leftAlong = controller.getHeadPosition(DraperySide.LEFT, partialTick).subtract(origin).dot(axis);
        double rightAlong = controller.getHeadPosition(DraperySide.RIGHT, partialTick).subtract(origin).dot(axis);
        // Don't pin the gathered edge to the structure. When the rail runs past the curtain's own
        // width the carriage (and the head it carries) keep travelling, and the bunched fabric should
        // ride out with it instead of sticking at the edge. Only the side the head never moves toward
        // stays bounded, so a long rail lets the bunch follow the carriage to its end.
        float leftEnd = Math.min(width, (float) leftAlong + 1);
        float rightStart = Math.max(0, (float) rightAlong);

        float u0 = UV_INSET;
        float v0 = UV_INSET;
        float u1 = 1 - UV_INSET;
        float v1 = 1 - UV_INSET;

        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("create_hammer_bid",
                "textures/block/drapery/drapery_" + sizeGroup(width) + "_"
                        + controller.getColor().getName() + ".png");
        float travel = width / 2.0F;
        float leftProgress = Mth.clamp(((width / 2.0F - 1) - (float) leftAlong) / travel, 0, 1);
        float rightProgress = Mth.clamp(((float) rightAlong - width / 2.0F) / travel, 0, 1);
        float leftFold = 0.75F * leftProgress;
        float rightFold = 0.75F * rightProgress;
        float leftFlatEnd = Math.max(0, leftEnd - leftFold);
        float rightFlatStart = Math.min(width, rightStart + rightFold);

        // The texture is the whole closed curtain: left half belongs to the left panel, right half to
        // the right panel. Each panel's half is parametrized ONCE, continuously, across its full
        // gathered width [flat + fold]. The flat part and the bunched fold split that half-range at a
        // point proportional to where the geometry splits, so the inner edge compresses smoothly with
        // the panel instead of being drawn twice (which duplicated it and collapsed it to ~1 block).
        float uMid = Mth.lerp(0.5F, u0, u1);
        float leftSplitU = leftEnd > 0.01F ? Mth.lerp(leftFlatEnd / leftEnd, u0, uMid) : u0;
        float rightSpan = width - rightStart;
        float rightSplitU = rightSpan > 0.01F
                ? Mth.lerp((rightFlatStart - rightStart) / rightSpan, uMid, u1)
                : u1;

        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        if (leftFlatEnd > 0.01F)
            renderPanel(poseStack, consumer, controller, 0, leftFlatEnd, u0, leftSplitU,
                    v0, v1, packedLight, false);
        if (rightFlatStart < width - 0.01F)
            renderPanel(poseStack, consumer, controller, rightFlatStart, width,
                    rightSplitU, u1, v0, v1, packedLight, false);
        if (leftFold > 0.01F)
            renderPanel(poseStack, consumer, controller, leftEnd - leftFold, leftEnd,
                    leftSplitU, uMid, v0, v1, packedLight, true);
        if (rightFold > 0.01F)
            renderPanel(poseStack, consumer, controller, rightStart, rightStart + rightFold,
                    uMid, rightSplitU, v0, v1, packedLight, true);
    }

    /** Two adjacent kit widths share one texture: 4/6 -> small, 8/10 -> medium, 12/14 -> large. */
    private static String sizeGroup(int width) {
        if (width <= 6)
            return "small";
        if (width <= 10)
            return "medium";
        return "large";
    }

    private static void renderPanel(PoseStack poseStack, VertexConsumer consumer, DraperyControllerBE controller,
            float from, float to, float uFrom, float uTo, float v0, float v1, int packedLight,
            boolean folded) {
        float panelWidth = to - from;
        // A flat panel is one planar quad: the GPU interpolates UV/light linearly across it, so
        // subdividing it adds nothing but vertices. MC rebuilds every BER vertex on the render thread
        // each frame, so the old max(2, width*4) strips on flat panels (up to ~28 on a 14-wide curtain)
        // were pure per-frame CPU cost. Only the wavy fold actually needs the subdivision.
        int strips = folded ? Math.max(2, Mth.ceil(panelWidth * 4)) : 1;
        for (int i = 0; i < strips; i++) {
            float a = i / (float) strips;
            float b = (i + 1) / (float) strips;
            float s0 = Mth.lerp(a, from, to);
            float s1 = Mth.lerp(b, from, to);
            float wave0 = folded
                    ? Mth.sin(a * (float) (Math.PI * 2) * Math.max(1, panelWidth)) * 0.035F
                    : 0;
            float wave1 = folded
                    ? Mth.sin(b * (float) (Math.PI * 2) * Math.max(1, panelWidth)) * 0.035F
                    : 0;
            float ua = Mth.lerp(a, uFrom, uTo);
            float ub = Mth.lerp(b, uFrom, uTo);
            addRibbonSegment(poseStack, consumer, controller, s0, s1, wave0, wave1,
                    ua, ub, v0, v1, packedLight, i == 0, i == strips - 1);
        }
    }

    private static void addRibbonSegment(PoseStack poseStack, VertexConsumer consumer,
            DraperyControllerBE controller,
            float s0, float s1, float wave0, float wave1, float u0, float u1, float v0, float v1,
            int packedLight, boolean first, boolean last) {
        Direction right = controller.getRightDirection();
        Direction facing = controller.getFacing();
        float height = controller.getHeight();
        PoseStack.Pose pose = poseStack.last();

        float front0 = wave0 + HALF_THICKNESS;
        float front1 = wave1 + HALF_THICKNESS;
        float back0 = wave0 - HALF_THICKNESS;
        float back1 = wave1 - HALF_THICKNESS;

        verticalFace(pose, consumer, controller, s0, s1, front0, front1,
                u0, u1, v0, v1, facing, false, packedLight);
        verticalFace(pose, consumer, controller, s0, s1, back0, back1,
                u0, u1, v0, v1, facing.getOpposite(), true, packedLight);

        horizontalFace(pose, consumer, controller, s0, s1, front0, front1, back0, back1,
                height, 1, u0, u1, v0, v1, packedLight);
        horizontalFace(pose, consumer, controller, s0, s1, front0, front1, back0, back1,
                0, -1, u0, u1, v0, v1, packedLight);

        if (first)
            endFace(pose, consumer, controller, s0, front0, back0, height,
                    right.getOpposite(), u0, u1, v0, v1, packedLight);
        if (last)
            endFace(pose, consumer, controller, s1, front1, back1, height,
                    right, u0, u1, v0, v1, packedLight);
    }

    private static void verticalFace(PoseStack.Pose pose, VertexConsumer consumer,
            DraperyControllerBE controller, float s0, float s1, float n0, float n1,
            float u0, float u1, float v0, float v1, Direction normal, boolean reverse,
            int packedLight) {
        float height = controller.getHeight();
        if (reverse) {
            // Back face: reverse only the winding so the normal points outward. The U stays tied to
            // world position (s0->u0, s1->u1), exactly like the front. A thin cloth shows the same
            // texel at the same world spot on both sides; the mirrored look comes from the viewpoint.
            // (Swapping U here instead flipped each strip independently, shredding the texture.)
            vertex(consumer, pose, controller, s1, 0, n1, u1, v1, normal, packedLight);
            vertex(consumer, pose, controller, s0, 0, n0, u0, v1, normal, packedLight);
            vertex(consumer, pose, controller, s0, height, n0, u0, v0, normal, packedLight);
            vertex(consumer, pose, controller, s1, height, n1, u1, v0, normal, packedLight);
            return;
        }
        vertex(consumer, pose, controller, s0, 0, n0, u0, v1, normal, packedLight);
        vertex(consumer, pose, controller, s1, 0, n1, u1, v1, normal, packedLight);
        vertex(consumer, pose, controller, s1, height, n1, u1, v0, normal, packedLight);
        vertex(consumer, pose, controller, s0, height, n0, u0, v0, normal, packedLight);
    }

    private static void horizontalFace(PoseStack.Pose pose, VertexConsumer consumer,
            DraperyControllerBE controller, float s0, float s1,
            float front0, float front1, float back0, float back1,
            float y, float normalY, float u0, float u1, float v0, float v1, int packedLight) {
        if (normalY > 0) {
            vertex(consumer, pose, controller, s0, y, front0, u0, v0, 0, normalY, 0, packedLight);
            vertex(consumer, pose, controller, s1, y, front1, u1, v0, 0, normalY, 0, packedLight);
            vertex(consumer, pose, controller, s1, y, back1, u1, v1, 0, normalY, 0, packedLight);
            vertex(consumer, pose, controller, s0, y, back0, u0, v1, 0, normalY, 0, packedLight);
            return;
        }
        vertex(consumer, pose, controller, s0, y, back0, u0, v0, 0, normalY, 0, packedLight);
        vertex(consumer, pose, controller, s1, y, back1, u1, v0, 0, normalY, 0, packedLight);
        vertex(consumer, pose, controller, s1, y, front1, u1, v1, 0, normalY, 0, packedLight);
        vertex(consumer, pose, controller, s0, y, front0, u0, v1, 0, normalY, 0, packedLight);
    }

    private static void endFace(PoseStack.Pose pose, VertexConsumer consumer,
            DraperyControllerBE controller, float along, float front, float back, float height,
            Direction normal, float u0, float u1, float v0, float v1, int packedLight) {
        boolean reverse = normal == controller.getRightDirection();
        float first = reverse ? front : back;
        float second = reverse ? back : front;
        vertex(consumer, pose, controller, along, 0, first, u0, v1, normal, packedLight);
        vertex(consumer, pose, controller, along, 0, second, u1, v1, normal, packedLight);
        vertex(consumer, pose, controller, along, height, second, u1, v0, normal, packedLight);
        vertex(consumer, pose, controller, along, height, first, u0, v0, normal, packedLight);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, DraperyControllerBE controller,
            float along, float y, float normalOffset, float u, float v,
            Direction normal, int packedLight) {
        vertex(consumer, pose, controller, along, y, normalOffset, u, v,
                normal.getStepX(), normal.getStepY(), normal.getStepZ(), packedLight);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, DraperyControllerBE controller,
            float along, float y, float normalOffset, float u, float v,
            float normalX, float normalY, float normalZ, int packedLight) {
        Direction right = controller.getRightDirection();
        Direction facing = controller.getFacing();
        float x = (right.getStepX() < 0 ? 1 : 0) + right.getStepX() * along;
        float z = (right.getStepZ() < 0 ? 1 : 0) + right.getStepZ() * along;
        if (facing.getAxis() == Direction.Axis.X)
            x += 0.5F + facing.getStepX() * normalOffset;
        else
            z += 0.5F + facing.getStepZ() * normalOffset;
        consumer.addVertex(pose, x, y, z)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(pose, normalX, normalY, normalZ);
    }
}
