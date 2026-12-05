package dev.overgrown.origins.badge;

import dev.overgrown.apoli.condition.context.ItemCtx;
import dev.overgrown.apoli.power.ApoliIds;
import dev.overgrown.apoli.power.ApoliPowers;
import dev.overgrown.apoli.power.Power;
import dev.overgrown.apoli.power.builtin.ModifyCraftingPower;
import dev.overgrown.apoli.power.builtin.MultiplePower;
import dev.overgrown.apoli.recipe.ApoliPowerRecipes;
import dev.overgrown.origins.origin.Origin;
import dev.overgrown.origins.origin.OriginRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CraftingModifiers {
    static final CraftingModifiers NONE = new CraftingModifiers(null, Map.of());

    private final ServerLevel level;
    private final Map<ResourceLocation, List<ModifyCraftingPower.Config>> byPower;

    private CraftingModifiers(ServerLevel level, Map<ResourceLocation, List<ModifyCraftingPower.Config>> byPower) {
        this.level = level;
        this.byPower = byPower;
    }

    static CraftingModifiers of(MinecraftServer server) {
        if (!ApoliPowers.anyOfType(ApoliIds.MODIFY_CRAFTING)) return NONE;
        ServerLevel level = server.overworld();
        if (level == null) return NONE;
        Map<ResourceLocation, List<ModifyCraftingPower.Config>> byPower = new HashMap<>();
        for (Origin origin : OriginRegistry.all()) group(origin.powers(), byPower);
        for (ResourceLocation id : ApoliPowers.view().keySet()) {
            if (!byPower.containsKey(id) && !ApoliPowers.isSubPower(id)) group(List.of(id), byPower);
        }
        return byPower.isEmpty() ? NONE : new CraftingModifiers(level, byPower);
    }

    private static void group(List<ResourceLocation> roots, Map<ResourceLocation, List<ModifyCraftingPower.Config>> byPower) {
        List<ResourceLocation> members = new ArrayList<>();
        List<ModifyCraftingPower.Config> configs = new ArrayList<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (ResourceLocation root : roots) walk(root, members, configs, seen);
        if (configs.isEmpty()) return;
        List<ModifyCraftingPower.Config> shared = List.copyOf(configs);
        for (ResourceLocation member : members) byPower.putIfAbsent(member, shared);
    }

    private static void walk(ResourceLocation id, List<ResourceLocation> members,
                             List<ModifyCraftingPower.Config> configs, Set<ResourceLocation> seen) {
        if (!seen.add(id)) return;
        Power power = ApoliPowers.get(id);
        if (power == null) return;
        members.add(id);
        if (power.config() instanceof ModifyCraftingPower.Config cfg) {
            if (cfg.result().isPresent() || cfg.itemAction().isPresent()) configs.add(cfg);
        } else if (power.config() instanceof MultiplePower.Cfg multiple) {
            for (ResourceLocation sub : multiple.subPowerIds()) walk(sub, members, configs, seen);
        }
    }

    CraftingRecipeBadge apply(ResourceLocation powerId, CraftingRecipeBadge badge) {
        if (badge.output().isEmpty()) return badge;
        List<ModifyCraftingPower.Config> configs = byPower.get(powerId);
        if (configs == null) return badge;
        ResourceLocation recipeId = badge.recipe()
            .flatMap(source -> source.left())
            .map(ApoliPowerRecipes::declaredId)
            .orElse(null);
        ItemStack result = badge.output();
        boolean changed = false;
        for (ModifyCraftingPower.Config cfg : configs) {
            if (cfg.recipe().isPresent() && !cfg.recipe().get().equals(recipeId)) continue;
            try {
                if (cfg.itemCondition().isPresent() && !cfg.itemCondition().get().test(new ItemCtx(result, level, null))) continue;
                ItemStack next = cfg.result().isPresent() ? cfg.result().get().stack().copy() : result.copy();
                if (cfg.itemAction().isPresent()) cfg.itemAction().get().run(new ItemCtx(next, level, null));
                result = next;
                changed = true;
            } catch (RuntimeException e) {
                BadgeManager.warnOnce("Could not preview modify_crafting on a crafting_recipe badge of power " + powerId + ": " + e);
            }
        }
        return changed && !result.isEmpty() ? badge.withOutput(result) : badge;
    }
}
