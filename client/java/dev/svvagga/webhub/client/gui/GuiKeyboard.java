/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.client.gui.camera.KeyboardCamera;
import dev.svvagga.webhub.client.gui.controls.Button;
import dev.svvagga.webhub.client.gui.controls.Control;
import dev.svvagga.webhub.client.gui.controls.Label;
import dev.svvagga.webhub.client.gui.loading.FillControl;
import dev.svvagga.webhub.controls.builtin.ClickControl;
import dev.svvagga.webhub.entity.KeyboardBlockEntity;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.server_bound.C2SMessageKbTeleport;
import dev.svvagga.webhub.net.server_bound.C2SMessageScreenCtrl;
import dev.svvagga.webhub.config.ClientConfig;
import org.jetbrains.annotations.Nullable;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.TypeData;
import dev.svvagga.webhub.utilities.serialization.Util;
import org.cef.browser.CefBrowser;
import dev.svvagga.webhub.utilities.data.CefCursorType;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.vivecraft.client_vr.gameplay.VRPlayer;
import org.vivecraft.client_vr.gameplay.screenhandlers.KeyboardHandler;

import java.io.*;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
public class GuiKeyboard extends WDScreen {

    private static final String WARNING_FNAME = "wd_keyboard_warning.txt";

    private ScreenBlockEntity tes;
    private BlockSide side;
    private final ArrayList<TypeData> evStack = new ArrayList<>();
    /** GLFW codes of the keys currently held down (stuck-key cleanup on close). */
    private final Set<Integer> pressedKeys = new HashSet<>();
    /**
     * Mouse buttons currently held down ON THE SCREEN (a DOWN was injected).
     * beta-16: if the button is released while the cursor ray misses the
     * screen (dragged off the edge, released over the GUI...), the browser
     * never receives the UP and stays stuck in drag - every following click
     * misbehaves ("mouse works every other time"). The release fallback sends
     * the UP at the last known cursor pixel.
     */
    private final Set<Integer> pressedButtons = new HashSet<>();
    private BlockPos kbPos;
    private boolean showWarning = true;
    // beta-18: the 1-player keyboard slot is released ONCE when the GUI dies
    private boolean kbSlotReleased;

    // move event dedupe: only flood the server when the cursor pixel changes
    private int lastMoveX = Integer.MIN_VALUE;
    private int lastMoveY = Integer.MIN_VALUE;
    private long lastMoveMs;
    private int lastSentX = Integer.MIN_VALUE;
    private int lastSentY = Integer.MIN_VALUE;

    @FillControl
    private Label lblInfo;

    @FillControl
    private Button btnOk;

    public GuiKeyboard() {
        super(Component.nullToEmpty(null));
    }

    public GuiKeyboard(ScreenBlockEntity tes, BlockSide side, BlockPos kbPos) {
        this();
        this.tes = tes;
        this.side = side;
        this.kbPos = kbPos;
    }

    @Override
    protected void addLoadCustomVariables(Map<String, Double> vars) {
        vars.put("showWarning", showWarning ? 1.0 : 0.0);
    }

    private static final boolean vivecraftPresent;

    static {
        boolean vivePres = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vivecraft");
        vivecraftPresent = vivePres;
    }

    @Override
    public void init() {
        super.init();

        if (minecraft.getSingleplayerServer() != null && !minecraft.getSingleplayerServer().isPublished())
            showWarning = false; //NO NEED
        else
            showWarning = !hasUserReadWarning();

        loadFrom(Identifier.fromNamespaceAndPath("webhub", "gui/kb_right.json"));

        if (showWarning) {
            int maxLabelW = 0;
            int totalH = 0;

            for (Control ctrl : controls) {
                if (ctrl != lblInfo && ctrl instanceof Label) {
                    if (ctrl.getWidth() > maxLabelW)
                        maxLabelW = ctrl.getWidth();

                    totalH += ctrl.getHeight();
                    ctrl.setPos((width - ctrl.getWidth()) / 2, 0);
                }
            }

            btnOk.setWidth(maxLabelW);
            btnOk.setPos((width - maxLabelW) / 2, 0);
            totalH += btnOk.getHeight();

            int y = (height - totalH) / 2;
            for (Control ctrl : controls) {
                if (ctrl != lblInfo) {
                    ctrl.setPos(ctrl.getX(), y);
                    y += ctrl.getHeight();
                }
            }
        } else {
            // NOTE: never grab the mouse here - the keyboard GUI is driven by
            // the on-screen cursor (it is unprojected onto the screen surface).
            // Grabbing hid the cursor and froze it at the window center, which
            // made every button/click in the keyboard mode dead.
        }

        defaultBackground = showWarning;
        syncTicks = 5;



        if (vivecraftPresent)
            if (VRPlayer.get() != null)
                KeyboardHandler.setOverlayShowing(true);

        KeyboardCamera.focus(tes, side);

        // beta-22: the camera glide onto the screen is done by the render
        // mixin (KeyboardCamera.overrideCamera) - the PLAYER is never
        // teleported anymore. The camera checks the monitor scale (block
        // width/height) and the player FOV and parks exactly in front of the
        // face, so the screen fills the view edge to edge. Works identically
        // on dedicated servers: it is a client-only render camera, nothing is
        // sent over the network, nothing to break anti-cheat.
    }

    /**
     * beta-16: releases a button the browser still holds DOWN. `hit` is the
     * pixel the UP belongs to, or null to release at the last known cursor
     * pixel (the browser keeps its own lastMousePos; MouseControl UP supports
     * a null coordinate and the renderer resolves it there).
     */
    private void sendButtonUp(@Nullable Vector2i hit, int button) {
        if (tes == null)
            return;

        tes.handleMouseEvent(side, ClickControl.ControlType.UP, hit, button);
        WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.mouse(tes, side,
                new dev.svvagga.webhub.controls.builtin.MouseControl(
                        dev.svvagga.webhub.controls.builtin.MouseControl.ActionType.UP, hit, button)));
    }

    @Override
    public void removed() {
        // beta-18: release the 1-player keyboard slot on the server so the
        // next player can take the keyboard immediately. removed() can run
        // twice (onClose + vanilla close) - the flag sends exactly once.
        if (tes != null && side != null && !kbSlotReleased) {
            kbSlotReleased = true;

            if (minecraft != null && minecraft.getConnection() != null)
                WDNetworkRegistry.INSTANCE.sendToServer(new dev.svvagga.webhub.net.server_bound.C2SMessageKbRelease(tes, side));
        }

        // release every key still held down: the browser must not keep stuck
        // Ctrl/Shift/Alt (they made clicks behave strangely after closing the
        // keyboard in the middle of a combo, e.g. Ctrl held forever)
        if (tes != null && !pressedKeys.isEmpty()) {
            for (int k : new ArrayList<>(pressedKeys))
                tes.type(side, "[" + WebHub.GSON.toJson(
                                new TypeData(TypeData.Action.RELEASE, k, 0, 0)) + "]", kbPos);

            pressedKeys.clear();
        }

        // beta-16: also release every mouse button still held DOWN on the
        // screen - closing the keyboard GUI in the middle of a drag must not
        // leave the browser stuck with a pressed button
        if (!pressedButtons.isEmpty()) {
            for (int b : new ArrayList<>(pressedButtons))
                sendButtonUp(null, b);

            pressedButtons.clear();
        }

        super.removed();
        if (vivecraftPresent)
            if (VRPlayer.get() != null)
                KeyboardHandler.setOverlayShowing(false);
        KeyboardCamera.focus(null, null);
    }

    @Override
    public void onClose() {
        removed();
        super.onClose();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        if (!canManage()) return true;
        final int keyCode = e.key();
        final int scanCode = e.scancode();
        final int modifiers = e.modifiers();
        if (quitOnEscape && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }

        // MC delivers GLFW_REPEAT through keyPressed as well; forwarding it as
        // another PRESS is exactly what Chromium expects for auto-repeat.
        addKey(new TypeData(TypeData.Action.PRESS, keyCode, modifiers, scanCode));
        pressedKeys.add(keyCode);
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
        if (!canManage()) return true;
        // TYPE events carry the real character (letters, Cyrillic, symbols);
        // MC delivers surrogate pairs as two separate char events - forward
        // both, the browser reassembles them
        if (e.codepoint() > 0)
            addKey(new TypeData(TypeData.Action.TYPE, (char) e.codepoint(), 0, 0));
        return super.charTyped(e);
    }

    @Override
    public boolean keyReleased(net.minecraft.client.input.KeyEvent e) {
        if (!canManage()) return true;
        final int keyCode = e.key();
        final int scanCode = e.scancode();
        final int modifiers = e.modifiers();
        addKey(new TypeData(TypeData.Action.RELEASE, keyCode, modifiers, scanCode));
        pressedKeys.remove(keyCode);
        return super.keyReleased(e);
    }

    private boolean privateInput() {
        ScreenData screen=tes.getScreen(side);
        return screen==null || !(screen.browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser browser)
            || browser.sensitiveField;
    }

    void addKey(TypeData data) {
        if(privateInput()){evStack.clear();return;}
        tes.type(side, "[" + WebHub.GSON.toJson(data) + "]", kbPos);

        evStack.add(data);
        if (!evStack.isEmpty() && !syncRequested())
            requestSync();
    }

    @Override
    protected void sync() {
        if(privateInput()){evStack.clear();return;}
        if(!evStack.isEmpty()) {
            WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.type(tes, side, WebHub.GSON.toJson(evStack), kbPos));
            evStack.clear();
        }
    }

    @GuiSubscribe
    public void onClick(Button.ClickEvent ev) {
        if(showWarning && ev.getSource() == btnOk) {
            writeUserAcknowledge();

            for(Control ctrl: controls) {
                if(ctrl instanceof Label) {
                    Label lbl = (Label) ctrl;
                    lbl.setVisible(!lbl.isVisible());
                }
            }

            btnOk.setDisabled(true);
            btnOk.setVisible(false);
            showWarning = false;
            defaultBackground = false;
            // keep the cursor visible and free - see init()
        }
    }

    private boolean hasUserReadWarning() {
        try {
            File f = new File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toString(), WARNING_FNAME);

            if(f.exists()) {
                BufferedReader br = new BufferedReader(new FileReader(f));
                String str = br.readLine();
                Util.silentClose(br);

                return str != null && str.trim().equalsIgnoreCase("read");
            }
        } catch(Throwable t) {
            Log.warningEx("Can't know if user has already read the warning", t);
        }

        return false;
    }

    private void writeUserAcknowledge() {
        try {
            File f = new File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toString(), WARNING_FNAME);

            BufferedWriter bw = new BufferedWriter(new FileWriter(f));
            bw.write("read\n");
            Util.silentClose(bw);
        } catch(Throwable t) {
            Log.warningEx("Can't write that the user read the warning", t);
        }
    }

    @Override
    public boolean isForBlock(BlockPos bp, BlockSide side) {
        return bp.equals(kbPos) || (bp.equals(tes.getBlockPos()) && side == this.side);
    }

    /**
     * beta-14 self-test hook: runs the EXACT same unproject -> raycast ->
     * keyboard-skip -> hit2pixels chain as mouseMoved/tick/click, so the
     * automated client can verify the real keyboard cursor path without
     * touching the frozen input logic.
     */
    public void debugMouseAt(double mouseX, double mouseY, Consumer<Vector2i> func) {
        mouse(mouseX, mouseY, func);
    }

    // beta-22 perf fix: mouse moves fire many times per tick and each one did
    // a full world clip() + multiblock lookup, so the STANDING-STILL cursor is
    // throttled to ~12 Hz with a cached hit. But the cache must NEVER swallow
    // a real cursor move: if the incoming GUI coords differ from the cached
    // ones, the cursor actually moved and the hit is re-raycast exactly
    // (otherwise a click-sized jump within the 80 ms window landed the browser
    // cursor on the previous pixel). Clicks/releases always raycast exactly.
    private long lastRayMs = -1000;
    private double lastRayGuiX = Double.NaN;
    private double lastRayGuiY = Double.NaN;
    private Vector2i lastRayHit;
    private boolean lastRayValid;

    protected void mouseThrottled(double mouseX, double mouseY, Consumer<Vector2i> func) {
        long now = System.currentTimeMillis();
        boolean cursorActuallyMoved = Double.isNaN(lastRayGuiX)
                || Math.abs(mouseX - lastRayGuiX) > 1.0
                || Math.abs(mouseY - lastRayGuiY) > 1.0;

        // beta-22: while the camera fit is still gliding to the screen the
        // cached hit would belong to a previous camera pose - raycast exactly
        // until the camera settles
        if (!KeyboardCamera.isAnimating() && !cursorActuallyMoved && now - lastRayMs < 80) {
            if (lastRayValid && lastRayHit != null)
                func.accept(lastRayHit);
            return;
        }
        lastRayMs = now;
        lastRayGuiX = mouseX;
        lastRayGuiY = mouseY;
        lastRayValid = false;
        mouse(mouseX, mouseY, hit -> {
            lastRayHit = new Vector2i(hit.x, hit.y);
            lastRayValid = true;
            func.accept(hit);
        });
    }

    protected void mouse(double mouseX, double mouseY, Consumer<Vector2i> func) {
        // Unproject the GUI cursor into a world ray and raycast with it. While
        // this screen is open the vanilla camera is frozen, so raycasting along
        // the look vector always hit the SAME browser pixel - every click went
        // to one spot and "nothing worked except typing". The projected ray
        // follows the real mouse cursor instead.
        try {
            Minecraft mc = Minecraft.getInstance();
            Entity e = mc.getCameraEntity();
            if (e == null || mc.level == null || tes == null) return;

            Vec3[] ray = cursorRay(mouseX, mouseY, e);
            if (ray == null) return;

            // beta-13: the cursor ray can hit the KEYBOARD block itself (it sits
            // right in front of the screen). This used to ClassCastException-spam
            // KeyboardBlockEntity -> ScreenBlockEntity every tick ("Keyboard
            // raycast failed") and froze the in-browser cursor. Skip keyboard
            // blocks: jump past the hit and raycast again.
            BlockHitResult bhr = null;
            Vec3 start = ray[0];
            for (int tries = 0; tries < 5; tries++) {
                bhr = mc.level.clip(new net.minecraft.world.level.ClipContext(
                        start, ray[1], net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, e));

                // nothing hit: keep the in-browser cursor where it was
                if (bhr == null || bhr.getType() != HitResult.Type.BLOCK) return;

                // beta-16 THE "mouse dead in keyboard mode" FIX: a multiblock
                // screen has exactly ONE block entity (the origin block); every
                // other screen block of the wall has NONE. beta-13 checked the
                // BLOCK ENTITY of the hit block here, so nearly every cursor ray
                // (any pixel of a multiblock screen except the origin block)
                // fell through to "unrelated block in the way" and the keyboard
                // cursor froze - typing worked, the mouse did not. Detect the
                // screen surface by BLOCK STATE instead (exactly like the
                // normal-mode click path does) and let findOrigin() below
                // resolve the origin block entity.
                net.minecraft.world.level.block.entity.BlockEntity hit = mc.level.getBlockEntity(bhr.getBlockPos());
                if (hit instanceof ScreenBlockEntity
                        || mc.level.getBlockState(bhr.getBlockPos()).getBlock() == dev.svvagga.webhub.registry.BlockRegistry.SCREEN_BLOCk.get())
                    break;

                if (!(hit instanceof KeyboardBlockEntity))
                    return; // unrelated block in the way: leave the cursor alone

                Vec3 dir = ray[1].subtract(ray[0]);
                if (dir.lengthSqr() < 1.0E-8) return;
                dir = dir.normalize();

                double dn = Math.abs(dir.x * bhr.getDirection().getStepX()
                        + dir.y * bhr.getDirection().getStepY()
                        + dir.z * bhr.getDirection().getStepZ());
                double step = 1.03 / Math.max(0.2, dn);
                if (step > 4.0) return; // nearly parallel to the keyboard face

                start = bhr.getLocation().add(dir.scale(step));
                bhr = null;
            }

            if (bhr == null) return;

            Vector2i tmp = new Vector2i();
            Vector3i pos = new Vector3i(bhr.getBlockPos());
            BlockSide bside = BlockSide.values()[bhr.getDirection().ordinal()];
            dev.svvagga.webhub.utilities.Multiblock.findOrigin(mc.level, pos, bside, null);
            net.minecraft.world.level.block.entity.BlockEntity origin = mc.level.getBlockEntity(pos.toBlock());
            if (!(origin instanceof ScreenBlockEntity)) return; // odd multiblock: keep the cursor
            ScreenBlockEntity ste = (ScreenBlockEntity) origin;

            ScreenData scr = ste.getScreen(bside);
            if (scr == null) return;

            float hitX = ((float) bhr.getLocation().x) - (float) pos.x;
            float hitY = ((float) bhr.getLocation().y) - (float) pos.y;
            float hitZ = ((float) bhr.getLocation().z) - (float) pos.z;

            if (!dev.svvagga.webhub.block.ScreenBlock.hit2pixels(bside, bhr.getBlockPos(), new Vector3i(bhr.getBlockPos()), scr, hitX, hitY, hitZ, tmp))
                return;

            func.accept(tmp);
        } catch (Throwable t) {
            // never let a bad raycast kill the game while the keyboard is open
            Log.warningEx("Keyboard raycast failed", t);
        }
    }


    /**
     * Builds a world-space ray (start, end) through the given GUI cursor
     * position, using the same math as the vanilla perspective projection
     * (vertical FOV, aspect ratio) and the frozen camera basis.
     *
     * beta-22 THE "клава не туда фокусится" FIX: the ray now starts from the
     * RENDER camera pose (KeyboardCamera) instead of the player entity.
     * Since the camera fit, the view you SEE comes from the virtual camera
     * parked in front of the screen - unprojecting from the player's eyes
     * disagreed with the rendered image, so the browser cursor landed next
     * to the real one. Origin + yaw/pitch now come from the same pose the
     * frame was drawn with.
     */
    private Vec3[] cursorRay(double guiX, double guiY, Entity e) {
        var win = Minecraft.getInstance().getWindow();
        double w = win.getWidth();
        double h = win.getHeight();
        if (w <= 0.0 || h <= 0.0)
            return null;

        // GUI coordinates -> window pixels -> normalized device coordinates
        double guiScale = win.getGuiScale();
        double ndcX = net.minecraft.util.Mth.clamp(((guiX * guiScale) / w) * 2.0 - 1.0, -1.0, 1.0);
        double ndcY = net.minecraft.util.Mth.clamp(1.0 - ((guiY * guiScale) / h) * 2.0, -1.0, 1.0);

        // vertical FOV of the vanilla perspective projection
        double fovRaw = Minecraft.getInstance().options.fov().get();
        if (fovRaw <= 1.0) fovRaw = 70.0; // 0.0 = AUTO
        double tanHalf = Math.tan(Math.toRadians(fovRaw) * 0.5);
        double vx = ndcX * tanHalf * (w / h); // view-space x of the ray
        double vy = ndcY * tanHalf;           // view-space y of the ray

        // camera basis: use the RENDER camera while the fit owns the view,
        // the player entity otherwise (third person / camera option off)
        double yawRad;
        double pitchRad;
        Vec3 origin;
        if (KeyboardCamera.isActive()) {
            yawRad = Math.toRadians(KeyboardCamera.renderYaw());
            pitchRad = Math.toRadians(KeyboardCamera.renderPitch());
            origin = KeyboardCamera.renderPos();
        } else {
            yawRad = Math.toRadians(e.getYRot());
            pitchRad = Math.toRadians(e.getXRot());
            origin = e.getEyePosition(1.0f);
        }
        double cy = Math.cos(yawRad), sy = Math.sin(yawRad);
        double cp = Math.cos(pitchRad), sp = Math.sin(pitchRad);

        double fx = -sy * cp, fy = -sp, fz = cy * cp; // forward
        double rx = -cy, ry = 0.0, rz = -sy;          // right (only yaw dependent)
        double ux = ry * fz - rz * fy;                // up = right x forward
        double uy = rz * fx - rx * fz;
        double uz = rx * fy - ry * fx;

        // view-space ray -> world-space direction
        double dx = rx * vx + ux * vy + fx;
        double dy = ry * vx + uy * vy + fy;
        double dz = rz * vx + uz * vy + fz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-6)
            return null;

        dx /= len;
        dy /= len;
        dz /= len;

        Vec3 start = origin;
        Vec3 end = start.add(dx * 64.0, dy * 64.0, dz * 64.0);
        return new Vec3[]{start, end};
    }

    private void sendMove(Vector2i hit) {
        // apply locally (no-op for watchers) and relay to the shared browser:
        // MouseControl needs only the INTERACT right - no laser upgrade
        tes.handleMouseEvent(side, ClickControl.ControlType.MOVE, hit, -1);

        // only send when the pixel actually changed: a static cursor used to
        // re-broadcast a MOVE event every 500ms, keeping the renderer's page
        // busy and making WebOS feel sluggish in multiplayer
        boolean moved = lastSentX != hit.x || lastSentY != hit.y;
        long now = System.currentTimeMillis();
        if (!moved && now - lastMoveMs < 1000)
            return;

        lastSentX = hit.x;
        lastSentY = hit.y;
        lastMoveMs = now;

        WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.mouse(tes, side,
                new dev.svvagga.webhub.controls.builtin.MouseControl(
                        dev.svvagga.webhub.controls.builtin.MouseControl.ActionType.MOVE, hit, -1)));
    }

    private boolean canManage() {
        return ScreenData.canControl(net.minecraft.client.Minecraft.getInstance().player);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (!canManage()) return;
        mouseThrottled(mouseX, mouseY, this::sendMove);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        if (!canManage()) return true;
        final int button = event.buttonInfo().button();
        mouse(event.x(), event.y(), (hit) -> {
            tes.handleMouseEvent(side, ClickControl.ControlType.MOVE, hit, -1);
            tes.handleMouseEvent(side, ClickControl.ControlType.DOWN, hit, button);
            WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.mouse(tes, side,
                    new dev.svvagga.webhub.controls.builtin.MouseControl(
                            dev.svvagga.webhub.controls.builtin.MouseControl.ActionType.DOWN, hit, button)));

            // beta-16: remember the button so the release below (or the GUI
            // close) can always pair it with an UP, even off the screen
            pressedButtons.add(button);
        });

        KeyboardCamera.setMouse(button, true);

        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (!canManage()) return true;
        final int button = event.buttonInfo().button();
        // beta-16: the UP must ALWAYS be paired with the DOWN that went out
        // before - releasing the button while the cursor ray misses the screen
        // (dragged off the edge / released over the GUI) used to swallow the
        // UP and leave the browser stuck in drag state
        final Vector2i[] releaseAt = {null};
        mouse(event.x(), event.y(), (hit) -> releaseAt[0] = hit);

        if (releaseAt[0] != null || pressedButtons.contains(button)) {
            sendButtonUp(releaseAt[0], button);
            pressedButtons.remove(button);
        }

        KeyboardCamera.setMouse(button, false);

        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!canManage()) return true;
        // scroll the page under the cursor, like a real browser; relayed
        // through the server so the mirror-sync renderer scrolls the page
        // for EVERYONE (watchers included)
        mouse(mouseX, mouseY, (hit) -> {
            ScreenData scr = tes.getScreen(side);
            if (scr == null)
                return;

            if (scr.browser != null)
                scr.browser.sendMouseScroll(hit.x, hit.y, verticalAmount);

            if (WebHub.PROXY.hasServerConnection())
                WDNetworkRegistry.INSTANCE.sendToServer(new C2SMessageScreenCtrl(tes, side, new dev.svvagga.webhub.controls.builtin.ScrollControl(hit, verticalAmount)));
        });

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void tick() {
        if (!canManage()) { onClose(); return; }
        // beta-16: convert the raw cursor exactly like vanilla does for
        // mouseMoved (MouseHandler.getScaledXPos: cursor screen coords ->
        // GUI coords). The old code divided by the FRAMEBUFFER size, which
        // differs from the cursor space on HiDPI setups and displaced the
        // whole keyboard cursor.
        var win = Minecraft.getInstance().getWindow();
        var mh = Minecraft.getInstance().mouseHandler;
        mouseThrottled(mh.getScaledXPos(win), mh.getScaledYPos(win), this::sendMove);
        super.tick();
    }
}
