package dev.svvagga.webhub.config;

import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.config.annoconfg.AnnoCFG;
import dev.svvagga.webhub.config.annoconfg.annotation.format.*;
import dev.svvagga.webhub.config.annoconfg.annotation.value.Default;
import dev.svvagga.webhub.config.annoconfg.annotation.value.DoubleRange;
import dev.svvagga.webhub.config.annoconfg.annotation.value.IntRange;

@Config(type = Config.Type.CLIENT)
public class ClientConfig {
        public static void init() {
                normalizeTablets();
        }
        
        @Name("load_distance")
        @Comment("How far (in blocks) you can be before a screen starts rendering")
        @Translation("config.webhub.load_distance")
        @DoubleRange(minV = 0, maxV = Double.MAX_VALUE)
        @Default(valueD = 46)
        public static double loadDistance = 46.0;
        
        @Name("unload_distance")
        @Comment("How far you can be before a screen stops rendering")
        @Translation("config.webhub.unload_distance")
        @DoubleRange(minV = 0, maxV = Double.MAX_VALUE)
        @Default(valueD = 48)
        public static double unloadDistance = 48.0;

        @Name("screen_brightness")
        @Comment({
                        "Brightness of the browser image on the screens",
                        "100 = full bright: the page is shown exactly as bright as a real monitor,",
                        "and does NOT depend on the world light level around the screen",
                        "Lower values dim the image (useful for dark builds or eye comfort),",
                        "values above 100 make the picture BRIGHTER than the real page",
                        "(130 = +30% brightness). You can adjust it live while the keyboard",
                        "mode is open: use the - / + buttons at the top or the [ and ] keys;",
                        "the value is saved and reused for all screens.",
        })
        @Translation("config.webhub.screen_brightness")
        @IntRange(minV = 0, maxV = 300)
        @Default(valueI = 130)
        public static int screenBrightness = 130;

        @Name("screen_contrast")
        @Comment({
                        "Contrast of the browser image on the screens, in percent.",
                        "100 = no change; values above 100 add a slight contrast S-curve",
                        "around display mid-grey (beta-22 shader path), making text and",
                        "colors look punchier - like a real monitor with a proper",
                        "picture mode. Unlike the old additive brightness boost this",
                        "keeps blacks black instead of washing them towards grey.",
        })
        @Translation("config.webhub.screen_contrast")
        @IntRange(minV = 100, maxV = 200)
        @Default(valueI = 112)
        public static int screenContrast = 112;

        /**
         * Persists the current client config values (e.g. after the keyboard
         * GUI changed screenBrightness with the - / + buttons).
         */
        public static void save() {
                normalizeTablets();
                CFG.save();
        }
        
        @Name("pad_resolution")
        @Comment({
                        "The resolution that minePads should use",
                        "Smaller values produce lower qualities, higher values produce higher qualities",
                        "Due to how web browsers work however, the larger this value is, the smaller text is",
                        "Also, higher values will invariably lag more",
                        "A good goto value for this would be the height of your monitor, in pixels",
                        "A standard monitor is (at least currently) 1080",
        })
        @Translation("config.webhub.pad_res")
        @IntRange(minV = 0, maxV = Integer.MAX_VALUE)
        @Default(valueI = 720)
        public static int padResolution = 720;
        
        @Name("side_pad")
        @Comment({
                        "When this is true, the minePad is placed off to the side of the screen when held, so it's visible but doesn't take up too much of the screen",
                        "When this is false, the minePad is placed closer to the center of the screen, allow it to be seen better, but taking up more of your view",
        })
        @Translation("config.webhub.side_pad")
        @Default(valueBoolean = true)
        public static boolean sidePad = true;

        @Name("browser_fps")
        @Comment({
                        "Maximum repaint rate of in-world browser screens, in frames per second",
                        "60 is the new default (smooth video); lower to 30 or less if many",
                        "visible screens make your frames drop",
        })
        @Translation("config.webhub.browser_fps")
        @IntRange(minV = 5, maxV = 120)
        @Default(valueI = 60)
        public static int browserFPS = 60;

        @Name("screen_smooth")
        @Comment({
                        "Smooth (bilinear) filtering of the browser picture.",
                        "On = smooth text and scaling; Off = sharp pixel-perfect look.",
                        "Applies immediately.",
        })
        @Translation("config.webhub.screen_smooth")
        @Default(valueBoolean = true)
        public static boolean screenSmooth = true;

        @Name("tablet_public")
        @Default(valueBoolean = true)
        public static boolean tabletPublic = true;

        @Name("tablet_preload")
        @IntRange(minV = 16, maxV = 80)
        @Default(valueI = 50)
        public static int tabletPreload = 50;

        @Name("tablet_unload")
        @IntRange(minV = 17, maxV = 96)
        @Default(valueI = 64)
        public static int tabletUnload = 64;

        @Name("tablet_limit")
        @IntRange(minV = 1, maxV = 8)
        @Default(valueI = 3)
        public static int tabletLimit = 3;

        public static void normalizeTablets(){
                tabletPreload=Math.clamp(tabletPreload,16,80);
                tabletUnload=Math.clamp(tabletUnload,tabletPreload+1,96);
                tabletLimit=Math.clamp(tabletLimit,1,8);
        }

        @Name("tablet_radius")
        @IntRange(minV = 4, maxV = 16)
        @Default(valueI = 12)
        public static int tabletRadius = 12;

        @Name("compact_toolbar")
        @Default(valueBoolean = false)
        public static boolean compactToolbar = false;

        @Name("focus_address")
        @Default(valueBoolean = false)
        public static boolean focusAddress = false;

        @Name("personal_bookmarks")
        @Default(valueStr = "")
        public static String bookmarks = "";

        @Name("browser_home")
        @Comment({
                        "Home page of the standalone built-in browser (B key).",
                        "Empty = the common home_page is used.",
        })
        @Translation("config.webhub.browser_home")
        @Default(valueStr = "")
        public static String browserHome = "";

        @Name("screen_srgb")
        @Comment({
                        "Upload the browser picture as an sRGB texture.",
                        "Fixes the washed-out, greyish colors on modern color-managed",
                        "render pipelines. Turn this off only if your screen looks",
                        "TOO DARK after an update.",
        })
        @Translation("config.webhub.screen_srgb")
        @Default(valueBoolean = true)
        public static boolean screenSRGB = true;

        @Name("keep_alive_screens")
        @Comment({
                        "How many screens keep their browser running while their chunk is unloaded or you are out of range",
                        "When you come back, the page continues exactly where it was instead of reloading",
                        "0 disables the keep-alive cache (screens reload like before)",
        })
        @Translation("config.webhub.keep_alive_screens")
        @IntRange(minV = 0, maxV = 64)
        @Default(valueI = 6)
        public static int keepAliveScreens = 6;

        @Name("browser_volume")
        @Comment("Local HTML media volume for the personal browser and world screens")
        @Translation("config.webhub.browser_volume")
        @IntRange(minV = 0, maxV = 100)
        @Default(valueI = 100)
        public static int browserVolume = 100;

        @Name("browser_license_accepted")
        @Comment({
                        "Internal flag: true after you accepted the built-in browser license /",
                        "security notice once. Set it back to false to see the notice again.",
        })
        @Translation("config.webhub.browser_license_accepted")
        @Default(valueBoolean = false)
        public static boolean browserLicenseAccepted = false;

        @Name("personal_width")
        @IntRange(minV = 0, maxV = 3840)
        @Default(valueI = 0)
        public static int personalWidth = 0;

        @Name("personal_zoom")
        @IntRange(minV = 50, maxV = 250)
        @Default(valueI = 100)
        public static int personalZoom = 100;

        // Preserve the installed quality factor for world screens only.
        @Name("browser_scale")
        @Translation("config.webhub.browser_scale")
        @DoubleRange(minV = 0.5, maxV = 2.0)
        @Default(valueD = 1)
        public static double browserScale = 1.0;

        @Comment({
                        "Options relating to input handling"
        })
        @CFGSegment("input")
        public static class Input {
                @Name("keyboard_camera")
                @Comment({
                                "If this is on, entering a keyboard smoothly glides the RENDER",
                                "camera onto the screen: it checks the monitor scale (block",
                                "width/height) and your field of view and parks perpendicular",
                                "in front of the face, so the screen fills the view like a real",
                                "monitor. The player body stays where it is - nothing is sent",
                                "to the server (works identically on dedicated servers).",
                })
                @Translation("config.webhub.keyboard_camera")
                @Default(valueBoolean = true)
                public static boolean keyboardCamera = true;

                @Name("switch_buttons")
                @Comment("If the left and right buttons should be swapped when using a laser")
                @Translation("config.webhub.switch_buttons")
                @Default(valueBoolean = true)
                public static boolean switchButtons = true;
        }

        @SuppressWarnings("unused")
        public static void postLoad() {
                loadDistance = Math.clamp(loadDistance, 4, 128);
                if (unloadDistance < loadDistance + 2.0)
                        unloadDistance = loadDistance + 2.0;

                double effectiveLoad = loadDistance;
                double effectiveUnload = unloadDistance;

                // cache pad resolution
                WebHub.INSTANCE.padResY = padResolution;
                WebHub.INSTANCE.padResX = WebHub.INSTANCE.padResY * WebHub.PAD_RATIO;

                // cache unload/load distances
                WebHub.INSTANCE.unloadDistance2 = effectiveUnload * effectiveUnload;
                WebHub.INSTANCE.loadDistance2 = effectiveLoad * effectiveLoad;
        }
    // Bind only after Java has initialized all default field values.
        private static final AnnoCFG CFG = new AnnoCFG(ClientConfig.class);
}
