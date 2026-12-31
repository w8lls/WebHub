/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-24: pixel-art toolbar icons drawn with plain fills. The old browser
 * toolbar used unicode glyphs (U+2190, U+21BB, U+2699...) that Minecraft
 * renders through the fallback unifont at inconsistent visual sizes - some
 * icons looked tiny, others huge. A fixed 8x8 pattern scaled per button
 * gives every icon exactly the same weight and size, at any GUI scale.
 */

package dev.svvagga.webhub.client.gui.style;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.Map;

public final class WDIcons {

        public static final String BACK = "back";
        public static final String FWD = "fwd";
        public static final String RELOAD = "reload";
        public static final String HOME = "home";
        public static final String PLAY = "play";
        public static final String GEAR = "gear";
        public static final String MIN = "min";
        public static final String CLOSE = "close";
        public static final String RESET = "reset";

        private static final Map<String, String[]> PATTERNS = new HashMap<>();

        static {
                // left arrow: tip at col1, feathers cols 2-3, shaft along row 3
                PATTERNS.put(BACK, new String[]{
                        "........",
                        "...X....",
                        "..XX....",
                        ".XXXXXX.",
                        "..XX....",
                        "...X....",
                        "........",
                        "........"
                });

                // right arrow (mirror of BACK)
                PATTERNS.put(FWD, new String[]{
                        "........",
                        "....X...",
                        "....XX..",
                        ".XXXXXX.",
                        "....XX..",
                        "....X...",
                        "........",
                        "........"
                });

                // refresh: circular outline with an arrowhead biting in on the right
                PATTERNS.put(RELOAD, new String[]{
                        "..XXXX..",
                        ".X....X.",
                        "X.....XX",
                        "X....XXX",
                        "X....XX.",
                        "X.....X.",
                        ".X....X.",
                        "..XXXX.."
                });

                // house: roof, walls, door, floor
                PATTERNS.put(HOME, new String[]{
                        "...X....",
                        "..XXX...",
                        ".XXXXX..",
                        "X..XX..X",
                        "X..XX..X",
                        "X..XX..X",
                        "XXXXXXXX",
                        "........"
                });

                // solid play triangle (optically centered; draw shifts +1 px)
                PATTERNS.put(PLAY, new String[]{
                        "........",
                        "...X....",
                        "...XX...",
                        "...XXX..",
                        "...XXXX.",
                        "...XXX..",
                        "...XX...",
                        "...X...."
                });

                // gear: 8 teeth around a 2px hole
                PATTERNS.put(GEAR, new String[]{
                        "X..XX..X",
                        "X.XXXX.X",
                        ".XXXXXX.",
                        "XXX..XXX",
                        "XXX..XXX",
                        ".XXXXXX.",
                        "X.XXXX.X",
                        "X..XX..X"
                });

                // minimize dash
                PATTERNS.put(MIN, new String[]{
                        "........",
                        "........",
                        "........",
                        "XXXXXXXX",
                        "XXXXXXXX",
                        "........",
                        "........",
                        "........"
                });

                // close cross
                PATTERNS.put(CLOSE, new String[]{
                        "XX....XX",
                        "XXX..XXX",
                        ".XXXXXX.",
                        "..XXXX..",
                        "..XXXX..",
                        ".XXXXXX.",
                        "XXX..XXX",
                        "XX....XX"
                });

                // reset: refresh mirrored (arrow on the left)
                PATTERNS.put(RESET, new String[]{
                        "..XXXX..",
                        ".X....X.",
                        "XX.....X",
                        "XXX....X",
                        ".XX....X",
                        ".X.....X",
                        ".X....X.",
                        "..XXXX.."
                });
        }

        private WDIcons() {
        }

        /**
         * Draws an 8x8 pattern centered at (cx, cy) scaled by {@code scale}
         * pixels per pattern cell. All icons share one silhouette size, so
         * the toolbar looks uniform.
         */
        public static void draw(GuiGraphicsExtractor gg, String id, int cx, int cy, int scale, int color) {
                String[] rows = PATTERNS.get(id);
                if (rows == null || scale <= 0)
                        return;

                int size = 8 * scale;
                int x0 = cx - size / 2;
                int y0 = cy - size / 2;

                for (int r = 0; r < 8; r++) {
                        String row = rows[r];

                        for (int c = 0; c < 8; c++) {
                                if (row.charAt(c) == 'X')
                                        gg.fill(x0 + c * scale, y0 + r * scale, x0 + (c + 1) * scale, y0 + (r + 1) * scale, color);
                        }
                }
        }
}
