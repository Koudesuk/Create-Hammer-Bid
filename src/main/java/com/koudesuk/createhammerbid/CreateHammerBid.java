package com.koudesuk.createhammerbid;

import org.slf4j.Logger;

import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.data.ModDataGenerators;
import com.koudesuk.createhammerbid.compat.DraperyHeadMovementBehaviour;
import com.koudesuk.createhammerbid.registry.ModArmInteractionPointTypes;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.koudesuk.createhammerbid.registry.ModCapabilities;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModDisplaySources;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.koudesuk.createhammerbid.registry.ModMenus;
import com.koudesuk.createhammerbid.registry.ModPackets;
import com.koudesuk.createhammerbid.registry.ModTriggers;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(CreateHammerBid.MODID)
public class CreateHammerBid {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "create_hammer_bid";
    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();
    // Create a Deferred Register to hold Blocks which will all be registered under the "create_hammer_bid" namespace
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    // Create a Deferred Register to hold Items which will all be registered under the "create_hammer_bid" namespace
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    // Create a Deferred Register to hold CreativeModeTabs which will all be registered under the "create_hammer_bid" namespace
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB = CREATIVE_MODE_TABS.register("main_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.create_hammer_bid")) //The language key for the title of your CreativeModeTab
            .withTabsBefore(CreativeModeTabs.BUILDING_BLOCKS)
            .icon(() -> ModItems.AUCTION_DISPLAY_CASE.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(ModItems.AUCTION_DISPLAY_CASE.get());
                output.accept(ModItems.AUCTION_PACKING_STATION.get());
                output.accept(ModItems.BRASS_FRAMED_WOOD.get());
                output.accept(ModItems.BRASS_FRAMED_PLANKS.get());
                output.accept(ModItems.BRASS_FRAMED_TRIM.get());
                output.accept(ModItems.BRASS_FRAMED_PILLAR.get());
                output.accept(ModItems.BRASS_FRAMED_GLASS.get());
                output.accept(ModItems.BRASS_FRAMED_STAIRS.get());
                output.accept(ModItems.BRASS_FRAMED_SLAB.get());
                output.accept(ModItems.DRAPERY_FABRIC.get());
                output.accept(ModItems.AUCTION_DRAPERY_4_WIDE.get());
                output.accept(ModItems.AUCTION_DRAPERY_6_WIDE.get());
                output.accept(ModItems.AUCTION_DRAPERY_8_WIDE.get());
                output.accept(ModItems.AUCTION_DRAPERY_10_WIDE.get());
                output.accept(ModItems.AUCTION_DRAPERY_12_WIDE.get());
                output.accept(ModItems.AUCTION_DRAPERY_14_WIDE.get());
                output.accept(ModItems.AUCTIONEER_LEDGER.get());
                output.accept(ModItems.BIDDER_PADDLE.get());
                output.accept(ModItems.VAULT_ACCOUNT_CARD.get());
                output.accept(ModItems.AUCTION_TICKET.get());
                output.accept(ModItems.AUCTION_PACKAGE.get());
                output.accept(ModItems.CONTAINMENT_CHAMBER_CORE.get());
                output.accept(ModItems.CONTAINMENT_WALL.get());
                output.accept(ModItems.CONTAINMENT_GLASS.get());
                output.accept(ModItems.CONTAINMENT_DOOR.get());
                output.accept(ModItems.CONTAINMENT_VENT.get());
                output.accept(ModItems.CONTAINMENT_LAMP.get());
                output.accept(ModItems.ANDESITE_SPECIMEN_CAPSULE.get());
                output.accept(ModItems.BRASS_SPECIMEN_CAPSULE.get());
                output.accept(ModItems.STURDY_SPECIMEN_CAPSULE.get());
                output.accept(ModItems.NETHERITE_SPECIMEN_CAPSULE.get());
            }).build());

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public CreateHammerBid(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.register();
        ModBlockEntities.register();
        ModItems.register();
        ModMenus.register();
        ModDataComponents.register();
        ModTriggers.register();

        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);

        // Network payloads (auction config, bids, live auction info)
        modEventBus.addListener(ModPackets::register);

        // Block entity capabilities (packing station item handler for funnels etc.)
        modEventBus.addListener(ModCapabilities::register);

        // Register data generation (runData). GatherDataEvent is a mod-bus event, so registering the
        // listener directly avoids the deprecated @EventBusSubscriber(bus = Bus.MOD) annotation.
        modEventBus.addListener(ModDataGenerators::gatherData);

        // Register the Deferred Register to the mod event bus so blocks get registered
        BLOCKS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so block entities get registered
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        // Register the Deferred Register to the mod event bus so menus get registered
        ModMenus.MENUS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so items get registered
        ITEMS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so data components get registered
        ModDataComponents.COMPONENTS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so display sources get registered
        ModDisplaySources.DISPLAY_SOURCES.register(modEventBus);
        // Register the Deferred Register to the mod event bus so advancement triggers get registered
        ModTriggers.TRIGGERS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so mechanical arms can target our machines
        ModArmInteractionPointTypes.ARM_POINT_TYPES.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (CreateHammerBid) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);

        // Gameplay settings live with the world and sync to clients (see Config javadoc).
        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        // Attach our display sources to the display case so Display Links let players pick one.
        // BY_BLOCK_ENTITY is a plain registry map - mutate it on the main thread only.
        event.enqueueWork(() -> {
            DisplaySource.BY_BLOCK_ENTITY.add(
                    ModBlockEntities.AUCTION_DISPLAY_CASE.get(), ModDisplaySources.AUCTION_STATUS.get());
            DisplaySource.BY_BLOCK_ENTITY.add(
                    ModBlockEntities.AUCTION_DISPLAY_CASE.get(), ModDisplaySources.MARKET_PRICE.get());
            DisplaySource.BY_BLOCK_ENTITY.add(
                    ModBlockEntities.AUCTION_DISPLAY_CASE.get(), ModDisplaySources.MARKET_BOARD.get());
            MovementBehaviour.REGISTRY.register(ModBlocks.DRAPERY_HEAD.get(), new DraperyHeadMovementBehaviour());

            // Base stress impact of the chamber core; the BE adds a volume-scaled surcharge on
            // top via its calculateStressApplied override.
            com.simibubi.create.api.stress.BlockStressValues.IMPACTS.register(
                    ModBlocks.CONTAINMENT_CHAMBER_CORE.get(), () -> Config.CONTAINMENT_STRESS_BASE.get());
        });
    }

    /** Drives auction expiry; the manager throttles itself to one pass per second. */
    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        AuctionManager.get(event.getServer()).serverTick(event.getServer());
    }

    /** Delivers queued refunds, payouts and tickets the moment their owner comes online. */
    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            AuctionManager.get(player.server).deliverPending(player);
    }
}
