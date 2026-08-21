package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * Client-side model predicates. {@code create_hammer_bid:specimen} drives the three Specimen
 * Capsule looks from one datum: 0 empty, 1 filled, 2 over-compressed. The item model generated
 * by runData overrides on exactly these values, so art and predicate can never drift apart.
 * <p>
 * Deliberately a plain {@link ItemPropertyFunction} and not a clamped one - the clamped variant
 * caps every reading at 1 and the over-compressed capsule would never reach its own model.
 */
public final class ModItemProperties {

    public static final ResourceLocation SPECIMEN =
            ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "specimen");

    private ModItemProperties() {}

    public static void register() {
        ItemPropertyFunction specimen = (stack, level, entity, seed) -> {
            SpecimenData data = stack.get(ModDataComponents.SPECIMEN_DATA.get());
            if (data == null)
                return 0f;
            return data.compressed() ? 2f : 1f;
        };

        for (Item capsule : new Item[] {
                ModItems.ANDESITE_SPECIMEN_CAPSULE.get(),
                ModItems.BRASS_SPECIMEN_CAPSULE.get(),
                ModItems.STURDY_SPECIMEN_CAPSULE.get(),
                ModItems.NETHERITE_SPECIMEN_CAPSULE.get() })
            ItemProperties.register(capsule, SPECIMEN, specimen);
    }
}
