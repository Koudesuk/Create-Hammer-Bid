package com.koudesuk.createhammerbid.item.data;

import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

/**
 * Reads the interesting parts of a captured creature's NBT snapshot back out for the capsule
 * tooltip - health left, a horse's rolled speed and jump, a villager's trade, and so on.
 * <p>
 * Everything here keys off NBT that {@link SpecimenData#of} already preserved, never off the
 * entity class, so a modded creature that stores its stats the vanilla way is described just as
 * well as a horse. Attributes are only reported when this individual actually differs from what
 * its species is born with: that is exactly what makes one horse worth more than another, and it
 * keeps the tooltip silent about the dozen attributes every zombie shares.
 */
public final class SpecimenDetails {

    /** Blocks per second per point of movement speed - a player walks 4.317 at the default 0.1. */
    private static final double BLOCKS_PER_SECOND = 43.17;
    /** How many effects are worth listing before the tooltip turns into a wall of text. */
    private static final int MAX_LISTED_EFFECTS = 3;

    private SpecimenDetails() {}

    public static void appendTo(List<Component> tooltip, SpecimenData data) {
        CompoundTag nbt = data.entityData();
        EntityType<?> type = data.type().orElse(null);

        appendHealth(tooltip, nbt, type);

        if (nbt.getInt("Age") < 0)
            tooltip.add(line("juvenile"));

        appendProfession(tooltip, nbt);

        Double speed = rolled(nbt, type, Attributes.MOVEMENT_SPEED);
        if (speed != null)
            tooltip.add(line("speed", value(format(speed * BLOCKS_PER_SECOND))));

        Double jump = rolled(nbt, type, Attributes.JUMP_STRENGTH);
        if (jump != null)
            tooltip.add(line("jump", value(format(jumpHeight(jump)))));

        Double attack = rolled(nbt, type, Attributes.ATTACK_DAMAGE);
        if (attack != null)
            tooltip.add(line("attack", value(format(attack))));

        Double armor = rolled(nbt, type, Attributes.ARMOR);
        if (armor != null)
            tooltip.add(line("armor", value(format(armor))));

        // Capsules filled before owners were recorded still say plainly that the creature is tamed.
        if (nbt.getBoolean("Tame") || nbt.hasUUID("Owner"))
            tooltip.add(data.ownerName()
                    .map(owner -> line("tamed_by", Component.literal(owner).withStyle(ChatFormatting.AQUA)))
                    .orElseGet(() -> line("tamed")));

        appendEffects(tooltip, nbt);
    }

    // ---- Individual lines ------------------------------------------------------------------

    private static void appendHealth(List<Component> tooltip, CompoundTag nbt, @Nullable EntityType<?> type) {
        if (!nbt.contains("Health", Tag.TAG_FLOAT))
            return;
        float health = nbt.getFloat("Health");
        Double saved = savedBase(nbt, Attributes.MAX_HEALTH);
        Double fallback = defaultBase(type, Attributes.MAX_HEALTH);
        double max = saved != null ? saved : fallback != null ? fallback : health;

        double ratio = max > 0 ? health / max : 1;
        ChatFormatting color = ratio >= 1 ? ChatFormatting.GREEN
                : ratio >= 0.5 ? ChatFormatting.GOLD
                        : ChatFormatting.RED;
        tooltip.add(line("health", Component.literal(format(health)).withStyle(color),
                Component.literal(format(max)).withStyle(ChatFormatting.GRAY)));
    }

    /**
     * Only villagers carry a VillagerData compound, and only some of them have taken up a trade.
     * The registry lookup is the guard that matters: {@code ResourceLocation.tryParse("")} yields
     * a valid location with an empty path rather than null, so a missing compound would otherwise
     * sail straight through and print a raw "entity.minecraft.villager." key on every specimen.
     */
    private static void appendProfession(List<Component> tooltip, CompoundTag nbt) {
        if (!nbt.contains("VillagerData", Tag.TAG_COMPOUND))
            return;
        CompoundTag villager = nbt.getCompound("VillagerData");
        ResourceLocation id = ResourceLocation.tryParse(villager.getString("profession"));
        if (id == null || !BuiltInRegistries.VILLAGER_PROFESSION.containsKey(id) || id.getPath().equals("none"))
            return;
        int level = Mth.clamp(villager.getInt("level"), 1, 5);
        tooltip.add(line("profession",
                Component.translatable("entity." + id.getNamespace() + ".villager." + id.getPath())
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("merchant.level." + level).withStyle(ChatFormatting.GRAY)));
    }

    private static void appendEffects(List<Component> tooltip, CompoundTag nbt) {
        ListTag effects = nbt.getList("active_effects", Tag.TAG_COMPOUND);
        MutableComponent joined = Component.empty();
        int shown = 0;
        for (int i = 0; i < effects.size() && shown < MAX_LISTED_EFFECTS; i++) {
            CompoundTag entry = effects.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("id"));
            MobEffect effect = id == null ? null : BuiltInRegistries.MOB_EFFECT.get(id);
            if (effect == null)
                continue;
            if (shown++ > 0)
                joined.append(", ");
            joined.append(Component.translatable(effect.getDescriptionId()));
            int amplifier = entry.getInt("amplifier");
            if (amplifier > 0)
                joined.append(" ").append(potency(amplifier));
        }
        if (shown > 0)
            tooltip.add(line("effects", joined.withStyle(ChatFormatting.AQUA)));
    }

    /** Vanilla writes roman numerals for the first few tiers; past those a plain number reads better. */
    private static Component potency(int amplifier) {
        return amplifier <= 4 ? Component.translatable("potion.potency." + amplifier)
                : Component.literal(String.valueOf(amplifier + 1));
    }

    // ---- Attributes ------------------------------------------------------------------------

    /** This individual's base value, but only when it differs from its species default. */
    private static @Nullable Double rolled(CompoundTag nbt, @Nullable EntityType<?> type,
            Holder<Attribute> attribute) {
        Double saved = savedBase(nbt, attribute);
        if (saved == null)
            return null;
        Double base = defaultBase(type, attribute);
        return base != null && Math.abs(saved - base) < 1.0E-6 ? null : saved;
    }

    private static @Nullable Double savedBase(CompoundTag nbt, Holder<Attribute> attribute) {
        String id = attribute.unwrapKey().map(key -> key.location().toString()).orElse(null);
        if (id == null)
            return null;
        ListTag saved = nbt.getList("attributes", Tag.TAG_COMPOUND);
        for (int i = 0; i < saved.size(); i++) {
            CompoundTag entry = saved.getCompound(i);
            if (id.equals(entry.getString("id")))
                return entry.getDouble("base");
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Double defaultBase(@Nullable EntityType<?> type, Holder<Attribute> attribute) {
        if (type == null || !DefaultAttributes.hasSupplier(type))
            return null;
        AttributeSupplier supplier = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
        return supplier.hasAttribute(attribute) ? supplier.getBaseValue(attribute) : null;
    }

    /**
     * Vanilla's own curve from a mount's jump strength to the peak height it reaches, so the
     * number matches what the creature will actually clear once it is let out again.
     */
    private static double jumpHeight(double strength) {
        return -0.1817584952 * strength * strength * strength
                + 3.689713992 * strength * strength
                + 2.128599134 * strength
                - 0.343930367;
    }

    // ---- Formatting ------------------------------------------------------------------------

    private static Component line(String key, Object... args) {
        return Component.translatable("tooltip.create_hammer_bid.capsule." + key, args)
                .withStyle(ChatFormatting.DARK_GRAY);
    }

    private static Component value(String text) {
        return Component.literal(text).withStyle(ChatFormatting.AQUA);
    }

    /** Whole numbers stay whole; everything else gets one decimal. */
    private static String format(double number) {
        return number == Math.rint(number) ? String.valueOf((long) number)
                : String.format(Locale.ROOT, "%.1f", number);
    }
}
