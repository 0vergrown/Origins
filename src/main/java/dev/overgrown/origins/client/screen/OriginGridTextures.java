package dev.overgrown.origins.client.screen;

import dev.overgrown.origins.client.Season;
import dev.overgrown.origins.origin.OriginLayer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

@Environment(EnvType.CLIENT)
public record OriginGridTextures(ResourceLocation background, ResourceLocation border,
                                 ResourceLocation slot, ResourceLocation slotSelected,
                                 ResourceLocation slotHovered, ResourceLocation slotSelectedHovered,
                                 ResourceLocation[] impacts, ResourceLocation[] impactsHovered,
                                 ResourceLocation random, ResourceLocation sort, ResourceLocation sortHovered) {

    private static final String[] IMPACT_FILES = {"none", "low", "medium", "high"};

    public ResourceLocation slot(boolean selected, boolean hovered) {
        if (selected) return hovered ? slotSelectedHovered : slotSelected;
        return hovered ? slotHovered : slot;
    }

    public ResourceLocation impact(int level, boolean hovered) {
        ResourceLocation[] set = hovered ? impactsHovered : impacts;
        return set[Math.max(0, Math.min(level, set.length - 1))];
    }

    public static OriginGridTextures resolve(@Nullable OriginLayer layer, Season season) {
        ResourceLocation[] impacts = new ResourceLocation[IMPACT_FILES.length];
        ResourceLocation[] impactsHovered = new ResourceLocation[IMPACT_FILES.length];
        for (int level = 0; level < IMPACT_FILES.length; level++) {
            impacts[level] = OriginGuiTextures.grid(layer, season, "impact/" + IMPACT_FILES[level] + ".png");
            impactsHovered[level] = OriginGuiTextures.grid(layer, season, "impact/" + IMPACT_FILES[level] + "_hovered.png");
        }
        return new OriginGridTextures(
            OriginGuiTextures.grid(layer, season, "background.png"),
            OriginGuiTextures.grid(layer, season, "border.png"),
            OriginGuiTextures.grid(layer, season, "slot.png"),
            OriginGuiTextures.grid(layer, season, "slot_selected.png"),
            OriginGuiTextures.grid(layer, season, "slot_hovered.png"),
            OriginGuiTextures.grid(layer, season, "slot_selected_hovered.png"),
            impacts,
            impactsHovered,
            OriginGuiTextures.grid(layer, season, "random.png"),
            OriginGuiTextures.grid(layer, season, "sort.png"),
            OriginGuiTextures.grid(layer, season, "sort_hovered.png"));
    }
}
