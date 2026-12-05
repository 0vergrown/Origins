package dev.overgrown.origins.client.config;

import dev.overgrown.origins.OriginsConfig;
import dev.overgrown.origins.client.screen.OriginScreens;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

@OnlyIn(Dist.CLIENT)
public final class OriginsConfigSection extends ConfigurationScreen.ConfigurationSectionScreen {

    public OriginsConfigSection(Screen parent, ModConfig.Type type, ModConfig modConfig, Component title) {
        super(parent, type, modConfig, title);
    }

    @Override
    protected @Nullable Element createStringValue(String key, Predicate<String> tester, Supplier<String> source,
                                                  Consumer<String> target) {
        return switch (key) {
            case "gui_theme" -> cycle(key, OriginsConfig.GUI_THEMES, source.get(),
                value -> Component.translatable("origins.config.gui_theme." + value), source, target);
            case "selection_screen" -> cycle(key, ids(OriginScreens.chooseScreens()),
                OriginsConfig.normalizeScreen(source.get()), value -> OriginScreens.chooseName(id(value)), source, target);
            case "view_screen" -> cycle(key, ids(OriginScreens.viewScreens()),
                OriginsConfig.normalizeScreen(source.get()), value -> OriginScreens.viewName(id(value)), source, target);
            default -> super.createStringValue(key, tester, source, target);
        };
    }

    private Element cycle(String key, List<String> values, String current, Function<String, Component> label,
                          Supplier<String> source, Consumer<String> target) {
        List<String> choices = new ArrayList<>(values);
        if (!choices.contains(current)) choices.add(0, current);
        return new Element(getTranslationComponent(key), getTooltipComponent(key, null),
            new OptionInstance<>(getTranslationKey(key), getTooltip(key, null), (caption, value) -> label.apply(value),
                new Custom<>(choices), current, newValue -> undoManager.add(v -> {
                    target.accept(v);
                    onChanged(key);
                }, newValue, v -> {
                    target.accept(v);
                    onChanged(key);
                }, source.get())));
    }

    private static List<String> ids(List<ResourceLocation> ids) {
        List<String> out = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            out.add(id.toString());
        }
        return out;
    }

    private static ResourceLocation id(String value) {
        ResourceLocation id = ResourceLocation.tryParse(OriginsConfig.normalizeScreen(value));
        return id == null ? OriginScreens.CLASSIC : id;
    }
}
