package dev.overgrown.origins.client.screen;

import dev.overgrown.origins.origin.Origin;
import dev.overgrown.origins.origin.OriginLayer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class ChooseOriginScreen extends OriginDisplayScreen implements ChoosingScreen {

    private final ArrayList<OriginLayer> layerList;
    private final int currentLayerIndex;
    private final List<Origin> originSelection;
    private int currentOrigin = 0;
    private int maxSelection;
    private Origin randomOrigin;
    private final OriginSelection selection;

    public ChooseOriginScreen(OriginSelection selection) {
        super(Component.translatable("origins.screen.choose_origin"), selection.dirtBackground());
        this.selection = selection;
        this.layerList = new ArrayList<>(selection.layers());
        this.currentLayerIndex = selection.layerIndex();
        this.originSelection = new ArrayList<>(selection.origins());
        this.maxSelection = selection.size();
        if (maxSelection > 0) {
            Origin first = getCurrentOriginInternal();
            showOrigin(first, layerList.get(currentLayerIndex), first == randomOrigin);
        }
    }

    public ChooseOriginScreen(ArrayList<OriginLayer> layerList, int currentLayerIndex,
                              boolean showDirtBackground, boolean fromOrb) {
        this(OriginSelection.of(layerList, currentLayerIndex, showDirtBackground, fromOrb));
    }

    public ChooseOriginScreen(OriginLayer layer, boolean fromOrb) {
        this(OriginSelection.of(layer, fromOrb));
    }

    public OriginSelection selection() {
        return selection;
    }

    protected int selectedIndex() {
        return currentOrigin;
    }

    protected void select(int index) {
        if (index < 0 || index >= maxSelection) return;
        currentOrigin = index;
        Origin origin = getCurrentOriginInternal();
        showOrigin(origin, layerList.get(currentLayerIndex), origin == randomOrigin);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        if (maxSelection > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"),
                    b -> select((currentOrigin - 1 + maxSelection) % maxSelection))
                .bounds(guiLeft - 40, this.height / 2 - 10, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"),
                    b -> select((currentOrigin + 1) % maxSelection))
                .bounds(guiLeft + windowWidth + 20, this.height / 2 - 10, 20, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("origins.gui.select"), b -> {
            if (maxSelection > 0) selection.choose(getCurrentOriginInternal());
        }).bounds(guiLeft + windowWidth / 2 - 50, guiTop + windowHeight + 5, 100, 20).build());
    }

    @Override
    protected Component getTitleText() {
        return selection.title();
    }

    private Origin getCurrentOriginInternal() {
        if (currentOrigin == originSelection.size()) {
            if (randomOrigin == null) initRandomOrigin();
            return randomOrigin;
        }
        return originSelection.get(currentOrigin);
    }

    private void initRandomOrigin() {
        this.randomOrigin = selection.random();
        setRandomOriginText(selection.randomNames());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (maxSelection == 0) {
            Minecraft.getInstance().setScreen(null);
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
