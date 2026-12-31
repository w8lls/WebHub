/*
 * MinePad interaction adapted from ItemMinePad2, Copyright (C) 2018 BARBOTIN Nicolas.
 * Browser identity and URL stay entirely on the local client.
 */
package dev.svvagga.webhub.client;

import dev.svvagga.webhub.client.gui.*;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import net.minecraft.client.Minecraft;

public final class MinePad {
    private static boolean powered, waitingForLicense, pendingAddress, pendingStart, displaying;
    private static long lastDraw;
    private MinePad() {}

    public static boolean powered(){return powered;}
    public static boolean visible(){
        return powered && TabletAudio.held()
                && !Minecraft.getInstance().options.hideGui;
    }
    public static void use(boolean shift) {
        var mc=Minecraft.getInstance();
        if(!ClientConfig.browserLicenseAccepted) {
            waitingForLicense=true;
            pendingAddress=shift;
            mc.setScreen(new GuiBrowserLicense());
            return;
        }
        waitingForLicense=false;
        TabletAudio.tablet=true;
        TabletAudio.unsupported=false;
        if(shift) {
            TabletAudio.stop();
            mc.setScreen(new GuiTabletAddress(powered ? OverlayBrowser.PAD.currentUrl() : ""));
        } else if(!powered) {
            powered=true;
            pendingStart=true;
            start();
        } else {
            mc.setScreen(new GuiBrowserOverlay());
        }
    }
    public static boolean accepted(){
        if(!waitingForLicense || !TabletAudio.held())return false;
        Minecraft.getInstance().setScreen(null);
        use(pendingAddress);
        return true;
    }
    private static void start(){
        var b=OverlayBrowser.PAD.obtain();
        if(b==null)return;
        pendingStart=false;
        OverlayBrowser.PAD.activate();
        OverlayBrowser.PAD.applyPreferences();
        b.setFocus(false);
        displaying=true;
        lastDraw=System.nanoTime();
    }
    public static boolean navigate(String url) {
        if(!TabletAudio.held() || !OverlayBrowser.isAllowedUrl(url))return false;
        if(!powered){powered=true;pendingStart=true;start();}
        if(pendingStart)return false;
        OverlayBrowser.PAD.activate();
        return OverlayBrowser.PAD.navigate(url);
    }
    public static void drawn(){lastDraw=System.nanoTime();}
    public static void tick(Minecraft mc) {
        if(!(mc.screen instanceof GuiBrowserLicense))waitingForLicense=false;
        if(!powered)return;
        if(!dev.svvagga.webhub.sync.TabletPacket.carried(mc.player)){
            OverlayBrowser.PAD.shutdown();
            if(mc.screen instanceof GuiBrowserOverlay gui && gui.tabletMode() || mc.screen instanceof GuiTabletAddress)mc.setScreen(null);
            TabletAudio.privateMode();
            return;
        }
        if(pendingStart && TabletAudio.held())start();
        if(mc.screen instanceof GuiBrowserOverlay gui && gui.tabletMode()){displaying=false;return;}
        WDClientBrowser b=OverlayBrowser.PAD.get();
        if(b==null)return;
        boolean draw=visible() && (mc.screen==null || mc.screen instanceof GuiTabletAddress);
        if(draw && (!displaying || System.nanoTime()-lastDraw<500_000_000L)){
            if(!displaying)drawn();
            displaying=true;
            if(b.isSuspended())OverlayBrowser.PAD.activate();
        }else if(displaying || !b.isSuspended()){
            if(!draw)displaying=false;
            b.setSuspended(true);
            b.trimSurface(false);
        }
    }
    public static void reset(){
        TabletAudio.powerOff();
        powered=pendingStart=displaying=waitingForLicense=pendingAddress=false;
    }
}
