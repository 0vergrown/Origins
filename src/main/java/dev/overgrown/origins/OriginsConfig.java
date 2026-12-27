package dev.overgrown.origins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class OriginsConfig {
    private static final String FILE = "origins.json";

    public static final List<String> GUI_THEMES = List.of("seasonal", "default", "rainbow", "hallow", "frigid", "gilded");

    public static final String DEFAULT_SELECTION_SCREEN = "origins:grid";
    public static final String DEFAULT_VIEW_SCREEN = "origins:classic";

    private record Data(String guiTheme, Optional<Boolean> seasonalGui, Optional<String> selectionScreen,
                        Optional<String> viewScreen) {
        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("gui_theme", "seasonal").forGetter(Data::guiTheme),
            Codec.BOOL.optionalFieldOf("seasonal_gui").forGetter(Data::seasonalGui),
            Codec.STRING.optionalFieldOf("selection_screen").forGetter(Data::selectionScreen),
            Codec.STRING.optionalFieldOf("view_screen").forGetter(Data::viewScreen)
        ).apply(i, Data::new));
    }

    private static String guiTheme = "seasonal";
    private static String selectionScreen = DEFAULT_SELECTION_SCREEN;
    private static String viewScreen = DEFAULT_VIEW_SCREEN;
    private static boolean loaded = false;

    private OriginsConfig() {}

    public static String guiTheme() {
        if (!loaded) load();
        return guiTheme;
    }

    public static void setGuiTheme(String value) {
        if (!loaded) load();
        String theme = normalize(value);
        if (theme.equals(guiTheme)) return;
        guiTheme = theme;
        write(path());
    }

    public static boolean seasonalGuiEnabled() {
        return "seasonal".equals(guiTheme());
    }

    public static String selectionScreen() {
        if (!loaded) load();
        return selectionScreen;
    }

    public static void setSelectionScreen(String value) {
        if (!loaded) load();
        String id = normalizeScreen(value, DEFAULT_SELECTION_SCREEN);
        if (id.equals(selectionScreen)) return;
        selectionScreen = id;
        write(path());
    }

    public static String viewScreen() {
        if (!loaded) load();
        return viewScreen;
    }

    public static void setViewScreen(String value) {
        if (!loaded) load();
        String id = normalizeScreen(value, DEFAULT_VIEW_SCREEN);
        if (id.equals(viewScreen)) return;
        viewScreen = id;
        write(path());
    }

    public static String normalizeScreen(@Nullable String raw, String fallback) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        ResourceLocation id = value.isEmpty() ? null
            : ResourceLocation.tryParse(value.indexOf(':') < 0 ? "origins:" + value : value);
        if (id != null) return id.toString();
        Origins.LOGGER.warn("[Origins] '{}' isn't a screen id, so {} is used.", raw, fallback);
        return fallback;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE);
    }

    private static synchronized void load() {
        if (loaded) return;
        Path path = path();
        try {
            if (Files.exists(path)) {
                Optional<Data> parsed = Data.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(Files.readString(path)))
                    .resultOrPartial(err -> Origins.LOGGER.warn("[Origins] Invalid {}: {}", FILE, err));
                Data data = parsed.orElse(new Data("seasonal", Optional.empty(), Optional.empty(), Optional.empty()));
                String theme = normalize(data.guiTheme());
                guiTheme = !"seasonal".equals(theme) ? theme
                    : (data.seasonalGui().orElse(true) ? "seasonal" : "default");
                selectionScreen = data.selectionScreen().map(id -> normalizeScreen(id, DEFAULT_SELECTION_SCREEN)).orElse(DEFAULT_SELECTION_SCREEN);
                viewScreen = data.viewScreen().map(id -> normalizeScreen(id, DEFAULT_VIEW_SCREEN)).orElse(DEFAULT_VIEW_SCREEN);
                if (parsed.isPresent() && (data.selectionScreen().isEmpty() || data.viewScreen().isEmpty())) write(path);
            } else {
                write(path);
            }
        } catch (Exception e) {
            Origins.LOGGER.warn("[Origins] Couldn't read {} ({}); using defaults.", FILE, e.toString());
        }
        loaded = true;
    }

    private static String normalize(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (GUI_THEMES.contains(v)) return v;
        Origins.LOGGER.warn("[Origins] Unknown gui_theme '{}' — using 'seasonal'. Valid: {}.",
            raw, String.join(", ", GUI_THEMES));
        return "seasonal";
    }

    private static void write(Path path) {
        try {
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Data.CODEC.encodeStart(JsonOps.INSTANCE, new Data(guiTheme, Optional.empty(), Optional.of(selectionScreen),
                Optional.of(viewScreen)))
                .resultOrPartial(err -> Origins.LOGGER.warn("[Origins] Couldn't encode default {} ({}).", FILE, err))
                .ifPresent(json -> {
                    try {
                        Files.writeString(path, GsonHelper.toStableString(json));
                    } catch (Exception e) {
                        Origins.LOGGER.warn("[Origins] Couldn't write default {} ({}).", FILE, e.toString());
                    }
                });
        } catch (Exception e) {
            Origins.LOGGER.warn("[Origins] Couldn't write default {} ({}).", FILE, e.toString());
        }
    }
}
