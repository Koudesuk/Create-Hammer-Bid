package com.koudesuk.createhammerbid.ponder;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.registry.ModItems;

import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

public class HammerBidPonderPlugin implements PonderPlugin {

    @Override
    public String getModId() {
        return CreateHammerBid.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(
                        ModItems.AUCTION_DISPLAY_CASE.getId(),
                        ModItems.AUCTION_PACKING_STATION.getId(),
                        ModItems.AUCTIONEER_LEDGER.getId(),
                        ModItems.BIDDER_PADDLE.getId(),
                        ModItems.AUCTION_PACKAGE.getId())
                .addStoryBoard("auction_basics", AuctionPonderScenes::auctionBasics);
        // The station deep-dive reuses the basics schematic (case + station).
        helper.forComponents(ModItems.AUCTION_PACKING_STATION.getId())
                .addStoryBoard("auction_basics", AuctionPonderScenes::packingStation);
        helper.forComponents(ModItems.AUCTION_PACKAGE.getId())
                .addStoryBoard("auction_package", AuctionPonderScenes::auctionPackage);
        helper.forComponents(ModItems.VAULT_ACCOUNT_CARD.getId())
                .addStoryBoard("vault_card", AuctionPonderScenes::vaultCard);

        // Every Drapery Kit width shares the same two scenes.
        ResourceLocation[] draperyKits = {
                ModItems.AUCTION_DRAPERY_4_WIDE.getId(),
                ModItems.AUCTION_DRAPERY_6_WIDE.getId(),
                ModItems.AUCTION_DRAPERY_8_WIDE.getId(),
                ModItems.AUCTION_DRAPERY_10_WIDE.getId(),
                ModItems.AUCTION_DRAPERY_12_WIDE.getId(),
                ModItems.AUCTION_DRAPERY_14_WIDE.getId()
        };
        // Both scenes share the single generated ponder/drapery.nbt schematic; the differing scene
        // ids ("drapery_setup"/"drapery_color") live in each storyboard's scene.title() call.
        helper.forComponents(draperyKits)
                .addStoryBoard("drapery", AuctionPonderScenes::draperySetup);
        helper.forComponents(draperyKits)
                .addStoryBoard("drapery", AuctionPonderScenes::draperyColor);

        // One chapter per job, all on the single generated ponder/containment_chamber.nbt stage:
        // the Core teaches building and powering the room, then loading it, then the process
        // itself; the capsules get the two chapters that are about the capsule rather than the
        // room. The differing scene ids live in each storyboard's scene.title() call.
        ResourceLocation core = ModItems.CONTAINMENT_CHAMBER_CORE.getId();
        helper.forComponents(core)
                .addStoryBoard("containment_chamber", AuctionPonderScenes::containmentChamber);
        helper.forComponents(core)
                .addStoryBoard("containment_chamber", AuctionPonderScenes::containmentSealing);
        helper.forComponents(core)
                .addStoryBoard("containment_chamber", AuctionPonderScenes::containmentCapture);

        ResourceLocation[] capsules = {
                ModItems.ANDESITE_SPECIMEN_CAPSULE.getId(),
                ModItems.BRASS_SPECIMEN_CAPSULE.getId(),
                ModItems.STURDY_SPECIMEN_CAPSULE.getId(),
                ModItems.NETHERITE_SPECIMEN_CAPSULE.getId()
        };
        helper.forComponents(capsules)
                .addStoryBoard("specimen_capsule", AuctionPonderScenes::specimenCapsule);
        helper.forComponents(capsules)
                .addStoryBoard("specimen_capsule", AuctionPonderScenes::specimenLimits);
    }
}
