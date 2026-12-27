package dev.overgrown.origins.origin;

import dev.overgrown.apoli.PowerContainerAttachment;
import dev.overgrown.apoli.power.PowerContainer;
import dev.overgrown.apoli.power.builtin.ActionOnCallbackPower;
import dev.overgrown.origins.OriginsWorldConfig;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import dev.overgrown.origins.network.OriginsServerNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class MobOrigins {

    private MobOrigins() {}

    public static boolean set(LivingEntity mob, ResourceLocation layerId, ResourceLocation originId) {
        if (!fillLayer(mob, layerId, originId)) return false;
        ActionOnCallbackPower.fireChosen(mob, false);
        return true;
    }

    public static boolean fillLayer(LivingEntity mob, ResourceLocation layerId, ResourceLocation originId) {
        OriginLayer layer = OriginLayers.get(layerId);
        Origin origin = OriginRegistry.get(originId);
        if (layer == null || origin == null || layer.swappable()) return false;
        PlayerOriginsAttachment.getOrCreate(mob).setOrigin(layerId, originId);
        OriginManager.applyOriginPowers(mob, layer, origin);
        OriginsServerNetwork.broadcastMobOrigins(mob);
        return true;
    }

    public static boolean remove(LivingEntity mob, ResourceLocation layerId) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(mob);
        if (state == null || !state.hasOrigin(layerId)) return false;
        PowerContainer container = PowerContainerAttachment.getOrCreate(mob);
        if (container != null) container.removeAllFromSource(OriginManager.sourceFor(layerId));
        state.clearOrigin(layerId);
        OriginsServerNetwork.broadcastMobOrigins(mob);
        return true;
    }

    public static void onLoad(Entity entity) {
        LivingEntity mob = holder(entity);
        MinecraftServer server = entity.getServer();
        if (mob == null || server == null) return;
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (!mob.isRemoved()) reapply(mob);
        }));
    }

    public static void onConverted(Entity entity) {
        LivingEntity mob = holder(entity);
        if (mob != null) OriginsServerNetwork.broadcastMobOrigins(mob);
    }

    public static void onStartTracking(Entity entity, ServerPlayer player) {
        LivingEntity mob = holder(entity);
        if (mob != null) OriginsServerNetwork.sendPlayerOriginsTo(player, mob);
    }

    public static void reapplyAll(MinecraftServer server) {
        List<LivingEntity> mobs = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                LivingEntity mob = holder(entity);
                if (mob != null) mobs.add(mob);
            }
        }
        mobs.forEach(MobOrigins::reapply);
    }

    private static void reapply(LivingEntity mob) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(mob);
        PowerContainer container = PowerContainerAttachment.getOrCreate(mob);
        if (state == null || container == null) return;
        for (var entry : state.snapshot().entrySet()) {
            if (OriginsWorldConfig.blocks(entry.getKey(), entry.getValue())) {
                container.removeAllFromSource(OriginManager.sourceFor(entry.getKey()));
                continue;
            }
            OriginLayer layer = OriginLayers.get(entry.getKey());
            Origin origin = OriginRegistry.get(entry.getValue());
            if (layer != null && origin != null) OriginManager.refreshOriginPowers(mob, layer, origin);
        }
    }

    private static @Nullable LivingEntity holder(Entity entity) {
        if (entity instanceof Player || !(entity instanceof LivingEntity mob)) return null;
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(mob);
        return state == null || state.snapshot().isEmpty() ? null : mob;
    }
}
