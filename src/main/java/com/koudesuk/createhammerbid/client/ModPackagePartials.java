package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.item.AuctionPackageItem;
import com.simibubi.create.AllPartialModels;

import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.minecraft.resources.ResourceLocation;

/**
 * Create renders packages on belts, frogports and chain conveyors through
 * {@link AllPartialModels#PACKAGES} / {@link AllPartialModels#PACKAGE_RIGGING}, keyed by item
 * registry id and populated only for Create's own styles. Without these entries our package
 * would crash those renderers. Must run before the first resource reload (client mod ctor).
 */
public final class ModPackagePartials {
    private ModPackagePartials() {}

    public static void register() {
        ResourceLocation key = ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "auction_package");
        AllPartialModels.PACKAGES.put(key, PartialModel.of(
                ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "item/auction_package")));
        // Same 12x10 footprint as Create's boxes, so Create's rigging model fits.
        AllPartialModels.PACKAGE_RIGGING.put(key, PartialModel.of(AuctionPackageItem.STYLE.getRiggingModel()));
        // Deliberately not added to PACKAGES_TO_HIDE_AS - cardboard armour should never
        // disguise players as an auction box.
    }
}
