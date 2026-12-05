package dev.overgrown.origins.client.screen;

import dev.overgrown.origins.Origins;
import dev.overgrown.origins.OriginsConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Environment(EnvType.CLIENT)
public final class OriginScreens {

    public static final ResourceLocation CLASSIC = Origins.id("classic");
    public static final ResourceLocation GRID = Origins.id("grid");

    private static final Map<ResourceLocation, Entry<ChooseFactory>> CHOOSE = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Entry<ViewFactory>> VIEW = new LinkedHashMap<>();

    static {
        registerChoose(CLASSIC, Component.translatable("origins.screen_layout.classic"), ChooseOriginScreen::new);
        registerChoose(GRID, Component.translatable("origins.screen_layout.grid"), ChooseOriginGridScreen::new);
        registerView(CLASSIC, Component.translatable("origins.screen_layout.classic"), ViewOriginScreen::new);
    }

    private OriginScreens() {}

    public static synchronized void registerChoose(ResourceLocation id, Component name, ChooseFactory factory) {
        Entry<ChooseFactory> entry = new Entry<>(Objects.requireNonNull(name, "name"), Objects.requireNonNull(factory, "factory"));
        if (CHOOSE.put(Objects.requireNonNull(id, "id"), entry) != null) {
            Origins.LOGGER.info("[Origins] The choose screen {} was registered again; the newer factory replaces the older one.", id);
        }
    }

    public static synchronized void registerView(ResourceLocation id, Component name, ViewFactory factory) {
        Entry<ViewFactory> entry = new Entry<>(Objects.requireNonNull(name, "name"), Objects.requireNonNull(factory, "factory"));
        if (VIEW.put(Objects.requireNonNull(id, "id"), entry) != null) {
            Origins.LOGGER.info("[Origins] The view screen {} was registered again; the newer factory replaces the older one.", id);
        }
    }

    public static synchronized List<ResourceLocation> chooseScreens() {
        return List.copyOf(CHOOSE.keySet());
    }

    public static synchronized List<ResourceLocation> viewScreens() {
        return List.copyOf(VIEW.keySet());
    }

    public static synchronized Component chooseName(ResourceLocation id) {
        Entry<ChooseFactory> entry = CHOOSE.get(id);
        return entry == null ? Component.literal(String.valueOf(id)) : entry.name();
    }

    public static synchronized Component viewName(ResourceLocation id) {
        Entry<ViewFactory> entry = VIEW.get(id);
        return entry == null ? Component.literal(String.valueOf(id)) : entry.name();
    }

    public static synchronized ResourceLocation activeChoose() {
        ResourceLocation id = ResourceLocation.tryParse(OriginsConfig.selectionScreen());
        return id != null && CHOOSE.containsKey(id) ? id : CLASSIC;
    }

    public static synchronized ResourceLocation activeView() {
        ResourceLocation id = ResourceLocation.tryParse(OriginsConfig.viewScreen());
        return id != null && VIEW.containsKey(id) ? id : CLASSIC;
    }

    public static Screen choose(OriginSelection selection) {
        ResourceLocation id;
        ChooseFactory factory;
        synchronized (OriginScreens.class) {
            id = activeChoose();
            factory = CHOOSE.get(id).factory();
        }
        try {
            return Objects.requireNonNull(factory.create(selection), "the factory returned no screen");
        } catch (RuntimeException e) {
            Origins.LOGGER.error("[Origins] The choose screen {} couldn't open, so the classic one opens instead.", id, e);
            return new ChooseOriginScreen(selection);
        }
    }

    public static Screen view() {
        ResourceLocation id;
        ViewFactory factory;
        synchronized (OriginScreens.class) {
            id = activeView();
            factory = VIEW.get(id).factory();
        }
        try {
            return Objects.requireNonNull(factory.create(), "the factory returned no screen");
        } catch (RuntimeException e) {
            Origins.LOGGER.error("[Origins] The view screen {} couldn't open, so the classic one opens instead.", id, e);
            return new ViewOriginScreen();
        }
    }

    public static void openChoose(OriginSelection selection) {
        Minecraft.getInstance().setScreen(choose(selection));
    }

    public static void openView() {
        Minecraft.getInstance().setScreen(view());
    }

    public static boolean isChoosing(@Nullable Screen screen) {
        return screen instanceof ChoosingScreen;
    }

    @FunctionalInterface
    public interface ChooseFactory {
        Screen create(OriginSelection selection);
    }

    @FunctionalInterface
    public interface ViewFactory {
        Screen create();
    }

    private record Entry<F>(Component name, F factory) {}
}
