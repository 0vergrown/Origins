package dev.overgrown.origins.client.screen;

import dev.overgrown.apoli.client.IconRenderer;
import dev.overgrown.origins.client.Season;
import dev.overgrown.origins.origin.Origin;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public class ChooseOriginGridScreen extends OriginDisplayScreen implements ChoosingScreen {

    protected static final int PANEL_WIDTH = 219;
    protected static final int PANEL_HEIGHT = 182;
    protected static final int PANEL_GAP = 10;
    protected static final int SLOT_SIZE = 26;
    protected static final int COLUMNS = 7;
    protected static final int ROWS = 5;
    protected static final int PER_PAGE = COLUMNS * ROWS;

    private final OriginSelection selection;
    private final List<Origin> entries = new ArrayList<>();
    private final List<OriginSlot> slots = new ArrayList<>();
    private Sort sort = Sort.IMPACT;
    private String query = "";
    private @Nullable Origin shown;
    private int page;
    private @Nullable EditBox search;
    private @Nullable Button previousPage;
    private @Nullable Button nextPage;
    private OriginGridTextures grid;
    protected int panelLeft;
    protected int panelTop;

    public ChooseOriginGridScreen(OriginSelection selection) {
        super(Component.translatable("origins.screen.choose_origin"), selection.dirtBackground());
        this.selection = selection;
        this.grid = OriginGridTextures.resolve(selection.layer(), Season.current());
        rebuildEntries();
        if (!selection.isEmpty()) show(selection.get(0));
    }

    public OriginSelection selection() {
        return selection;
    }

    public @Nullable Origin shown() {
        return shown;
    }

    protected List<Origin> entries() {
        return Collections.unmodifiableList(entries);
    }

    protected String query() {
        return query;
    }

    protected OriginGridTextures gridTextures() {
        return grid;
    }

    protected boolean fitsGrid() {
        return this.width >= PANEL_WIDTH + PANEL_GAP + windowWidth && this.height >= PANEL_HEIGHT + 30;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        slots.clear();
        previousPage = null;
        nextPage = null;
        grid = OriginGridTextures.resolve(selection.layer(), Season.current());
        if (fitsGrid()) {
            initGrid();
        } else {
            initArrows();
        }
        addRenderableWidget(Button.builder(Component.translatable("origins.gui.select"), b -> {
            if (shown != null) selection.choose(shown);
        }).bounds(guiLeft + windowWidth / 2 - 50, guiTop + windowHeight + 5, 100, 20).build());
        refreshSlots();
    }

    protected void initGrid() {
        panelLeft = (this.width - (PANEL_WIDTH + PANEL_GAP + windowWidth)) / 2;
        panelTop = (this.height - PANEL_HEIGHT) / 2;
        guiLeft = panelLeft + PANEL_WIDTH + PANEL_GAP;
        guiTop = panelTop;
        addRenderableOnly(this::renderPanel);
        EditBox box = new EditBox(this.font, panelLeft + 13, panelTop + 12, 167, 10, search,
            Component.translatable("origins.gui.search"));
        box.setBordered(false);
        box.setMaxLength(50);
        box.setTextColor(0xC8C8C8);
        box.setHint(Component.translatable("origins.gui.search"));
        box.setResponder(this::filter);
        search = addRenderableWidget(box);
        addRenderableWidget(new SortButton(panelLeft + PANEL_WIDTH - 35, panelTop + 9));
        for (int i = 0; i < PER_PAGE; i++) {
            slots.add(addRenderableWidget(new OriginSlot(
                panelLeft + 12 + (i % COLUMNS) * (SLOT_SIZE + 2),
                panelTop + 30 + (i / COLUMNS) * (SLOT_SIZE + 1))));
        }
        int buttonY = panelTop + PANEL_HEIGHT + 5;
        previousPage = addRenderableWidget(Button.builder(Component.literal("<"), b -> turnPage(-1))
            .bounds(panelLeft, buttonY, 20, 20).build());
        nextPage = addRenderableWidget(Button.builder(Component.literal(">"), b -> turnPage(1))
            .bounds(panelLeft + PANEL_WIDTH - 20, buttonY, 20, 20).build());
    }

    protected void initArrows() {
        search = null;
        if (!query.isEmpty()) {
            query = "";
            rebuildEntries();
        }
        if (entries.size() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> step(-1))
                .bounds(guiLeft - 40, this.height / 2 - 10, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> step(1))
                .bounds(guiLeft + windowWidth + 20, this.height / 2 - 10, 20, 20).build());
        }
    }

    protected void show(Origin origin) {
        shown = origin;
        boolean random = selection.isRandom(origin);
        if (random) setRandomOriginText(selection.randomNames());
        showOrigin(origin, selection.layer(), random);
    }

    protected boolean matches(Origin origin) {
        if (query.isEmpty()) return true;
        return origin.name().getString().toLowerCase(Locale.ROOT).contains(query)
            || origin.id().toString().contains(query);
    }

    protected int pages() {
        return Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
    }

    private void filter(String text) {
        String next = text.trim().toLowerCase(Locale.ROOT);
        if (next.equals(query)) return;
        query = next;
        page = 0;
        rebuildEntries();
        refreshSlots();
    }

    private void rebuildEntries() {
        entries.clear();
        for (Origin origin : selection.origins()) {
            if (matches(origin)) entries.add(origin);
        }
        entries.sort(sort.order);
        if (selection.allowsRandom() && matches(selection.random())) entries.add(selection.random());
    }

    private void refreshSlots() {
        int pages = pages();
        if (page >= pages) page = pages - 1;
        int first = page * PER_PAGE;
        for (int i = 0; i < slots.size(); i++) {
            int index = first + i;
            slots.get(i).setOrigin(index < entries.size() ? entries.get(index) : null);
        }
        boolean paged = pages > 1;
        if (previousPage != null) {
            previousPage.visible = paged;
            previousPage.active = paged;
        }
        if (nextPage != null) {
            nextPage.visible = paged;
            nextPage.active = paged;
        }
    }

    private void turnPage(int delta) {
        page = Math.floorMod(page + delta, pages());
        refreshSlots();
    }

    private void step(int delta) {
        if (entries.isEmpty()) return;
        int at = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) == shown) {
                at = i;
                break;
            }
        }
        show(entries.get(Math.floorMod(at + delta, entries.size())));
    }

    protected void renderPanel(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        beginBlit();
        graphics.blit(grid.background(), panelLeft, panelTop, 0.0F, 0.0F, PANEL_WIDTH, PANEL_HEIGHT, PANEL_WIDTH, PANEL_HEIGHT);
        graphics.blit(grid.border(), panelLeft, panelTop, 0.0F, 0.0F, PANEL_WIDTH, PANEL_HEIGHT, PANEL_WIDTH, PANEL_HEIGHT);
        int pages = pages();
        if (pages > 1) {
            graphics.drawCenteredString(this.font, (page + 1) + "/" + pages, panelLeft + PANEL_WIDTH / 2,
                panelTop + PANEL_HEIGHT + 5 + (20 - this.font.lineHeight) / 2 + 1, 0xFFFFFF);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (selection.isEmpty()) {
            Minecraft.getInstance().setScreen(null);
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected Component getTitleText() {
        return selection.title();
    }

    protected class OriginSlot extends AbstractButton {

        private @Nullable Origin origin;

        protected OriginSlot(int x, int y) {
            super(x, y, SLOT_SIZE, SLOT_SIZE, Component.empty());
            this.visible = false;
            this.active = false;
        }

        public @Nullable Origin origin() {
            return origin;
        }

        public void setOrigin(@Nullable Origin origin) {
            this.origin = origin;
            this.visible = origin != null;
            this.active = origin != null;
            setMessage(origin == null ? Component.empty() : origin.name());
            setTooltip(origin == null ? null
                : Tooltip.create(selection.layer().name().copy().append(": ").append(origin.name())));
        }

        @Override
        public void onPress() {
            if (origin != null) show(origin);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (origin == null) return;
            boolean lit = isHoveredOrFocused();
            int x = getX();
            int y = getY();
            beginBlit();
            graphics.blit(grid.slot(origin == shown, lit), x, y, 0.0F, 0.0F, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE);
            if (selection.isRandom(origin)) {
                graphics.blit(grid.random(), x + 6, y + 5, 0.0F, 0.0F, 13, 16, 13, 16);
                int level = (int) (Util.getMillis() / 750L % 4L);
                graphics.blit(grid.impact(level, lit), x, y, 0.0F, 0.0F, 8, 8, 8, 8);
                return;
            }
            graphics.blit(grid.impact(origin.impact().level(), lit), x, y, 0.0F, 0.0F, 8, 8, 8, 8);
            IconRenderer.render(graphics, origin.icon(), x + 5, y + 5);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    protected class SortButton extends AbstractButton {

        protected SortButton(int x, int y) {
            super(x, y, 26, 13, sort.label());
            setTooltip(Tooltip.create(sort.label()));
        }

        @Override
        public void onPress() {
            sort = sort.next();
            setMessage(sort.label());
            setTooltip(Tooltip.create(sort.label()));
            page = 0;
            rebuildEntries();
            refreshSlots();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            beginBlit();
            graphics.blit(isHoveredOrFocused() ? grid.sortHovered() : grid.sort(), getX(), getY(),
                0.0F, 0.0F, 26, 13, 26, 13);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    protected enum Sort {
        IMPACT("impact", OriginSelection.DEFAULT_ORDER),
        NAME("name", Comparator.comparing((Origin origin) -> origin.name().getString().toLowerCase(Locale.ROOT))
            .thenComparing(OriginSelection.DEFAULT_ORDER)),
        NAMESPACE("namespace", Comparator.comparing((Origin origin) -> origin.id().getNamespace())
            .thenComparing(OriginSelection.DEFAULT_ORDER));

        private final String key;
        private final Comparator<Origin> order;

        Sort(String key, Comparator<Origin> order) {
            this.key = key;
            this.order = order;
        }

        public Component label() {
            return Component.translatable("origins.gui.sort", Component.translatable("origins.gui.sort." + key));
        }

        public Sort next() {
            Sort[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }
}
