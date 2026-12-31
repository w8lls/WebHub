package dev.svvagga.webhub.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import dev.svvagga.webhub.client.ClientSelfTest;
import dev.svvagga.webhub.cef.WDCef;
import dev.svvagga.webhub.client.renderers.ScreenRenderer;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.client.gui.camera.KeyboardCamera;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.registry.TileRegistry;

public class ClientFabricInit implements ClientModInitializer {

        @Override
        public void onInitializeClient() {
                dev.svvagga.webhub.client.renderers.ScreenFrameModel.register();
                ClientConfig.init();

                //Register client bound packets + client sender
                ClientNet.init();

                ClientSelfTest.maybeInit();

                // browser repaint throttle (texture upload rate; CEF paints at
                // its default 30fps windowless rate)
                int fps = Math.max(5, Math.min(120, ClientConfig.browserFPS));
                dev.svvagga.webhub.utilities.browser.WDClientBrowser.minFrameIntervalMs = Math.max(0, 1000 / fps);

                // The dedicated host verifies its renderer token before reporting readiness.
                WDCef.init();

                WebHub.PROXY.preInit();
                ((ClientProxy) WebHub.PROXY).registerResourceReloadListener();
                WebHub.PROXY.init();
                WebHub.PROXY.postInit();

                WDCef.future().thenAccept(client -> {
                        if (client != null)
                                ((ClientProxy) WebHub.PROXY).onCefInit();
                });

                ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
                        // Also release everything when the game window closes while
                        // still inside a world (no DISCONNECT fired in some paths).
                        try {
                                ((ClientProxy) WebHub.PROXY).onWorldUnload();
                        } catch (Throwable ignored) {
                        }

                        // beta-18: the standalone browser dies with the game
                        OverlayBrowser.PAD.shutdown();
                        OverlayBrowser.PERSONAL.shutdown();

                        WDCef.shutdown();
                        dev.svvagga.webhub.utilities.browser.WDClientBrowser.retireTextures(true);
                });

                //Block entity renderer
                BlockEntityRendererRegistry.register(TileRegistry.SCREEN_BLOCK_ENTITY.get(), (ctx) -> new ScreenRenderer());

                //Keybinding
                KeyMappingHelper.registerKeyMapping(ClientProxy.KEY_MOUSE);
                KeyMappingHelper.registerKeyMapping(ClientProxy.KEY_WIKI);
                // beta-18: settings hub + standalone browser
                KeyMappingHelper.registerKeyMapping(ClientProxy.KEY_SETTINGS);
                KeyMappingHelper.registerKeyMapping(ClientProxy.KEY_BROWSER);
                KeyMappingHelper.registerKeyMapping(ClientProxy.KEY_SHOW_PAD);

                //Client ticks (replaces TickEvent.ClientTickEvent + LevelTickEvent)
                ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                        ClientProxy proxy = (ClientProxy) WebHub.PROXY;
                        ClientSelfTest.tick(mc);
                        proxy.onTick();
                        proxy.onLevelTick();
                        WDCef.finishStartup();
                        if(mc.level==null)dev.svvagga.webhub.utilities.browser.WDClientBrowser.retireTextures(false);
                        if(mc.level==null)proxy.pumpBrowsers();

                        //Flush packets queued by respondLater once the connection is up
                        Packet.flushRunLater();

                        // CEF runs a single threaded message loop: pump it once
                        // per tick as a fallback (the render hook below is the
                        // primary pump).
                        if(mc.level==null || mc.isPaused())WDCef.pumpMessageLoop();
                });

                // NOTE: Fabric fires DISCONNECT on the NETTY thread; the teardown
                // deletes GL textures and closes CEF browsers, so it MUST hop onto
                // the render thread (caught in the self-test phase 9).
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
                        try {
                                client.execute(() -> {
                                        try {
                                                ((ClientProxy) WebHub.PROXY).onWorldUnload();
                                        } catch (Throwable t) {
                                                dev.svvagga.webhub.utilities.Log.warningEx("World unload cleanup failed", t);
                                        }
                                });
                        } catch (Throwable t) {
                                dev.svvagga.webhub.utilities.Log.warningEx("Could not schedule world unload cleanup", t);
                        }
                });

                // Pump CEF's message loop once per rendered frame. Fabric's
                // level render callback fires on the render thread for every
                // frame, exactly like MCEF's own GameRenderer mixin.
                // beta-20: also flush throttled browser frames here - the
                // old per-tick (20 tps) flush added up to 50 ms of jitter to
                // uploads that the repaint throttle deferred, which showed
                // up as "frame by frame" motion on in-world screens.
                net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.START_MAIN.register(context -> {
                        dev.svvagga.webhub.utilities.browser.WDClientBrowser.retireTextures(false);
                        WDCef.pumpMessageLoop();

                        try {
                                ((ClientProxy) WebHub.PROXY).pumpBrowsers();
                        } catch (Throwable t) {
                                // never let a pump failure kill the render hook
                        }
                });

                // beta-22: KeyboardCamera no longer polls the focused element
                // every tick - the camera fit is driven entirely by the render
                // mixin (saves a CEF JS query per tick while the keyboard GUI
                // is open)
        }
}
