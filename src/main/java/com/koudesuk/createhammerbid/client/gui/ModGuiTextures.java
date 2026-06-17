package com.koudesuk.createhammerbid.client.gui;

import com.koudesuk.createhammerbid.CreateHammerBid;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * This mod's own GUI panel textures (hand-drawn, 256x256 sheets). Each entry crops the panel's
 * actual content so screens can blit it at their window origin; all slot/widget coordinates in the
 * screens are relative to that origin.
 */
public enum ModGuiTextures {
    AUCTION_DISPLAY("auction_display_case", 12, 18, 232, 126),
    AUCTIONEER_LEDGER("auctioneer_ledger", 12, 13, 232, 135),
    BIDDER_PADDLE("bidder_paddle", 9, 15, 238, 130);

    public final ResourceLocation location;
    public final int u, v, width, height;

    ModGuiTextures(String name, int u, int v, int width, int height) {
        this.location = ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID,
                "textures/gui/" + name + ".png");
        this.u = u;
        this.v = v;
        this.width = width;
        this.height = height;
    }

    public void render(GuiGraphics graphics, int x, int y) {
        graphics.blit(location, x, y, u, v, width, height);
    }
}
