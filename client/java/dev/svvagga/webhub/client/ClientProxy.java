/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client;

import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.config.CommonConfig;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.SharedProxy;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.client.gui.GuiDataClient;
import dev.svvagga.webhub.client.gui.GuiSetURL2;
import dev.svvagga.webhub.client.gui.GuiScreenConfig;
import dev.svvagga.webhub.client.gui.WDScreen;
import dev.svvagga.webhub.client.gui.loading.GuiLoader;
import dev.svvagga.webhub.data.GuiData;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.item.ItemLaserPointer;
import dev.svvagga.webhub.item.WDItem;
import dev.svvagga.webhub.miniserv.client.Client;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.registry.BlockRegistry;
import dev.svvagga.webhub.registry.ItemRegistry;
import dev.svvagga.webhub.utilities.ItemNBT;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.browser.InWorldQueries;
import dev.svvagga.webhub.utilities.browser.WDBrowser;
import dev.svvagga.webhub.utilities.browser.WDBrowsers;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import org.cef.browser.CefBrowser;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.*;

public class ClientProxy extends SharedProxy {

        private static ClientProxy INSTANCE;

        public ClientProxy() {
                INSTANCE = this;
        }

        public static ClientProxy getInstance() {
                return INSTANCE;
        }

        @Override
        public boolean isClientProxy() {
                return true;
        }

        @Override
        public void receiveMedia(dev.svvagga.webhub.sync.MediaPacket state) {
                MediaClient.receive(state);
        }

        //set during overlay extraction when the WD cursor replaces the vanilla crosshair
        public static boolean hideCrosshair;

        //called by the OverlayMixin; draws the custom crosshair/cursor.
        //Crosshair hiding is applied by CrosshairMixin (extractCrosshair), because
        //extractCameraOverlays is not cancellable in the 26.x HUD pipeline.
        public static void renderCrosshair(net.minecraft.client.Options options, int screenWidth, int screenHeight, int offset, net.minecraft.client.gui.GuiGraphicsExtractor gg) {
                hideCrosshair = false;
                ItemStack stack = Minecraft.getInstance().player.getItemInHand(InteractionHand.MAIN_HAND);
                ItemStack stack1 = Minecraft.getInstance().player.getItemInHand(InteractionHand.OFF_HAND);

                if (!(stack.getItem() instanceof ItemLaserPointer ||
                                stack1.getItem() instanceof ItemLaserPointer || mouseOn && holdingPointer(Minecraft.getInstance())))
                        return;

                if (!LaserPointerClient.isOn()) {
                        gg.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("webhub", "textures/gui/cursors.png"),
                                        (screenWidth - 15) / 2, (screenHeight - 15) / 2, 240, 240, 15, 15, 256, 256);
                        hideCrosshair = true;
                        return;
                }

                Minecraft mc = Minecraft.getInstance();

                BlockHitResult result = raycast(64.0);
                if(mouseOn && stack.getItem() instanceof dev.svvagga.webhub.item.ItemScreenConfigurator){
                        // This item still uses vanilla useOn. Only the reticle is animated.
                        boolean over=mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK &&
                                mc.level.getBlockState(hit.getBlockPos()).getBlock()==BlockRegistry.SCREEN_BLOCk.get();
                        long tick=System.nanoTime();
                        double blend=1-Math.exp(-Math.min((tick-lastPointerFrame)*1e-9,.05)*23);
                        pointerFocus+=((over?1:0)-pointerFocus)*blend;
                        lastPointerFrame=tick;
                        int cx=screenWidth/2,cy=screenHeight/2,r=3+(int)Math.round(4*pointerFocus);
                        int color=over?0xFF75EAFF:0xFFE0EBFF;
                        gg.fill(cx-1,cy-1,cx+1,cy+1,color);
                        gg.fill(cx-r-2,cy,cx-r,cy+1,color);gg.fill(cx+r,cy,cx+r+2,cy+1,color);
                        gg.fill(cx,cy-r-2,cx+1,cy-r,color);gg.fill(cx,cy+r,cx+1,cy+r+2,color);
                        hideCrosshair=true;return;
                }

                BlockPos bpos = result.getBlockPos();

                if (result.getType() != HitResult.Type.BLOCK || mc.level.getBlockState(bpos).getBlock() != BlockRegistry.SCREEN_BLOCk.get()) {
                        gg.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("webhub", "textures/gui/cursors.png"),
                                        (screenWidth - 15) / 2, (screenHeight - 15) / 2, 240, 240, 15, 15, 256, 256);
                        hideCrosshair = true;
                        return;
                }

                Vector3i pos = new Vector3i(result.getBlockPos());
                BlockSide side = BlockSide.values()[result.getDirection().ordinal()];

                Multiblock.findOrigin(mc.level, pos, side, null);
                ScreenBlockEntity te = (ScreenBlockEntity) mc.level.getBlockEntity(pos.toBlock());

                // the original 1.20 code NPE'd here when the origin block had no block
                // entity yet (e.g. the multiblock never formed); guard it
                if (te == null) {
                        hideCrosshair = true;
                        return;
                }

                ScreenData sc = te.getScreen(side);

                if (sc == null) return;

                int coordX = sc.mouseType * 15;
                int coordY = coordX / 255;
                coordX -= coordY * 255;
                coordY *= 15;
                // for some reason, the cursor gets offset at this value
                if (sc.mouseType >= dev.svvagga.webhub.utilities.data.CefCursorType.NOT_ALLOWED.ordinal()) coordX -= 15;

                gg.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("webhub", "textures/gui/cursors.png"),
                                        (screenWidth - 15) / 2, (screenHeight - 15) / 2, coordX, coordY, 15, 15, 256, 256);

                hideCrosshair = true;
        }

        public List<ScreenBlockEntity> getScreens() {
                return screenTracking;
        }


        private Minecraft mc;
        private boolean isF1Down;

        //Miniserv handling
        private int miniservPort;
        private boolean msClientStarted;

        //Tracking
        private final ArrayList<ScreenBlockEntity> screenTracking = new ArrayList<>();
        private net.minecraft.client.multiplayer.ClientLevel lastWorld;
        private int lastTracked = 0;

        //Screen content sync: polls the live browser URL of every tracked screen
        //twice per second. CEF does not always fire onAddressChange for SPA
        //(pushState) navigations - the poll guarantees they are still synced,
        //so every player sees the same page.
        private int urlPollCounter = 0;

        //Keep-alive cache: browsers of screens whose chunk unloaded / player went
        //far away. Keeps the page (scroll position, video time) without reloading.
        private static final class CacheKey {
                final long pos;
                final int side;

                CacheKey(long pos, int side) {
                        this.pos = pos;
                        this.side = side;
                }

                @Override
                public boolean equals(Object o) {
                        return o instanceof CacheKey k && k.pos == pos && k.side == side;
                }

                @Override
                public int hashCode() {
                        return (int) (pos * 31 + side);
                }
        }

        private static final class CachedBrowser {
                final dev.svvagga.webhub.utilities.browser.WDClientBrowser browser;
                final String cachedUrl;

                CachedBrowser(dev.svvagga.webhub.utilities.browser.WDClientBrowser browser, String cachedUrl) {
                        this.browser = browser;
                        this.cachedUrl = cachedUrl;
                }
        }

        private final java.util.LinkedHashMap<CacheKey, CachedBrowser> browserCache = new java.util.LinkedHashMap<>();

        /**************************************** SETUP ****************************************/

        @Override
        public void preInit() {
                super.preInit();
                mc = Minecraft.getInstance();
        }

        /**
         * Called once MCEF Modern finished loading. Registers the wd:// scheme
         * handler on the shared CefApp instance.
         */
        public void onCefInit() {
                WDClientHooks.init();
        }

        /** Flushes throttled browser frames on the client tick. */
        public void pumpBrowsers() {
                // beta-18: the standalone overlay browser flushes its frames too
                try {
                        OverlayBrowser.PERSONAL.pump();
                        OverlayBrowser.PAD.pump();
                        TabletViews.pump();
                } catch (Throwable t) {
                        dev.svvagga.webhub.utilities.Log.warningEx("Overlay browser pump failed", t);
                }

                // beta-12: every pump is isolated - one broken screen or pad
                // must never abort the flush loop (an abort used to skip the
                // remaining screens' deferred frames for that tick).
                for (ScreenBlockEntity tes : screenTracking) {
                        try {
                                for (int i = 0; i < tes.screenCount(); i++) {
                                        ScreenData scr = tes.getScreen(i);
                                        if (scr != null && scr.browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wd)
                                                wd.pump();
                                }
                        } catch (Throwable t) {
                                dev.svvagga.webhub.utilities.Log.warningEx("Browser frame pump failed for a screen", t);
                        }
                }

        }

        /**
         * beta-24: Chromium visibility sweep (every 2s). A world screen whose
         * picture nobody rendered for 3+ seconds (behind the player, out of
         * the render range, another dimension) still made Chromium composite
         * and rasterize the whole page in software at full rate - pure waste,
         * and with several screens this is what "browser eats all resources"
         * felt like. setWindowVisibility(false) stops that instantly while
         * the page state and its audio keep running; the very frame the
         * screen becomes visible again (markRendered) Chromium wakes up.
         */
        private void sweepChromiumVisibility() {
                long now = System.currentTimeMillis();
                if (now - lastVisibilitySweepMs < 350)
                        return;

                lastVisibilitySweepMs = now;

                try {
                        for (var b : dev.svvagga.webhub.utilities.browser.WDBrowsers.liveBrowsers()) {
                                if (b.isUnwatchedScreen(now, 450L)){
                                        b.hideFromChromium();
                                        b.trimSurface(false);
                                }
                                else if (b.getBe() != null && !b.isSuspended())
                                        b.showToChromium(); // GUI browsers keep their own suspend state
                        }
                } catch (Throwable t) {
                        // visibility is an optimization; never break the tick loop
                }
        }

        private long lastVisibilitySweepMs;

        @Override
        public void postInit() {
                // resource reload listener registration happens in ClientFabricInit
        }

        public void registerResourceReloadListener() {
                // the GUI json cache is rebuilt lazily; no reload hook needed
        }

        public void onResourceManagerReload() {
                Log.info("Resource manager reload: clearing GUI cache...");
                GuiLoader.clearCache();
        }

        /**************************************** INHERITED METHODS ****************************************/

        @Override
        public Level getWorld(ResourceKey<Level> dim) {
                Level ret = mc.level;
//        if(dim == CURRENT_DIMENSION)
//            return ret;
                if (ret != null) {
                        if (!ret.dimension().equals(dim))
                                throw new RuntimeException("Can't get non-current dimension " + dim + " from client.");
                        return ret;
                } else {
                        throw new RuntimeException("Level on client is null");
                }
        }

        @Override
        public void enqueue(Runnable r) {
                mc.execute(r);
        }

        @Override
        public void displayGui(GuiData data) {
                Screen gui = GuiDataClient.createGui(data, mc.screen, mc.level);
                if (gui != null)
                        mc.setScreen(gui);
        }

        @Override
        public void trackScreen(ScreenBlockEntity tes, boolean track) {
                int idx = -1;
                for (int i = 0; i < screenTracking.size(); i++) {
                        if (screenTracking.get(i) == tes) {
                                idx = i;
                                break;
                        }
                }

                if (track) {
                        if (idx < 0)
                                screenTracking.add(tes);
                } else if (idx >= 0)
                        screenTracking.remove(idx);
        }

        @Override
        public void onAutocompleteResult(NameUUIDPair[] pairs) {
                if (mc.screen != null && mc.screen instanceof WDScreen screen) {
                        if (pairs.length == 0)
                                (screen).onAutocompleteFailure();
                        else
                                (screen).onAutocompleteResult(pairs);
                }
        }

        @Override
        public GameProfile[] getOnlineGameProfiles() {
                // on integrated servers there are more players than just the local one
                var sp = mc.getSingleplayerServer();
                if (sp != null && sp.getPlayerList() != null) {
                        var list = sp.getPlayerList().getPlayers();
                        GameProfile[] ret = new GameProfile[list.size()];
                        for (int i = 0; i < list.size(); i++)
                                ret[i] = list.get(i).getGameProfile();
                        return ret;
                }

                return new GameProfile[]{mc.player.getGameProfile()};
        }

        @Override
        public void screenUpdateResolutionInGui(Vector3i pos, BlockSide side, Vector2i res) {
                if (mc.screen != null && mc.screen instanceof GuiScreenConfig gsc) {
                        if (gsc.isForBlock(pos.toBlock(), side))
                                gsc.updateResolution(res);
                }
        }

        @Override
        public void screenUpdateRotationInGui(Vector3i pos, BlockSide side, Rotation rot) {
                if (mc.screen != null && mc.screen instanceof GuiScreenConfig gsc) {
                        if (gsc.isForBlock(pos.toBlock(), side))
                                gsc.updateRotation(rot);
                }
        }

        @Override
        public void screenUpdateFadeInGui(Vector3i pos, BlockSide side, int av) {
                if (mc.screen != null && mc.screen instanceof GuiScreenConfig gsc) {
                        if (gsc.isForBlock(pos.toBlock(), side))
                                gsc.updateFade(av);
                }
        }

        public MinecraftServer getServer() {
                return mc.getSingleplayerServer();
        }

        @Override
        public boolean hasServerConnection() {
                // true while connected to ANY server (dedicated or LAN/integrated);
                // this is what enables the screen content synchronization
                return mc.getConnection() != null;
        }

        @Override
        public Packet beginMiniservConnection() {
                return Client.getInstance().beginConnection();
        }

        @Override
        public boolean decryptMiniservKey(byte[] encryptedKey) {
                return Client.getInstance().decryptKey(encryptedKey);
        }

        @Override
        public void setMiniservClientPort(int port) {
                miniservPort = port;
        }

        @Override
        public void startMiniservClient() {
                if (miniservPort <= 0) {
                        Log.warning("Can't start miniserv client: miniserv is disabled");
                        return;
                }

                if (mc.player == null) {
                        Log.warning("Can't start miniserv client: player is null");
                        return;
                }

                java.net.SocketAddress saddr = mc.player.connection.getConnection().getRemoteAddress();
                if (saddr == null || !(saddr instanceof InetSocketAddress)) {
                        Log.warning("Miniserv client: remote address is not inet, assuming local address");
                        saddr = new InetSocketAddress("127.0.0.1", 1234);
                }

                InetSocketAddress msAddr = new InetSocketAddress(((InetSocketAddress) saddr).getAddress(), miniservPort);
                Client.getInstance().start(msAddr);
                msClientStarted = true;
        }

        @Override
        public boolean isMiniservDisabled() {
                return miniservPort <= 0;
        }

        @Override
        public void closeGui(BlockPos bp, BlockSide bs) {
                if (mc.screen instanceof WDScreen) {
                        WDScreen scr = (WDScreen) mc.screen;

                        if (scr.isForBlock(bp, bs))
                                mc.setScreen(null);
                }
        }

        @Override
        public boolean isShiftDown() {
                return dev.svvagga.webhub.client.gui.controls.Control.isShiftDown();
        }

        /**************************************** SCREEN BROWSER CREATION ****************************************/

        private long lastScreenCreate;
        @Override
        public void createScreenBrowser(ScreenBlockEntity be, ScreenData sd, boolean doAnim) {
                String targetUrl = WebHub.applyBlacklist(sd.url != null && !sd.url.isEmpty() ? sd.url : CommonConfig.Browser.homepage);

                // Spread a wall of simultaneous native renderer starts across frames.
                long now=System.nanoTime();
                if(now-lastScreenCreate<35_000_000L)return;
                lastScreenCreate=now;
                // keep-alive: reuse the browser of a screen whose chunk was unloaded
                CacheKey key = new CacheKey(be.getBlockPos().asLong(), sd.side.ordinal());
                CachedBrowser cached = browserCache.remove(key);
                dev.svvagga.webhub.utilities.browser.WDClientBrowser browser;

                if (cached != null) {
                        browser = cached.browser;
                        browser.setSuspended(false);
                        // only reload when the server-side URL actually changed while away
                        if (sd.url != null && !sd.url.isEmpty() && !sd.url.equals(cached.cachedUrl))
                                browser.loadURL(targetUrl);
                } else {
                        //WDBrowsers returns null while CEF is still downloading/initializing;
                        //the renderer retries every frame until the browser appears.
                        browser = WDBrowsers.createBrowser(targetUrl, false);
                        if (browser == null)
                                return;
                }

                // beta-23: in-world render quality ("Качество браузера" slider)
                // applies to SCREEN browsers: Chromium paints the page at
                // resolution * factor, the texture stays resolution-sized, so
                // text is visibly sharper. The standalone browser and minePads
                // scale themselves and keep factor 1.0.
                InWorldQueries.attach(be, sd.side, browser);
                if (sd.rotation.isVertical)
                        browser.resize(sd.resolution.y, sd.resolution.x);
                else
                        browser.resize(sd.resolution.x, sd.resolution.y);

                sd.browser = browser;
                sd.lastSyncedUrl = targetUrl;
                MediaClient.attach(browser);
                sd.doTurnOnAnim = doAnim;
                sd.turnOnTime = System.currentTimeMillis();
        }

        /**
         * Moves the browsers of a screen into the keep-alive cache instead of
         * closing them: the page survives chunk unload / going out of range.
         */
        @Override
        public void suspendScreenBrowser(ScreenBlockEntity tes) {
                

                for (int i = 0; i < tes.screenCount(); i++) {
                        ScreenData scr = tes.getScreen(i);
                        if (scr == null || !(scr.browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wd))
                                continue;

                        scr.browser = null;
                        // Muting a hidden CEF surface does not stop its decoder or native stream.
                        // Dispose world surfaces on range/chunk exit. The server owns the timeline.
                        if (wd.getBe()!=null) {
                                wd.close(true);
                                continue;
                        }
                        wd.setSuspended(true);
                        CachedBrowser previous = browserCache.put(new CacheKey(tes.getBlockPos().asLong(), scr.side.ordinal()), new CachedBrowser(wd, scr.url));
                        if (previous != null && previous.browser != wd) previous.browser.close(true);
                }

                // evict the oldest cached browsers beyond the limit
                trimCache();
        }

        public void trimCache() {
                while (browserCache.size() > Math.max(0, ClientConfig.keepAliveScreens)) {
                        var it = browserCache.entrySet().iterator();
                        if (!it.hasNext())
                                break;

                        var e = it.next();
                        it.remove();
                        e.getValue().browser.close(true);
                }
        }

        /**
         * Mirror sync: closes and FORGETS the cached browser of a screen
         * (used when this client becomes a watcher - the picture then comes
         * from the renderer's stream, no browser must survive in the cache).
         */
        public void removeCachedBrowser(net.minecraft.core.BlockPos pos, dev.svvagga.webhub.utilities.data.BlockSide side) {
                CachedBrowser cb = browserCache.remove(new CacheKey(pos.asLong(), side.ordinal()));
                if (cb != null)
                        cb.browser.close(true);
        }

        /** Same as {@link #removeCachedBrowser}, for EVERY side of a screen
         * (used when the block entity is not loaded on this client, so the
         * sides are unknown). */
        public void removeCachedBrowsers(net.minecraft.core.BlockPos pos) {
                long key = pos.asLong();
                var it = browserCache.entrySet().iterator();
                while (it.hasNext()) {
                        var e = it.next();
                        if (e.getKey().pos == key) {
                                it.remove();
                                e.getValue().browser.close(true);
                        }
                }
        }

        /** Closes every cached browser (world unload / dimension change). */
        private void clearBrowserCache() {
                for (CachedBrowser cb : browserCache.values())
                        cb.browser.close(true);

                browserCache.clear();
        }

        /**************************************** TICK HANDLERS ****************************************/

        /**
         * Screen content sync, part 2: twice per second, compare the LIVE
         * browser URL of every tracked screen with the URL that was last
         * reported to the server. Anything different (SPA/pushState clicks
         * that never fire onAddressChange, missed throttled events...) is
         * reported through the same path as onAddressChange, so the server
         * can broadcast it and every player ends up on the same page.
         */
        public void pollScreenURLs() {
                if (++urlPollCounter < 10)
                        return; //twice per second

                urlPollCounter = 0;

                if (mc.getConnection() == null || mc.level == null || screenTracking.isEmpty())
                        return;

                for (ScreenBlockEntity tes : screenTracking) {
                        if (tes.getLevel() != mc.level)
                                continue;

                        for (int i = 0; i < tes.screenCount(); i++) {
                                ScreenData scr = tes.getScreen(i);
                                if (scr == null || !(scr.browser instanceof WDClientBrowser wcb) || wcb.isSuspended())
                                        continue;

                                String cur = wcb.getURL();
                                if (cur == null || cur.isEmpty() || cur.startsWith("wd://") || cur.startsWith("about:"))
                                        continue;

                                // already reported (exactly this URL)? then nothing to do
                                if (cur.equals(scr.lastSyncedUrl) || wcb.isPageLoading())
                                        continue;

                                // a genuinely different URL: run it through the same
                                // path as onAddressChange (blacklist, throttle, packet)
                                tes.updateClientSideURL(wcb, cur);
                        }
                }
        }

        public void onLevelTick() {
                //Unload/load screens depending on client player distance
                if (mc.player == null || screenTracking.isEmpty() || mc.level == null)
                        return;

                for (int i = 0, n = Math.min(8, screenTracking.size()); i < n; i++) {
                        if (lastTracked >= screenTracking.size()) lastTracked = 0;
                        ScreenBlockEntity tes = screenTracking.get(lastTracked++);
                        if (tes.getLevel() != mc.level) continue;
                        if (distanceTo(tes, mc.player.position()) > WebHub.INSTANCE.unloadDistance2)
                                suspendScreenBrowser(tes);
                }
                MediaClient.tick(mc);
        }

        @Override public void tabletSound(dev.svvagga.webhub.sync.TabletPacket packet){ TabletViews.receive(packet); }
        @Override public void openTablet(boolean shift) {
                MinePad.use(shift);
        }
        public void onTick() {
                SpatialSound.tick(mc);
                TabletAudio.tick(mc);
                MinePad.tick(mc);
                OverlayBrowser.PERSONAL.trimTabs();
                OverlayBrowser.PAD.trimTabs();
                if (lastWorld != mc.level) {
                        clearBrowserCache();
                        screenTracking.removeIf(screen -> {
                                if (screen.getLevel() == mc.level) return false;
                                screen.deactivate();
                                return true;
                        });
                        lastWorld = mc.level;
                }
                //Screen content sync (URL poll) - see urlPollCounter
                pollScreenURLs();

                // beta-24: hide Chromium rendering of browsers nobody is
                // watching - the single biggest CPU saver for worlds with
                // several screens (raster cost goes to zero for unseen pages)
                sweepChromiumVisibility();

                while(KEY_MOUSE.consumeClick()){
                        if(mc.screen==null && holdingPointer(mc))mouseOn=!mouseOn;
                }
                if(mc.screen!=null || !holdingPointer(mc))mouseOn=false;

                //F1 over a WebHub item in any container screen opens its wiki page
                while (KEY_WIKI.consumeClick()) {
                        if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs
                                        && cs.hoveredSlot != null && cs.hoveredSlot.hasItem()
                                        && cs.hoveredSlot.getItem().getItem() instanceof dev.svvagga.webhub.item.WDItem)
                                mc.setScreen(new dev.svvagga.webhub.client.gui.ItemWikiScreen(cs.hoveredSlot.getItem()));
                }
                // beta-18: the settings hub (the "." key by default) - all client-side
                // graphics/rendering/audio options in one place
                while (KEY_SETTINGS.consumeClick()) {
                        if (mc.player != null) {
                                TabletAudio.privateMode();
                                mc.setScreen(new dev.svvagga.webhub.client.gui.GuiSettings());
                        }
                }

                // beta-18: the standalone ("Steam-like") built-in browser - completely
                // independent from world screens; license notice on the first open
                while (KEY_SHOW_PAD.consumeClick()) {
                        if(mc.screen==null && TabletAudio.held())
                                TabletAudio.turn();
                }
                while (KEY_BROWSER.consumeClick()) {
                        if (mc.player != null) {
                                TabletAudio.privateMode();
                                if (ClientConfig.browserLicenseAccepted)
                                        mc.setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserOverlay());
                                else
                                        mc.setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserLicense());
                        }
                }

                // beta-20 FIX: on some keyboard layouts/drivers the OEM "." key
                // ("ю" on RU) never produces KeyMapping clicks, so the settings
                // hub would not open. Poll the raw window keys as a second
                // chance (edge-detected, in-game only - a GUI eats keys itself).
                try {
                        long win = mc.getWindow().handle();
                        boolean rawSettings = org.lwjgl.glfw.GLFW.glfwGetKey(win, GLFW.GLFW_KEY_PERIOD) == GLFW.GLFW_PRESS;
                        boolean rawBrowser = org.lwjgl.glfw.GLFW.glfwGetKey(win, GLFW.GLFW_KEY_B) == GLFW.GLFW_PRESS;

                        if (rawSettings && !settingsRawDown && mc.player != null && mc.screen == null) {
                                TabletAudio.privateMode();
                                mc.setScreen(new dev.svvagga.webhub.client.gui.GuiSettings());
                        }

                        if (rawBrowser && !browserRawDown && mc.player != null && mc.screen == null) {
                                TabletAudio.privateMode();
                                if (ClientConfig.browserLicenseAccepted)
                                        mc.setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserOverlay());
                                else
                                        mc.setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserLicense());
                        }

                        settingsRawDown = rawSettings;
                        browserRawDown = rawBrowser;
                } catch (Throwable t) {
                        // window not ready: ignore this tick
                }

                //Laser pointer raycast
                if (LaserPointerClient.isOn() && mc.screen==null && mc.player!=null && mc.player.getMainHandItem().getItem() instanceof ItemLaserPointer) {
                        LaserPointerClient.tick(mc);
                } else {
                        LaserPointerClient.deselect(mc);
                }

                //Miniserv
                if (msClientStarted && mc.player == null) {
                        msClientStarted = false;
                        Client.getInstance().stop();
                }
        }

        /**************************************** WORLD UNLOAD ****************************************/

        public void onWorldUnload() {
                dev.svvagga.webhub.entity.ScreenData.clientManage=false;
                OverlayBrowser.PAD.shutdown();
                OverlayBrowser.PERSONAL.minimize();
                TabletViews.clear();
                TabletAudio.privateMode();
                SpatialSound.clear();
                Log.info("World unloaded; killing screens...");
                lastWorld = null;
                clearBrowserCache();
                dev.svvagga.webhub.client.WDClientHooks.resetLoadRetries();
                for (int i = screenTracking.size() - 1; i >= 0; i--) {
                        screenTracking.get(i).unload();
                        screenTracking.remove(i);
                }
        }

        public static BlockHitResult raycast(double dist) {
                Minecraft mc = Minecraft.getInstance();

                Vec3 start = mc.player.getEyePosition(1.0f);
                Vec3 lookVec = mc.player.getLookAngle();
                Vec3 end = start.add(lookVec.x * dist, lookVec.y * dist, lookVec.z * dist);

                return mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, mc.player));
        }

        public static final class ScreenSidePair {

                public ScreenBlockEntity tes;
                public BlockSide side;
                public WDClientBrowser browser;

        }

        public boolean findScreenFromBrowser(CefBrowser browser, ScreenSidePair pair) {
                // HARDENING: runs on the CEF IPC thread; screenTracking/screens
                // are mutated by the client thread. Any exception here would be
                // fatal for the game, so iterate defensively.
                ScreenBlockEntity[] tracked = screenTracking.toArray(new ScreenBlockEntity[0]);
                for (ScreenBlockEntity tes : tracked) {
                        ScreenData[] screens = tes.snapshotScreens();
                        for (int i = 0; i < screens.length; i++) {
                                ScreenData scr = screens[i];

                                if (scr != null && scr.browser instanceof WDClientBrowser wd && wd.getCefBrowser() == browser) {
                                        pair.tes = tes;
                                        pair.side = scr.side;
                                        pair.browser = wd;
                                        return true;
                                }
                        }
                }

                return false;
        }

        @Override
        public net.minecraft.world.level.BlockGetter getWorld(PacketContext context) {
                net.minecraft.world.level.BlockGetter senderLevel = super.getWorld(context);
                if (senderLevel == null) return Minecraft.getInstance().level;
                return senderLevel;
        }

        /**
         * KEYBINDS
         **/
        public static final KeyMapping KEY_MOUSE = new KeyMapping("webhub.key.toggle_mouse", GLFW.GLFW_KEY_R, net.minecraft.client.KeyMapping.Category.MISC);
        public static final KeyMapping KEY_WIKI = new KeyMapping("webhub.key.wiki", GLFW.GLFW_KEY_F1, net.minecraft.client.KeyMapping.Category.MISC);
        // beta-18: settings hub + standalone browser keybinds (rebindable in
        // the vanilla controls menu like every other key)
        public static final KeyMapping KEY_SETTINGS = new KeyMapping("webhub.key.settings", GLFW.GLFW_KEY_PERIOD, net.minecraft.client.KeyMapping.Category.MISC);
        public static final KeyMapping KEY_SHOW_PAD = new KeyMapping("webhub.key.show_pad", GLFW.GLFW_KEY_V, net.minecraft.client.KeyMapping.Category.MISC);
        public static final KeyMapping KEY_BROWSER = new KeyMapping("webhub.key.browser", GLFW.GLFW_KEY_B, net.minecraft.client.KeyMapping.Category.MISC);
        private static boolean holdingPointer(Minecraft mc){
                if(mc.player==null)return false;
                var item=mc.player.getMainHandItem().getItem();
                return item instanceof ItemLaserPointer || item instanceof dev.svvagga.webhub.item.ItemScreenConfigurator;
        }
        // beta-20: raw-key edge detection state for the settings/browser keys
        static boolean settingsRawDown = false;
        static boolean browserRawDown = false;
        private static long lastPointerFrame;
        private static double pointerFocus;
        public static boolean mouseOn = false;
}
