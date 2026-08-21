package com.koudesuk.createhammerbid.item.data;

import java.util.Optional;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * A living entity preserved inside a Specimen Capsule: its type, full NBT snapshot and
 * presentation hints. All NBT hygiene lives in {@link #of} — nowhere else — so a released
 * specimen always spawns with a fresh UUID and no stale position/leash/passenger links.
 */
public record SpecimenData(ResourceLocation entityTypeId, CompoundTag entityData,
        Optional<Component> customName, boolean compressed, Optional<String> ownerName) {

    public static final Codec<SpecimenData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("entity_type").forGetter(SpecimenData::entityTypeId),
            CompoundTag.CODEC.fieldOf("entity_data").forGetter(SpecimenData::entityData),
            ComponentSerialization.CODEC.optionalFieldOf("custom_name").forGetter(SpecimenData::customName),
            Codec.BOOL.optionalFieldOf("compressed", false).forGetter(SpecimenData::compressed),
            // Optional so capsules filled before owners were recorded still load.
            Codec.STRING.optionalFieldOf("owner_name").forGetter(SpecimenData::ownerName)
    ).apply(instance, SpecimenData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpecimenData> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, SpecimenData::entityTypeId,
            ByteBufCodecs.TRUSTED_COMPOUND_TAG, SpecimenData::entityData,
            ByteBufCodecs.optional(ComponentSerialization.TRUSTED_STREAM_CODEC), SpecimenData::customName,
            ByteBufCodecs.BOOL, SpecimenData::compressed,
            ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8), SpecimenData::ownerName,
            SpecimenData::new);

    /** Keys that must never survive capture: identity, location and cross-entity links. */
    private static final String[] STRIPPED_KEYS = {
            "UUID", "Pos", "Motion", "Rotation", "FallDistance", "PortalCooldown",
            "Leash", "leash", "Passengers"
    };

    /** Snapshot a living entity into capsule data. The entity itself is untouched. */
    public static SpecimenData of(LivingEntity entity, boolean compressed) {
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        for (String key : STRIPPED_KEYS)
            tag.remove(key);
        return new SpecimenData(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()), tag,
                Optional.ofNullable(entity.getCustomName()), compressed, ownerNameOf(entity, tag));
    }

    /**
     * A tamed creature only remembers its owner's UUID, and the capsule will be read on clients
     * that have never seen that player - in a museum case years later, quite possibly. Resolving
     * the name here, on the server that still holds the profile cache, makes the owner part of the
     * snapshot rather than a lookup that goes blank the moment they log off.
     * <p>
     * Read from the saved NBT rather than any owner interface, so a modded pet that stores its
     * owner the vanilla way is credited too.
     */
    private static Optional<String> ownerNameOf(LivingEntity entity, CompoundTag tag) {
        if (!tag.hasUUID("Owner"))
            return Optional.empty();
        MinecraftServer server = entity.level().getServer();
        if (server == null)
            return Optional.empty();
        UUID owner = tag.getUUID("Owner");
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online != null)
            return Optional.of(online.getGameProfile().getName());
        GameProfileCache cache = server.getProfileCache();
        return cache == null ? Optional.empty() : cache.get(owner).map(GameProfile::getName);
    }

    /** Empty when the entity type no longer exists (mod removed since capture). */
    public Optional<EntityType<?>> type() {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(entityTypeId);
    }

    public Component displayName() {
        return customName.orElseGet(() -> type()
                .map(EntityType::getDescription)
                .orElseGet(() -> Component.literal(entityTypeId.toString())));
    }

    /** Stable key for the client-side dummy-entity cache. */
    public int cacheKey() {
        return 31 * (31 * entityTypeId.hashCode() + entityData.hashCode()) + (compressed ? 1 : 0);
    }
}
