package dev.overgrown.origins.event;

import dev.overgrown.origins.Origins;
import dev.overgrown.origins.OriginsWorldConfig;
import dev.overgrown.origins.command.OriginCommands;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import dev.overgrown.origins.network.OriginsServerNetwork;
import dev.overgrown.origins.origin.MobOrigins;
import dev.overgrown.origins.origin.OriginLayer;
import dev.overgrown.origins.origin.OriginManager;
import dev.overgrown.origins.origin.OriginRandomizer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class OriginsServerEvents {
    private static final ResourceLocation AFTER_ATTACHMENTS = Origins.id("after_attachments");

    private OriginsServerEvents() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            OriginCommands.register(dispatcher));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            OriginsServerNetwork.sendRegistries(player);
            OriginsServerNetwork.sendBadges(player);
            OriginsServerNetwork.sendOriginCaps(player);
            server.tell(new TickTask(server.getTickCount(), () -> {
                if (!player.hasDisconnected()) onJoined(server, player);
            }));
        });

        ServerPlayerEvents.AFTER_RESPAWN.addPhaseOrdering(Event.DEFAULT_PHASE, AFTER_ATTACHMENTS);
        ServerPlayerEvents.AFTER_RESPAWN.register(AFTER_ATTACHMENTS, (oldPlayer, newPlayer, alive) -> {
            if (!alive) OriginRandomizer.onDeath(newPlayer);
        });

        EntitySleepEvents.STOP_SLEEPING.register((entity, sleepingPos) -> {
            if (entity instanceof ServerPlayer player && ((Player) player).isSleepingLongEnough()) {
                OriginRandomizer.onSleep(player);
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            dev.overgrown.origins.origin.SwapManager.forgetAvailable(handler.player);
            PlayerOriginsImpl state = PlayerOriginsAttachment.get(handler.player);
            if (state != null) {
                state.setSelectingOrigin(false);

                Origins.LOGGER.info(
                    "[Origins] {} disconnecting — origins to persist={}",
                    handler.player.getName().getString(), state.snapshot());
            }
        });

        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
            dev.overgrown.origins.origin.OriginUpgrades::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
            dev.overgrown.origins.origin.SwapManager::tickPools);

        ServerLifecycleEvents.SERVER_STARTING.register(OriginsWorldConfig::apply);

        ServerLifecycleEvents.SERVER_STARTED.register(OriginsServerNetwork::broadcastOriginCaps);

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            dev.overgrown.origins.origin.OriginCaps.clear();
            OriginsWorldConfig.clear();
        });

        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (!success) return;
            OriginsWorldConfig.apply(server);
            OriginsServerNetwork.broadcastOriginCaps(server);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                OriginsServerNetwork.sendRegistries(player);
                OriginsServerNetwork.sendBadges(player);
                OriginManager.reapplyAll(player);
                OriginManager.checkAutoChoosingLayers(player, true);

                OriginsServerNetwork.broadcastPlayerOrigins(server, player);
            }
            MobOrigins.reapplyAll(server);
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> MobOrigins.onLoad(entity));

        EntityTrackingEvents.START_TRACKING.register(MobOrigins::onStartTracking);

        ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, keepEquipment) ->
            MobOrigins.onConverted(converted));
    }

    private static void onJoined(MinecraftServer server, ServerPlayer player) {
        OriginManager.reapplyAll(player);

        boolean filled = OriginRandomizer.onFirstJoin(player);
        filled |= OriginManager.checkAutoChoosingLayers(player, true);

        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);

        OriginsServerNetwork.sendPlayerOriginsTo(player, player);
        OriginsServerNetwork.sendPlayerSwapsTo(player, player);
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other == player) continue;
            OriginsServerNetwork.sendPlayerOriginsTo(player, other);
            OriginsServerNetwork.sendPlayerOriginsTo(other, player);
            OriginsServerNetwork.sendPlayerSwapsTo(player, other);
            OriginsServerNetwork.sendPlayerSwapsTo(other, player);
        }

        Origins.LOGGER.info("[Origins] {} joined — persisted origins={}, firstJoinDone={}",
            player.getName().getString(), state.snapshot(), state.firstJoinDone());
        OriginLayer pending = OriginManager.firstUnchosenLayer(player, state);
        if (pending != null) {
            OriginManager.openChoice(player, state, pending, false);
        } else if (filled) {
            OriginManager.finishSelection(player, false);
        }
    }
}
