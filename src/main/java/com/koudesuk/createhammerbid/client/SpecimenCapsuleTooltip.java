package com.koudesuk.createhammerbid.client;

import java.util.List;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.item.RainbowText;
import com.koudesuk.createhammerbid.item.SpecimenCapsuleItem;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Marks over-compressed Specimen Capsules on hover: the name line and the tooltip border cycle
 * through the same animated rainbow the capsule's own lines use. Purely cosmetic and purely
 * client-side - the stack itself is never touched, so nothing downstream sees coloured names.
 */
@EventBusSubscriber(modid = CreateHammerBid.MODID, value = Dist.CLIENT)
public final class SpecimenCapsuleTooltip {

    private SpecimenCapsuleTooltip() {}

    @SubscribeEvent
    static void onItemTooltip(ItemTooltipEvent event) {
        if (!isMarked(event.getItemStack()))
            return;
        List<Component> tooltip = event.getToolTip();
        if (tooltip.isEmpty())
            return;
        tooltip.set(0, RainbowText.of(tooltip.get(0)));
    }

    @SubscribeEvent
    static void onTooltipColor(RenderTooltipEvent.Color event) {
        if (!isMarked(event.getItemStack()))
            return;
        event.setBorderStart(RainbowText.argb(0f));
        event.setBorderEnd(RainbowText.argb(0.5f));
    }

    private static boolean isMarked(ItemStack stack) {
        return stack.getItem() instanceof SpecimenCapsuleItem && SpecimenCapsuleItem.isOvercompressed(stack);
    }
}
