package dev.overgrown.origins.origin;

import dev.overgrown.apoli.PowerContainerAttachment;
import dev.overgrown.apoli.power.ApoliPowers;
import dev.overgrown.apoli.power.PowerContainer;
import dev.overgrown.apoli.power.PowerContainerImpl;
import dev.overgrown.apoli.condition.EntityCondition;
import dev.overgrown.apoli.condition.builtin.meta.AllOfMeta;
import dev.overgrown.apoli.condition.builtin.meta.AnyOfMeta;
import dev.overgrown.apoli.power.builtin.ActionOnCallbackPower;
import dev.overgrown.apoli.power.builtin.ModifyPlayerSpawnHandler;
import dev.overgrown.apoli.skill.SkillTrees;
import dev.overgrown.origins.condition.OriginCondition;
import dev.overgrown.origins.Origins;
import dev.overgrown.origins.OriginsWorldConfig;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import dev.overgrown.origins.network.OriginsServerNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class OriginManager {

    private static final int MAX_RECONCILE_PASSES = 8;
    private OriginManager() {}

    private static final String LAYER_SOURCE_PREFIX = "layer/";

    static ResourceLocation sourceFor(ResourceLocation layerId) {
        return ResourceLocation.fromNamespaceAndPath(layerId.getNamespace(), LAYER_SOURCE_PREFIX + layerId.getPath());
    }

    public static @org.jetbrains.annotations.Nullable ResourceLocation layerOfSource(ResourceLocation sourceId) {
        String path = sourceId.getPath();
        if (!path.startsWith(LAYER_SOURCE_PREFIX)) return null;
        return ResourceLocation.fromNamespaceAndPath(sourceId.getNamespace(),
            path.substring(LAYER_SOURCE_PREFIX.length()));
    }

    public static void chooseOrigin(ServerPlayer player, ResourceLocation layerId,
                                    ResourceLocation originId, boolean fromOrb) {
        if (fillLayer(player, layerId, originId)) finishSelection(player, fromOrb);
    }

    public static void giveOrigin(ServerPlayer player, ResourceLocation layerId, ResourceLocation originId) {
        if (!fillLayer(player, layerId, originId)) return;
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        if (state.isSelectingOrigin() && hasChosenAllLayers(player, state)) state.setSelectingOrigin(false);
    }

    public static boolean fillLayer(ServerPlayer player, ResourceLocation layerId, ResourceLocation originId) {
        OriginLayer layer = OriginLayers.get(layerId);
        Origin origin = OriginRegistry.get(originId);
        if (layer == null || origin == null) {
            Origins.LOGGER.warn("Cannot set origin {} on layer {}, one of them is not loaded", originId, layerId);
            return false;
        }
        if (layer.swappable()) {
            SwapManager.grantToPool(player, layerId, originId);
            return false;
        }
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        SwapManager.revokeSwapGrants(player, layerId);
        state.setOrigin(layerId, originId);
        state.setPinned(layerId, true);
        applyOriginPowers(player, layer, origin);
        reconcileLayers(player);
        broadcast(player);
        dev.overgrown.origins.advancement.OriginsCriteria.chose(player, layerId, originId);
        return true;
    }

    private static void broadcast(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server != null) OriginsServerNetwork.broadcastPlayerOrigins(server, player);
    }

    public static void finishSelection(ServerPlayer player, boolean fromOrb) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        if (!hasChosenAllLayers(player, state)) return;
        state.setSelectingOrigin(false);
        if (!state.selectionCompleted()) {
            state.markSelectionCompleted();
            ModifyPlayerSpawnHandler.teleportToModifiedSpawn(player);
        }
        ActionOnCallbackPower.fireChosen(player, fromOrb);
    }

    public static void removeOrigin(ServerPlayer player, ResourceLocation layerId) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
        if (state == null) return;
        OriginLayer target = OriginLayers.get(layerId);
        if (target != null && target.swappable()) {
            SwapManager.clearPool(player, layerId);
            return;
        }
        SwapManager.revokeSwapGrants(player, layerId);
        if (!state.hasOrigin(layerId)) return;
        PowerContainer container = PowerContainerAttachment.getOrCreate(player);
        if (container != null) container.removeAllFromSource(sourceFor(layerId));
        state.clearOrigin(layerId);
        reconcileLayers(player);
        broadcast(player);
    }

    public static boolean transferOrigin(ServerPlayer donor, ServerPlayer recipient,
                                         ResourceLocation fromLayer, ResourceLocation toLayer, boolean copy) {
        return transferOrigin(donor, recipient, fromLayer, toLayer, copy, null, null, false);
    }

    public static boolean transferOrigin(ServerPlayer donor, ServerPlayer recipient,
                                         ResourceLocation fromLayer, ResourceLocation toLayer, boolean copy,
                                         @Nullable OriginSelection selection,
                                         @Nullable ResourceLocation explicitOrigin, boolean random) {
        OriginLayer destination = OriginLayers.get(toLayer);
        if (destination == null) return false;

        List<ResourceLocation> candidates = explicitOrigin != null
            ? List.of(explicitOrigin)
            : selectableOrigins(donor, fromLayer, selection);
        if (candidates.isEmpty()) return false;

        List<ResourceLocation> moving;
        if (explicitOrigin == null && effectiveSelection(fromLayer, selection) == OriginSelection.ALL) {
            moving = candidates;
        } else if (random && candidates.size() > 1) {
            moving = List.of(candidates.get(donor.getRandom().nextInt(candidates.size())));
        } else {
            moving = List.of(candidates.get(0));
        }

        boolean any = false;
        for (ResourceLocation originId : moving) {
            if (OriginRegistry.get(originId) == null || originId.equals(OriginRegistry.EMPTY_ID)) continue;
            if (destination.swappable()) {
                if (!SwapManager.grantToPool(recipient, toLayer, originId)) continue;
            } else {
                giveOrigin(recipient, toLayer, originId);
            }
            any = true;
            if (donor != recipient) copyResources(donor, recipient, originId);
            if (copy || (donor == recipient && fromLayer.equals(toLayer))) continue;
            takeFromDonor(donor, fromLayer, originId);
        }
        return any;
    }

    private static OriginSelection effectiveSelection(ResourceLocation fromLayer, @Nullable OriginSelection selection) {
        if (selection != null) return selection;
        OriginLayer layer = OriginLayers.get(fromLayer);
        return layer != null && layer.swappable() ? OriginSelection.POOL : OriginSelection.MAIN;
    }

    public static List<ResourceLocation> selectableOrigins(ServerPlayer donor, ResourceLocation fromLayer,
                                                           @Nullable OriginSelection selection) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(donor);
        if (state == null) return List.of();
        OriginSelection mode = effectiveSelection(fromLayer, selection);
        List<ResourceLocation> out = new ArrayList<>();
        if (mode == OriginSelection.MAIN || mode == OriginSelection.ALL) {
            addLive(out, state.getOrigin(fromLayer));
        }
        if (mode == OriginSelection.ACTIVE) {
            OriginLayer layer = OriginLayers.get(fromLayer);
            ResourceLocation targetLayer = layer != null && layer.swappable()
                ? SwapManager.resolveTarget(fromLayer)
                : fromLayer;
            if (targetLayer != null) addLive(out, SwapManager.activeOrigin(donor, targetLayer));
        }
        if (mode == OriginSelection.POOL || mode == OriginSelection.ALL) {
            for (ResourceLocation id : SwapManager.grantedPoolOf(donor, fromLayer)) addLive(out, id);
        }
        return out;
    }

    private static void addLive(List<ResourceLocation> out, @Nullable ResourceLocation originId) {
        if (originId == null || originId.equals(OriginRegistry.EMPTY_ID)) return;
        if (OriginRegistry.get(originId) == null || out.contains(originId)) return;
        out.add(originId);
    }

    public static boolean upgradeOrigin(ServerPlayer player, ResourceLocation layerId, ResourceLocation originId) {
        OriginLayer layer = OriginLayers.get(layerId);
        Origin origin = OriginRegistry.get(originId);
        if (layer == null || origin == null || layer.swappable()) return false;
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        if (originId.equals(state.getOrigin(layerId))) return false;
        state.setOrigin(layerId, originId);
        state.setPinned(layerId, true);
        applyOriginPowers(player, layer, origin);
        reconcileLayers(player);
        broadcast(player);
        return true;
    }

    public static boolean upgradePooledOrigin(ServerPlayer player, ResourceLocation swapLayerId,
                                              ResourceLocation fromOriginId, ResourceLocation toOriginId) {
        if (OriginRegistry.get(toOriginId) == null) return false;
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
        if (state == null || state.poolOf(swapLayerId).contains(toOriginId)) return false;
        if (!SwapManager.grantToPool(player, swapLayerId, toOriginId)) return false;
        SwapManager.revokeFromPool(player, swapLayerId, fromOriginId);
        return true;
    }

    private static void copyResources(ServerPlayer donor, ServerPlayer recipient, ResourceLocation originId) {
        Origin origin = OriginRegistry.get(originId);
        if (origin == null) return;
        if (!(PowerContainerAttachment.get(donor) instanceof PowerContainerImpl source)) return;
        if (!(PowerContainerAttachment.getOrCreate(recipient) instanceof PowerContainerImpl target)) return;
        for (ResourceLocation powerId : origin.powers()) {
            copyPowerResources(source, target, powerId);
            Set<ResourceLocation> nested = dev.overgrown.apoli.power.PowerSources.powersOf(powerId);
            if (nested == null) continue;
            for (ResourceLocation sub : nested) copyPowerResources(source, target, sub);
        }
    }

    private static void copyPowerResources(PowerContainerImpl source, PowerContainerImpl target,
                                           ResourceLocation powerId) {
        if (!source.hasPower(powerId) || !target.hasPower(powerId)) return;
        double single = source.getAuxDoubleOr(powerId, Double.NaN);
        if (!Double.isNaN(single)) target.setAuxDouble(powerId, single);
        double[] table = source.getAuxDoubles(powerId);
        if (table != null) target.setAuxDoubles(powerId, table.clone());
    }

    private static void takeFromDonor(ServerPlayer donor, ResourceLocation fromLayer, ResourceLocation originId) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(donor);
        if (state == null) return;
        if (originId.equals(state.getOrigin(fromLayer))) {
            removeOrigin(donor, fromLayer);
        } else {
            SwapManager.revokeFromAnyPool(donor, fromLayer, originId);
        }
    }

    public static void reapplyAll(ServerPlayer player) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        PowerContainer container = PowerContainerAttachment.getOrCreate(player);
        for (var entry : state.snapshot().entrySet()) {
            if (OriginsWorldConfig.blocks(entry.getKey(), entry.getValue())) {
                if (container != null) container.removeAllFromSource(sourceFor(entry.getKey()));
                continue;
            }
            OriginLayer layer = OriginLayers.get(entry.getKey());
            if (layer == null) continue;
            if (layer.swappable()) {
                demoteSwappableLayerRecord(player, state, container, layer, entry.getValue());
                continue;
            }
            Origin origin = OriginRegistry.get(entry.getValue());
            if (origin == null) continue;
            refreshOriginPowers(player, layer, origin);
        }
        SwapManager.reconcileAll(player);
        reconcileLayers(player);
        dev.overgrown.origins.advancement.OriginsCriteria.refresh(player);
    }

    private static void demoteSwappableLayerRecord(ServerPlayer player, PlayerOriginsImpl state,
                                                   PowerContainer container, OriginLayer layer,
                                                   ResourceLocation originId) {
        if (container != null) container.removeAllFromSource(sourceFor(layer.id()));
        state.clearOrigin(layer.id());
        SwapManager.grantToPool(player, layer.id(), originId);
        Origins.LOGGER.info("[Origins] {} had {} recorded as a chosen origin on swappable layer {}; "
            + "its powers were revoked and the origin moved into that layer's swap pool.",
            player.getName().getString(), originId, layer.id());
    }

    public static boolean checkAutoChoosingLayers(ServerPlayer player, boolean includeDefaults) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        boolean chose = false;
        for (OriginLayer layer : OriginLayers.enabledOrdered()) {
            if (layer.swappable()) continue;
            if (state.hasOrigin(layer.id())) continue;
            if (!dependenciesSettled(player, state, layer)) continue;
            ResourceLocation pick = autoPick(player, layer, includeDefaults);
            if (pick == null) continue;
            Origin origin = OriginRegistry.get(pick);
            if (origin == null) continue;
            SwapManager.revokeSwapGrants(player, layer.id());
            state.setOrigin(layer.id(), pick);
            applyOriginPowers(player, layer, origin);
            dev.overgrown.origins.advancement.OriginsCriteria.chose(player, layer.id(), pick);
            chose = true;
        }
        return chose;
    }

    public static void openChoice(ServerPlayer player, PlayerOriginsImpl state, OriginLayer layer, boolean fromOrb) {
        if (dev.overgrown.apoli.compat.FakePlayers.isBot(player)) {
            state.setSelectingOrigin(false);
            return;
        }
        state.setSelectingOrigin(true);
        OriginsServerNetwork.openChooseScreen(player, layer, fromOrb);
    }

    private static boolean dependenciesSettled(Player player, PlayerOriginsImpl state, OriginLayer layer) {
        Set<ResourceLocation> deps = new HashSet<>();
        boolean[] anyLayer = {false};
        for (ConditionedOrigin co : layer.conditionedOrigins()) {
            if (co.condition() != null) collectLayerDeps(co.condition(), deps, anyLayer);
        }
        if (anyLayer[0]) {
            for (OriginLayer other : OriginLayers.enabledOrdered()) {
                if (other.id().equals(layer.id())) continue;
                if (!settled(player, state, other)) return false;
            }
            return true;
        }
        for (ResourceLocation depId : deps) {
            if (depId.equals(layer.id())) continue;
            OriginLayer dep = OriginLayers.get(depId);
            if (dep == null || !dep.enabled()) continue;
            if (!settled(player, state, dep)) return false;
        }
        return true;
    }

    private static boolean settled(Player player, PlayerOriginsImpl state, OriginLayer layer) {
        return state.hasOrigin(layer.id()) || !hasChoosableOrigins(player, layer);
    }

    private static void collectLayerDeps(EntityCondition condition, Set<ResourceLocation> out, boolean[] anyLayer) {
        Object cfg = condition.config();
        if (cfg instanceof OriginCondition.Cfg originCfg) {
            originCfg.layer().ifPresentOrElse(out::add, () -> anyLayer[0] = true);
            return;
        }
        if (cfg instanceof AllOfMeta.Cfg<?> allOf) {
            for (Object nested : allOf.conditions()) {
                if (nested instanceof EntityCondition ec) collectLayerDeps(ec, out, anyLayer);
            }
            return;
        }
        if (cfg instanceof AnyOfMeta.Cfg<?> anyOf) {
            for (Object nested : anyOf.conditions()) {
                if (nested instanceof EntityCondition ec) collectLayerDeps(ec, out, anyLayer);
            }
        }
    }

    private static ResourceLocation autoPick(Player player, OriginLayer layer, boolean includeDefaults) {
        if (layer.autoChooseIfNoChoice()) {
            ResourceLocation onlyChoosable = null;
            ResourceLocation onlyAvailable = null;
            int choosable = 0;
            int available = 0;
            for (ResourceLocation id : layer.availableOrigins(player)) {
                Origin origin = OriginRegistry.get(id);
                if (origin == null) continue;
                if (!availableTo(player, layer.id(), id)) continue;
                if (++available == 1) onlyAvailable = id;
                if (origin.choosable() && ++choosable == 1) onlyChoosable = id;
            }
            if (choosable == 1) return onlyChoosable;
            if (choosable == 0 && available == 1) return onlyAvailable;
        }
        return includeDefaults ? defaultOriginFor(player, layer) : null;
    }

    private static @Nullable ResourceLocation defaultOriginFor(Player player, OriginLayer layer) {
        ResourceLocation id = layer.defaultOrigin();
        if (id == null || id.equals(OriginRegistry.EMPTY_ID) || OriginRegistry.get(id) == null) return null;
        if (OriginsWorldConfig.blocks(layer.id(), id) || !availableTo(player, layer.id(), id)) return null;
        return id;
    }

    private static boolean redriveDerivedLayers(Player player) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
        if (state == null) return false;
        boolean changed = false;
        for (ResourceLocation layerId : List.copyOf(state.snapshot().keySet())) {
            if (!state.hasOrigin(layerId)) continue;
            OriginLayer layer = OriginLayers.get(layerId);
            if (layer == null || layer.swappable() || !layer.revalidate()) continue;
            ResourceLocation held = state.getOrigin(layerId);
            if (held == null) continue;
            if (state.isPinned(layerId)) {
                if (layer.allOrigins().contains(held)) continue;
                state.setPinned(layerId, false);
            }
            List<ResourceLocation> available = layer.availableOrigins(player);
            if (available.contains(held)) continue;
            ResourceLocation replacement = derivedReplacement(player, layer, available);
            if (replacement == null || replacement.equals(held)) {
                Origins.LOGGER.debug("[Origins] Layer {} offers {} no replacement for {}; keeping it.",
                    layerId, player.getName().getString(), held);
                continue;
            }
            Origin origin = OriginRegistry.get(replacement);
            if (origin == null) continue;
            if (player instanceof ServerPlayer serverPlayer) SwapManager.revokeSwapGrants(serverPlayer, layerId);
            state.setOrigin(layerId, replacement);
            applyOriginPowers(player, layer, origin);
            changed = true;
        }
        return changed;
    }

    private static ResourceLocation derivedReplacement(Player player, OriginLayer layer, List<ResourceLocation> available) {
        ResourceLocation only = null;
        int count = 0;
        for (ResourceLocation id : available) {
            if (OriginRegistry.get(id) == null) continue;
            if (!availableTo(player, layer.id(), id)) continue;
            if (++count > 1) break;
            only = id;
        }
        if (count == 1) return only;
        ResourceLocation fallback = layer.defaultOrigin();
        return fallback != null && OriginRegistry.get(fallback) != null ? fallback : null;
    }

    public static void reconcileLayers(ServerPlayer player) {
        for (int pass = 0; pass < MAX_RECONCILE_PASSES; pass++) {
            boolean redriven = redriveDerivedLayers(player);
            boolean chose = checkAutoChoosingLayers(player, false);
            if (!redriven && !chose) {
                SwapManager.revalidate(player);
                SkillTrees.refresh(player);
                refreshClaims(player);
                return;
            }
        }
        SkillTrees.refresh(player);
        refreshClaims(player);
        Origins.LOGGER.warn("[Origins] Layer conditions for {} did not settle after {} passes; "
            + "check for origin layers whose conditions depend on each other in a cycle.",
            player.getName().getString(), MAX_RECONCILE_PASSES);
    }

    static void refreshOriginPowers(LivingEntity entity, OriginLayer layer, Origin origin) {
        applyOriginPowers(entity, layer, origin);
        PowerContainer container = PowerContainerAttachment.getOrCreate(entity);
        if (container == null) return;
        for (ResourceLocation powerId : origin.powers()) {
            if (ApoliPowers.get(powerId) == null) container.removeAllFromSource(powerId);
        }
    }

    static void applyOriginPowers(LivingEntity entity, OriginLayer layer, Origin origin) {
        PowerContainer container = PowerContainerAttachment.getOrCreate(entity);
        if (container == null) return;
        ResourceLocation source = sourceFor(layer.id());
        Set<ResourceLocation> desired = new HashSet<>(origin.powers());
        Set<ResourceLocation> current = new HashSet<>();
        for (ResourceLocation power : container.allPowers()) {
            if (container.sourcesOf(power).contains(source)) current.add(power);
        }
        for (ResourceLocation power : current) {
            if (desired.contains(power)) continue;
            container.removePower(power, source);
            if (!holds(entity, layer, origin)) return;
        }
        for (ResourceLocation power : origin.powers()) {
            if (current.contains(power)) continue;
            container.addPower(power, source);
            if (!holds(entity, layer, origin)) return;
        }
    }

    private static boolean holds(LivingEntity entity, OriginLayer layer, Origin origin) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(entity);
        return state != null && origin.id().equals(state.getOrigin(layer.id()));
    }

    public static void refreshClaims(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
        Map<ResourceLocation, Set<ResourceLocation>> held = new HashMap<>();
        if (state != null) {
            state.snapshot().forEach((layerId, originId) -> {
                if (originId == null || originId.equals(OriginRegistry.EMPTY_ID)) return;
                held.computeIfAbsent(layerId, key -> new HashSet<>()).add(originId);
            });
            state.poolSnapshot().forEach((layerId, origins) -> {
                if (origins.isEmpty()) return;
                held.computeIfAbsent(layerId, key -> new HashSet<>()).addAll(origins);
            });
        }
        if (!OriginClaims.get(server).refresh(player.getUUID(), held)) return;
        OriginsServerNetwork.broadcastOriginCaps(server);
    }

    @FunctionalInterface
    public interface OriginHolding {
        boolean holds(Player player, ResourceLocation layerId, ResourceLocation originId);
    }

    private static OriginHolding clientHolding = (player, layerId, originId) -> false;

    public static void setClientHolding(OriginHolding lookup) {
        clientHolding = lookup;
    }

    public static boolean availableTo(Player player, ResourceLocation layerId, ResourceLocation originId) {
        if (!OriginCaps.isFull(layerId, originId)) return true;
        if (player.level().isClientSide()) return clientHolding.holds(player, layerId, originId);
        PlayerOriginsImpl state = PlayerOriginsAttachment.get(player);
        if (state == null) return false;
        if (originId.equals(state.getOrigin(layerId))) return true;
        return SwapManager.grantedPoolOf(player, layerId).contains(originId);
    }

    public static boolean hasChosenAllLayers(Player player, PlayerOriginsImpl state) {
        return firstUnchosenLayer(player, state) == null;
    }

    public static void clearAllLayers(ServerPlayer player) {
        PlayerOriginsImpl state = PlayerOriginsAttachment.getOrCreate(player);
        PowerContainer container = PowerContainerAttachment.getOrCreate(player);
        SwapManager.revokeAllSwaps(player);
        for (ResourceLocation layerId : state.snapshot().keySet()) {
            if (container != null) container.removeAllFromSource(sourceFor(layerId));
            state.clearOrigin(layerId);
        }
        reconcileLayers(player);
    }

    public static OriginLayer promptLayer(Player player, PlayerOriginsImpl state) {
        OriginLayer unchosen = firstUnchosenLayer(player, state);
        if (unchosen != null) return unchosen;
        for (OriginLayer layer : OriginLayers.enabledFor(player)) {
            if (hasChoosableOrigins(player, layer)) return layer;
        }
        return null;
    }

    public static OriginLayer firstUnchosenLayer(Player player, PlayerOriginsImpl state) {
        for (OriginLayer layer : OriginLayers.enabledFor(player)) {
            if (!hasChoosableOrigins(player, layer)) continue;
            if (!state.hasOrigin(layer.id())) return layer;
        }
        return null;
    }

    public static boolean hasChoosableOrigins(Player player, OriginLayer layer) {
        if (layer.swappable()) return false;
        boolean randomRollsUnchoosable = layer.allowRandom() && layer.randomAllowsUnchoosable();
        for (ResourceLocation id : layer.availableOrigins(player)) {
            Origin origin = OriginRegistry.get(id);
            if (origin == null) continue;
            if (!availableTo(player, layer.id(), id)) continue;
            if (origin.choosable() || randomRollsUnchoosable) return true;
        }
        return false;
    }
}
