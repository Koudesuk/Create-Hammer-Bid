package com.koudesuk.createhammerbid.auction.payment;

import java.util.ArrayList;
import java.util.List;

import com.koudesuk.createhammerbid.auction.PriceSpec;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Payment taken straight from the bidding player's main inventory (36 slots). */
public class PlayerInventoryPaymentSource implements PaymentSource {
    private final ServerPlayer player;

    public PlayerInventoryPaymentSource(ServerPlayer player) {
        this.player = player;
    }

    @Override
    public Status status() {
        return Status.ONLINE;
    }

    @Override
    public long countAvailable(PriceSpec spec) {
        long total = 0;
        for (ItemStack stack : player.getInventory().items)
            if (spec.matches(stack))
                total += stack.getCount();
        return total;
    }

    @Override
    public List<ItemStack> extract(PriceSpec spec) {
        // Single-threaded server: nothing can change the inventory between this check and the
        // split loop below, so check-then-take is safe.
        if (countAvailable(spec) < spec.count())
            return List.of();

        // Hand over the very items that were taken; rebuilding them from the template would let a
        // mismatch create or destroy components.
        List<ItemStack> extracted = new ArrayList<>();
        Inventory inventory = player.getInventory();
        long remaining = spec.count();
        for (int slot = 0; slot < inventory.items.size() && remaining > 0; slot++) {
            ItemStack stack = inventory.items.get(slot);
            if (!spec.matches(stack))
                continue;
            int take = (int) Math.min(remaining, stack.getCount());
            extracted.add(stack.split(take));
            remaining -= take;
        }
        inventory.setChanged();
        return extracted;
    }

    @Override
    public List<ItemStack> insert(List<ItemStack> stacks) {
        // placeItemBackInInventory drops any overflow at the player, so nothing is ever lost.
        for (ItemStack stack : stacks)
            player.getInventory().placeItemBackInInventory(stack);
        return List.of();
    }
}
