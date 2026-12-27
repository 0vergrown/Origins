package dev.overgrown.origins;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class OriginsConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final String DEFAULT_SELECTION_SCREEN = "origins:grid";
    public static final String DEFAULT_VIEW_SCREEN = "origins:classic";

    private static final ModConfigSpec.BooleanValue SEASONAL_GUI = BUILDER
        .comment("Legacy toggle for the seasonal Origins GUI / Orb theme. Only applies when gui_theme = seasonal;",
                 "set gui_theme instead. false here forces the default texture.")
        .translation("origins.config.seasonal_gui")
        .define("seasonal_gui", true);

    public static final List<String> GUI_THEMES = List.of("seasonal", "default", "rainbow", "hallow", "frigid", "gilded");

    private static final ModConfigSpec.ConfigValue<String> GUI_THEME = BUILDER
        .comment("Origins GUI / Orb of Origin texture theme:",
                 "  seasonal  = auto by date (June rainbow, October hallow, Dec 24-26 frigid, else default),",
                 "  default  /  rainbow  /  hallow  /  frigid  /  gilded  = always that texture.")
        .translation("origins.config.gui_theme")
        .define("gui_theme", "seasonal", value -> value instanceof String theme && GUI_THEMES.contains(theme));

    private static final ModConfigSpec.ConfigValue<String> SELECTION_SCREEN = BUILDER
        .comment("Layout of the screen for choosing an origin.",
                 "  origins:classic  = one origin at a time with arrows,",
                 "  origins:grid  = every origin of the layer in a grid beside its details.",
                 "Other mods can add more layouts.")
        .translation("origins.config.selection_screen")
        .define("selection_screen", DEFAULT_SELECTION_SCREEN, value -> value instanceof String id && validScreen(id));

    private static final ModConfigSpec.ConfigValue<String> VIEW_SCREEN = BUILDER
        .comment("Screen that opens when you look at your origins. origins:classic is built in; other mods can add more.")
        .translation("origins.config.view_screen")
        .define("view_screen", DEFAULT_VIEW_SCREEN, value -> value instanceof String id && validScreen(id));

    public static final ModConfigSpec SPEC = BUILDER.build();

    private OriginsConfig() {}

    public static String guiTheme() {

        if (!SPEC.isLoaded()) return "seasonal";
        String theme = GUI_THEME.get();

        if (!"seasonal".equals(theme)) return theme;
        return SEASONAL_GUI.get() ? "seasonal" : "default";
    }

    public static boolean seasonalGuiEnabled() {
        return "seasonal".equals(guiTheme());
    }

    public static String selectionScreen() {
        return SPEC.isLoaded() ? normalizeScreen(SELECTION_SCREEN.get(), DEFAULT_SELECTION_SCREEN) : DEFAULT_SELECTION_SCREEN;
    }

    public static String viewScreen() {
        return SPEC.isLoaded() ? normalizeScreen(VIEW_SCREEN.get(), DEFAULT_VIEW_SCREEN) : DEFAULT_VIEW_SCREEN;
    }

    public static String normalizeScreen(@Nullable String raw, String fallback) {
        ResourceLocation id = parseScreen(raw);
        return id == null ? fallback : id.toString();
    }

    private static boolean validScreen(String raw) {
        return parseScreen(raw) != null;
    }

    private static @Nullable ResourceLocation parseScreen(@Nullable String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return null;
        return ResourceLocation.tryParse(value.indexOf(':') < 0 ? "origins:" + value : value);
    }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SPEC);
    }
}
