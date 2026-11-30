package dev.overgrown.origins.origin;

import dev.overgrown.origins.OriginsWorldConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class OriginLayers {
    private static final Map<ResourceLocation, OriginLayer> BY_ID = new HashMap<>();
    private static final List<OriginLayer> LOADED = new ArrayList<>();
    private static volatile @Nullable List<OriginLayer> swappable;

    private OriginLayers() {}

    public static @Nullable OriginLayer get(ResourceLocation id) {
        return BY_ID.get(id);
    }

    public static boolean contains(ResourceLocation id) {
        return BY_ID.containsKey(id);
    }

    public static Collection<OriginLayer> all() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    public static int size() {
        return BY_ID.size();
    }

    public static List<OriginLayer> enabledOrdered() {
        List<OriginLayer> out = new ArrayList<>();
        for (OriginLayer l : BY_ID.values()) {
            if (l.enabled()) out.add(l);
        }
        Collections.sort(out);
        return out;
    }

    public static List<OriginLayer> enabledSwappable() {
        List<OriginLayer> cached = swappable;
        if (cached == null) {
            List<OriginLayer> out = new ArrayList<>();
            for (OriginLayer l : enabledOrdered()) {
                if (l.swappable()) out.add(l);
            }
            cached = List.copyOf(out);
            swappable = cached;
        }
        return cached;
    }

    public static List<OriginLayer> enabledFor(LivingEntity entity) {
        List<OriginLayer> out = new ArrayList<>();
        for (OriginLayer l : enabledOrdered()) {
            if (!l.availableOrigins(entity).isEmpty()) out.add(l);
        }
        return out;
    }

    public static Collection<OriginLayer> loaded() {
        return Collections.unmodifiableList(LOADED);
    }

    public static void replaceAll(Collection<OriginLayer> layers) {
        LOADED.clear();
        LOADED.addAll(layers);
        refilter();
    }

    public static void refilter() {
        swappable = null;
        BY_ID.clear();
        for (OriginLayer layer : LOADED) {
            OriginLayer shown = OriginsWorldConfig.filter(layer);
            if (shown != null) BY_ID.put(layer.id(), shown);
        }
    }

    public static void acceptSynced(Collection<OriginLayer> layers) {
        swappable = null;
        BY_ID.clear();
        for (OriginLayer layer : layers) BY_ID.put(layer.id(), layer);
    }
}
