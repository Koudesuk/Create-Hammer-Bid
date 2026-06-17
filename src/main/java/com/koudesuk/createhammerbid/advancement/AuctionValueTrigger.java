package com.koudesuk.createhammerbid.advancement;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

/**
 * A criterion trigger carrying the final price of an auction. An advancement can require the price to
 * reach an optional {@code min_amount} threshold, which lets the same trigger back both an "any sale"
 * milestone and a "high value" challenge. Used for "sold an item" and "won an auction".
 */
public class AuctionValueTrigger extends SimpleCriterionTrigger<AuctionValueTrigger.TriggerInstance> {

    /** Fires the trigger for the given player with the auction's final price. */
    public void trigger(ServerPlayer player, long amount) {
        this.trigger(player, instance -> instance.matches(amount));
    }

    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    public record TriggerInstance(Optional<ContextAwarePredicate> player, Optional<Long> minAmount)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player),
                Codec.LONG.optionalFieldOf("min_amount").forGetter(TriggerInstance::minAmount)
        ).apply(instance, TriggerInstance::new));

        public boolean matches(long amount) {
            return minAmount.isEmpty() || amount >= minAmount.get();
        }
    }
}
