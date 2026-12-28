package com.otectus.guidetome.client.screen;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.client.ClientDataCache;
import com.otectus.guidetome.network.CopyBookPacket;
import com.otectus.guidetome.network.ExtractBookPacket;
import com.otectus.guidetome.network.GuideTomeNetwork;
import com.otectus.guidetome.network.OpenBookPacket;
import com.otectus.guidetome.network.SetAbsorptionPausedPacket;
import com.otectus.guidetome.network.ToggleFavoritePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Searchable, scrollable Guide Tome UI. Lists unlocked guide books with their item icon and
 * display name, favorites pinned to the top. Left-click opens a book, right-click toggles its
 * favorite flag, and each row carries icon buttons that copy or extract the physical book.
 */
public class GuideTomeScreen extends Screen {

    private static final int IMAGE_WIDTH = 300;
    private static final int IMAGE_HEIGHT = 214;

    private static final int TITLE_Y = 6;
    private static final int RULE_X = 12, RULE_Y = 15, RULE_W = 276;
    private static final int SEARCH_X = 7, SEARCH_Y = 19, SEARCH_W = 286, SEARCH_H = 14;
    private static final int SEARCH_TEXT_X = 11, SEARCH_TEXT_Y = 22;
    private static final int SEARCH_TEXT_W = 278, SEARCH_TEXT_H = 9;
    private static final int WELL_X = 7, WELL_Y = 35, WELL_W = 286, WELL_H = 138;
    private static final int LIST_X = 8, LIST_W = 284;
    private static final int LIST_TOP = 36, LIST_BOTTOM = 172;
    private static final int LIST_HEIGHT = LIST_BOTTOM - LIST_TOP;
    private static final int SCROLLBAR_X = 286;
    private static final int COUNT_Y = 175;
    private static final int BUTTON_Y = 186, BUTTON_W = 96, BUTTON_H = 20;
    private static final int ABSORB_X = 7, DONE_X = 197;

    private static final int ROW_HEIGHT = TomeSprites.ROW_SPRITE_H + 4;
    private static final int ROW_WIDTH = LIST_W + 2;
    private static final int ROW_CONTENT_W = 274;

    private static final int STAR_X = 20;
    private static final int NAME_X = 31;
    private static final int ICON_GAP = 2;
    private static final int COPY_DX = ROW_CONTENT_W - 2 * TomeSprites.ICON_SIZE - ICON_GAP;
    private static final int EXTRACT_DX = ROW_CONTENT_W - TomeSprites.ICON_SIZE;
    private static final int NAME_W = COPY_DX - 4 - NAME_X;

    private static final int TITLE_INK = 0x404040;
    private static final int COUNT_INK = 0x404040;
    private static final int NAME_INK = 0xFFFFFF;
    private static final int NAME_INK_HOVER = 0xFFFFA0;
    private static final int EMPTY_INK = 0x404040;
    private static final int SEARCH_INK = 0xFFFFFF;

    private static final List<Component> COPY_TIP = List.of(
            Component.translatable("gui.guidetome.copy"),
            Component.translatable("gui.guidetome.copy.tooltip").withStyle(ChatFormatting.GRAY));
    private static final List<Component> EXTRACT_TIP = List.of(
            Component.translatable("gui.guidetome.extract"),
            Component.translatable("gui.guidetome.extract.tooltip").withStyle(ChatFormatting.GRAY));
    private static final List<Component> FAVORITE_TIP = List.of(
            Component.translatable("gui.guidetome.favorite"),
            Component.translatable("gui.guidetome.favorite.add").withStyle(ChatFormatting.GRAY));
    private static final List<Component> UNFAVORITE_TIP = List.of(
            Component.translatable("gui.guidetome.favorite"),
            Component.translatable("gui.guidetome.favorite.remove").withStyle(ChatFormatting.GRAY));

    private int leftPos;
    private int topPos;

    private EditBox searchBox;
    private BookList list;
    private Button pauseButton;
    private boolean pauseLabelShowsPaused;
    private boolean pauseLabelInitialized;
    private String filter = "";

    private List<Component> hoverTip;
    private List<FormattedCharSequence> emptyLines = List.of();
    private Component countLabel;
    private int countShown = -1;

    public GuideTomeScreen() {
        super(Component.translatable("screen.guidetome.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - IMAGE_WIDTH) / 2;
        this.topPos = (this.height - IMAGE_HEIGHT) / 2;

        String query = this.searchBox == null ? "" : this.searchBox.getValue();
        double scroll = this.list == null ? 0.0D : this.list.getScrollAmount();

        this.searchBox = new EditBox(this.font,
                this.leftPos + SEARCH_TEXT_X, this.topPos + SEARCH_TEXT_Y,
                SEARCH_TEXT_W, SEARCH_TEXT_H, Component.translatable("screen.guidetome.search"));
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(SEARCH_INK);
        this.searchBox.setHint(Component.translatable("screen.guidetome.search"));
        this.searchBox.setResponder(text -> {
            this.filter = text == null ? "" : text.toLowerCase(Locale.ROOT).trim();
            rebuildRows();
        });
        addRenderableWidget(this.searchBox);

        this.list = new BookList(this.minecraft, LIST_W, LIST_HEIGHT,
                this.topPos + LIST_TOP, ROW_HEIGHT);
        this.list.setX(this.leftPos + LIST_X);
        // addWidget, not addRenderableWidget: renderBackground draws the list beneath the buttons
        // and tooltips, after our panel chrome and labels.
        addWidget(this.list);

        this.pauseButton = Button.builder(absorbLabel(), b -> toggleAbsorptionPaused())
                .bounds(this.leftPos + ABSORB_X, this.topPos + BUTTON_Y, BUTTON_W, BUTTON_H)
                .tooltip(Tooltip.create(Component.translatable("gui.guidetome.absorb.tooltip")))
                .build(TomeButton::new);
        addRenderableWidget(this.pauseButton);

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.leftPos + DONE_X, this.topPos + BUTTON_Y, BUTTON_W, BUTTON_H)
                .build(TomeButton::new));

        this.emptyLines = this.font.split(
                Component.translatable("screen.guidetome.empty"), WELL_W - 24);

        this.searchBox.setValue(query);
        rebuildRows();
        this.list.setScrollAmount(scroll);
        setInitialFocus(this.searchBox);
    }

    private void rebuildRows() {
        if (this.list == null) return;
        this.list.refresh(this.filter);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Container-style translucent dim (matching vanilla AbstractContainerScreen in 1.21.1),
        // followed by our textured panel chrome, labels, and scrolling list.
        this.renderTransparentBackground(graphics);
        renderChrome(graphics);
        renderLabels(graphics);
        if (this.list != null) {
            this.list.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.hoverTip = null;
        syncPauseLabel();

        // Screen.render invokes renderBackground(...) first, then renders all renderable widgets
        // (searchBox, pauseButton, Done button) cleanly on top.
        super.render(graphics, mouseX, mouseY, partialTick);

        if (ClientDataCache.size() == 0) {
            renderEmptyState(graphics);
        }
        if (this.hoverTip != null) {
            graphics.renderComponentTooltip(this.font, this.hoverTip, mouseX, mouseY);
        }
    }

    private void renderChrome(GuiGraphics graphics) {
        TomeSprites.panel(graphics, this.leftPos, this.topPos, IMAGE_WIDTH, IMAGE_HEIGHT);
        TomeSprites.rule(graphics, this.leftPos + RULE_X, this.topPos + RULE_Y, RULE_W);
        TomeSprites.trough(graphics, this.leftPos + SEARCH_X, this.topPos + SEARCH_Y,
                SEARCH_W, SEARCH_H);
        TomeSprites.trough(graphics, this.leftPos + WELL_X, this.topPos + WELL_Y, WELL_W, WELL_H);
    }

    private void renderLabels(GuiGraphics graphics) {
        graphics.drawString(this.font, this.title,
                this.leftPos + (IMAGE_WIDTH - this.font.width(this.title)) / 2,
                this.topPos + TITLE_Y, TITLE_INK, false);

        Component count = countLabel();
        graphics.drawString(this.font, count,
                this.leftPos + (IMAGE_WIDTH - this.font.width(count)) / 2,
                this.topPos + COUNT_Y, COUNT_INK, false);
    }

    private Component countLabel() {
        int total = ClientDataCache.size();
        if (this.countLabel == null || total != this.countShown) {
            this.countShown = total;
            this.countLabel = Component.translatable("screen.guidetome.count", total);
        }
        return this.countLabel;
    }

    private void renderEmptyState(GuiGraphics graphics) {
        int y = this.topPos + WELL_Y + (WELL_H - this.emptyLines.size() * 10) / 2;
        for (FormattedCharSequence line : this.emptyLines) {
            graphics.drawString(this.font, line,
                    this.leftPos + (IMAGE_WIDTH - this.font.width(line)) / 2, y, EMPTY_INK, false);
            y += 10;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && this.searchBox != null && inSearchTrough(mouseX, mouseY)) {
            setFocused(this.searchBox);
            return true;
        }
        return false;
    }

    private boolean inSearchTrough(double mouseX, double mouseY) {
        return mouseX >= this.leftPos + SEARCH_X && mouseX < this.leftPos + SEARCH_X + SEARCH_W
                && mouseY >= this.topPos + SEARCH_Y && mouseY < this.topPos + SEARCH_Y + SEARCH_H;
    }

    private void queueTooltip(List<Component> tip) {
        this.hoverTip = tip;
    }

    private static String ellipsize(String text) {
        Font font = Minecraft.getInstance().font;
        if (font.width(text) <= NAME_W) {
            return text;
        }
        return font.plainSubstrByWidth(text, NAME_W - font.width("...")) + "...";
    }

    private void openEntry(BookKey key) {
        Optional<GuideSystemAdapter> adapter = GuideTomeAPI.adapterFor(key.systemId());
        if (this.minecraft == null || this.minecraft.player == null) return;
        if (adapter.isEmpty()) {
            this.minecraft.player.displayClientMessage(
                    Component.translatable("guidetome.no_adapter", key.systemId().toString()), false);
            return;
        }
        GuideTomeNetwork.sendToServer(new OpenBookPacket(key));
        try {
            adapter.get().open(key, this.minecraft.player, ClientDataCache.getBookStack(key));
        } catch (Throwable t) {
            this.minecraft.player.displayClientMessage(
                    Component.translatable("guidetome.open_failed", key.bookId().toString()), false);
        }
    }

    private void toggleFavorite(BookKey key) {
        ClientDataCache.toggleFavoriteOptimistic(key);
        GuideTomeNetwork.sendToServer(new ToggleFavoritePacket(key));
        rebuildRows();
    }

    private void extractEntry(BookKey key) {
        GuideTomeNetwork.sendToServer(new ExtractBookPacket(key));
        onClose();
    }

    private void copyEntry(BookKey key) {
        GuideTomeNetwork.sendToServer(new CopyBookPacket(key));
    }

    private Component absorbLabel() {
        return Component.translatable(ClientDataCache.isAbsorptionPaused()
                ? "gui.guidetome.absorb.off" : "gui.guidetome.absorb.on");
    }

    private void toggleAbsorptionPaused() {
        boolean paused = !ClientDataCache.isAbsorptionPaused();
        ClientDataCache.setAbsorptionPausedOptimistic(paused);
        GuideTomeNetwork.sendToServer(new SetAbsorptionPausedPacket(paused));
        syncPauseLabel();
    }

    private void syncPauseLabel() {
        if (this.pauseButton == null) return;
        boolean paused = ClientDataCache.isAbsorptionPaused();
        if (paused == this.pauseLabelShowsPaused && this.pauseLabelInitialized) return;
        this.pauseLabelShowsPaused = paused;
        this.pauseLabelInitialized = true;
        this.pauseButton.setMessage(absorbLabel());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void updateNarratedWidget(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, this.title);
    }

    /** Scrollable list of book rows. */
    private final class BookList extends ObjectSelectionList<BookList.Row> {

        BookList(Minecraft mc, int width, int height, int y, int itemHeight) {
            super(mc, width, height, y, itemHeight);
        }

        @Override
        protected boolean isValidMouseClick(int button) {
            // 1.21.1 AbstractSelectionList defaults to left-click (button == 0) only, which would
            // swallow right-click favorite toggling before reaching Row#mouseClicked.
            return button == 0 || button == 1;
        }

        @Override
        protected void renderListBackground(GuiGraphics guiGraphics) {
            // The recessed trough behind the list is already drawn by renderChrome.
        }

        @Override
        protected void renderListSeparators(GuiGraphics guiGraphics) {
            // No vanilla header/footer separator lines inside our panel well.
        }

        @Override
        protected void renderSelection(GuiGraphics guiGraphics, int top, int width, int height,
                                       int outerColor, int innerColor) {
            // Rows draw their own selected sprite in renderBack.
        }

        @Override
        public int getRowWidth() {
            return ROW_WIDTH;
        }

        @Override
        protected int getScrollbarPosition() {
            return GuideTomeScreen.this.leftPos + SCROLLBAR_X;
        }

        @Override
        protected void renderDecorations(GuiGraphics graphics, int mouseX, int mouseY) {
            // Paint our opaque custom scrollbar track and thumb directly over vanilla's scrollbar
            // area so the visual geometry matches Guide Tome's sprite sheet identically.
            int x = getScrollbarPosition();
            int y = this.getY();
            int height = this.getHeight();
            TomeSprites.scrollTrack(graphics, x, y, height);

            int maxScroll = getMaxScroll();
            if (maxScroll > 0) {
                int thumb = Mth.clamp((int) ((float) (height * height) / (float) getMaxPosition()),
                        32, height - 8);
                int thumbY = (int) getScrollAmount() * (height - thumb) / maxScroll + y;
                if (thumbY < y) {
                    thumbY = y;
                }
                TomeSprites.scrollThumb(graphics, x, thumbY, thumb);
            }
        }

        void refresh(String filter) {
            clearEntries();
            List<BookKey> books = new ArrayList<>(ClientDataCache.getBooks());

            List<Row> rows = new ArrayList<>();
            for (BookKey key : books) {
                Optional<GuideSystemAdapter> adapter = GuideTomeAPI.adapterFor(key.systemId());
                ItemStack retained = ClientDataCache.getBookStack(key);
                Component name = adapter.map(a -> a.displayName(key, retained))
                        .orElse(Component.literal(key.bookId().toString()));
                ItemStack icon = adapter.map(a -> a.displayIcon(key, retained)).orElse(ItemStack.EMPTY);
                if (!filter.isEmpty() && !name.getString().toLowerCase(Locale.ROOT).contains(filter)) {
                    continue;
                }
                rows.add(new Row(key, name, icon));
            }
            rows.sort(Comparator
                    .comparing((Row r) -> ClientDataCache.isFavorite(r.key) ? 0 : 1)
                    .thenComparing(r -> r.name.getString().toLowerCase(Locale.ROOT)));
            rows.forEach(this::addEntry);
        }

        final class Row extends ObjectSelectionList.Entry<Row> {
            private final BookKey key;
            private final Component name;
            private final ItemStack icon;
            private final String label;

            Row(BookKey key, Component name, ItemStack icon) {
                this.key = key;
                this.name = name;
                this.icon = icon;
                this.label = ellipsize(name.getString());
            }

            @Override
            public void renderBack(GuiGraphics graphics, int index, int top, int left, int width,
                                   int height, int mouseX, int mouseY, boolean hovering,
                                   float partialTick) {
                TomeSprites.rowBackground(graphics, left, top, ROW_CONTENT_W,
                        hovering, BookList.this.isSelectedItem(index));
            }

            @Override
            public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                               int mouseX, int mouseY, boolean hovering, float partialTick) {
                Minecraft mc = Minecraft.getInstance();

                TomeSprites.slot(graphics, left, top);
                if (!this.icon.isEmpty()) {
                    graphics.renderItem(this.icon, left + 1, top + 1);
                }

                boolean favorite = ClientDataCache.isFavorite(this.key);
                if (favorite || hovering) {
                    TomeSprites.star(graphics, left + STAR_X,
                            top + (height - TomeSprites.STAR_SIZE) / 2, favorite);
                }

                graphics.drawString(mc.font, this.label, left + NAME_X, top + (height - 8) / 2,
                        hovering ? NAME_INK_HOVER : NAME_INK);

                int iconY = top + (height - TomeSprites.ICON_SIZE) / 2;
                boolean overCopy = hovering && hitsIcon(left + COPY_DX, iconY, mouseX, mouseY);
                boolean overExtract = hovering && hitsIcon(left + EXTRACT_DX, iconY, mouseX, mouseY);
                TomeSprites.copyIcon(graphics, left + COPY_DX, iconY, overCopy);
                TomeSprites.extractIcon(graphics, left + EXTRACT_DX, iconY, overExtract);

                if (overCopy) {
                    GuideTomeScreen.this.queueTooltip(COPY_TIP);
                } else if (overExtract) {
                    GuideTomeScreen.this.queueTooltip(EXTRACT_TIP);
                } else if (hovering && hitsStar(left, top, height, mouseX, mouseY)) {
                    GuideTomeScreen.this.queueTooltip(favorite ? UNFAVORITE_TIP : FAVORITE_TIP);
                }
            }

            private boolean hitsIcon(int x, int y, double mouseX, double mouseY) {
                return mouseX >= x && mouseX < x + TomeSprites.ICON_SIZE
                        && mouseY >= y && mouseY < y + TomeSprites.ICON_SIZE;
            }

            private boolean hitsStar(int left, int top, int height, double mouseX, double mouseY) {
                int y = top + (height - TomeSprites.STAR_SIZE) / 2;
                return mouseX >= left + STAR_X && mouseX < left + STAR_X + TomeSprites.STAR_SIZE
                        && mouseY >= y && mouseY < y + TomeSprites.STAR_SIZE;
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                int left = BookList.this.getRowLeft();
                int top = BookList.this.getRowTop(BookList.this.children().indexOf(this));
                int iconY = top + (TomeSprites.ROW_SPRITE_H - TomeSprites.ICON_SIZE) / 2;

                if (button == 0 && hitsIcon(left + COPY_DX, iconY, mouseX, mouseY)) {
                    copyEntry(this.key);
                    return true;
                }
                if (button == 0 && hitsIcon(left + EXTRACT_DX, iconY, mouseX, mouseY)) {
                    extractEntry(this.key);
                    return true;
                }
                if (button == 1) {
                    toggleFavorite(this.key);
                    return true;
                }
                if (button == 0) {
                    openEntry(this.key);
                    return true;
                }
                return false;
            }

            @Override
            public Component getNarration() {
                return Component.translatable("screen.guidetome.row.narration", this.name);
            }
        }
    }
}
