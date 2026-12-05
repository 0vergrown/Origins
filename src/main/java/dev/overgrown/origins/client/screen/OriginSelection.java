package dev.overgrown.origins.client.screen;

import dev.overgrown.apoli.data.IconData;
import dev.overgrown.origins.Origins;
import dev.overgrown.origins.item.OriginsItems;
import dev.overgrown.origins.network.OriginsClientNetwork;
import dev.overgrown.origins.origin.Impact;
import dev.overgrown.origins.origin.Origin;
import dev.overgrown.origins.origin.OriginLayer;
import dev.overgrown.origins.origin.OriginManager;
import dev.overgrown.origins.origin.OriginRegistry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Environment(EnvType.CLIENT)
public final class OriginSelection {

    public static final ResourceLocation RANDOM = Origins.id("random");

    public static final Comparator<Origin> DEFAULT_ORDER = Comparator
        .comparingInt((Origin origin) -> origin.impact().level())
        .thenComparingInt(Origin::order);

    private final List<OriginLayer> layers;
    private final int layerIndex;
    private final boolean dirtBackground;
    private final boolean fromOrb;
    private final List<Origin> origins;
    private final boolean randomAllowed;
    private @Nullable Origin random;

    private OriginSelection(List<OriginLayer> layers, int layerIndex, boolean dirtBackground, boolean fromOrb) {
        if (layers.isEmpty()) throw new IllegalArgumentException("An origin selection needs at least one layer");
        this.layers = List.copyOf(layers);
        this.layerIndex = Math.max(0, Math.min(layerIndex, this.layers.size() - 1));
        this.dirtBackground = dirtBackground;
        this.fromOrb = fromOrb;
        OriginLayer layer = this.layers.get(this.layerIndex);
        Player player = Minecraft.getInstance().player;
        List<Origin> found = new ArrayList<>();
        if (player != null) {
            for (ResourceLocation id : layer.availableOrigins(player)) {
                Origin origin = OriginRegistry.get(id);
                if (origin != null && origin.choosable() && OriginManager.availableTo(player, layer.id(), id)) {
                    found.add(origin);
                }
            }
        }
        found.sort(DEFAULT_ORDER);
        this.origins = Collections.unmodifiableList(found);
        this.randomAllowed = player != null && layer.allowRandom()
            && (!found.isEmpty() || layer.randomAllowsUnchoosable() && !layer.availableOrigins(player).isEmpty());
    }

    public static OriginSelection of(OriginLayer layer, boolean fromOrb) {
        return new OriginSelection(List.of(layer), 0, false, fromOrb);
    }

    public static OriginSelection of(List<OriginLayer> layers, int layerIndex, boolean dirtBackground, boolean fromOrb) {
        return new OriginSelection(layers, layerIndex, dirtBackground, fromOrb);
    }

    public OriginLayer layer() {
        return layers.get(layerIndex);
    }

    public List<OriginLayer> layers() {
        return layers;
    }

    public int layerIndex() {
        return layerIndex;
    }

    public boolean dirtBackground() {
        return dirtBackground;
    }

    public boolean fromOrb() {
        return fromOrb;
    }

    public List<Origin> origins() {
        return origins;
    }

    public boolean allowsRandom() {
        return randomAllowed;
    }

    public int size() {
        return origins.size() + (randomAllowed ? 1 : 0);
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    public Origin get(int index) {
        if (randomAllowed && index == origins.size()) return random();
        return origins.get(index);
    }

    public Origin random() {
        if (random == null) {
            random = new Origin(RANDOM, Collections.emptyList(), IconData.ofItem(new ItemStack(OriginsItems.ORB_OF_ORIGIN)),
                Impact.NONE, -1, Integer.MAX_VALUE, false, true, Optional.empty(), Optional.empty());
        }
        return random;
    }

    public boolean isRandom(@Nullable Origin origin) {
        return origin != null && (origin == random || RANDOM.equals(origin.id()));
    }

    public List<Component> randomNames() {
        List<Component> names = new ArrayList<>(origins.size());
        for (Origin origin : origins) {
            names.add(origin.name());
        }
        return names;
    }

    public Component title() {
        OriginLayer layer = layer();
        return layer.chooseTitleKey().isEmpty()
            ? Component.translatable("origins.gui.choose_origin.title", layer.name())
            : layer.chooseTitle();
    }

    public void choose(Origin origin) {
        OriginsClientNetwork.sendChoose(layer().id(), isRandom(origin) ? RANDOM : origin.id(), fromOrb);
        Minecraft.getInstance().setScreen(
            new WaitForNextLayerScreen(new ArrayList<>(layers), layerIndex, dirtBackground, fromOrb));
    }
}
