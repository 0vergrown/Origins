package dev.overgrown.origins.network;

import dev.overgrown.origins.Origins;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import dev.overgrown.origins.network.payload.ChooseOriginC2S;
import dev.overgrown.origins.network.payload.CloseChooseScreenS2C;
import dev.overgrown.origins.network.payload.OpenChooseScreenS2C;
import dev.overgrown.origins.network.payload.OpenSwapScreenS2C;
import dev.overgrown.origins.network.payload.SwapCycleC2S;
import dev.overgrown.origins.network.payload.SwapSelectC2S;
import dev.overgrown.origins.network.payload.SyncPlayerOriginsS2C;
import dev.overgrown.origins.network.payload.SyncPlayerSwapsS2C;
import dev.overgrown.origins.network.payload.SyncRegistriesS2C;
import dev.overgrown.origins.origin.Origin;
import dev.overgrown.origins.origin.OriginLayer;
import dev.overgrown.origins.origin.OriginLayers;
import dev.overgrown.origins.origin.OriginManager;
import dev.overgrown.origins.origin.OriginRegistry;
import dev.overgrown.origins.origin.SwapManager;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

public final class OriginsServerNetwork {
    private OriginsServerNetwork() {}

    public static final ResourceLocation RANDOM_ORIGIN = ResourceLocation.fromNamespaceAndPath("origins", "random");

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ChooseOriginC2S.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.server.execute(() -> handleChoose(player, payload.layerId(), payload.originId(), payload.fromOrb()));
        });
        ServerPlayNetworking.registerGlobalReceiver(SwapCycleC2S.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.server.execute(() -> {
                ResourceLocation target = SwapManager.resolveTarget(null);
                if (target != null) SwapManager.cycle(player, target, payload.toMain());
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SwapSelectC2S.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.server.execute(() -> {
                ResourceLocation target = SwapManager.resolveTarget(payload.layerId());
                if (target == null) return;
                boolean toMain = payload.originId().equals(SwapSelectC2S.MAIN);
                SwapManager.applySwap(player, target, toMain ? null : payload.originId());
            });
        });
    }

    public static void sendPlayerSwapsTo(ServerPlayer recipient, ServerPlayer subject) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(subject);
        ServerPlayNetworking.send(recipient,
            new SyncPlayerSwapsS2C(subject.getUUID(), state.swapSnapshot(), state.poolSnapshot()));
    }

    public static void sendSwapPool(ServerPlayer player, java.util.Map<ResourceLocation, List<ResourceLocation>> available) {
        if (!ServerPlayNetworking.canSend(player, dev.overgrown.origins.network.payload.SyncSwapPoolS2C.TYPE)) return;
        ServerPlayNetworking.send(player,
            new dev.overgrown.origins.network.payload.SyncSwapPoolS2C(player.getUUID(), available));
    }

    public static void broadcastPlayerSwaps(MinecraftServer server, ServerPlayer subject) {
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
            sendPlayerSwapsTo(recipient, subject);
        }
    }

    public static void openSwapScreen(ServerPlayer player, ResourceLocation targetLayerId) {
        ServerPlayNetworking.send(player, new OpenSwapScreenS2C(targetLayerId));
    }

    public static void sendOriginCaps(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, dev.overgrown.origins.network.payload.SyncOriginCapsS2C.TYPE)) return;
        ServerPlayNetworking.send(player,
            new dev.overgrown.origins.network.payload.SyncOriginCapsS2C(
                dev.overgrown.origins.origin.OriginCaps.snapshot()));
    }

    public static void broadcastOriginCaps(MinecraftServer server) {
        dev.overgrown.origins.origin.OriginCaps.replaceAll(
            dev.overgrown.origins.origin.OriginClaims.get(server).counts());
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) sendOriginCaps(recipient);
    }

    public static void sendRegistries(ServerPlayer player) {
        ServerPlayNetworking.send(player, new SyncRegistriesS2C(
            new ArrayList<>(OriginRegistry.all()), new ArrayList<>(OriginLayers.all())));
    }

    public static void sendBadges(ServerPlayer player) {
        ServerPlayNetworking.send(player, new dev.overgrown.origins.network.payload.SyncBadgesS2C(
            dev.overgrown.origins.badge.BadgeManager.collectForSend(player.server)));
    }

    public static void sendPlayerOriginsTo(ServerPlayer recipient, LivingEntity subject) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(subject);
        ServerPlayNetworking.send(recipient, new SyncPlayerOriginsS2C(subject.getUUID(), state.snapshot()));
    }

    public static void broadcastPlayerOrigins(MinecraftServer server, ServerPlayer subject) {
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
            sendPlayerOriginsTo(recipient, subject);
        }
    }

    public static void broadcastMobOrigins(LivingEntity mob) {
        for (ServerPlayer recipient : PlayerLookup.tracking(mob)) sendPlayerOriginsTo(recipient, mob);
    }

    public static void openChooseScreen(ServerPlayer player, OriginLayer layer, boolean fromOrb) {
        ServerPlayNetworking.send(player, new OpenChooseScreenS2C(layer.id(), fromOrb));
    }

    public static void closeChooseScreen(ServerPlayer player) {
        ServerPlayNetworking.send(player, CloseChooseScreenS2C.INSTANCE);
    }

    private static void handleChoose(ServerPlayer player, ResourceLocation layerId,
                                     ResourceLocation originId, boolean fromOrb) {
        OriginLayer layer = OriginLayers.get(layerId);
        if (layer == null) {
            Origins.LOGGER.warn("{} tried to choose unknown layer {}", player.getName().getString(), layerId);
            return;
        }

        boolean wasRandom = originId.equals(RANDOM_ORIGIN);
        if (wasRandom) {
            if (!layer.allowRandom()) {
                Origins.LOGGER.warn("{} tried to roll random on layer {} which doesn't allow it",
                    player.getName().getString(), layerId);
                advanceOrClose(player, fromOrb);
                return;
            }
            ResourceLocation rolled = rollRandom(player, layer);
            if (rolled == null) {
                Origins.LOGGER.warn("Random roll on layer {} produced no eligible origin", layerId);
                advanceOrClose(player, fromOrb);
                return;
            }
            originId = rolled;
        }

        Origin origin = OriginRegistry.get(originId);
        if (origin == null) {
            Origins.LOGGER.warn("{} tried to choose unknown origin {}", player.getName().getString(), originId);
            advanceOrClose(player, fromOrb);
            return;
        }
        if (!origin.choosable() && !originId.equals(OriginRegistry.EMPTY_ID)) {
            Origins.LOGGER.warn("{} tried to choose unchoosable origin {}",
                player.getName().getString(), originId);
            advanceOrClose(player, fromOrb);
            return;
        }
        if (!originId.equals(OriginRegistry.EMPTY_ID) && !OriginManager.availableTo(player, layerId, originId)) {
            int limit = dev.overgrown.origins.origin.OriginCaps.limitOf(layerId, originId);
            Origins.LOGGER.info("[Origins] {} tried to take {} on layer {}, which is capped at {} player(s) and full",
                player.getName().getString(), originId, layerId, limit);
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                "origins.gui.origin_taken", origin.name(), limit).withStyle(net.minecraft.ChatFormatting.RED));
            sendOriginCaps(player);
            openChooseScreen(player, layer, fromOrb);
            return;
        }
        OriginManager.chooseOrigin(player, layerId, originId, fromOrb);
        advanceOrClose(player, fromOrb);
        if (wasRandom) {
            sendOriginRoll(player, layer, originId);
        }
    }

    private static void advanceOrClose(ServerPlayer player, boolean fromOrb) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        OriginLayer nextUnchosen = OriginManager.firstUnchosenLayer(player, state);
        if (nextUnchosen != null) {
            openChooseScreen(player, nextUnchosen, fromOrb);
        } else {
            closeChooseScreen(player);
        }
    }

    private static ResourceLocation rollRandom(ServerPlayer player, OriginLayer layer) {
        return dev.overgrown.origins.origin.OriginRandomizer.roll(player, layer);
    }

    public static void sendOriginRoll(ServerPlayer player, OriginLayer layer, ResourceLocation pick) {
        if (layer.random().style() != OriginLayer.RandomConfig.Style.ROLL) {
            Origins.LOGGER.info("[Origins] Origin roll skipped for {}: layer {} random style is {} (needs \"roll\")",
                player.getGameProfile().getName(), layer.id(), layer.random().style());
            return;
        }
        if (!ServerPlayNetworking.canSend(player, dev.overgrown.origins.network.payload.OriginRollS2C.TYPE)) {
            Origins.LOGGER.warn("[Origins] Origin roll skipped for {}: client cannot receive origins:origin_roll (older Origins build on the client?)",
                player.getGameProfile().getName());
            return;
        }
        Origins.LOGGER.debug("[Origins] Origin roll sent to {}: {} in layer {} ({} ticks)",
            player.getGameProfile().getName(), pick, layer.id(), layer.random().rollDuration());
        ServerPlayNetworking.send(player,
            new dev.overgrown.origins.network.payload.OriginRollS2C(layer.id(), pick, layer.random().rollDuration()));
    }
}
