/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-19: shared "modern flat" styling for the WebHub GUIs (settings
 * hub, standalone browser, license notice, minePad toolbar). Pure fills and
 * gradients - no texture assets, resolution independent.
 */

package dev.svvagga.webhub.client.gui.style;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

public final class WDStyle {

        // ---- palette (beta-20: deeper dark, crisper accents) ----
        public static final int PANEL_BG      = 0xF50A0D11;
        public static final int PANEL_BORDER  = 0xFF2C3540;
        public static final int HEADER_TOP    = 0xFF242D38;
        public static final int HEADER_BOT    = 0xFF141A21;
        public static final int ACCENT        = 0xFF4FC3F7;
        public static final int ACCENT_DIM    = 0xFF275F79;
        public static final int TEXT          = 0xFFE6EDF3;
        public static final int TEXT_DIM      = 0xFF8C99A6;
        public static final int BTN_BG        = 0xFF1B2129;
        public static final int BTN_HOVER     = 0xFF2A333F;
        public static final int BTN_BORDER    = 0xFF3A4450;
        public static final int DANGER        = 0xFFE5534B;
        public static final int DANGER_HOVER  = 0xFFF2655D;
        public static final int OK            = 0xFF57AB5B;
        public static final int VIEW_BG       = 0xFF000000;
        public static final int FIELD_BG      = 0xFF12171D;
        public static final int FIELD_BORDER  = 0xFF39424D;

        private static int spinnerTicks = 0;

        private WDStyle() {
        }

        /** Ticked every GUI frame to keep the spinner animating. */
        public static void tickSpinner() {
                spinnerTicks++;
        }

        /**
         * A panel: soft dark fill, 1px border, a subtle lighter edge on top.
         */
        public static void drawPanel(GuiGraphicsExtractor gg, int x, int y, int w, int h) {
                if (w <= 0 || h <= 0)
                        return;

                // border
                gg.fill(x, y, x + w, y + h, PANEL_BORDER);
                // body
                gg.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);
                // top highlight
                gg.fill(x + 1, y + 1, x + w - 1, y + 2, 0x1AFFFFFF);
        }

        /** Panel with a gradient header strip on top (h >= 24 recommended). */
        public static void drawPanelWithHeader(GuiGraphicsExtractor gg, int x, int y, int w, int h, int headerH) {
                drawPanel(gg, x, y, w, h);

                if (headerH > 0) {
                        int hx = x + 1, hy = y + 1, hw = w - 2;
                        gg.fillGradient(hx, hy, hx + hw, hy + headerH, HEADER_TOP, HEADER_BOT);
                        gg.fill(hx, hy + headerH, hx + hw, hy + headerH + 1, ACCENT_DIM);
                }
        }

        /**
         * Flat modern button (beta-20): dark body, soft 2px "rounded" corners,
         * thin border, top highlight, accent glow when hovered.
         * {@code variant}: 0 = normal, 1 = accent (primary), 2 = danger, 3 = ok.
         */
        public static void drawButton(GuiGraphicsExtractor gg, int x, int y, int w, int h,
                                      String label, boolean hovered, boolean disabled, int variant) {
                int body = disabled ? 0xFF151A20
                        : hovered ? (variant == 2 ? DANGER_HOVER : variant == 1 ? 0xFF2E7396 : BTN_HOVER)
                        : (variant == 2 ? 0xFF712F2B : variant == 1 ? 0xFF1C4356 : BTN_BG);
                int border = disabled ? 0xFF232A32
                        : hovered ? (variant == 2 ? DANGER : ACCENT)
                        : (variant == 2 ? 0xFF96453F : variant == 1 ? 0xFF326A85 : BTN_BORDER);
                int fg = disabled ? 0xFF5D6670
                        : (variant == 1 && !hovered) ? ACCENT
                        : (variant == 2 && !hovered) ? 0xFFFFB4AE
                        : TEXT;

                // body + soft rounded corners (2px, same color as the panel bg)
                gg.fill(x + 1, y, x + w - 1, y + h, border);
                gg.fill(x, y + 1, x + w, y + h - 1, border);
                gg.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
                gg.fill(x + 2, y + 2, x + w - 2, y + h - 2, body);
                // top highlight for depth
                gg.fill(x + 2, y + 1, x + w - 2, y + 2, hovered ? 0x30FFFFFF : 0x16FFFFFF);

                if (label != null && !label.isEmpty()) {
                        Font font = Minecraft.getInstance().font;
                        int tw = font.width(label);
                        gg.text(font, label, x + (w - tw) / 2, y + (h - 8) / 2, fg, false);
                }
        }

        /** beta-24: the foreground color drawButton uses for a given state. */
        public static int buttonForeground(boolean hovered, boolean disabled, int variant) {
                return disabled ? 0xFF5D6670
                        : (variant == 1 && !hovered) ? ACCENT
                        : (variant == 2 && !hovered) ? 0xFFFFB4AE
                        : TEXT;
        }

        /** beta-24: button scale hint for pixel icons (26px button -> 16px icon). */
        public static int iconScale(int buttonHeight) {
                return Math.max(1, Math.min(3, buttonHeight / 13));
        }

        /**
         * A thin slider track with a filled accent portion and a knob at the
         * current value.
         */
        public static void drawSliderTrack(GuiGraphicsExtractor gg, int x, int y, int w, int h,
                                           float fraction, boolean hovered) {
                int trackY = y + h / 2 - 2;
                gg.fill(x, trackY, x + w, trackY + 4, 0xFF20262E);
                int fillW = Math.round(w * Mth.clamp(fraction, 0.0f, 1.0f));
                gg.fill(x, trackY, x + fillW, trackY + 4, hovered ? ACCENT : ACCENT_DIM);

                // knob
                int kx = x + fillW - 3;
                gg.fill(kx - 1, y + h / 2 - 6, kx + 7, y + h / 2 + 6, hovered ? ACCENT : 0xFFB8C4D0);
                gg.fill(kx, y + h / 2 - 5, kx + 5, y + h / 2 + 5, 0xFF101418);
        }

        /**
         * Small animated loading spinner (arc of dashes rotating around the
         * center). Pure fills, no shaders.
         */
        public static void drawSpinner(GuiGraphicsExtractor gg, int cx, int cy, int r, int color) {
                final int dashes = 8;
                int phase = (spinnerTicks / 2) % dashes;

                for (int i = 0; i < dashes; i++) {
                        double ang = (i + phase) * (Math.PI * 2.0 / dashes);
                        int px = cx + (int) Math.round(Math.cos(ang) * r);
                        int py = cy + (int) Math.round(Math.sin(ang) * r);
                        int alpha = 40 + (180 * i) / (dashes - 1);
                        int c = (color & 0x00FFFFFF) | (alpha << 24);
                        gg.fill(px - 1, py - 1, px + 2, py + 2, c);
                }
        }

        /** Thin separator line with a soft look. */
        public static void drawSeparator(GuiGraphicsExtractor gg, int x, int y, int w) {
                gg.fill(x, y, x + w, y + 1, 0x606A7480);
        }

        /**
         * beta-20: dark inset text field (address bar, home page field).
         * {@code focused} adds an accent border.
         * (beta-24: the FIELD_* colors are shared with GuiSettings rows.)
         */
        public static void drawField(GuiGraphicsExtractor gg, int x, int y, int w, int h, boolean focused) {
                int border = focused ? ACCENT_DIM : FIELD_BORDER;
                gg.fill(x, y, x + w, y + h, border);
                gg.fill(x + 1, y + 1, x + w - 1, y + h - 1, FIELD_BG);
        }

        /**
         * beta-20: slim toolbar strip behind the browser buttons (a slightly
         * lighter band over the panel, separated by a hairline).
         */
        public static void drawToolbar(GuiGraphicsExtractor gg, int x, int y, int w, int h) {
                gg.fillGradient(x, y, x + w, y + h, 0xFF1A212A, 0xFF10151B);
                gg.fill(x, y + h, x + w, y + h + 1, PANEL_BORDER);
        }
}
