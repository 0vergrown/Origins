package dev.overgrown.origins.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.overgrown.apoli.command.ApoliPermissions;
import dev.overgrown.apoli.power.builtin.ActionOnCallbackPower;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import dev.overgrown.origins.network.OriginsServerNetwork;
import dev.overgrown.origins.origin.MobOrigins;
import dev.overgrown.origins.origin.Origin;
import dev.overgrown.origins.origin.OriginCaps;
import dev.overgrown.origins.origin.OriginClaims;
import dev.overgrown.origins.origin.OriginLayer;
import dev.overgrown.origins.origin.OriginLayers;
import dev.overgrown.origins.origin.OriginManager;
import dev.overgrown.origins.origin.OriginRandomizer;
import dev.overgrown.origins.origin.OriginRegistry;
import dev.overgrown.origins.origin.RenamedOrigins;
import dev.overgrown.origins.origin.SwapManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import dev.overgrown.origins.item.OrbOfOriginItem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class OriginCommands {

    private OriginCommands() {}

    private static final SuggestionProvider<CommandSourceStack> LAYERS = (ctx, b) ->
        SharedSuggestionProvider.suggestResource(OriginLayers.all().stream().map(OriginLayer::id), b);
    private static final SuggestionProvider<CommandSourceStack> ORIGINS = (ctx, b) -> {
        OriginLayer layer = layerArg(ctx);
        java.util.stream.Stream<ResourceLocation> ids = layer != null
            ? java.util.stream.Stream.concat(layer.allOrigins().stream(), java.util.stream.Stream.of(OriginRegistry.EMPTY_ID))
            : OriginRegistry.all().stream().map(Origin::id);
        return SharedSuggestionProvider.suggestResource(ids, b);
    };

    private static ResourceLocation originArg(CommandContext<CommandSourceStack> ctx) {
        return RenamedOrigins.current(ResourceLocationArgument.getId(ctx, "origin"));
    }

    private static OriginLayer layerArg(CommandContext<CommandSourceStack> ctx) {
        try {
            return OriginLayers.get(ResourceLocationArgument.getId(ctx, "layer"));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("origin")
            .then(Commands.literal("set").requires(ApoliPermissions.require("origins.command.origin.set", 2))
                .then(Commands.argument("targets", EntityArgument.entities())
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .then(Commands.argument("origin", ResourceLocationArgument.id()).suggests(ORIGINS)
                            .executes(OriginCommands::set)))))
            .then(Commands.literal("has")
                .then(Commands.argument("targets", EntityArgument.entities())
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .then(Commands.argument("origin", ResourceLocationArgument.id()).suggests(ORIGINS)
                            .executes(OriginCommands::has)))))
            .then(Commands.literal("get")
                .executes(OriginCommands::getAll)
                .then(Commands.argument("target", EntityArgument.entity())
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(OriginCommands::getOne))))
            .then(Commands.literal("gui").requires(ApoliPermissions.require("origins.command.origin.gui", 2))
                .executes(ctx -> gui(ctx, List.of(ctx.getSource().getPlayerOrException()), null, true))
                .then(Commands.literal("unchosen")
                    .executes(ctx -> gui(ctx, List.of(ctx.getSource().getPlayerOrException()), null, false))
                    .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> gui(ctx, EntityArgument.getPlayers(ctx, "targets"), null, false))))
                .then(Commands.argument("targets", EntityArgument.players())
                    .executes(ctx -> gui(ctx, EntityArgument.getPlayers(ctx, "targets"), null, true))
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(ctx -> gui(ctx, EntityArgument.getPlayers(ctx, "targets"),
                            ResourceLocationArgument.getId(ctx, "layer"), false)))))
            .then(Commands.literal("random").requires(ApoliPermissions.require("origins.command.origin.random", 2))
                .executes(ctx -> random(ctx, List.of(ctx.getSource().getPlayerOrException()), null))
                .then(Commands.argument("targets", EntityArgument.entities())
                    .executes(ctx -> random(ctx, livingTargets(ctx), null))
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(ctx -> random(ctx, livingTargets(ctx),
                            ResourceLocationArgument.getId(ctx, "layer"))))))
            .then(Commands.literal("revoke").requires(ApoliPermissions.require("origins.command.origin.set", 2))
                .then(Commands.argument("targets", EntityArgument.entities())
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(ctx -> revoke(ctx, null))
                        .then(Commands.argument("origin", ResourceLocationArgument.id()).suggests(ORIGINS)
                            .executes(ctx -> revoke(ctx, originArg(ctx)))))))
            .then(Commands.literal("cap")
                .requires(ApoliPermissions.require("origins.command.origin.cap", 2))
                .executes(ctx -> capList(ctx, null))
                .then(Commands.literal("list")
                    .executes(ctx -> capList(ctx, null))
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(ctx -> capList(ctx, ResourceLocationArgument.getId(ctx, "layer")))))
                .then(Commands.literal("clear")
                    .executes(ctx -> capClear(ctx, null, null))
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(ctx -> capClear(ctx, ResourceLocationArgument.getId(ctx, "layer"), null))
                        .then(Commands.argument("origin", ResourceLocationArgument.id()).suggests(ORIGINS)
                            .executes(ctx -> capClear(ctx, ResourceLocationArgument.getId(ctx, "layer"),
                                originArg(ctx)))))))
            .then(Commands.literal("orb").requires(ApoliPermissions.require("origins.command.origin.orb", 2))
                .then(Commands.argument("targets", EntityArgument.players())
                    .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                        .executes(ctx -> orb(ctx, EntityArgument.getPlayers(ctx, "targets"),
                            ResourceLocationArgument.getId(ctx, "layer"), null))
                        .then(Commands.argument("origin", ResourceLocationArgument.id()).suggests(ORIGINS)
                            .executes(ctx -> orb(ctx, EntityArgument.getPlayers(ctx, "targets"),
                                ResourceLocationArgument.getId(ctx, "layer"),
                                originArg(ctx))))))
                .then(Commands.argument("layer", ResourceLocationArgument.id()).suggests(LAYERS)
                    .executes(ctx -> orb(ctx, List.of(ctx.getSource().getPlayerOrException()),
                        ResourceLocationArgument.getId(ctx, "layer"), null))
                    .then(Commands.argument("origin", ResourceLocationArgument.id()).suggests(ORIGINS)
                        .executes(ctx -> orb(ctx, List.of(ctx.getSource().getPlayerOrException()),
                            ResourceLocationArgument.getId(ctx, "layer"),
                            originArg(ctx))))))
            .then(StorageCommands.build()));
    }

    private static List<LivingEntity> livingTargets(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity entity : EntityArgument.getEntities(ctx, "targets")) {
            if (entity instanceof LivingEntity living) out.add(living);
        }
        if (out.isEmpty()) throw EntityArgument.NO_ENTITIES_FOUND.create();
        return out;
    }

    private static String noun(Collection<? extends LivingEntity> targets) {
        for (LivingEntity target : targets) {
            if (!(target instanceof Player)) return " target(s)";
        }
        return " player(s)";
    }

    private static int orb(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets,
                           ResourceLocation layerId, ResourceLocation originId) {
        OriginLayer layer = OriginLayers.get(layerId);
        if (layer == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown origin layer: " + layerId));
            return 0;
        }
        if (layer.swappable()) {
            ctx.getSource().sendFailure(Component.literal(
                "Layer " + layerId + " is swappable, so an orb cannot choose for it."));
            return 0;
        }
        if (originId != null && OriginRegistry.get(originId) == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown origin: " + originId));
            return 0;
        }

        int given = 0;
        for (ServerPlayer target : targets) {
            ItemStack stack = OrbOfOriginItem.forLayer(layerId, originId);
            if (!target.getInventory().add(stack)) {
                ItemEntity dropped = target.drop(stack, false);
                if (dropped != null) {
                    dropped.setNoPickUpDelay();
                    dropped.setTarget(target.getUUID());
                }
            }
            given++;
        }

        Component what = originId == null
            ? Component.literal("an Orb of Origin for ").append(layer.name())
            : Component.literal("an Orb of Origin for ").append(layer.name()).append(" \u2192 ")
                .append(OriginRegistry.getOrEmpty(originId).name());
        int count = given;
        ctx.getSource().sendSuccess(() -> Component.literal("Gave " + count + " player(s) ").append(what), true);
        return given;
    }

    private static int capList(CommandContext<CommandSourceStack> ctx, ResourceLocation onlyLayer) {
        MinecraftServer server = ctx.getSource().getServer();
        OriginClaims claims = OriginClaims.get(server);
        MutableComponent out = Component.literal("Origin caps:").withStyle(ChatFormatting.BOLD);
        int listed = 0;
        for (OriginLayer layer : OriginLayers.all()) {
            if (onlyLayer != null && !onlyLayer.equals(layer.id())) continue;
            for (ResourceLocation originId : layer.allOrigins()) {
                int limit = OriginCaps.limitOf(layer.id(), originId);
                if (limit <= OriginCaps.UNLIMITED) continue;
                java.util.Set<java.util.UUID> holders = claims.holders(layer.id(), originId);
                listed++;
                out.append(Component.literal("\n - " + layer.id() + " / " + originId + ": ")
                        .withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(holders.size() + "/" + limit)
                        .withStyle(holders.size() >= limit ? ChatFormatting.RED : ChatFormatting.GREEN))
                    .append(Component.literal(holders.isEmpty() ? "" : " " + names(server, holders))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (listed == 0) {
            ctx.getSource().sendSuccess(() -> Component.literal(onlyLayer == null
                ? "No origin declares a player cap."
                : "No origin on layer " + onlyLayer + " declares a player cap."), false);
            return 0;
        }
        int total = listed;
        ctx.getSource().sendSuccess(() -> out, false);
        return total;
    }

    private static String names(MinecraftServer server, java.util.Set<java.util.UUID> holders) {
        StringBuilder builder = new StringBuilder("[");
        for (java.util.UUID uuid : holders) {
            if (builder.length() > 1) builder.append(", ");
            ServerPlayer online = server.getPlayerList().getPlayer(uuid);
            if (online != null) {
                builder.append(online.getGameProfile().getName());
                continue;
            }
            builder.append(server.getProfileCache() == null
                ? uuid.toString()
                : server.getProfileCache().get(uuid).map(com.mojang.authlib.GameProfile::getName).orElse(uuid.toString()));
        }
        return builder.append(']').toString();
    }

    private static int capClear(CommandContext<CommandSourceStack> ctx, ResourceLocation layerId,
                                ResourceLocation originId) {
        MinecraftServer server = ctx.getSource().getServer();
        OriginClaims claims = OriginClaims.get(server);
        boolean cleared;
        String what;
        if (layerId == null) {
            cleared = claims.clearAll();
            what = "every layer";
        } else if (originId == null) {
            cleared = claims.clearLayer(layerId);
            what = layerId.toString();
        } else {
            cleared = claims.clearOrigin(layerId, originId);
            what = layerId + " / " + originId;
        }
        if (!cleared) {
            ctx.getSource().sendFailure(Component.literal("No origin claims recorded for " + what + "."));
            return 0;
        }
        for (ServerPlayer online : server.getPlayerList().getPlayers()) OriginManager.refreshClaims(online);
        OriginsServerNetwork.broadcastOriginCaps(server);
        String target = what;
        ctx.getSource().sendSuccess(() -> Component.literal("Cleared origin claims for " + target
            + ". Players who are online kept theirs; offline holders released their slot."), true);
        return 1;
    }

    private static int revoke(CommandContext<CommandSourceStack> ctx, ResourceLocation originId)
        throws CommandSyntaxException {
        List<LivingEntity> targets = livingTargets(ctx);
        ResourceLocation layerId = ResourceLocationArgument.getId(ctx, "layer");
        OriginLayer layer = OriginLayers.get(layerId);
        if (layer == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown origin layer: " + layerId));
            return 0;
        }
        int affected = 0;
        for (LivingEntity target : targets) {
            if (!(target instanceof ServerPlayer player)) {
                PlayerOriginsImpl state = PlayerOriginsAttachment.get(target);
                if (state == null || originId != null && !originId.equals(state.getOrigin(layerId))) continue;
                if (MobOrigins.remove(target, layerId)) affected++;
                continue;
            }
            boolean changed;
            if (originId == null) {
                OriginManager.removeOrigin(player, layerId);
                changed = true;
                for (ResourceLocation granted : List.copyOf(SwapManager.grantedPoolOf(player, layerId))) {
                    SwapManager.revokeFromAnyPool(player, layerId, granted);
                }
            } else {
                changed = SwapManager.revokeFromAnyPool(player, layerId, originId);
                PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
                if (!changed && state != null && originId.equals(state.getOrigin(layerId))) {
                    OriginManager.removeOrigin(player, layerId);
                    changed = true;
                }
            }
            if (changed) affected++;
        }
        int changed = affected;
        ctx.getSource().sendSuccess(() -> Component.literal("Revoked "
            + (originId == null ? "everything on " + layerId : originId + " from " + layerId)
            + " for " + changed + noun(targets)), true);
        return changed;
    }

    private static int set(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<LivingEntity> targets = livingTargets(ctx);
        ResourceLocation layerId = ResourceLocationArgument.getId(ctx, "layer");
        ResourceLocation originId = originArg(ctx);
        OriginLayer layer = OriginLayers.get(layerId);
        if (layer == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown origin layer: " + layerId));
            return 0;
        }
        Origin origin = OriginRegistry.get(originId);
        if (origin == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown origin: " + originId));
            return 0;
        }
        if (!origin.special() && !layer.swappable() && !layer.allOrigins().contains(originId)) {
            ctx.getSource().sendFailure(Component.literal("Origin " + originId + " is not part of layer " + layerId));
            return 0;
        }
        boolean clearing = OriginRegistry.EMPTY_ID.equals(originId);
        if (layer.swappable() && targets.stream().anyMatch(target -> !(target instanceof Player))) {
            ctx.getSource().sendFailure(Component.literal("Layer " + layerId
                + " is swappable, so only players can have its origins."));
        }
        int applied = 0;
        for (LivingEntity target : targets) {
            if (!(target instanceof ServerPlayer player)) {
                if (clearing ? MobOrigins.remove(target, layerId) : MobOrigins.set(target, layerId, originId)) applied++;
                continue;
            }
            if (clearing) {
                OriginManager.removeOrigin(player, layerId);
                applied++;
                continue;
            }
            OriginManager.chooseOrigin(player, layerId, originId, false);
            PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
            if (layer.swappable()) {
                if (state != null && state.poolOf(layerId).contains(originId)) {
                    applied++;
                } else {
                    ctx.getSource().sendFailure(Component.literal(originId
                        + " could not be added to the swap pool of " + layerId));
                }
                continue;
            }
            ResourceLocation now = state == null ? OriginRegistry.EMPTY_ID : state.getOrigin(layerId);
            if (originId.equals(now)) {
                applied++;
            } else {
                ctx.getSource().sendFailure(Component.literal(player.getGameProfile().getName()
                    + " is on " + now + " for " + layerId + " — that layer's conditions decide it."));
            }
        }
        int changed = applied;
        if (clearing) {
            ctx.getSource().sendSuccess(() -> Component.literal("Cleared " + layerId
                + " for " + changed + noun(targets) + "; its conditions decide it again"), true);
        } else {
            ctx.getSource().sendSuccess(() -> Component.literal("Set ").append(origin.name())
                .append(" for " + changed + noun(targets) + " on " + layerId), true);
        }
        return changed;
    }

    private static int has(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<LivingEntity> targets = livingTargets(ctx);
        ResourceLocation layerId = ResourceLocationArgument.getId(ctx, "layer");
        ResourceLocation originId = originArg(ctx);
        int count = 0;
        for (LivingEntity target : targets) {
            PlayerOriginsImpl state = PlayerOriginsAttachment.get(target);
            if (state != null && originId.equals(state.getOrigin(layerId))) count++;
        }
        int matched = count;
        ctx.getSource().sendSuccess(() -> Component.literal(matched + "/" + targets.size()
            + noun(targets) + " have " + originId + " on " + layerId), false);
        return count;
    }

    private static int getAll(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No players online."), false);
            return 0;
        }
        MutableComponent list = Component.literal("Origins:").withStyle(ChatFormatting.BOLD);
        for (ServerPlayer player : players) {
            list.append(Component.literal(" - " + player.getGameProfile().getName() + ": ").withStyle(ChatFormatting.WHITE))
                .append(originsOf(player));
        }
        source.sendSuccess(() -> list, false);
        return players.size();
    }

    private static int getOne(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity target = EntityArgument.getEntity(ctx, "target");
        ResourceLocation layerId = ResourceLocationArgument.getId(ctx, "layer");
        PlayerOriginsImpl state = target instanceof LivingEntity living ? PlayerOriginsAttachment.get(living) : null;
        ResourceLocation originId = state == null ? OriginRegistry.EMPTY_ID : state.getOrigin(layerId);
        Origin origin = OriginRegistry.get(originId);
        Component name = origin != null ? origin.name() : Component.literal(String.valueOf(originId));
        ctx.getSource().sendSuccess(() -> Component.literal(target.getName().getString() + " — " + layerId + ": ")
            .append(name), false);
        return 1;
    }

    private static int gui(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets,
                           ResourceLocation layerId, boolean reset) {
        if (layerId != null && OriginLayers.get(layerId) == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown origin layer: " + layerId));
            return 0;
        }
        int opened = 0;
        int bots = 0;
        for (ServerPlayer player : targets) {
            if (dev.overgrown.apoli.compat.FakePlayers.isBot(player)) {
                bots++;
                continue;
            }
            if (reset) OriginManager.clearAllLayers(player);
            PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
            OriginLayer layer = layerId != null
                ? OriginLayers.get(layerId)
                : (reset ? OriginManager.promptLayer(player, state)
                         : OriginManager.firstUnchosenLayer(player, state));
            if (layer == null) {
                if (reset) OriginsServerNetwork.broadcastPlayerOrigins(player.getServer(), player);
                continue;
            }
            state.setSelectingOrigin(true);
            OriginsServerNetwork.openChooseScreen(player, layer, reset);
            if (reset) OriginsServerNetwork.broadcastPlayerOrigins(player.getServer(), player);
            opened++;
        }
        if (opened == 0) {
            String why = bots == targets.size()
                ? "Fake players such as Carpet bots have no screen to open. Use /origin set to give them origins."
                : reset
                    ? "No origin layer with choosable origins is enabled for those players."
                    : "Those players have already chosen an origin on every layer.";
            ctx.getSource().sendFailure(Component.literal(why));
            return 0;
        }
        int finalOpened = opened;
        ctx.getSource().sendSuccess(() -> Component.literal("Opened the origin screen for " + finalOpened + " player(s)"), true);
        return opened;
    }

    private static int random(CommandContext<CommandSourceStack> ctx, Collection<? extends LivingEntity> targets,
                              ResourceLocation layerId) {
        int rolled = 0;
        for (LivingEntity target : targets) {
            ServerPlayer player = target instanceof ServerPlayer found ? found : null;
            boolean changed = false;
            List<OriginLayer> layers = layerId != null
                ? (OriginLayers.get(layerId) == null ? List.of() : List.of(OriginLayers.get(layerId)))
                : OriginLayers.enabledFor(target);
            for (OriginLayer layer : layers) {
                if (layer.swappable()) continue;
                ResourceLocation pick = OriginRandomizer.roll(target, layer);
                if (pick == null) continue;
                if (player == null) {
                    if (!MobOrigins.fillLayer(target, layer.id(), pick)) continue;
                } else {
                    if (!OriginManager.fillLayer(player, layer.id(), pick)) continue;
                    OriginsServerNetwork.sendOriginRoll(player, layer, pick);
                }
                changed = true;
                rolled++;
            }
            if (!changed) continue;
            if (player == null) {
                ActionOnCallbackPower.fireChosen(target, false);
            } else {
                OriginManager.finishSelection(player, false);
            }
        }
        int finalRolled = rolled;
        ctx.getSource().sendSuccess(() -> Component.literal("Randomised " + finalRolled + " origin(s)"), true);
        return rolled;
    }

    private static Component originsOf(ServerPlayer player) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
        if (state == null || state.snapshot().isEmpty()) {
            return Component.literal("—").withStyle(ChatFormatting.GRAY);
        }
        MutableComponent out = Component.empty();
        boolean first = true;
        for (var entry : state.snapshot().entrySet()) {
            Origin origin = OriginRegistry.get(entry.getValue());
            if (origin == null || entry.getValue().equals(OriginRegistry.EMPTY_ID)) continue;
            if (!first) out.append(", ");
            out.append(origin.name());
            first = false;
        }
        return first ? Component.literal("—").withStyle(ChatFormatting.GRAY) : out;
    }
}
