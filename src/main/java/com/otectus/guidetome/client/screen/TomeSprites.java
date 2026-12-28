package com.otectus.guidetome.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.otectus.guidetome.GuideTome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * The Guide Tome's GUI sprite sheet and every blit that reads from it.
 *
 * <p>The sheet is generated, not hand-drawn: {@code tools/gui/generate_gui_sheet.py} is the source
 * of truth for the palette, the geometry and the sprite map below, and it verifies the nine-slice
 * invariants before writing the PNG. {@code GuiSheetTest} fails the build if the two drift apart.
 *
 * <p><b>The sheet stays exactly 256x256.</b> Minecraft 1.21.1 removed {@code GuiGraphics#blitNineSliced}
 * in favor of atlas sprites; {@link #blitNineSliced} reproduces the exact nine-slice tiling against
 * the single 256x256 PNG so visual presentation and resource packs stay 100% compatible with the
 * Forge 1.20.1 edition.
 */
public final class TomeSprites {

    public static final ResourceLocation SHEET = GuideTome.id("textures/gui/guide_tome.png");
    private static final int SHEET_SIZE = 256;

    // Nine-slice sources: x, y, source size, corner slice.
    private static final int PANEL_X = 0, PANEL_Y = 0, PANEL_SRC = 96, PANEL_SLICE = 8;
    private static final int TROUGH_X = 100, TROUGH_Y = 0, TROUGH_SRC = 48, TROUGH_SLICE = 4;
    private static final int BTN_Y = 0, BTN_SRC = 20, BTN_SLICE = 4;
    private static final int RULE_X = 108, RULE_Y = 100, RULE_W = 32, RULE_H = 2, RULE_SLICE = 4;

    /** Button state columns, exposed so {@link TomeButton} can pick one. */
    public static final int BTN_NORMAL_U = 152;
    public static final int BTN_HOVER_U = 174;
    public static final int BTN_DISABLED_U = 196;

    private static final int TRACK_X = 218, TRACK_Y = 0;
    private static final int THUMB_X = 226, THUMB_Y = 0;
    private static final int BAR_W = 6, BAR_SRC_H = 32;
    private static final int TRACK_SLICE = 1, THUMB_SLICE = 3;

    // Row strips, authored exactly ROW_SPRITE_H tall so they blit 1:1 vertically.
    private static final int ROW_Y = 100, ROW_SRC_W = 32, ROW_SLICE = 4;
    /** Drawn row height: {@code itemHeight - 4}, and the height of {@link #slot}. */
    public static final int ROW_SPRITE_H = 18;
    private static final int ROW_LEDGER_X = 0;
    private static final int ROW_HOVER_X = 36;
    private static final int ROW_SELECTED_X = 72;

    private static final int SLOT_X = 0, SLOT_Y = 122;
    public static final int SLOT_SIZE = 18;

    private static final int ICON_Y = 122;
    public static final int ICON_SIZE = 16;
    private static final int ICON_COPY_X = 20;
    private static final int ICON_COPY_HOVER_X = 38;
    private static final int ICON_EXTRACT_X = 56;
    private static final int ICON_EXTRACT_HOVER_X = 74;

    private static final int STAR_Y = 122;
    public static final int STAR_SIZE = 8;
    private static final int STAR_FILLED_X = 92;
    private static final int STAR_HOLLOW_X = 102;

    private TomeSprites() {}

    public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        blitNineSliced(graphics, x, y, width, height, PANEL_SLICE, PANEL_SLICE,
                PANEL_SRC, PANEL_SRC, PANEL_X, PANEL_Y);
    }

    public static void trough(GuiGraphics graphics, int x, int y, int width, int height) {
        blitNineSliced(graphics, x, y, width, height, TROUGH_SLICE, TROUGH_SLICE,
                TROUGH_SRC, TROUGH_SRC, TROUGH_X, TROUGH_Y);
    }

    public static void rule(GuiGraphics graphics, int x, int y, int width) {
        blitNineSliced(graphics, x, y, width, RULE_H, RULE_SLICE, RULE_SLICE,
                RULE_W, RULE_H, RULE_X, RULE_Y);
    }

    public static void button(GuiGraphics graphics, int x, int y, int width, int height, int u) {
        RenderSystem.enableBlend();
        blitNineSliced(graphics, x, y, width, height, BTN_SLICE, BTN_SLICE,
                BTN_SRC, BTN_SRC, u, BTN_Y);
    }

    public static void scrollTrack(GuiGraphics graphics, int x, int y, int height) {
        blitNineSliced(graphics, x, y, BAR_W, height, TRACK_SLICE, TRACK_SLICE,
                BAR_W, BAR_SRC_H, TRACK_X, TRACK_Y);
    }

    public static void scrollThumb(GuiGraphics graphics, int x, int y, int height) {
        blitNineSliced(graphics, x, y, BAR_W, height, THUMB_SLICE, THUMB_SLICE,
                BAR_W, BAR_SRC_H, THUMB_X, THUMB_Y);
    }

    public static void rowBackground(GuiGraphics graphics, int x, int y, int width,
                                     boolean hovered, boolean selected) {
        RenderSystem.enableBlend();
        int u = hovered ? ROW_HOVER_X : (selected ? ROW_SELECTED_X : ROW_LEDGER_X);
        blitNineSliced(graphics, x, y, width, ROW_SPRITE_H, ROW_SLICE, ROW_SLICE,
                ROW_SRC_W, ROW_SPRITE_H, u, ROW_Y);
    }

    public static void slot(GuiGraphics graphics, int x, int y) {
        graphics.blit(SHEET, x, y, SLOT_X, SLOT_Y, SLOT_SIZE, SLOT_SIZE, SHEET_SIZE, SHEET_SIZE);
    }

    public static void star(GuiGraphics graphics, int x, int y, boolean filled) {
        RenderSystem.enableBlend();
        graphics.blit(SHEET, x, y, filled ? STAR_FILLED_X : STAR_HOLLOW_X, STAR_Y,
                STAR_SIZE, STAR_SIZE, SHEET_SIZE, SHEET_SIZE);
    }

    public static void copyIcon(GuiGraphics graphics, int x, int y, boolean hovered) {
        graphics.blit(SHEET, x, y, hovered ? ICON_COPY_HOVER_X : ICON_COPY_X, ICON_Y,
                ICON_SIZE, ICON_SIZE, SHEET_SIZE, SHEET_SIZE);
    }

    public static void extractIcon(GuiGraphics graphics, int x, int y, boolean hovered) {
        graphics.blit(SHEET, x, y, hovered ? ICON_EXTRACT_HOVER_X : ICON_EXTRACT_X, ICON_Y,
                ICON_SIZE, ICON_SIZE, SHEET_SIZE, SHEET_SIZE);
    }

    /**
     * Symmetric nine-slice blit with tiled edges and center, matching Minecraft 1.20.1's
     * {@code GuiGraphics#blitNineSliced} behavior against the 256x256 {@link #SHEET}.
     */
    private static void blitNineSliced(GuiGraphics g, int x, int y, int width, int height,
                                       int sliceW, int sliceH,
                                       int srcW, int srcH, int u, int v) {
        if (width <= 0 || height <= 0) return;
        int sw = Math.min(sliceW, Math.min(srcW / 2, width / 2));
        int sh = Math.min(sliceH, Math.min(srcH / 2, height / 2));
        int midW = width - 2 * sw;
        int midH = height - 2 * sh;
        int srcMidW = srcW - 2 * sw;
        int srcMidH = srcH - 2 * sh;

        // 4 corners
        if (sw > 0 && sh > 0) {
            g.blit(SHEET, x, y, u, v, sw, sh, SHEET_SIZE, SHEET_SIZE);
            g.blit(SHEET, x + width - sw, y, u + srcW - sw, v, sw, sh, SHEET_SIZE, SHEET_SIZE);
            g.blit(SHEET, x, y + height - sh, u, v + srcH - sh, sw, sh, SHEET_SIZE, SHEET_SIZE);
            g.blit(SHEET, x + width - sw, y + height - sh, u + srcW - sw, v + srcH - sh, sw, sh,
                    SHEET_SIZE, SHEET_SIZE);
        }

        // Top & bottom edges
        if (midW > 0 && sh > 0 && srcMidW > 0) {
            blitTiled(g, x + sw, y, midW, sh, u + sw, v, srcMidW, sh);
            blitTiled(g, x + sw, y + height - sh, midW, sh, u + sw, v + srcH - sh, srcMidW, sh);
        }

        // Left & right edges
        if (midH > 0 && sw > 0 && srcMidH > 0) {
            blitTiled(g, x, y + sh, sw, midH, u, v + sh, sw, srcMidH);
            blitTiled(g, x + width - sw, y + sh, sw, midH, u + srcW - sw, v + sh, sw, srcMidH);
        }

        // Center
        if (midW > 0 && midH > 0 && srcMidW > 0 && srcMidH > 0) {
            blitTiled(g, x + sw, y + sh, midW, midH, u + sw, v + sh, srcMidW, srcMidH);
        }
    }

    private static void blitTiled(GuiGraphics g, int x, int y, int width, int height,
                                  int u, int v, int tileW, int tileH) {
        for (int dy = 0; dy < height; dy += tileH) {
            int drawH = Math.min(tileH, height - dy);
            for (int dx = 0; dx < width; dx += tileW) {
                int drawW = Math.min(tileW, width - dx);
                g.blit(SHEET, x + dx, y + dy, u, v, drawW, drawH, SHEET_SIZE, SHEET_SIZE);
            }
        }
    }
}
