package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.menu.AuctionDisplayMenu;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.menu.BidMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CreateHammerBid.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<AuctionDisplayMenu>> AUCTION_DISPLAY =
            MENUS.register("auction_display", () -> IMenuTypeExtension.create(AuctionDisplayMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AuctioneerControlMenu>> AUCTIONEER_CONTROL =
            MENUS.register("auctioneer_control", () -> IMenuTypeExtension.create(AuctioneerControlMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<BidMenu>> BID =
            MENUS.register("bid", () -> IMenuTypeExtension.create(BidMenu::new));

    private ModMenus() {}

    public static void register() {}
}
