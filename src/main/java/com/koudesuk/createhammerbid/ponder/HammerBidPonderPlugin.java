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
    }
}
