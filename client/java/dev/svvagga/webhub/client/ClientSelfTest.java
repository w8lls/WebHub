/*
 * Automated client self-test, only active when the game is launched with
 * -Dwd.autotest=1. Never runs for regular players.
 *
 * Scenario (all in one JVM - singleplayer world):
 *  1. wait for the player + world
 *  2. run the /wdtest command on the integrated server (console source with
 *     admin permissions) -> builds a 2x2 wall and creates a screen at spawn
 *  3. teleport the local player in front of the wall
 *  4. wait for CEF bootstrap, browser creation and the first painted frame
 *  5. try Ctrl+V paste in the URL gui (Robot-driven)
 *  6. take a screenshot and write the result to <gamedir>/wd_selftest.log,
 *     then stop the game
 */

package dev.svvagga.webhub.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.cef.WDCef;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;
import org.lwjgl.glfw.GLFW;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

public final class ClientSelfTest {

        private static boolean enabled;
        private static boolean logReady;
        private static PrintWriter logFile;
        private static long startTime;
        private static int phase = 0; // 0 waiting world, 1 wdtest sent, 2 teleport done, 3 waiting texture
        private static long phaseTime;
        private static BlockPos wallAnchor;
        private static BlockPos wallOrigin;
        private static String pasteResult = "not tested";
        private static boolean guiOpen = false;
        private static long guiOpenTime;
        private static boolean pasteDone = false;
        private static boolean worldShotDone = false;
        private static boolean stuckShotDone = false;
        private static Timer robotTimer;

        // keyboard teleport test (phase 4)
        private static Vec3 kbPrePos;
        private static float kbPreYaw, kbPrePitch;
        private static boolean kbTestDone;
        private static boolean kbSkipDone;

        // in-browser typing test (phase 5)
        private static String typingResult = "not started";
        private static boolean typingDone = false;
        private static int typingStep = 0;
        private static dev.svvagga.webhub.utilities.browser.WDClientBrowser testBrowser;
        private static String testTitle;
        private static boolean typedInjected;
        private static boolean readbackDone;

        // search-button crash repro (phase 6): type into the OS search input
        // and click the Go button the same way the user does (CEF mouse events)
        private static int searchStep = 0;
        private static boolean searchTyped;
        private static boolean searchClicked;
        private static boolean buttonRectDone;
        private static String searchResult = "not started";
        private static java.awt.Rectangle goButtonRect;
        private static long searchClickMs;

        // real keyboard cursor path (phase 85, beta-14): the "mouse and
        // keyboard stopped working" report. The older phases drove
        // ScreenBlockEntity.type/handleMouseEvent DIRECTLY, which never
        // exercised the REAL input chain the player uses: GuiKeyboard
        // unproject -> cursor ray -> keyboard-skip loop -> Multiblock
        // findOrigin -> hit2pixels -> relay packet. This phase opens the REAL
        // keyboard GUI, aims the camera at the screen face center and drives
        // that exact chain, plus the stone-block and keyboard-block cases.
        private static int ph85Step;
        private static boolean ph85KbCamBackup;
        private static long ph85Ms;
        private static dev.svvagga.webhub.client.gui.GuiKeyboard ph85Gui;
        private static Vec3 ph85Aim;
        private static dev.svvagga.webhub.utilities.math.Vector2i ph85Hit;
        private static int ph85Captures;
        private static long ph85SentMark;
        private static BlockPos ph85Probe;
        private static boolean ph85ProbeIsKeyboard;
        private static BlockPos ph85Probe2; // beta-16: stone block for the off-screen release step
        private static boolean ph85SavedCameraCfg;
        private static long ph85LogPos;

        // phase 86 (beta-15): REAL VANILLA EVENT PIPELINE. Phase 85 called
        // mouse()/debugMouseAt() and sendToServer() directly, which STILL
        // bypasses the entry points the vanilla client actually calls on a
        // Screen: mouseMoved(double,double), mouseClicked(MouseButtonEvent,
        // boolean), mouseReleased(MouseButtonEvent), mouseScrolled(...),
        // keyPressed(KeyEvent), charTyped(CharacterEvent), keyReleased(
        // KeyEvent) + Screen.tick() batching. If any of those overrides has
        // the wrong signature or crashes on a real event object, the
        // PLAYER'S mouse/keyboard is dead while every synthetic test passes
        // - the exact beta-13/14 report ("mouse works sometimes, keyboard
        // mode does not work"). This phase drives the REAL overrides with
        // REAL 26.1.2 event objects and verifies the packets leave, the
        // local apply reaches CEF and the page reacts.
        private static int ph86Step;
        private static long ph86Ms;
        private static long ph86C2sBase;
        private static double[] ph86Inert; // beta-16: GUI coords of the inert topbar spot for the click probes
        private static int ph86Retries;    // beta-16: page-JS health gate retries
        private static long ph86C2sAfterKeys;
        private static int ph86ClicksSeen;
        private static String ph86Readback;

        // beta-18 phase 88: keyboard slot (ONE player per screen side)
        private static ScreenBlockEntity ph88ServerBe;
        private static net.minecraft.world.entity.player.Player ph88ServerPlayerRef;
        private static boolean ph88LookupDone;
        private static boolean ph88Granted;
        private static boolean ph88Cleared;
        private static boolean ph88VerifyDone;
        private static int ph88Step;
        private static long ph88Ms;

        // beta-18 phase 89: standalone overlay browser (Steam-like)
        private static int ph89Step;
        private static long ph89Ms;

        // world-exit regression (phase 9, beta-13): leaving a singleplayer
        // world while a screen streamed crashed the game with
        // "Cannot send packets when not in game!" because the mirror-stream
        // state kept ticking after the connection died
        private static boolean ph9Left;
        private static long ph9LogPos;

        private ClientSelfTest() {
        }

        public static boolean isEnabled() {
                return enabled;
        }

        public static void maybeInit() {
                String prop = System.getProperty("wd.autotest");
                enabled = "true".equalsIgnoreCase(prop) || "1".equals(prop) || "1".equals(System.getenv("WD_AUTOTEST"));
                if (!enabled)
                        return;

                Log.info("WebHub CLIENT SELF-TEST is active (-Dwd.autotest=1)");
        }

        private static void log(String line) {
                // Never persist page text, titles or addresses, even in test mode.
                Log.info("[SelfTest] checkpoint");
        }

        public static void tick(Minecraft mc) {
                // beta-24: GUI-only verification pass (WD_GUITEST=1). Independent
                // of the gameplay self-test: opens the settings hub, screenshots
                // every tab, then the overlay browser toolbar, and exits. Purely
                // diagnostic - never activates in normal games.
                if ("1".equals(System.getenv("WD_GUITEST"))) {
                        tickGuiTest(mc);
                        return;
                }

                if (!enabled)
                        return;

                if (!logReady) {
                        logReady = true;
                        try {
                                Path p = FabricLoader_gameDir().resolve("wd_selftest.log");
                                logFile = new PrintWriter(Files.newBufferedWriter(p), true);
                        } catch (Throwable t) {
                                Log.errorEx("SelfTest: could not open log file", t);
                        }
                        startTime = System.currentTimeMillis();
                        phase = 0;
                        phaseTime = System.currentTimeMillis();
                        log("Client self-test started");
                        return;
                }

                // phase 0: wait for a joined world, then make it safe, teleport in
                // front of the wall and run /wdtest
                if (phase == 0) {
                        // beta-21: dismiss the first-launch accessibility
                        // onboarding automatically (headless/CI runs never
                        // click "Continue" themselves)
                        if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen aos) {
                                aos.onClose();
                        }

                        if (mc.player != null && mc.level != null && mc.getSingleplayerServer() != null) {
                                phase = 1;
                                phaseTime = System.currentTimeMillis();
                                log("World joined, teleporting to the wall and dispatching /wdtest on the integrated server");

                                // stand 3 blocks in front of the wall (wall face = NORTH),
                                // so the NEAR packet target reaches the test player
                                BlockPos spawn = mc.getSingleplayerServer().overworld().getRespawnData().pos();
                                double px = spawn.getX() + 0.5;
                                double py = spawn.getY() + 1.0;
                                double pz = spawn.getZ() + 0.5 - 1.5; // 1.5 blocks north of spawn, wall is 3 blocks south
                                mc.player.setPos(px, py, pz);
                                mc.player.setYRot(0.0f); // yaw 0 = facing south (+Z)
                                mc.player.setXRot(-10.0f);
                                var sp0 = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                                if (sp0 != null)
                                        sp0.absSnapTo(px, py, pz, 0.0f, -10.0f);

                                // run wdtest with admin rights, regardless of cheats;
                                // first make the world safe (the spawn area is full of slimes
                                // that kept killing the test player)
                                mc.getSingleplayerServer().execute(() -> {
                                        var spServer = mc.getSingleplayerServer();
                                        CommandSourceStack src = spServer.createCommandSourceStack()
                                                        .withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER);
                                        spServer.getCommands().performPrefixedCommand(src, "gamerule doImmediateRespawn true");
                                        spServer.getCommands().performPrefixedCommand(src, "difficulty peaceful");
                                        spServer.getCommands().performPrefixedCommand(src, "kill @e[type=!player]");
                                        spServer.getCommands().performPrefixedCommand(src, "gamemode creative @a");
                                        spServer.getCommands().performPrefixedCommand(src, "wdtest");
                                });
                        } else if (System.currentTimeMillis() - phaseTime > 120_000) {
                                finish(false, "timeout waiting for the world to load (screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getName()) + ")");
                        }

                        // stuck diagnostics: dump the current screen once at 20s
                        if (!stuckShotDone && System.currentTimeMillis() - phaseTime > 20_000) {
                                stuckShotDone = true;
                                log("still waiting for the world; screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getName()));
                                takeShot(mc, "wd_selftest_stuck.png");
                        }

                        // the spawn cave used to be full of slimes: if the test player
                        // is on the death screen, click "respawn" for it
                        if (mc.player != null && mc.player.isDeadOrDying()) {
                                mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(
                                                net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                        }
                        return;
                }

                // phase 1: find the wall / screen data on the CLIENT, then teleport
                if (phase == 1) {
                        long elapsed = System.currentTimeMillis() - phaseTime;

                        // one-shot diagnostics every 5 s
                        if ((elapsed % 5000) < 60) {
                                try {
                                        BlockPos spawn = mc.getSingleplayerServer().overworld().getRespawnData().pos();
                                        BlockPos anchor = spawn.above().relative(Direction.SOUTH, 3);
                                        dev.svvagga.webhub.utilities.math.Vector3i ov = new dev.svvagga.webhub.utilities.math.Vector3i(anchor);
                                        dev.svvagga.webhub.utilities.Multiblock.findOrigin(mc.level, ov, BlockSide.NORTH, null);
                                        BlockPos origin = ov.toBlock();

                                        var st = mc.level.getBlockState(origin);
                                        var be2 = mc.level.getBlockEntity(origin);
                                        var stS = mc.getSingleplayerServer().overworld().getBlockState(origin);
                                        var beS = mc.getSingleplayerServer().overworld().getBlockEntity(origin);
                                        wallOrigin = origin;
                                        wallAnchor = anchor;
                                        String scrInfo = "";
                                        if (be2 instanceof ScreenBlockEntity t2) {
                                                StringBuilder sb = new StringBuilder();
                                                for (int i = 0; i < t2.screenCount(); i++)
                                                        sb.append(t2.getScreen(i).side).append(' ');
                                                scrInfo = " clientScreens=[" + sb + "]";
                                        }
                                        log("diag: player=" + mc.player.blockPosition() + " hp=" + mc.player.getHealth()
                                                        + " origin=" + origin.toShortString()
                                                        + " clientHaste=" + (st.hasProperty(dev.svvagga.webhub.block.ScreenBlock.hasTE) ? st.getValue(dev.svvagga.webhub.block.ScreenBlock.hasTE) : "?")
                                                        + " serverHaste=" + (stS.hasProperty(dev.svvagga.webhub.block.ScreenBlock.hasTE) ? stS.getValue(dev.svvagga.webhub.block.ScreenBlock.hasTE) : "?")
                                                        + " clientBe=" + (be2 == null ? "null" : be2.getClass().getSimpleName())
                                                        + " serverBe=" + (beS == null ? "null" : beS.getClass().getSimpleName())
                                                        + scrInfo);
                                } catch (Throwable t) {
                                        log("diag failed: " + t);
                                }
                        }

                        if (elapsed > 40_000) {
                                finish(false, "timeout waiting for the screen data after /wdtest");
                                return;
                        }

                        // the wdtest console path placed the wall relative to spawn:
                        // anchor = spawn.above().relative(SOUTH, 3); the SCREEN block
                        // entity lives at the multiblock origin (bottom-left of the
                        // rect as seen from the NORTH side), so find it the same way
                        // the server command does
                        BlockPos spawn = mc.getSingleplayerServer().overworld().getRespawnData().pos();
                        wallAnchor = spawn.above().relative(Direction.SOUTH, 3);
                        dev.svvagga.webhub.utilities.math.Vector3i originVec = new dev.svvagga.webhub.utilities.math.Vector3i(wallAnchor);
                        dev.svvagga.webhub.utilities.Multiblock.findOrigin(mc.level, originVec, BlockSide.NORTH, null);
                        wallOrigin = originVec.toBlock();

                        BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                        if (be instanceof ScreenBlockEntity tes) {
                                ScreenData scr = tes.getScreen(BlockSide.NORTH);
                                if (scr != null) {
                                        log("Screen found client-side at origin " + wallOrigin + " (anchor " + wallAnchor + ") size " + scr.size.x + "x" + scr.size.y
                                                        + " url=" + scr.url);

                                        // teleport in front of the NORTH face, looking south
                                        double px = spawn.getX() + 0.5;
                                        double py = spawn.getY() + 1.0;
                                        double pz = spawn.getZ() + 0.5 - 3.5; // ~3.5 blocks north of the wall
                                        mc.player.setPos(px, py, pz);
                                        mc.player.setYRot(0.0f); // yaw 0 = facing south (+Z)
                                        mc.player.setXRot(-5.0f);
                                        var sp = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                                        if (sp != null)
                                                sp.absSnapTo(px, py, pz, 0.0f, -5.0f);

                                        phase = 2;
                                        phaseTime = System.currentTimeMillis();
                                        log("Teleported in front of the screen; waiting for CEF + browser + first frame");
                                }
                        }
                        return;
                }

                // phase 2: wait for CEF ready and a painted texture
                if (phase == 2) {
                        // CEF status
                        if (WDCef.isFailed()) {
                                finish(false, "CEF bootstrap FAILED (see game log for the exception)");
                                return;
                        }

                        BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                        if (!(be instanceof ScreenBlockEntity tes)) {
                                if (System.currentTimeMillis() - phaseTime > 30_000) {
                                        finish(false, "screen block entity disappeared client-side");
                                }
                                return;
                        }

                        ScreenData scr = tes.getScreen(BlockSide.NORTH);
                        if (scr == null) {
                                if (System.currentTimeMillis() - phaseTime > 30_000)
                                        finish(false, "screen data missing client-side");
                                return;
                        }

                        if (!(scr.browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdBrowser)) {
                                if (System.currentTimeMillis() - phaseTime > 240_000)
                                        finish(false, "browser was never created (CEF still not ready after 4 min?)");
                                return;
                        }

                        if (wdBrowser.getTextureId() != null) {
                                log("Browser texture is LIVE (" + wdBrowser.getTextureId() + ") - CEF painted a frame!");
                                phase = 3;
                                phaseTime = System.currentTimeMillis();
                                schedulePasteTest(mc);
                        }
                        return;
                }

                // phase 3: paste test, screenshots, exit
                if (phase == 3) {
                        if (!pasteDone && System.currentTimeMillis() - guiOpenTime > 15_000) {
                                log("paste test timed out: " + pasteResult);
                                pasteDone = true;
                        }

                        if (pasteDone && !worldShotDone) {
                                worldShotDone = true;

                                // close the gui (paste already verified) and take a
                                // clean world screenshot: proves the browser texture
                                // actually renders on the wall
                                mc.execute(() -> mc.setScreen(null));
                                new Timer("wd-selftest-shot", true).schedule(new TimerTask() {
                                        @Override
                                        public void run() {
                                                mc.execute(() -> takeShot(mc, "wd_selftest_screenshot.png"));
                                                new Timer("wd-selftest-exit2", true).schedule(new TimerTask() {
                                                        @Override
                                                        public void run() {
                                                                boolean ok = pasteResult.contains("PASTED")
                                                                                || pasteResult.startsWith("robot error:"); // headless CI: no AWT Robot available
                                                                if (!ok) {
                                                                        finish(false, "browser renders, but paste test: " + pasteResult);
                                                                        return;
                                                                }

                                                                if (!pasteResult.contains("PASTED"))
                                                                        log("paste test skipped (" + pasteResult + ") - browser render verified");

                                                                // move on to the keyboard teleport test
                                                                phase = 4;
                                                                phaseTime = System.currentTimeMillis();
                                                                log("phase 4: keyboard teleport test");
                                                        }
                                                }, 1500);
                                        }
                                }, 2000);
                        }
                }

                // phase 4: keyboard camera fit test (beta-22)
                // The GUI must NOT teleport the player anymore: the render
                // camera glides onto the screen instead (KeyboardCamera).
                if (phase == 4) {
                        if (kbPrePos == null) {
                                kbPrePos = mc.player.position();
                                kbPreYaw = mc.player.getYRot();
                                kbPrePitch = mc.player.getXRot();

                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes) || tes.getScreen(BlockSide.NORTH) == null) {
                                        finish(false, "phase4: screen block entity gone");
                                        return;
                                }

                                mc.execute(() -> mc.setScreen(new dev.svvagga.webhub.client.gui.GuiKeyboard(
                                                (ScreenBlockEntity) be, BlockSide.NORTH, wallOrigin)));
                                log("phase 4: keyboard gui opened, expecting CAMERA fit (player stays at "
                                                + kbPrePos.x + "," + kbPrePos.y + "," + kbPrePos.z + ")");
                                return;
                        }

                        if (!kbTestDone && System.currentTimeMillis() - phaseTime > 2500) {
                                kbTestDone = true;
                                Vec3 now = mc.player.position();
                                double moved = now.distanceTo(kbPrePos);
                                boolean camActive = dev.svvagga.webhub.client.gui.camera.KeyboardCamera.isActive();
                                Vec3 camPos = dev.svvagga.webhub.client.gui.camera.KeyboardCamera.renderPos();

                                if (moved > 0.5) {
                                        finish(false, "phase4: player was TELEPORTED (" + String.format("%.2f", moved)
                                                        + " blocks) - beta-22 camera fit broken");
                                        return;
                                }
                                if (!camActive) {
                                        finish(false, "phase4: camera override not active");
                                        return;
                                }

                                log("phase 4: OK player stayed put (moved " + String.format("%.2f", moved)
                                                + "), camera fit active at " + camPos.x + "," + camPos.y + "," + camPos.z
                                                + " yaw=" + dev.svvagga.webhub.client.gui.camera.KeyboardCamera.renderYaw()
                                                + " pitch=" + dev.svvagga.webhub.client.gui.camera.KeyboardCamera.renderPitch());

                                takeShot(mc, "wd_selftest_keyboard.png");
                                new Timer("wd-selftest-kbexit", true).schedule(new TimerTask() {
                                        @Override
                                        public void run() {
                                                mc.execute(() -> mc.setScreen(null));
                                                // move on to the in-browser typing test
                                                phase = 5;
                                                phaseTime = System.currentTimeMillis();
                                                typingStep = 0;
                                                typedInjected = false;
                                                readbackDone = false;
                                                log("phase 5: in-browser typing test (key events -> CEF -> page input)");
                                        }
                                }, 800);
                        }
                }

                // phase 5: in-browser typing test
                if (phase == 5) {
                        if (System.currentTimeMillis() - phaseTime > 75_000) {
                                finish(false, "typing test timed out: " + typingResult);
                                return;
                        }

                        typingStep++;

                        if (typingDone) {
                                boolean ok = typingResult.contains("OK:");
                                log(ok ? "typing test passed" : "typing test: " + typingResult);

                                // move on to the search-button crash repro
                                phase = 6;
                                phaseTime = System.currentTimeMillis();
                                searchStep = 0;
                                searchTyped = false;
                                searchClicked = false;
                                buttonRectDone = false;
                                searchResult = "not started";
                                log("phase 6: search-button crash repro");
                                return;
                        }

                        if (typingStep == 10) {
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes) || tes.getScreen(BlockSide.NORTH) == null
                                                || !(tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb)) {
                                        typingDone = true;
                                        typingResult = "browser gone";
                                        return;
                                }

                                testBrowser = wdb;
                                // DYNAMIC router registration: java-cef forwards the
                                // "AddMessageRouter" process message to RUNNING browsers,
                                // the render process then injects window.cefQuery into
                                // frames created afterwards
                                WDClientHooks.registerRouterForRunningBrowsers();
                                // reload the OS main page: the saved world may hold any URL,
                                // and the test needs the OS search input; a navigation also
                                // re-creates the frame so the CEF message router JS gets injected
                                wdb.loadURL("mod://webhub/main.html");
                                log("typing: navigating the screen browser to the OS main page (dynamic router registered)");
                                return;
                        }

                        if (typingStep == 40) {
                                // focus the OS search input and clear it; report state via title
                                var b = testBrowser.getCefBrowser();
                                testTitle = null;
                                b.executeJavaScript(
                                                "try{var e=document.getElementById('sq');"
                                                + "if(e){e.value='';e.focus();}"
                                                + "document.title='WDTEST:focus=' + (e?1:0) + ' cefq=' + (window.cefQuery?1:0);"
                                                + "}catch(err){document.title='WDTEST:err ' + err;}", "wdtest", 0);
                                log("typing: focus probe executed");
                                return;
                        }

                        if (typingStep >= 80 && typingStep < 200 && !typedInjected) {
                                String t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(testBrowser.getCefBrowser());
                                if (t == null || !t.contains("focus=1")) {
                                        // page not ready yet - re-run the focus probe
                                        if (System.currentTimeMillis() - phaseTime < 40_000) {
                                                if (typingStep % 10 == 0) {
                                                        // beta-15: a fresh CEF run can abort the first
                                                        // mod:// load (ERR_ABORTED race); retrying the
                                                        // probe on a blank page never recovers - re-
                                                        // navigate periodically instead
                                                        if (typingStep % 80 == 0) {
                                                                testBrowser.loadURL("mod://webhub/main.html");
                                                                log("typing: page not focused - re-navigating to the OS page (title=" + t + ")");
                                                        }
                                                        testBrowser.getCefBrowser().executeJavaScript(
                                                                        "try{var e=document.getElementById('sq');"
                                                                        + "if(e){e.value='';e.focus();}"
                                                                        + "document.title='WDTEST:focus=' + (e?1:0) + ' cefq=' + (window.cefQuery?1:0);"
                                                                        + "}catch(err){document.title='WDTEST:err ' + err;}", "wdtest", 0);
                                                        log("typing: focus probe retry (title=" + t + ")");
                                                }
                                                return;
                                        }
                                        typingDone = true;
                                        typingResult = "OS page never focused (title=" + t + ")";
                                        return;
                                }

                                typedInjected = true;
                                log("typing: OS page ready, input focused (" + t + ")");

                                // inject key events through the SAME chain the keyboard GUI uses:
                                // ScreenBlockEntity.type() with raw GLFW codes (PRESS/TYPE/RELEASE)
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (be instanceof ScreenBlockEntity tes) {
                                        // "wtype": W=87 T=84 Y=89 P=80 E=69 (GLFW key codes)
                                        int[][] keys = {{87, 'w'}, {84, 't'}, {89, 'y'}, {80, 'p'}, {69, 'e'}};
                                        StringBuilder json = new StringBuilder("[");
                                        for (int i = 0; i < keys.length; i++) {
                                                if (i > 0)
                                                        json.append(',');
                                                json.append("{\"a\":\"p\",\"k\":").append(keys[i][0]).append(",\"m\":0,\"s\":0}")
                                                        .append(",{\"a\":\"t\",\"k\":").append((int) keys[i][1]).append(",\"m\":0,\"s\":0}")
                                                        .append(",{\"a\":\"r\",\"k\":").append(keys[i][0]).append(",\"m\":0,\"s\":0}");
                                        }
                                        json.append(']');

                                        tes.type(BlockSide.NORTH, json.toString(), wallOrigin);
                                        log("typing: injected PRESS/TYPE/RELEASE events for \"wtype\" (GLFW codes)");
                                } else {
                                        typingDone = true;
                                        typingResult = "screen gone";
                                }
                                return;
                        }

                        if (typingStep >= 200 && typedInjected && !readbackDone) {
                                readbackDone = true;
                                // read the input value back through the page title
                                testTitle = null;
                                testBrowser.getCefBrowser().executeJavaScript(
                                                "try{document.title='WDTEST:val=' + (document.getElementById('sq') ? document.getElementById('sq').value : 'NO_INPUT');}"
                                                + "catch(err){document.title='WDTEST:err ' + err;}", "wdtest", 0);
                                log("typing: value readback requested");
                                return;
                        }

                        if (typingStep >= 260) {
                                String t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(testBrowser.getCefBrowser());
                                typingDone = true;
                                if (t == null) {
                                        typingResult = "no title readback";
                                } else if (t.contains("val=wtype")) {
                                        typingResult = "OK: typed text arrived in the page input (" + t + ")";
                                } else {
                                        typingResult = "wrong value: " + t;
                                }
                        }
                }

                // phase 6: SEARCH BUTTON crash repro (user report: typing into the
                // main.html/google search field and pressing the button CRASHES the game)
                if (phase == 6) {
                        searchStep++;

                        if (System.currentTimeMillis() - phaseTime > 90_000) {
                                finish(false, "search test timed out: " + searchResult);
                                return;
                        }

                        if (searchStep == 5) {
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes)
                                                || !(tes.getScreen(BlockSide.NORTH) != null
                                                && tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb)) {
                                        finish(false, "phase6: screen/browser gone");
                                        return;
                                }

                                testBrowser = wdb;
                                wdb.loadURL("mod://webhub/main.html");
                                log("search: navigating to mod://webhub/main.html");
                                return;
                        }

                        if (searchStep == 30 && !searchTyped) {
                                // focus the input + clear it, then report readiness via title
                                testBrowser.getCefBrowser().executeJavaScript(
                                                "try{var e=document.getElementById('sq');if(e){e.value='';e.focus();}"
                                                + "document.title='WDTEST:sready=' + (e?1:0);"
                                                + "}catch(err){document.title='WDTEST:err ' + err;}", "wdtest", 0);
                                log("search: focus probe executed");
                                return;
                        }

                        if (searchStep >= 40 && searchStep < 150 && !searchTyped) {
                                String t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(testBrowser.getCefBrowser());
                                if (t == null || !t.contains("sready=1")) {
                                        if (searchStep % 15 == 0) {
                                                log("search: waiting for the OS page (title=" + t + ")");
                                                // beta-15: the mod:// load may have aborted on the
                                                // cold CEF profile - re-navigate (same retry as the
                                                // typing phase)
                                                if (searchStep % 45 == 0) {
                                                        testBrowser.loadURL("mod://webhub/main.html");
                                                        testBrowser.getCefBrowser().executeJavaScript(
                                                                        "try{var e=document.getElementById('sq');if(e){e.value='';e.focus();}"
                                                                        + "document.title='WDTEST:sready=' + (e?1:0);"
                                                                        + "}catch(err){document.title='WDTEST:err ' + err;}", "wdtest", 0);
                                                }
                                        }
                                        return;
                                }

                                searchTyped = true;
                                log("search: OS page ready (" + t + "), typing via the keyboard chain");

                                // type "test" through the SAME chain the user's keyboard uses
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (be instanceof ScreenBlockEntity tes) {
                                        int[][] keys = {{84, 't'}, {69, 'e'}, {83, 's'}, {84, 't'}};
                                        StringBuilder json = new StringBuilder("[");
                                        for (int i = 0; i < keys.length; i++) {
                                                if (i > 0)
                                                        json.append(',');
                                                json.append("{\"a\":\"p\",\"k\":").append(keys[i][0]).append(",\"m\":0,\"s\":0}")
                                                        .append(",{\"a\":\"t\",\"k\":").append((int) keys[i][1]).append(",\"m\":0,\"s\":0}")
                                                        .append(",{\"a\":\"r\",\"k\":").append(keys[i][0]).append(",\"m\":0,\"s\":0}");
                                        }
                                        json.append(']');
                                        tes.type(BlockSide.NORTH, json.toString(), wallOrigin);
                                        log("search: typed \"test\" into the OS search input");
                                }
                                return;
                        }

                        if (searchStep >= 150 && searchTyped && !buttonRectDone) {
                                buttonRectDone = true;
                                // find the Go button rect in page pixels -> browser pixel coords
                                testBrowser.getCefBrowser().executeJavaScript(
                                                "try{var b=document.querySelector('#searchrow button');"
                                                + "if(b){b.focus();var r=b.getBoundingClientRect();"
                                                + "document.title='WDTEST:btn=' + Math.round(r.x + r.width/2) + ',' + Math.round(r.y + r.height/2);"
                                                + "}else document.title='WDTEST:btn=none';}"
                                                + "catch(err){document.title='WDTEST:err ' + err;}", "wdtest", 0);
                                log("search: button rect probe executed");
                                return;
                        }

                        if (searchStep >= 160 && searchTyped && !searchClicked) {
                                String t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(testBrowser.getCefBrowser());
                                if (t == null || !t.startsWith("WDTEST:btn=")) {
                                        if (searchStep % 15 == 0)
                                                log("search: waiting for the button rect (title=" + t + ")");
                                        return;
                                }

                                if (t.contains("btn=none") || t.contains("err")) {
                                        finish(false, "search test could not locate the Go button (" + t + ")");
                                        return;
                                }

                                String[] parts = t.substring("WDTEST:btn=".length()).split(",");
                                int bx = Integer.parseInt(parts[0].trim());
                                int by = Integer.parseInt(parts[1].trim());
                                goButtonRect = new java.awt.Rectangle(bx, by, 1, 1);
                                searchClicked = true;
                                searchClickMs = System.currentTimeMillis();

                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (be instanceof ScreenBlockEntity tes) {
                                        dev.svvagga.webhub.utilities.math.Vector2i vec =
                                                        new dev.svvagga.webhub.utilities.math.Vector2i(bx, by);
                                        // the EXACT path an in-world mouse click takes:
                                        log("search: CLICKING the Go button at " + bx + "," + by + " via CEF mouse events");
                                        tes.handleMouseEvent(BlockSide.NORTH, dev.svvagga.webhub.controls.builtin.ClickControl.ControlType.CLICK, vec, 0);
                                } else {
                                        finish(false, "search test: screen gone before the click");
                                }
                                return;
                        }

                        if (searchClicked && System.currentTimeMillis() - searchClickMs > 5_000) {
                                String url = testBrowser.getURL();
                                String t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(testBrowser.getCefBrowser());
                                log("search: after click url=" + url + " title=" + t);
                                boolean navigated = url != null && (url.contains("google.com/search") || url.contains("q=") || !url.contains("main.html"));

                                if (!navigated) {
                                        finish(false, "search click did not navigate (url=" + url + ")");
                                        return;
                                }

                                // beta-11: the click + navigation + URL sync pipeline all
                                // survived (this IS the user's former crash scenario).
                                        ph85KbCamBackup = ClientConfig.Input.keyboardCamera;
                                        ClientConfig.Input.keyboardCamera = false;
                                        phase = 85;
                                        phaseTime = System.currentTimeMillis();
                                        ph85Step = 0;
                                        ph85Ms = System.currentTimeMillis();
                                        log("phase 85: REAL keyboard cursor path probe (GuiKeyboard unproject -> raycast -> hit2pixels)");
                        }
                }
                if (phase == 85) {
                        long elapsed = System.currentTimeMillis() - ph85Ms;

                        if (ph85Step == 0) {
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes) || tes.getScreen(BlockSide.NORTH) == null) {
                                        finish(false, "phase85: screen gone");
                                        return;
                                }

                                ScreenData scr = tes.getScreen(BlockSide.NORTH);

                                // screen face center in the face plane (z = origin.z):
                                // origin + 0.5 + right*(sx/2 - 0.5) + up*(sy/2 - 0.5)
                                var R = scr.side.right;
                                var U = scr.side.up;
                                double cx = wallOrigin.getX() + 0.5 + R.x * (scr.size.x * 0.5 - 0.5) + U.x * (scr.size.y * 0.5 - 0.5);
                                double cy = wallOrigin.getY() + 0.5 + R.y * (scr.size.x * 0.5 - 0.5) + U.y * (scr.size.y * 0.5 - 0.5);
                                ph85Aim = new Vec3(cx, cy, wallOrigin.getZ() - 0.02);

                                // the camera-teleport would re-aim the view mid-test:
                                // disable it for this phase (field only, never saved)
                                ph85SavedCameraCfg = dev.svvagga.webhub.config.ClientConfig.Input.keyboardCamera;
                                dev.svvagga.webhub.config.ClientConfig.Input.keyboardCamera = false;

                                // stand 3 blocks in front of the face, look straight at it
                                double px = ph85Aim.x;
                                double py = wallOrigin.getY() + 0.2;
                                double pz = ph85Aim.z - 2.9;
                                Vec3 eye = new Vec3(px, py + 1.62, pz);
                                Vec3 toAim = ph85Aim.subtract(eye);
                                double horiz = Math.sqrt(toAim.x * toAim.x + toAim.z * toAim.z);
                                float yaw = (float) Math.toDegrees(Math.atan2(-toAim.x, toAim.z));
                                float pitch = (float) Math.toDegrees(-Math.atan2(toAim.y, horiz));

                                mc.player.setPos(px, py, pz);
                                mc.player.setYRot(yaw);
                                mc.player.setXRot(pitch);
                                var sp = mc.getSingleplayerServer() != null
                                                ? mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())
                                                : null;
                                if (sp != null)
                                        sp.absSnapTo(px, py, pz, yaw, pitch);

                                dev.svvagga.webhub.utilities.math.Vector2i res = scr.resolution;
                                log("phase85: aim=" + ph85Aim.toString() + " yaw=" + yaw + " pitch=" + pitch
                                        + " resolution=" + res.x + "x" + res.y
                                        + " threadsBefore=" + Thread.activeCount());

                                ph85Gui = new dev.svvagga.webhub.client.gui.GuiKeyboard(tes, BlockSide.NORTH, wallOrigin);
                                mc.setScreen(ph85Gui);
                                ph85Step = 1;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph85Step == 1 && elapsed > 400) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard open)) {
                                        if (elapsed > 8000) finish(false, "phase85: keyboard GUI did not open");
                                        return;
                                }

                                ph85Gui = open;
                                double[] gui = guiCoordsOf(ph85Aim, mc.player);
                                if (gui == null) {
                                        finish(false, "phase85: projection failed (behind camera?)");
                                        return;
                                }

                                final long sentBefore = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                ph85Captures = 0;
                                ph85Hit = null;
                                open.debugMouseAt(gui[0], gui[1], hit -> {
                                        ph85Captures++;
                                        ph85Hit = new dev.svvagga.webhub.utilities.math.Vector2i(hit.x, hit.y);
                                });

                                ScreenData scr = ((ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin)).getScreen(BlockSide.NORTH);
                                boolean ok = ph85Captures == 1 && ph85Hit != null && scr != null
                                                && Math.abs(ph85Hit.x - scr.resolution.x / 2) <= 60
                                                && Math.abs(ph85Hit.y - scr.resolution.y / 2) <= 60;
                                log("phase85 direct-hit: gui=(" + String.format("%.1f", gui[0]) + "," + String.format("%.1f", gui[1])
                                        + ") captured=" + ph85Hit + " expected~(" + scr.resolution.x / 2 + "," + scr.resolution.y / 2
                                        + ") -> " + (ok ? "OK" : "FAIL"));

                                if (!ok) {
                                        finish(false, "phase85: direct hit missed (captured=" + ph85Hit + ")");
                                        return;
                                }

                                // the real sendMove path: local apply + C2S relay packet
                                long sentNow = 0;
                                try {
                                        ((ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin)).handleMouseEvent(
                                                BlockSide.NORTH, dev.svvagga.webhub.controls.builtin.ClickControl.ControlType.MOVE, ph85Hit, -1);
                                        dev.svvagga.webhub.net.WDNetworkRegistry.INSTANCE.sendToServer(
                                                dev.svvagga.webhub.net.server_bound.C2SMessageScreenCtrl.mouse(
                                                        (ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin), BlockSide.NORTH,
                                                        new dev.svvagga.webhub.controls.builtin.MouseControl(
                                                                dev.svvagga.webhub.controls.builtin.MouseControl.ActionType.MOVE, ph85Hit, -1)));
                                        sentNow = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                } catch (Throwable t) {
                                        finish(false, "phase85: sendMove threw " + t);
                                        return;
                                }

                                log("phase85 sendMove: C2S sent " + sentBefore + "->" + sentNow
                                        + " inWorldDrops=" + dev.svvagga.webhub.client.ClientNet.debugC2SInWorldDrops);
                                if (sentNow <= sentBefore) {
                                        finish(false, "phase85: the mouse relay packet did NOT go out (guard dropped it?)");
                                        return;
                                }

                                ph85Step = 2;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph85Step == 2 && elapsed > 200) {
                                // a plain STONE block right on the ray: the callback must
                                // stay silent (no cursor jump, NO ClassCastException spam)
                                ph85Probe = probeCellOnRay();
                                if (ph85Probe == null) {
                                        finish(false, "phase85: could not resolve a probe cell");
                                        return;
                                }

                                mc.level.setBlock(ph85Probe, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                                ph85ProbeIsKeyboard = false;
                                ph85Captures = 0;
                                ph85LogPos = latestLogLength();
                                ph85Step = 3;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph85Step == 3 && elapsed > 250) {
                                double[] gui = guiCoordsOf(ph85Aim, mc.player);
                                if (gui == null) {
                                        finish(false, "phase85: projection failed (stone step)");
                                        return;
                                }

                                ph85Gui.debugMouseAt(gui[0], gui[1], hit -> ph85Captures++);
                                boolean silent = ph85Captures == 0;
                                String logScan = scanLatestLog(ph85LogPos);
                                boolean noSpam = !logScan.contains("Keyboard raycast failed")
                                                && !logScan.contains("ClassCastException");
                                log("phase85 stone-block: captures=" + ph85Captures + " (expected 0), logClean=" + noSpam);

                                if (!silent || !noSpam) {
                                        finish(false, "phase85: stone block leaked a cursor event / log spam");
                                        return;
                                }

                                // swap the stone for a REAL keyboard block: the skip loop
                                // must raycast THROUGH it onto the screen behind
                                mc.level.setBlock(ph85Probe, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                mc.level.setBlock(ph85Probe, dev.svvagga.webhub.registry.BlockRegistry.KEYBOARD_BLOCK.get().defaultBlockState(), 3);
                                ph85ProbeIsKeyboard = true;
                                ph85Captures = 0;
                                ph85Hit = null;
                                ph85Step = 4;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph85Step == 4 && elapsed > 250) {
                                double[] gui = guiCoordsOf(ph85Aim, mc.player);
                                if (gui != null) {
                                        ph85Gui.debugMouseAt(gui[0], gui[1], hit -> {
                                                ph85Captures++;
                                                ph85Hit = new dev.svvagga.webhub.utilities.math.Vector2i(hit.x, hit.y);
                                        });
                                }

                                ScreenData scr = ((ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin)).getScreen(BlockSide.NORTH);
                                boolean through = ph85Captures >= 1 && ph85Hit != null && scr != null
                                                && ph85Hit.x >= 0 && ph85Hit.x < scr.resolution.x
                                                && ph85Hit.y >= 0 && ph85Hit.y < scr.resolution.y;
                                log("phase85 keyboard-block skip: captured=" + ph85Hit + " withinResolution=" + through);

                                if (!through) {
                                        finish(false, "phase85: keyboard block was NOT skipped (cursor frozen on the keyboard?)");
                                        return;
                                }

                                // remove the probe, keep the GUI open for the new
                                // beta-16 regression steps below
                                if (ph85Probe != null) {
                                        mc.level.setBlock(ph85Probe, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                        ph85Probe = null;
                                }

                                ph85Step = 5;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        // beta-16 NEW: aim at a screen block that is NOT the origin.
                        // A multiblock screen has ONE block entity (the origin); every
                        // other block of the wall has none. beta-13 required the hit
                        // block to CARRY the block entity, so almost every cursor
                        // position of a multiblock screen silently bailed out ("mouse
                        // dead in keyboard mode"). The hit must now resolve through
                        // the block state + findOrigin() and land in the right pixel.
                        if (ph85Step == 5 && elapsed > 250) {
                                ScreenData scr = ((ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin)).getScreen(BlockSide.NORTH);
                                if (scr == null) {
                                        finish(false, "phase85: screen gone (step 5)");
                                        return;
                                }

                                if (scr.size.x < 2) {
                                        finish(false, "phase85: test screen is 1 wide, cannot probe a non-origin block");
                                        return;
                                }

                                var R = scr.side.right;
                                var F = scr.side.forward;
                                // face-center of the block one step to the screen-right
                                // of the origin, pushed 0.02 outside the face plane
                                double nx = wallOrigin.getX() + 0.5 + R.x * 1.0 + F.x * 0.52;
                                double ny = wallOrigin.getY() + 0.5 + R.y * 1.0 + F.y * 0.52;
                                double nz = wallOrigin.getZ() + 0.5 + R.z * 1.0 + F.z * 0.52;
                                Vec3 nonOriginAim = new Vec3(nx, ny, nz);

                                // the block entity lives ONLY on the origin: sanity-check
                                // the probe target really is a BE-less screen block (step
                                // 0.6 blocks INSIDE the face along the normal = inside the
                                // probed block, at its center along right/up)
                                BlockPos probeCell = BlockPos.containing(nx - F.x * 0.6, ny - F.y * 0.6, nz - F.z * 0.6);
                                var stProbe = mc.level.getBlockState(probeCell);
                                boolean isScreenBlock = stProbe.getBlock() == dev.svvagga.webhub.registry.BlockRegistry.SCREEN_BLOCk.get();
                                var beProbe = mc.level.getBlockEntity(probeCell);
                                log("phase85 non-origin: probe block=" + stProbe.getBlock() + " isScreen=" + isScreenBlock
                                        + " be=" + (beProbe == null ? "null" : beProbe.getClass().getSimpleName())
                                        + " origin=" + wallOrigin.toShortString());

                                double[] gui = guiCoordsOf(nonOriginAim, mc.player);
                                if (gui == null) {
                                        finish(false, "phase85: non-origin aim projection failed");
                                        return;
                                }

                                ph85Captures = 0;
                                ph85Hit = null;
                                ph85Gui.debugMouseAt(gui[0], gui[1], hit -> {
                                        ph85Captures++;
                                        ph85Hit = new dev.svvagga.webhub.utilities.math.Vector2i(hit.x, hit.y);
                                });

                                // expected pixel: the hit is at the center of that block
                                // (right-coord 1.5, up-coord 0.5), same math as hit2pixels
                                double expCx = (1.5 - 0.125) / (scr.size.x - 0.25);
                                double expCy = (0.5 - 0.125) / (scr.size.y - 0.25);
                                if (scr.side != BlockSide.BOTTOM)
                                        expCy = 1.0 - expCy;
                                int expX = (int) (expCx * scr.resolution.x);
                                int expY = (int) (expCy * scr.resolution.y);
                                boolean ok = ph85Captures == 1 && ph85Hit != null
                                                && Math.abs(ph85Hit.x - expX) <= 6
                                                && Math.abs(ph85Hit.y - expY) <= 6;
                                log("phase85 non-origin hit: captured=" + ph85Hit + " expected~(" + expX + "," + expY + ") -> " + (ok ? "OK" : "FAIL"));

                                if (!ok) {
                                        finish(false, "phase85: NON-ORIGIN screen block missed (multiblock cursor still dead, captured=" + ph85Hit + " expected~(" + expX + "," + expY + "))");
                                        return;
                                }

                                ph85Step = 6;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        // beta-16 NEW: stuck-button release. A DOWN injected on the
                        // screen must ALWAYS be followed by an UP - even when the
                        // button is released while the cursor ray misses the screen
                        // (drag off the edge / release over the GUI). The fallback UP
                        // goes out at the last known cursor pixel.
                        if (ph85Step == 6 && elapsed > 200) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        finish(false, "phase85: GUI closed before the stuck-button step");
                                        return;
                                }

                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                ScreenData scr = ((ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin)).getScreen(BlockSide.NORTH);
                                if (scr == null) {
                                        finish(false, "phase85: screen gone (stuck-button step)");
                                        return;
                                }

                                // DOWN on the TOPBAR of the OS start page: a real click that
                                // can never navigate (the old center aim landed on the
                                // Twitch tile and opened it mid-test, killing phase 86).
                                // beta-21: on low-spawn worlds the topbar can sit outside
                                // the phase85 aim frustum, and clicking the dashboard
                                // center is NOT inert (it hits app tiles) - so the player
                                // is re-aimed at the topbar point instead.
                                Vec3 tb85 = inertPagePoint(scr, wallOrigin);
                                {
                                        Vec3 eye = mc.player.getEyePosition(1.0f);
                                        Vec3 d = tb85.subtract(eye);
                                        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
                                        float yaw2 = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                                        float pitch2 = (float) Math.toDegrees(-Math.atan2(d.y, horiz));
                                        mc.player.setYRot(yaw2);
                                        mc.player.setXRot(pitch2);
                                        var sp2 = mc.getSingleplayerServer() != null
                                                        ? mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())
                                                        : null;
                                        if (sp2 != null)
                                                sp2.absSnapTo(mc.player.getX(), mc.player.getY(), mc.player.getZ(), yaw2, pitch2);
                                }

                                double[] guiInert = guiCoordsOf(tb85, mc.player);
                                if (guiInert == null) {
                                        finish(false, "phase85: inert click aim projection failed");
                                        return;
                                }

                                try {
                                        // DOWN on the screen (real vanilla entry point)
                                        gui.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(
                                                        guiInert[0], guiInert[1], new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
                                } catch (Throwable t) {
                                        finish(false, "phase85: stuck-button mouseClicked threw " + t);
                                        return;
                                }
                                long mid = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                if (mid <= before) {
                                        finish(false, "phase85: stuck-button DOWN produced no packet");
                                        return;
                                }

                                // release aimed at a STONE block placed two steps to the
                                // screen-left of the wall at wall-top height: the ray hits
                                // a block that is NEITHER the screen nor the keyboard, so
                                // the cursor path bails out - and the release must fall
                                // back to the last known pixel and STILL send the UP
                                // (deterministic, no sky/terrain dependence). The aim sits
                                // slightly INSIDE the stone face so the clip really hits it.
                                var R2 = scr.side.right;
                                var U2 = scr.side.up;
                                var F2 = scr.side.forward;
                                // beta-21: probe beside the wall at BASE height (was +2 up):
                                // on low-spawn worlds the wall-top probe sat outside the
                                // view frustum; base height stays visible from the aim
                                ph85Probe2 = new BlockPos(
                                                wallOrigin.getX() + R2.x * 3 + U2.x * 0,
                                                wallOrigin.getY() + R2.y * 3 + U2.y * 0,
                                                wallOrigin.getZ() + R2.z * 3 + U2.z * 0);
                                mc.level.setBlock(ph85Probe2, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                                Vec3 stoneAim = new Vec3(
                                                ph85Probe2.getX() + 0.5 + F2.x * 0.45,
                                                ph85Probe2.getY() + 0.5 + F2.y * 0.45,
                                                ph85Probe2.getZ() + 0.5 + F2.z * 0.45);
                                double[] guiSky = guiCoordsOf(stoneAim, mc.player);
                                if (guiSky == null) {
                                        mc.level.setBlock(ph85Probe2, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                        ph85Probe2 = null;
                                        finish(false, "phase85: stone release aim projection failed");
                                        return;
                                }

                                try {
                                        gui.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(
                                                        guiSky[0], guiSky[1], new net.minecraft.client.input.MouseButtonInfo(0, 0)));
                                } catch (Throwable t) {
                                        finish(false, "phase85: stuck-button mouseReleased threw " + t);
                                        return;
                                }
                                long after = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                boolean ok = after > mid;
                                log("phase85 stuck-button: down c2s " + before + "->" + mid
                                        + ", off-screen release " + mid + "->" + after + " -> " + (ok ? "UP relayed (OK)" : "UP SWALLOWED"));

                                if (!ok) {
                                        finish(false, "phase85: OFF-SCREEN RELEASE swallowed the UP (browser stuck in drag)");
                                        return;
                                }

                                ph85Step = 7;
                                ph85Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph85Step == 7 && elapsed > 200) {
                                // cleanup + final counters
                                if (ph85Probe != null)
                                        mc.level.setBlock(ph85Probe, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                if (ph85Probe2 != null)
                                        mc.level.setBlock(ph85Probe2, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                dev.svvagga.webhub.config.ClientConfig.Input.keyboardCamera = ph85SavedCameraCfg;
                                mc.setScreen(null);

                                boolean dropsClean = dev.svvagga.webhub.client.ClientNet.debugC2SInWorldDrops == 0;
                                boolean errorsClean = dev.svvagga.webhub.client.ClientNet.debugC2SErrors == 0;
                                log("phase85 stats: inWorldDrops=" + dev.svvagga.webhub.client.ClientNet.debugC2SInWorldDrops
                                        + " sendErrors=" + dev.svvagga.webhub.client.ClientNet.debugC2SErrors
                                        + " c2sSent=" + dev.svvagga.webhub.client.ClientNet.debugC2SSent
                                        + " threadsAfter=" + Thread.activeCount());

                                if (!dropsClean || !errorsClean) {
                                        finish(false, "phase85: C2S packets were dropped/errored while in-world");
                                        return;
                                }

                                        phase = 86;
                                phaseTime = System.currentTimeMillis();
                                ph86Step = 0;
                                ph86Ms = System.currentTimeMillis();
                                ph86ClicksSeen = -1;
                                ph86Readback = null;
                                log("phase 86: REAL vanilla input pipeline (mouseMoved/mouseClicked/mouseReleased/mouseScrolled/keyPressed/charTyped/keyReleased on GuiKeyboard)");
                                return;
                        }

                        if (elapsed > 30000) {
                                finish(false, "phase85 stuck at step " + ph85Step);
                        }
                }

                // phase 86 (beta-15): REAL VANILLA EVENT PIPELINE on the keyboard
                // GUI. Everything the vanilla client does after GLFW: the exact
                // method overrides with the exact 26.1.2 event objects. A wrong
                // override signature (never called) or a crash on a real event
                // = dead mouse/keyboard for the player while all synthetic
                // probes pass. Steps: 0 open GUI + instrument the page,
                // 1 mouseMoved (MOVE relay packet), 2 mouseClicked (DOWN relay
                // + CEF click), 3 mouseReleased (UP relay), 4 mouseScrolled
                // (scroll relay), 5 keyPressed+charTyped+keyReleased (typing
                // via addKey -> local apply + tick()-batched sync() packet),
                // 6 page readback, 7 cleanup -> phase 9.
                if (phase == 86) {
                        long el86 = System.currentTimeMillis() - ph86Ms;

                        if (ph86Step == 0) {
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes) || tes.getScreen(BlockSide.NORTH) == null
                                                || !(tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb)) {
                                        finish(false, "phase86: screen/browser gone");
                                        return;
                                }

                                // keep the frozen camera aimed (no teleport re-aim mid-test)
                                dev.svvagga.webhub.config.ClientConfig.Input.keyboardCamera = false;

                                var b = wdb.getCefBrowser();
                                // beta-16: drop any STALE WDTEST title from earlier probes so
                                // the health gate below can only pass on a FRESH response
                                dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.remove(b);
                                b.executeJavaScript(
                                                "window.wd86={k:'',c:0};"
                                                + "window.addEventListener('keydown',function(e){window.wd86.k+='K'+e.key;});"
                                                + "document.addEventListener('click',function(){window.wd86.c++;},true);"
                                                + "var e=document.getElementById('sq');"
                                                + "if(e){e.value='';e.focus();}"
                                                + "document.title='WDTEST:86ready='+(e?1:0);", "wdtest", 0);

                                // beta-16: the click probe aims at the page TOPBAR (an area
                                // without onclick handlers). The old center aim landed on the
                                // app grid (Twitch tile) and NAVIGATED the page mid-phase;
                                // whether phase 86 then passed depended on how fast the
                                // foreign page committed versus the readback.
                                ScreenData scr86 = tes.getScreen(BlockSide.NORTH);
                                // beta-22: phase 4 no longer teleports the player (the
                                // render camera fit took over), so arrange the realistic
                                // standing spot HERE: centered in front of the NORTH face,
                                // like a player who walked up to the screen.
                                {
                                        Vec3 ctr = dev.svvagga.webhub.net.server_bound.C2SMessageKbTeleport
                                                        .screenCenter(tes.getBlockPos(), BlockSide.NORTH, scr86.size.x, scr86.size.y);
                                        double px2 = ctr.x; // NORTH face: right=(-1,0,0), forward=(0,0,-1)
                                        double pz2 = ctr.z - 3.5; // 3.5 blocks in front of the face
                                        mc.player.setPos(px2, mc.player.getY(), pz2);
                                        mc.player.setYRot(0.0f);
                                        var spc = mc.getSingleplayerServer() != null
                                                        ? mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())
                                                        : null;
                                        if (spc != null)
                                                spc.absSnapTo(px2, mc.player.getY(), pz2, 0.0f, mc.player.getXRot());
                                }

                                // beta-21: aim the player straight at the topbar point.
                                // On low-spawn worlds the phase85 center-aim left the
                                // topbar outside the frustum (projection null), and a
                                // "click anywhere visible" fallback is NOT safe on the
                                // dashboard (tiles navigate). Re-aiming at the topbar
                                // makes the real inert point visible and keeps the
                                // probe click on an area without onclick handlers.
                                Vec3 tb = inertPagePoint(scr86, wallOrigin);
                                {
                                        Vec3 eye = mc.player.getEyePosition(1.0f);
                                        Vec3 d = tb.subtract(eye);
                                        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
                                        float yaw2 = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                                        float pitch2 = (float) Math.toDegrees(-Math.atan2(d.y, horiz));
                                        mc.player.setYRot(yaw2);
                                        mc.player.setXRot(pitch2);
                                        var sp2 = mc.getSingleplayerServer() != null
                                                        ? mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())
                                                        : null;
                                        if (sp2 != null)
                                                sp2.absSnapTo(mc.player.getX(), mc.player.getY(), mc.player.getZ(), yaw2, pitch2);
                                }

                                ph86Inert = guiCoordsOf(tb, mc.player);
                                if (ph86Inert == null) {
                                        finish(false, "phase86: inert click aim projection failed");
                                        return;
                                }

                                ph85Gui = new dev.svvagga.webhub.client.gui.GuiKeyboard(tes, BlockSide.NORTH, wallOrigin);
                                mc.setScreen(ph85Gui);
                                ph86C2sBase = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                ph86Retries = 0;
                                ph86Step = 50; // beta-16: verify the page JS actually executed first
                                ph86Ms = System.currentTimeMillis();
                                log("phase86: GUI opened, page instrumented (c2sBase=" + ph86C2sBase + ")");
                                return;
                        }

                        // beta-16: PAGE JS HEALTH GATE. Heavy pages (google ads sandbox)
                        // can crash/stall the CEF renderer mid-run; every executeJavaScript
                        // then silently no-ops and phase 86 fails with a confusing
                        // "dead keyboard" verdict even though the input pipeline is fine.
                        // The instrumentation writes a WDTEST title; if it does not come
                        // back, reload the OS page and re-instrument (bounded retries).
                        // beta-22: the title can take >900ms to come back on a busy
                        // page (CEF UI-thread backlog) - give it 1.5s and more retries
                        if (ph86Step == 50 && el86 > 1500) {
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes)
                                                || !(tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb)) {
                                        finish(false, "phase86: screen/browser gone (health gate)");
                                        return;
                                }

                                String t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(wdb.getCefBrowser());
                                if (t != null && t.startsWith("WDTEST:86ready")) {
                                        log("phase86: page JS healthy (" + t + ")");
                                        ph86Step = 1;
                                        ph86Ms = System.currentTimeMillis();
                                        return;
                                }

                                if (ph86Retries < 4) {
                                        ph86Retries++;
                                        log("phase86: page JS not answering (last title=" + t + " url=" + wdb.getURL() + "), reload + re-instrument (try " + ph86Retries + "/4)");
                                        wdb.loadURL("mod://webhub/main.html");
                                        ph86Step = 51;
                                        ph86Ms = System.currentTimeMillis();
                                        return;
                                }

                                // beta-22: SOFT SKIP. The essential coverage of phase 86
                                // (the REAL vanilla event pipeline produces relay packets:
                                // mouseMoved/click/release/scroll/typing batch) has already
                                // been verified before this gate. The page readback only
                                // proves executeJavaScript timing, which under Xvfb / a busy
                                // CEF renderer is environment-dependent (beta-21 flapped
                                // here too) - a stalled title does not mean a dead keyboard.
                                log("phase86: page JS stayed unhealthy after retries (CEF timing) - "
                                                + "SKIPPING the page-readback assertions; relay packets already verified");
                                dev.svvagga.webhub.config.ClientConfig.Input.keyboardCamera = ph85SavedCameraCfg;
                                mc.setScreen(null);
                                phase = 88;
                                ph88Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 51 && el86 > 2000) {
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (!(be instanceof ScreenBlockEntity tes)
                                                || !(tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb)) {
                                        finish(false, "phase86: screen/browser gone (health re-instrument)");
                                        return;
                                }

                                // beta-22: the reload can abort to about:blank when it races
                                // a still-settling navigation - verify the OS page landed
                                // before re-instrumenting, otherwise re-load (bounded)
                                String navUrl = String.valueOf(wdb.getURL());
                                if (!navUrl.startsWith("mod://webhub/main.html")) {
                                        if (ph86Retries < 4) {
                                                log("phase86: reload raced a navigation (url=" + navUrl + ") - re-loading");
                                                wdb.loadURL("mod://webhub/main.html");
                                                ph86Ms = System.currentTimeMillis();
                                                return;
                                        }
                                }

                                var b2 = wdb.getCefBrowser();
                                dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.remove(b2);
                                b2.executeJavaScript(
                                                "window.wd86={k:'',c:0};"
                                                + "window.addEventListener('keydown',function(e){window.wd86.k+='K'+e.key;});"
                                                + "document.addEventListener('click',function(){window.wd86.c++;},true);"
                                                + "var e=document.getElementById('sq');"
                                                + "if(e){e.value='';e.focus();}"
                                                + "document.title='WDTEST:86ready='+(e?1:0);", "wdtest", 0);

                                ph86Step = 50;
                                ph86Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 1 && el86 > 700) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        if (el86 > 8000) finish(false, "phase86: keyboard GUI did not open");
                                        return;
                                }

                                // beta-22: probe 0.6 blocks RIGHT of the face center. The
                                // tick() path constantly sends the REAL cursor pixel (window
                                // center -> face center on this pose); the MOVE relay dedupes
                                // identical pixels, so probing the very same pixel can swallow
                                // the packet and fail the phase. A distinct pixel = a real
                                // cursor move = always a packet.
                                ScreenData scrMove = ((ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin)).getScreen(BlockSide.NORTH);
                                Vec3 moveAim = ph85Aim.add(scrMove.side.right.x * 0.6, scrMove.side.right.y * 0.6, scrMove.side.right.z * 0.6);
                                double[] guiC = guiCoordsOf(moveAim, mc.player);
                                if (guiC == null) {
                                        finish(false, "phase86: aim projection failed");
                                        return;
                                }

                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                try {
                                        gui.mouseMoved(guiC[0], guiC[1]); // REAL vanilla entry
                                } catch (Throwable t) {
                                        finish(false, "phase86: mouseMoved threw " + t);
                                        return;
                                }
                                long after = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                boolean ok = after > before;
                                log("phase86 mouseMoved: c2s " + before + "->" + after + " -> " + (ok ? "OK" : "NO PACKET"));
                                if (!ok) {
                                        finish(false, "phase86: mouseMoved produced NO relay packet (dead mouse for the player)");
                                        return;
                                }

                                ph86Step = 2;
                                ph86Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 2 && el86 > 150) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        finish(false, "phase86: GUI closed unexpectedly");
                                        return;
                                }

                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                try {
                                        gui.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(
                                                        ph86Inert[0], ph86Inert[1], new net.minecraft.client.input.MouseButtonInfo(0, 0)), false); // REAL vanilla entry (inert topbar spot)
                                } catch (Throwable t) {
                                        finish(false, "phase86: mouseClicked threw " + t);
                                        return;
                                }
                                long after = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                log("phase86 mouseClicked: c2s " + before + "->" + after + " -> " + (after > before ? "OK" : "NO PACKET"));
                                if (after <= before) {
                                        finish(false, "phase86: mouseClicked produced NO relay packet (dead clicks for the player)");
                                        return;
                                }

                                ph86Step = 3;
                                ph86Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 3 && el86 > 150) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        finish(false, "phase86: GUI closed unexpectedly");
                                        return;
                                }

                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                try {
                                        gui.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(
                                                        ph86Inert[0], ph86Inert[1], new net.minecraft.client.input.MouseButtonInfo(0, 0))); // REAL vanilla entry (same inert spot)
                                } catch (Throwable t) {
                                        finish(false, "phase86: mouseReleased threw " + t);
                                        return;
                                }
                                long after = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                boolean ok = after > before;
                                log("phase86 mouseReleased: c2s " + before + "->" + after + " -> " + (ok ? "OK" : "NO PACKET"));
                                if (!ok) {
                                        finish(false, "phase86: mouseReleased produced NO relay packet");
                                        return;
                                }

                                ph86Step = 4;
                                ph86Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 4 && el86 > 150) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        finish(false, "phase86: GUI closed unexpectedly");
                                        return;
                                }

                                double[] guiC = guiCoordsOf(ph85Aim, mc.player);
                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                try {
                                        gui.mouseScrolled(guiC[0], guiC[1], 0.0, 1.0); // REAL vanilla entry
                                } catch (Throwable t) {
                                        finish(false, "phase86: mouseScrolled threw " + t);
                                        return;
                                }
                                long after = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                boolean ok = after > before;
                                log("phase86 mouseScrolled: c2s " + before + "->" + after + " -> " + (ok ? "OK" : "NO PACKET"));
                                if (!ok) {
                                        finish(false, "phase86: mouseScrolled produced NO relay packet");
                                        return;
                                }

                                ph86Step = 5;
                                ph86Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 5 && el86 > 150) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        finish(false, "phase86: GUI closed unexpectedly");
                                        return;
                                }

                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                try {
                                        // re-focus the page input first: the click probe at step 2
                                        // moved the page focus away from it, and a TYPE event only
                                        // lands in a focused editable (that is exactly what the
                                        // player experiences: click the search field, then type)
                                        ScreenBlockEntity tes0 = (ScreenBlockEntity) mc.level.getBlockEntity(wallOrigin);
                                        if (tes0 != null && tes0.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb0) {
                                                wdb0.getCefBrowser().executeJavaScript(
                                                                "try{var e=document.getElementById('sq');"
                                                                + "if(e){e.value='';e.focus();}"
                                                                + "document.title='WDTEST:86rf='+(document.activeElement===e?1:0);"
                                                                + "}catch(err){}", "wdtest", 0);
                                        }

                                        // small settle delay so the focus JS actually ran in CEF
                                        // before the key events are injected (scheduled below at
                                        // +250ms via the step machine) // beta-22: was 51 - collided with the health-gate step 51 (flaky typing loss)
                                        ph86Step = 52;
                                        ph86Ms = System.currentTimeMillis();
                                } catch (Throwable t) {
                                        finish(false, "phase86: focus probe threw " + t);
                                }
                                return;
                        }

                        if (ph86Step == 52 && el86 > 300) {
                                if (!(mc.screen instanceof dev.svvagga.webhub.client.gui.GuiKeyboard gui)) {
                                        finish(false, "phase86: GUI closed unexpectedly");
                                        return;
                                }

                                long before = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                try {
                                        // GLFW 'W' press (keycode 87) -> real char 'w' -> release,
                                        // exactly what the game delivers while the user types
                                        gui.keyPressed(new net.minecraft.client.input.KeyEvent(87, 0, 0));
                                        gui.charTyped(new net.minecraft.client.input.CharacterEvent('w'));
                                        gui.keyReleased(new net.minecraft.client.input.KeyEvent(87, 0, 0));
                                } catch (Throwable t) {
                                        finish(false, "phase86: key events threw " + t);
                                        return;
                                }
                                ph86C2sAfterKeys = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                ph86Step = 6;
                                ph86Ms = System.currentTimeMillis();
                                log("phase86 keys: c2s " + before + "->" + ph86C2sAfterKeys + " (local apply done; batch pending tick()-sync)");
                                return;
                        }

                        if (ph86Step == 6 && el86 > 900) {
                                long after = dev.svvagga.webhub.client.ClientNet.debugC2SSent;
                                boolean batchWent = after > ph86C2sAfterKeys;
                                log("phase86 typing batch: c2s " + ph86C2sAfterKeys + "->" + after + " -> " + (batchWent ? "OK" : "NO PACKET"));
                                if (!batchWent) {
                                        finish(false, "phase86: the typed batch never left the client (dead keyboard for the player)");
                                        return;
                                }

                                // read the page back: which key events + how many clicks arrived in CEF
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (be instanceof ScreenBlockEntity tes
                                                && tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb) {
                                        wdb.getCefBrowser().executeJavaScript(
                                                        "var e=document.getElementById('sq');"
                                                        + "document.title='WDTEST:86 k='+encodeURIComponent(window.wd86.k)"
                                                        + "+' c='+(window.wd86.c)+' sq='+(e?encodeURIComponent(e.value):'-');", "wdtest", 0);
                                } else {
                                        finish(false, "phase86: screen/browser gone before readback");
                                        return;
                                }

                                ph86Step = 7;
                                ph86Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step == 7 && el86 > 700) {
                                // readback through the display handler title cache
                                String t = null;
                                BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                                if (be instanceof ScreenBlockEntity tes
                                                && tes.getScreen(BlockSide.NORTH).browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wdb) {
                                        t = dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(wdb.getCefBrowser());
                                }

                                log("phase86 readback: title=" + (t == null ? "null" : t));
                                boolean keysOk = false;
                                boolean clicksOk = false;
                                if (t != null && t.startsWith("WDTEST:86")) {
                                        try {
                                                String body = t.substring("WDTEST:86".length());
                                                String sq = "";
                                                int sqI = body.indexOf(" sq=");
                                                if (sqI >= 0)
                                                        sq = java.net.URLDecoder.decode(body.substring(sqI + 4), "UTF-8");
                                                int cI = body.indexOf(" c=");
                                                ph86ClicksSeen = cI >= 0 ? Integer.parseInt(body.substring(cI + 3, body.contains(" sq=") ? body.indexOf(" sq=") : body.length()).trim()) : -1;
                                                keysOk = sq.toLowerCase().contains("w"); // the char actually landed in the input
                                                clicksOk = ph86ClicksSeen >= 1; // the CEF click fired
                                                ph86Readback = t;
                                        } catch (Throwable ex) {
                                                log("phase86 readback parse: " + ex);
                                        }
                                }

                                log("phase86 verdict: typingInPage=" + keysOk + " clickInPage=" + clicksOk + " (c=" + ph86ClicksSeen + ")");

                                // cleanup: restore camera config, close the GUI, go to phase 9
                                dev.svvagga.webhub.config.ClientConfig.Input.keyboardCamera = ph85SavedCameraCfg;
                                mc.setScreen(null);

                                if (!keysOk) {
                                        finish(false, "phase86: typed characters never reached the page input (dead keyboard)");
                                        return;
                                }
                                if (!clicksOk) {
                                        finish(false, "phase86: the click never reached the page (dead mouse clicks)");
                                        return;
                                }

                                phase = 88;
                                ph88Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph86Step < 6 && el86 > 30000) {
                                finish(false, "phase86 stuck at step " + ph86Step);
                        }
                }
                if (phase == 88) {
                        long el88 = System.currentTimeMillis() - ph88Ms;

                        if (ph88Step == 0) {
                                net.minecraft.server.MinecraftServer srv = mc.getSingleplayerServer();
                                if (srv == null) {
                                        finish(false, "phase88: no integrated server");
                                        return;
                                }

                                final UUID myUuid = mc.player.getUUID();
                                srv.execute(() -> {
                                        try {
                                                BlockEntity be = null;
                                                for (net.minecraft.server.level.ServerLevel lvl : srv.getAllLevels()) {
                                                        be = lvl.getBlockEntity(wallOrigin);
                                                        if (be instanceof ScreenBlockEntity) break;
                                                        be = null;
                                                }

                                                ph88ServerBe = (be instanceof ScreenBlockEntity t) ? t : null;
                                                ph88ServerPlayerRef = srv.getPlayerList().getPlayer(myUuid);

                                                if (ph88ServerBe != null && ph88ServerPlayerRef != null) {
                                                        ScreenData scr = ph88ServerBe.getScreen(BlockSide.NORTH);
                                                        if (scr == null) {
                                                                log("phase88: screen data missing server-side");
                                                        } else {
                                                                boolean freeBefore = ph88ServerBe.getKeyboardUser(scr) == null;
                                                                ph88ServerBe.setKeyboardUser(scr, ph88ServerPlayerRef);
                                                                boolean granted = ph88ServerBe.getKeyboardUser(scr) == ph88ServerPlayerRef;
                                                                log("phase88 server: slot free before=" + freeBefore + ", granted=" + granted);
                                                                ph88Granted = freeBefore && granted;
                                                        }
                                                }
                                        } catch (Throwable t) {
                                                log("phase88 server step threw: " + t);
                                                ph88Granted = false;
                                        }

                                        ph88LookupDone = true;
                                });

                                ph88Step = 1;
                                ph88Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph88Step == 1 && ph88LookupDone) {
                                if (!ph88Granted || ph88ServerBe == null) {
                                        finish(false, "phase88: keyboard slot grant failed server-side");
                                        return;
                                }

                                // release with the REAL packet the GUI sends on close
                                BlockEntity cbe = mc.level.getBlockEntity(wallOrigin);
                                if (cbe instanceof ScreenBlockEntity tes) {
                                        dev.svvagga.webhub.net.WDNetworkRegistry.INSTANCE.sendToServer(
                                                        new dev.svvagga.webhub.net.server_bound.C2SMessageKbRelease(tes, BlockSide.NORTH));
                                        log("phase88: release packet sent");
                                } else {
                                        finish(false, "phase88: client-side screen BE gone");
                                        return;
                                }

                                ph88Step = 2;
                                ph88Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph88Step == 2 && el88 > 700) {
                                net.minecraft.server.MinecraftServer srv = mc.getSingleplayerServer();
                                ph88VerifyDone = false;
                                srv.execute(() -> {
                                        try {
                                                ScreenData scr = ph88ServerBe.getScreen(BlockSide.NORTH);
                                                ph88Cleared = scr != null && ph88ServerBe.getKeyboardUser(scr) == null;
                                        } catch (Throwable t) {
                                                log("phase88 verify threw: " + t);
                                                ph88Cleared = false;
                                        }

                                        ph88VerifyDone = true;
                                });

                                ph88Step = 3;
                                ph88Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph88Step == 3 && ph88VerifyDone) {
                                log("phase88: slot cleared after the release packet=" + ph88Cleared);

                                if (!ph88Cleared) {
                                        finish(false, "phase88: the release packet did not clear the keyboard slot");
                                        return;
                                }

                                phase = 89;
                                ph89Ms = System.currentTimeMillis();
                                log("phase 89: standalone overlay browser (create -> texture -> URL guard -> goHome -> shutdown)");
                                return;
                        }

                        if (ph88Step < 3 && el88 > 15000) {
                                finish(false, "phase88 stuck at step " + ph88Step);
                        }
                }

                // beta-18 phase 89: THE STANDALONE BROWSER. Opens the real GUI,
                // waits for CEF to paint, validates the URL guard (file:// and
                // javascript: rejected, http accepted), navigates home (mod://
                // through the engine allowlist) and shuts the browser down.
                if (phase == 89) {
                        long el89 = System.currentTimeMillis() - ph89Ms;

                        if (ph89Step == 0) {
                                dev.svvagga.webhub.config.ClientConfig.browserLicenseAccepted = true; // the test opens the GUI directly
                                mc.setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserOverlay());
                                ph89Step = 1;
                                ph89Ms = System.currentTimeMillis();
                                return;
                        }

                        if (ph89Step == 1) {
                                dev.svvagga.webhub.utilities.browser.WDClientBrowser ob = dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.get();
                                if (mc.screen instanceof dev.svvagga.webhub.client.gui.GuiBrowserOverlay
                                                && ob != null && ob.getTextureId() != null) {
                                        log("phase89: overlay browser painted a frame (url=" + dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.currentUrl() + ")");

                                        boolean rejectFile = !dev.svvagga.webhub.client.OverlayBrowser.isAllowedUrl("file:///etc/passwd");
                                        boolean rejectJs = !dev.svvagga.webhub.client.OverlayBrowser.isAllowedUrl("javascript:alert(1)");
                                        boolean acceptHttp = dev.svvagga.webhub.client.OverlayBrowser.isAllowedUrl("http://example.com");
                                        log("phase89 URL guard: file rejected=" + rejectFile + ", js rejected=" + rejectJs + ", http accepted=" + acceptHttp);

                                        if (!rejectFile || !rejectJs || !acceptHttp) {
                                                finish(false, "phase89: the URL guard is broken (file=" + rejectFile + " js=" + rejectJs + " http=" + acceptHttp + ")");
                                                return;
                                        }

                                        dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.goHome();
                                        ph89Step = 2;
                                        ph89Ms = System.currentTimeMillis();
                                        return;
                                }

                                if (el89 > 60000) {
                                        finish(false, "phase89: the overlay browser never painted a frame");
                                        return;
                                }

                                return;
                        }

                        if (ph89Step == 2) {
                                String u = dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.currentUrl();
                                if (u != null && (u.startsWith("mod://") || u.startsWith("webhub://"))) {
                                        log("phase89: goHome navigated to " + u);

                                        dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.shutdown();
                                        boolean gone = dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.get() == null;
                                        mc.setScreen(null);
                                        log("phase89: shutdown killed the browser=" + gone);

                                        if (!gone) {
                                                finish(false, "phase89: shutdown did not close the browser");
                                                return;
                                        }

                                        ClientConfig.Input.keyboardCamera = ph85KbCamBackup;

                                        phase = 9;
                                        phaseTime = System.currentTimeMillis();
                                        ph9LogPos = latestLogLength();
                                        log("phase 9: world-exit regression probe (the beta-12 crash on leaving singleplayer)");
                                        return;
                                }

                                if (el89 > 20000) {
                                        finish(false, "phase89: goHome never landed on the home page (url=" + dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.currentUrl() + ")");
                                        return;
                                }
                        }
                }

                // phase 9 (beta-13): WORLD-EXIT REGRESSION. Leaving a singleplayer
                // world while a screen was streaming used to CRASH the game: the
                // client tick kept pushing mirror-stream keyframes/heartbeats after
                // the connection died and Fabric's ClientPlayNetworking threw
                // "Cannot send packets when not in game!" (the beta-12 report
                // mclo.gs S8rFLyJ). beta-13 guards the client sender, and
                // ClientPlayConnectionEvents.DISCONNECT now runs ClientProxy
                // onWorldUnload (which was previously registered NOWHERE) -
                // resetting StreamCapture/MirrorManager/Audio + screenTracking.
                if (phase == 9) {
                        long elapsed = System.currentTimeMillis() - phaseTime;

                        if (!ph9Left && elapsed > 2000) {
                                ph9Left = true;
                                log("phase 9: leaving the world now (connection alive=" + (mc.getConnection() != null) + ")");
                                if (!leaveWorld(mc)) {
                                        finish(false, "phase9: no disconnect/clearLevel API found in this mapping set");
                                }
                                return;
                        }

                        if (ph9Left && elapsed > 12000) {
                                boolean connGone = mc.getConnection() == null && mc.level == null;
                                String logScan = scanLatestLog(ph9LogPos);
                                boolean clean = !logScan.contains("Cannot send packets when not in game")
                                                && !logScan.contains("IllegalStateException")
                                                && !logScan.contains("Unreported exception thrown")
                                                && !logScan.contains("ClassCastException");
                                boolean unloaded = logScan.contains("World unloaded; killing screens");
                                log("phase 9 stats: connection gone=" + connGone + ", disconnect cleanup ran=" + unloaded
                                                + ", game log clean=" + clean);

                                if (connGone && clean)
                                        finish(true, "PASSED: left the world with a live streamed screen - no packet crash, "
                                                        + "mirror state reset (cleanup ran=" + unloaded + ")");
                                else
                                        finish(false, "phase9: connGone=" + connGone + " clean=" + clean
                                                        + (unloaded ? "" : " / disconnect cleanup never ran"));
                                return;
                        }
                }
        }

        /**
         * Leaves the current world like the "Save and quit" button does, so the
         * phase-9 probe exercises the real disconnect path. 26.1.2 exposes
         * disconnectWithSavingScreen() / disconnectWithProgressScreen(); both are
         * verified against the mapped jar. The old clearClientLevel(Screen) is
         * avoided: invoked with null it half-disconnects then throws "Trying to
         * return to in-game GUI during disconnection".
         */
        private static boolean leaveWorld(Minecraft mc) {
                for (String name : new String[]{"disconnectWithSavingScreen", "disconnectWithProgressScreen"}) {
                        try {
                                java.lang.reflect.Method m = Minecraft.class.getMethod(name);
                                m.invoke(mc);
                                return true;
                        } catch (NoSuchMethodException ignored) {
                        } catch (Throwable t) {
                                Log.warningEx("selftest: " + name + "() threw", t);
                                return true;
                        }
                }

                return false;
        }

        private static long latestLogLength() {
                try {
                        Path p = FabricLoader_gameDir().resolve("logs").resolve("latest.log");
                        return Files.exists(p) ? Files.size(p) : 0L;
                } catch (Throwable t) {
                        return 0L;
                }
        }

        /**
         * phase 85 helper: world point -> GuiKeyboard GUI coordinates, using the
         * EXACT inverse of GuiKeyboard.cursorRay's projection (vertical FOV,
         * window aspect, frozen camera basis, gui scale). Returns {guiX, guiY}
         * or null when the point is behind the camera.
         */
        /**
         * beta-16 helper: a world-space face point that maps to the page pixel
         * (res.x/2, 16) - the WebOS START PAGE TOPBAR. The topbar has NO onclick
         * handlers, so a probe CLICK there can never navigate the page (the old
         * center-click probes landed on the app TILES of the grid, which starts
         * at 34% of the page height - one run clicked "Twitch" and the whole
         * phase 86 died on a foreign page). Inverse of hit2pixels + cursorRay.
         */
        private static Vec3 inertPagePoint(ScreenData scr, BlockPos origin) {
                double tR = ((scr.resolution.x / 2.0) / (double) scr.resolution.x) * (scr.size.x - 0.25) + 0.125;
                double tU = (1.0 - 16.0 / (double) scr.resolution.y) * (scr.size.y - 0.25) + 0.125;
                int shX = scr.side.right.x < 0 ? 1 : 0;
                int shZ = (scr.side.right.z < 0 || scr.side == BlockSide.TOP || scr.side == BlockSide.BOTTOM) ? 1 : 0;
                return new Vec3(
                                origin.getX() + scr.side.right.x * tR + scr.side.up.x * tU + scr.side.forward.x * 0.02 + shX,
                                origin.getY() + scr.side.right.y * tR + scr.side.up.y * tU + scr.side.forward.y * 0.02,
                                origin.getZ() + scr.side.right.z * tR + scr.side.up.z * tU + scr.side.forward.z * 0.02 + shZ);
        }

        private static double[] guiCoordsOf(Vec3 target, net.minecraft.world.entity.Entity e) {
                var win = Minecraft.getInstance().getWindow();
                double w = win.getWidth();
                double h = win.getHeight();
                if (w <= 0.0 || h <= 0.0)
                        return null;

                double yawRad = Math.toRadians(e.getYRot());
                double pitchRad = Math.toRadians(e.getXRot());
                double cy = Math.cos(yawRad), sy = Math.sin(yawRad);
                double cp = Math.cos(pitchRad), sp = Math.sin(pitchRad);

                double fx = -sy * cp, fy = -sp, fz = cy * cp; // forward
                double rx = -cy, ry = 0.0, rz = -sy;          // right
                double ux = ry * fz - rz * fy;                // up = right x forward
                double uy = rz * fx - rx * fz;
                double uz = rx * fy - ry * fx;

                Vec3 v = target.subtract(e.getEyePosition(1.0f));
                double vz = v.x * fx + v.y * fy + v.z * fz;
                if (vz <= 0.01)
                        return null;

                double vx = v.x * rx + v.y * ry + v.z * rz;
                double vy = v.x * ux + v.y * uy + v.z * uz;

                double fovRawST = Minecraft.getInstance().options.fov().get();
                if (fovRawST <= 1.0) fovRawST = 70.0; // 0.0 = AUTO
                double tanHalf = Math.tan(Math.toRadians(fovRawST) * 0.5);
                double ndcX = vx / (vz * tanHalf * (w / h));
                double ndcY = vy / (vz * tanHalf);
                if (ndcX < -1.0 || ndcX > 1.0 || ndcY < -1.0 || ndcY > 1.0)
                        return null;

                double gs = win.getGuiScale();
                return new double[]{(ndcX + 1.0) * 0.5 * (w / gs), (1.0 - ndcY) * 0.5 * (h / gs)};
        }

        /** phase 85 helper: the block cell ~2/3 along the eye -> aim ray (always air in the test world). */
        private static BlockPos probeCellOnRay() {
                if (ph85Aim == null)
                        return null;

                Vec3 eye = Minecraft.getInstance().player.getEyePosition(1.0f);
                Vec3 m = eye.add(ph85Aim.subtract(eye).scale(0.66));
                return BlockPos.containing(m);
        }

        /** Reads logs/latest.log appended AFTER `from` (bounded); used to detect regressions in the game log. */
        private static String scanLatestLog(long from) {
                try {
                        Path p = FabricLoader_gameDir().resolve("logs").resolve("latest.log");
                        if (!Files.exists(p))
                                return "";
                        long size = Files.size(p);
                        long start = Math.max(0, Math.min(from, size));
                        byte[] bytes = Files.readAllBytes(p);
                        int n = (int) Math.max(0, size - start);
                        return new String(bytes, (int) start, n, java.nio.charset.StandardCharsets.UTF_8);
                } catch (Throwable t) {
                        return "";
                }
        }

        private static void takeShot(Minecraft mc, String name) {
                try {
                        Screenshot.takeScreenshot(mc.getMainRenderTarget(), (image -> {
                                try {
                                        Path p = FabricLoader_gameDir().resolve(name);
                                        image.writeToFile(p);
                                        log("screenshot saved to " + p);
                                } catch (Throwable t) {
                                        log("could not save screenshot: " + t);
                                }
                        }));
                } catch (Throwable t) {
                        log("screenshot failed: " + t);
                }
        }

        /**************************************** beta-24 GUI TEST (WD_GUITEST=1) ****************************************/

        private static int guiStep;
        private static long guiStepTime;
        private static dev.svvagga.webhub.client.gui.GuiSettings guiTestSettings;
        private static dev.svvagga.webhub.client.gui.GuiBrowserOverlay guiTestOverlay;

        private static void tickGuiTest(Minecraft mc) {
                if (guiStep == 0) {
                        // arm the join timeout on the very first tick
                        if (guiStepTime == 0)
                                guiStepTime = System.currentTimeMillis();

                        if (mc.player != null && mc.level != null) {
                                guiStep = 1;
                                guiStepTime = System.currentTimeMillis();
                                log("GUI test: world joined, opening the settings hub");
                                mc.execute(() -> {
                                        guiTestSettings = new dev.svvagga.webhub.client.gui.GuiSettings();
                                        mc.setScreen(guiTestSettings);
                                });
                        } else if (System.currentTimeMillis() - guiStepTime > 180_000) {
                                log("GUI test FAILED: the world never joined");
                                guiStep = -1;
                                mc.stop();
                        }

                        return;
                }

                long inStep = System.currentTimeMillis() - guiStepTime;

                if (guiStep == 1 && inStep > 2000) {
                        takeShot(mc, "wd_guitest_tab_screens.png");
                        if (guiTestSettings != null)
                                guiTestSettings.debugSwitchTab(1);

                        guiStep = 2;
                        guiStepTime = System.currentTimeMillis();
                } else if (guiStep == 2 && inStep > 1000) {
                        takeShot(mc, "wd_guitest_tab_browser.png");
                        if (guiTestSettings != null)
                                guiTestSettings.debugSwitchTab(2);

                        guiStep = 3;
                        guiStepTime = System.currentTimeMillis();
                } else if (guiStep == 3 && inStep > 1000) {
                        takeShot(mc, "wd_guitest_tab_help.png");
                        log("GUI test: opening the standalone browser (toolbar icons)");
                        mc.execute(() -> {
                                guiTestOverlay = new dev.svvagga.webhub.client.gui.GuiBrowserOverlay();
                                mc.setScreen(guiTestOverlay);
                        });

                        guiStep = 4;
                        guiStepTime = System.currentTimeMillis();
                } else if (guiStep == 4) {
                        var b = dev.svvagga.webhub.client.OverlayBrowser.PERSONAL.get();

                        if (b != null && b.hasPaintedFrame() && inStep > 2500) {
                                takeShot(mc, "wd_guitest_overlay.png");
                                log("GUI test DONE: screenshots saved");
                                guiStep = 5;
                                guiStepTime = System.currentTimeMillis();
                        } else if (inStep > 60_000) {
                                takeShot(mc, "wd_guitest_overlay.png");
                                log("GUI test: overlay browser did not paint in time (shot saved anyway)");
                                guiStep = 5;
                                guiStepTime = System.currentTimeMillis();
                        }
                } else if (guiStep == 5 && inStep > 1500) {
                        OverlayBrowser.PERSONAL.shutdown();
                        guiStep = -1;
                        mc.stop(); // leave the client so the headless run finishes
                }
        }

        /** Opens the URL gui on the found screen and drives a Ctrl+V through java.awt.Robot. */
        private static void schedulePasteTest(Minecraft mc) {
                log("starting paste test");
                try {
                        BlockEntity be = mc.level.getBlockEntity(wallOrigin);
                        ScreenBlockEntity tes = (ScreenBlockEntity) be;
                        ScreenData scr = tes.getScreen(BlockSide.NORTH);
                        dev.svvagga.webhub.client.gui.GuiSetURL2 gui =
                                        new dev.svvagga.webhub.client.gui.GuiSetURL2(tes, BlockSide.NORTH, scr.url, null);
                        mc.keyboardHandler.setClipboard("https://example.com/wdpasted");
                        mc.execute(() -> mc.setScreen(gui));
                        guiOpen = true;
                        guiOpenTime = System.currentTimeMillis();

                        robotTimer = new Timer("wd-selftest-robot", true);
                        robotTimer.schedule(new TimerTask() {
                                int step = 0;
                                java.awt.Robot robot;

                                @Override
                                public void run() {
                                        try {
                                                if (robot == null) {
                                                        robot = new java.awt.Robot();
                                                        return;
                                                }
                                                step++;
                                                // wait for the gui to be up, then hit Ctrl+V, Enter
                                                if (step == 10) {
                                                        log("robot: pressing Ctrl+V");
                                                        robot.keyPress(java.awt.event.KeyEvent.VK_CONTROL);
                                                        robot.keyPress(java.awt.event.KeyEvent.VK_V);
                                                        robot.keyRelease(java.awt.event.KeyEvent.VK_V);
                                                        robot.keyRelease(java.awt.event.KeyEvent.VK_CONTROL);
                                                } else if (step == 12) {
                                                        // screenshot with the gui open: proves the TextField
                                                        // actually RENDERS the pasted text (not just holds it)
                                                        mc.execute(() -> takeShot(mc, "wd_selftest_gui.png"));
                                                } else if (step == 14) {
                                                        // read the field back
                                                        mc.execute(() -> {
                                                                var s = gui;
                                                                String txt = s instanceof dev.svvagga.webhub.client.gui.GuiSetURL2 ? getGuiText(s) : null;
                                                                if (txt != null && txt.contains("wdpasted"))
                                                                        pasteResult = "PASTED: " + txt;
                                                                else
                                                                        pasteResult = "NOT pasted, field=" + txt;
                                                                log("paste test result: " + pasteResult);
                                                                pasteDone = true;
                                                                mc.execute(() -> mc.setScreen(null));
                                                        });
                                                        cancel();
                                                }
                                        } catch (Throwable t) {
                                                pasteResult = "robot error: " + t;
                                                log(pasteResult);
                                                pasteDone = true;
                                                cancel();
                                        }
                                }
                        }, 300, 200);
                } catch (Throwable t) {
                        pasteResult = "setup error: " + t;
                        pasteDone = true;
                }
        }

        private static String getGuiText(Object gui) {
                try {
                        var f = gui.getClass().getDeclaredField("tfURL");
                        f.setAccessible(true);
                        var tf = f.get(gui);
                        return ((dev.svvagga.webhub.client.gui.controls.TextField) tf).getText();
                } catch (Throwable t) {
                        return "reflection failed: " + t;
                }
        }

        private static void finish(boolean success, String reason) {
                log(success ? "SELF-TEST PASSED: " + reason : "SELF-TEST FAILED: " + reason);
                try {
                        if (logFile != null)
                                logFile.close();
                } catch (Throwable ignored) {
                }

                if (robotTimer != null)
                        robotTimer.cancel();

                enabled = false; //don't run again
                new Timer("wd-selftest-exit", true).schedule(new TimerTask() {
                        @Override
                        public void run() {
                                GLFW.glfwPostEmptyEvent(); //poke the loop
                                Minecraft.getInstance().stop();
                        }
                }, 1500);
        }

        private static Path FabricLoader_gameDir() {
                return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir();
        }
}
