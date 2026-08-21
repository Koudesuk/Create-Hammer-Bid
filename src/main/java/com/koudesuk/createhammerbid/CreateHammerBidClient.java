package com.koudesuk.createhammerbid;

import com.koudesuk.createhammerbid.client.AuctionDisplayRenderer;
import com.koudesuk.createhammerbid.client.ContainmentChamberCoreRenderer;
import com.koudesuk.createhammerbid.client.DraperyRenderer;
import com.koudesuk.createhammerbid.client.ModConnectedTextures;
import com.koudesuk.createhammerbid.client.ModPackagePartials;
import com.koudesuk.createhammerbid.client.ModSpriteShifts;
import com.koudesuk.createhammerbid.client.SpecimenDummyCache;
import com.koudesuk.createhammerbid.client.gui.AuctionDisplayScreen;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModMenus;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = CreateHammerBid.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = CreateHammerBid.MODID, value = Dist.CLIENT)
public class CreateHammerBidClient {
    public CreateHammerBidClient(ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs.
        // The config screen is accessed by going to the Mods screen > clicking on your mod > clicking on config.
        // Do not forget to add translations for your config options to the en_us.json file.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // Flywheel PartialModels must be created before the first resource reload.
        ModPackagePartials.register();
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(CreateHammerBidClient::registerConnectedTextures);

        // Ponder scene registration (same hook Create itself uses).
        event.enqueueWork(() -> net.createmod.ponder.foundation.PonderIndex
                .addPlugin(new com.koudesuk.createhammerbid.ponder.HammerBidPonderPlugin()));

        // Create-style "Hold Shift" expandable item tooltips.
        event.enqueueWork(com.koudesuk.createhammerbid.client.ModItemDescriptions::register);

        // Specimen Capsule model predicate (empty / filled / over-compressed).
        event.enqueueWork(com.koudesuk.createhammerbid.client.ModItemProperties::register);

        // Flywheel visual for the chamber core's rotating shaft stub. The vanilla BER stays
        // as fallback (KineticBlockEntityRenderer skips itself when Flywheel is active).
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                .builder(ModBlockEntities.CONTAINMENT_CHAMBER_CORE.get())
                .factory(com.simibubi.create.content.kinetics.base.OrientedRotatingVisual
                        .backHorizontal(com.simibubi.create.AllPartialModels.SHAFT_HALF))
                .neverSkipVanillaRender()
                .apply());
    }

    private static void registerConnectedTextures() {
        ModConnectedTextures.registerCasing(ModBlocks.BRASS_FRAMED_WOOD.get(), ModSpriteShifts.BRASS_FRAMED_WOOD);
        ModConnectedTextures.registerCasing(ModBlocks.BRASS_FRAMED_PLANKS.get(), ModSpriteShifts.BRASS_FRAMED_PLANKS);
        ModConnectedTextures.registerColumnCasing(ModBlocks.BRASS_FRAMED_TRIM.get(),
                ModSpriteShifts.BRASS_FRAMED_TRIM, ModSpriteShifts.BRASS_FRAMED_TRIM_TOP);
        ModConnectedTextures.registerColumnCasing(ModBlocks.BRASS_FRAMED_PILLAR.get(),
                ModSpriteShifts.BRASS_FRAMED_PILLAR, ModSpriteShifts.BRASS_FRAMED_PILLAR_TOP);
        ModConnectedTextures.registerGlassCasing(ModBlocks.BRASS_FRAMED_GLASS.get(), ModSpriteShifts.BRASS_FRAMED_GLASS);
        ModConnectedTextures.registerStairCasing(ModBlocks.BRASS_FRAMED_STAIRS.get(), ModSpriteShifts.BRASS_FRAMED_STAIRS);
        ModConnectedTextures.registerSlabCasing(ModBlocks.BRASS_FRAMED_SLAB.get(), ModSpriteShifts.BRASS_FRAMED_SLAB);
    }

    @SubscribeEvent
    static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        AuctionDisplayRenderer.registerAdditionalModels(event);
    }

    @SubscribeEvent
    static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.AUCTION_DISPLAY_CASE.get(), AuctionDisplayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DRAPERY_CONTROLLER.get(), DraperyRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CONTAINMENT_CHAMBER_CORE.get(),
                ContainmentChamberCoreRenderer::new);
        // Create's own renderer animates the sliding panel; nothing custom needed.
        event.registerBlockEntityRenderer(ModBlockEntities.CONTAINMENT_DOOR.get(),
                com.simibubi.create.content.decoration.slidingDoor.SlidingDoorRenderer::new);
    }

    /** Specimen display dummies must not outlive the ClientLevel they were created for. */
    @SubscribeEvent
    static void onClientLoggingOut(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        SpecimenDummyCache.clear();
    }

    @SubscribeEvent
    static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(ModMenus.AUCTION_DISPLAY.get(), AuctionDisplayScreen::new);
        event.register(ModMenus.AUCTIONEER_CONTROL.get(),
                com.koudesuk.createhammerbid.client.gui.AuctioneerControlScreen::new);
        event.register(ModMenus.BID.get(), com.koudesuk.createhammerbid.client.gui.BidScreen::new);
    }
}
