package com.koudesuk.createhammerbid.client;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.item.data.SpecimenData;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Client-only pool of display dummies for Specimen Capsules. Dummies are created from the
 * capsule's stored NBT, never added to the level and never ticked — they exist purely so the
 * EntityRenderDispatcher has something to draw inside the Auction Display Case.
 */
public final class SpecimenDummyCache {

    private static final int MAX_ENTRIES = 16;

    /** Access-ordered LRU; eldest entry is discarded once the pool overflows. */
    private static final LinkedHashMap<Integer, Entity> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Entity> eldest) {
            if (size() > MAX_ENTRIES) {
                eldest.getValue().discard();
                return true;
            }
            return false;
        }
    };

    /** Null on any failure — the caller falls back to normal item rendering. */
    public static @Nullable Entity get(SpecimenData data, Level clientLevel) {
        int key = data.cacheKey();
        Entity cached = CACHE.get(key);
        if (cached != null) {
            // A dummy from a previous ClientLevel must not leak into the new one.
            if (cached.level() == clientLevel)
                return cached;
            CACHE.remove(key);
            cached.discard();
        }

        Entity created = create(data, clientLevel);
        if (created != null)
            CACHE.put(key, created);
        return created;
    }

    private static @Nullable Entity create(SpecimenData data, Level clientLevel) {
        EntityType<?> type = data.type().orElse(null);
        if (type == null)
            return null;

        Entity entity = type.create(clientLevel);
        if (entity == null)
            return null;

        try {
            entity.load(data.entityData().copy());
        } catch (Exception e) {
            // Partial NBT can upset modded entities; retry bare so at least the shape shows.
            entity.discard();
            entity = type.create(clientLevel);
            if (entity == null)
                return null;
        }
        data.customName().ifPresent(entity::setCustomName);
        return entity;
    }

    /** Called when the client leaves a world so no dummies reference a dead level. */
    public static void clear() {
        Iterator<Entity> iterator = CACHE.values().iterator();
        while (iterator.hasNext()) {
            iterator.next().discard();
            iterator.remove();
        }
    }

    private SpecimenDummyCache() {}
}
