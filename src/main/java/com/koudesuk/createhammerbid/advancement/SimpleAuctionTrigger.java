package com.koudesuk.createhammerbid.advancement;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

/**
 * A criterion trigger with no extra conditions: it fires for any listening advancement the moment
 * {@link #trigger(ServerPlayer)} is called for that player. Used for plain auction milestones such as
 * "started an auction", "placed a bid" and "got outbid".
 */
public class SimpleAuctionTrigger extends SimpleCriterionTrigger<SimpleAuctionTrigger.TriggerInstance> {

    /** Fires the trigger for the given player. Safe to call only with a real {@link ServerPlayer}. */
    public void trigger(ServerPlayer player) {
        this.trigger(player, instance -> true);
    }

    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    public record TriggerInstance(Optional<ContextAwarePredicate> player)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player)
        ).apply(instance, TriggerInstance::new));
    }
}
