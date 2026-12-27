package com.koudesuk.createhammerbid.auction.payment;

import java.util.List;
import java.util.Optional;

import com.koudesuk.createhammerbid.auction.PriceSpec;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

/**
 * Abstraction over "a place payment items can be taken from and returned to". The server is the
 * only party that ever constructs or queries these (design doc 6.2).
 */
public interface PaymentSource {

    enum Status {
        ONLINE,
        /** Backing storage exists but its chunk is not loaded; never force-load (design doc 6.4). */
        OFFLINE,
        /** Backing storage no longer exists (e.g. the bound vault was destroyed). */
        BROKEN
    }

    Status status();

    /** Total items matching {@code spec.template()} currently available. */
    long countAvailable(PriceSpec spec);

    /**
     * Removes exactly {@code spec.count()} matching items, all-or-nothing.
     *
     * @return the extracted stacks (each &le; max stack size), or an empty list if extraction failed
     */
    List<ItemStack> extract(PriceSpec spec);

    /** The vault a refund has to go back to, if this source is one. */
    default Optional<GlobalPos> vaultPos() {
        return Optional.empty();
    }

    /** Tries to put {@code stacks} back into this source. Returns whatever did not fit. */
    List<ItemStack> insert(List<ItemStack> stacks);
}
