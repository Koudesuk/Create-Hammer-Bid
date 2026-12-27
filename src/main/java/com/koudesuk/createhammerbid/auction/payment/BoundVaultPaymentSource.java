package com.koudesuk.createhammerbid.auction.payment;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.auction.PriceSpec;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;

import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Payment backed by a Create Item Vault, addressed by its controller position. Extraction follows
 * the count -&gt; simulate -&gt; execute plan of design doc 6.6 so a bid never deducts "halfway".
 */
public class BoundVaultPaymentSource implements PaymentSource {
    private final MinecraftServer server;
    private final GlobalPos vaultPos;

    public BoundVaultPaymentSource(MinecraftServer server, GlobalPos vaultPos) {
        this.server = server;
        this.vaultPos = vaultPos;
    }

    @Override
    public Optional<GlobalPos> vaultPos() {
        return Optional.of(vaultPos);
    }

    @Override
    public Status status() {
        ServerLevel level = server.getLevel(vaultPos.dimension());
        if (level == null || !level.isLoaded(vaultPos.pos()))
            return Status.OFFLINE;
        if (!(level.getBlockEntity(vaultPos.pos()) instanceof ItemVaultBlockEntity))
            return Status.BROKEN;
        return handler() != null ? Status.ONLINE : Status.BROKEN;
    }

    @Nullable
    private IItemHandler handler() {
        ServerLevel level = server.getLevel(vaultPos.dimension());
        if (level == null || !level.isLoaded(vaultPos.pos()))
            return null;
        if (!(level.getBlockEntity(vaultPos.pos()) instanceof ItemVaultBlockEntity))
            return null;
        return level.getCapability(Capabilities.ItemHandler.BLOCK, vaultPos.pos(), null);
    }

    @Override
    public long countAvailable(PriceSpec spec) {
        IItemHandler handler = handler();
        if (handler == null)
            return 0;
        // Vault capacity times 64 can exceed int range, so always count in long.
        long total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++)
            if (spec.matches(handler.getStackInSlot(slot)))
                total += handler.getStackInSlot(slot).getCount();
        return total;
    }

    @Override
    public List<ItemStack> extract(PriceSpec spec) {
        IItemHandler handler = handler();
        if (handler == null)
            return List.of();

        // 1. Count
        if (countAvailable(spec) < spec.count())
            return List.of();

        // 2. Simulate + plan
        record Step(int slot, int amount) {}
        List<Step> plan = new ArrayList<>();
        long remaining = spec.count();
        for (int slot = 0; slot < handler.getSlots() && remaining > 0; slot++) {
            if (!spec.matches(handler.getStackInSlot(slot)))
                continue;
            int want = (int) Math.min(remaining, handler.getStackInSlot(slot).getCount());
            ItemStack simulated = handler.extractItem(slot, want, true);
            if (simulated.isEmpty() || !spec.matches(simulated))
                continue;
            plan.add(new Step(slot, simulated.getCount()));
            remaining -= simulated.getCount();
        }
        if (remaining > 0)
            return List.of();

        // 3. Execute; on any mismatch roll back what was already taken
        List<ItemStack> extracted = new ArrayList<>();
        for (Step step : plan) {
            ItemStack taken = handler.extractItem(step.slot(), step.amount(), false);
            if (taken.getCount() != step.amount() || !spec.matches(taken)) {
                if (!taken.isEmpty())
                    extracted.add(taken);
                insert(extracted);
                return List.of();
            }
            extracted.add(taken);
        }
        return extracted;
    }

    @Override
    public List<ItemStack> insert(List<ItemStack> stacks) {
        IItemHandler handler = handler();
        if (handler == null)
            return stacks;
        List<ItemStack> leftovers = new ArrayList<>();
        for (ItemStack stack : stacks) {
            ItemStack leftover = ItemHandlerHelper.insertItemStacked(handler, stack, false);
            if (!leftover.isEmpty())
                leftovers.add(leftover);
        }
        return leftovers;
    }
}
