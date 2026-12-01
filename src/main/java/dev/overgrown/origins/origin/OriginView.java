package dev.overgrown.origins.origin;

import dev.overgrown.origins.client.OriginsClientState;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class OriginView {

    private OriginView() {}

    public static Map<ResourceLocation, ResourceLocation> chosen(LivingEntity entity) {
        if (entity.level().isClientSide()) return OriginsClientState.get(entity.getUUID());
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(entity);
        return state == null ? Map.of() : state.snapshot();
    }

    public static Map<ResourceLocation, ResourceLocation> swaps(LivingEntity entity) {
        if (entity.level().isClientSide()) return OriginsClientState.getSwaps(entity.getUUID());
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(entity);
        return state == null ? Map.of() : state.swapSnapshot();
    }

    public static List<ResourceLocation> pool(LivingEntity entity) {
        List<ResourceLocation> out = new ArrayList<>();
        if (entity.level().isClientSide()) {
            for (List<ResourceLocation> granted : OriginsClientState.getPool(entity.getUUID()).values()) {
                for (ResourceLocation id : granted) {
                    if (!out.contains(id)) out.add(id);
                }
            }
            return out;
        }
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(entity);
        if (state == null) return out;
        for (var granted : state.poolSnapshot().values()) {
            for (ResourceLocation id : granted) {
                if (!out.contains(id)) out.add(id);
            }
        }
        return out;
    }

    public static @Nullable ResourceLocation activeOn(LivingEntity entity, ResourceLocation layerId) {
        ResourceLocation swapped = swaps(entity).get(layerId);
        if (swapped != null) return swapped;
        ResourceLocation main = chosen(entity).get(layerId);
        return main == null || main.equals(OriginRegistry.EMPTY_ID) ? null : main;
    }

    public static boolean holds(LivingEntity entity, ResourceLocation originId) {
        for (ResourceLocation held : chosen(entity).values()) {
            if (originId.equals(held)) return true;
        }
        for (ResourceLocation held : swaps(entity).values()) {
            if (originId.equals(held)) return true;
        }
        return false;
    }

    public static boolean inPool(LivingEntity entity, ResourceLocation originId) {
        return pool(entity).contains(originId);
    }

    public static int impactOn(LivingEntity entity, ResourceLocation layerId) {
        ResourceLocation active = activeOn(entity, layerId);
        if (active == null) return 0;
        Origin origin = OriginRegistry.get(active);
        return origin == null ? 0 : origin.impact().level();
    }

    public static int layerCount(LivingEntity entity) {
        int count = 0;
        for (ResourceLocation held : chosen(entity).values()) {
            if (held != null && !held.equals(OriginRegistry.EMPTY_ID)) count++;
        }
        return count;
    }

    public static @Nullable LivingEntity holderOf(@Nullable Entity entity) {
        if (!(entity instanceof LivingEntity living)) return null;
        return entity instanceof Player || !chosen(living).isEmpty() ? living : null;
    }

    public static @Nullable Player playerOf(@Nullable Entity entity) {
        return entity instanceof Player player ? player : null;
    }
}
