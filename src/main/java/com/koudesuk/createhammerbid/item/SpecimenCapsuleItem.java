package com.koudesuk.createhammerbid.item;

import java.util.List;

import com.koudesuk.createhammerbid.containment.CapsuleTier;
import com.koudesuk.createhammerbid.containment.ContainmentRules;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.item.data.SpecimenDetails;
import com.koudesuk.createhammerbid.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A Specimen Capsule of one material tier. Empty capsules start a capture in a Containment
 * Chamber; filled ones (carrying {@link SpecimenData}) start a release. Capturing is only
 * possible through the chamber — the capsule itself has no click-to-catch shortcut.
 */
public class SpecimenCapsuleItem extends Item {

    public final CapsuleTier tier;

    public SpecimenCapsuleItem(CapsuleTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public static boolean isFilled(ItemStack stack) {
        return stack.has(ModDataComponents.SPECIMEN_DATA.get());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isFilled(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);

        SpecimenData data = stack.get(ModDataComponents.SPECIMEN_DATA.get());
        if (data == null) {
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.capsule.empty")
                    .withStyle(ChatFormatting.GRAY));
            // The chamber refuses to start with a crowd inside, so say so on the thing the
            // player is holding when they go to set the capture up.
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.capsule.single_occupant")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }

        tooltip.add(Component.translatable("tooltip.create_hammer_bid.capsule.contains",
                data.displayName().copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GRAY));
        data.type().ifPresent(type -> tooltip.add(Component
                .translatable("tooltip.create_hammer_bid.capsule.difficulty", ContainmentRules.requiredRpm(type))
                .withStyle(ChatFormatting.DARK_GRAY)));
        SpecimenDetails.appendTo(tooltip, data);
        if (data.compressed())
            tooltip.add(RainbowText.of(Component.translatable("tooltip.create_hammer_bid.capsule.compressed")));
    }

    /** True for capsules holding an over-compressed specimen - the rainbow-marked collector piece. */
    public static boolean isOvercompressed(ItemStack stack) {
        SpecimenData data = stack.get(ModDataComponents.SPECIMEN_DATA.get());
        return data != null && data.compressed();
    }
}
