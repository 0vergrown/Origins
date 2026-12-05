package dev.overgrown.origins.client.config;

import dev.overgrown.origins.OriginsConfig;
import dev.overgrown.origins.client.screen.OriginScreens;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

@Environment(EnvType.CLIENT)
public class OriginsConfigScreen extends Screen {

    private static final int WIDGET_WIDTH = 260;

    @Nullable
    private final Screen parent;

    public OriginsConfigScreen(@Nullable Screen parent) {
        super(Component.translatable("origins.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = this.width / 2 - WIDGET_WIDTH / 2;
        int y = Math.max(50, this.height / 2 - 30);

        this.addRenderableWidget(CycleButton.<String>builder(OriginsConfigScreen::themeLabel)
            .withValues(OriginsConfig.GUI_THEMES)
            .withInitialValue(OriginsConfig.guiTheme())
            .withTooltip(value -> Tooltip.create(Component.translatable("origins.config.gui_theme." + value + ".tooltip")))
            .create(x, y, WIDGET_WIDTH, 20,
                Component.translatable("origins.config.gui_theme"),
                (button, value) -> OriginsConfig.setGuiTheme(value)));

        y += 24;
        this.addRenderableWidget(screenButton(x, y, "origins.config.selection_screen", OriginScreens.chooseScreens(),
            OriginsConfig.selectionScreen(), OriginScreens::chooseName, OriginsConfig::setSelectionScreen));

        List<ResourceLocation> views = OriginScreens.viewScreens();
        if (views.size() > 1) {
            y += 24;
            this.addRenderableWidget(screenButton(x, y, "origins.config.view_screen", views,
                OriginsConfig.viewScreen(), OriginScreens::viewName, OriginsConfig::setViewScreen));
        }

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
            .bounds(this.width / 2 - 100, y + 32, 200, 20)
            .build());
    }

    private static CycleButton<ResourceLocation> screenButton(int x, int y, String key, List<ResourceLocation> ids,
                                                              String current, Function<ResourceLocation, Component> name,
                                                              Consumer<String> save) {
        ResourceLocation initial = ResourceLocation.tryParse(current);
        if (initial == null || !ids.contains(initial)) initial = OriginScreens.CLASSIC;
        return CycleButton.builder(name)
            .withValues(ids)
            .withInitialValue(initial)
            .withTooltip(value -> Tooltip.create(Component.translatable(key + ".tooltip")))
            .create(x, y, WIDGET_WIDTH, 20, Component.translatable(key), (button, value) -> save.accept(value.toString()));
    }

    private static Component themeLabel(String value) {
        return Component.translatable("origins.config.gui_theme." + value.toLowerCase(Locale.ROOT));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
