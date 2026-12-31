/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * Independent private and handheld tab collections. No session state is written to ItemStack.
 */

package dev.svvagga.webhub.client;

import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.cef.WDCef;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.serialization.Util;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import dev.svvagga.webhub.utilities.browser.WDBrowsers;

import java.util.Locale;

public final class OverlayBrowser {
    public static final OverlayBrowser PERSONAL=new OverlayBrowser(false);
    public static final OverlayBrowser PAD=new OverlayBrowser(true);
    public static OverlayBrowser selected(){return TabletAudio.tablet?PAD:PERSONAL;}
    private final boolean tablet;
    private OverlayBrowser(boolean tablet){this.tablet=tablet;}

    private volatile WDClientBrowser browser;
    private volatile String currentUrl = "";
    private final java.util.List<Tab> tabs=new java.util.ArrayList<>();
    private int active;
    private long clock;
    private static final class Tab {
        WDClientBrowser live;
        String url=defaultHome(), title="";
        boolean full;
        long used;
    }
    public int count(){return tabs.size();}
    public int active(){return active;}
    public boolean live(int i){return tabs.get(i).live!=null;}
    public String title(int i){
        Tab t=tabs.get(i);
        if(t.live!=null){
            String name=dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler.lastTitles.get(t.live.getCefBrowser());
            if(name!=null&&!name.isBlank()) t.title=name;
        }
        if(!t.title.isBlank())return t.title;
        if(t.url.startsWith("mod://"))return "WebHub";
        try{ String host=java.net.URI.create(t.url).getHost();if(host!=null)return host; }catch(Exception ignored){}
        return "WebHub";
    }
    public void add(){
        if(tabs.size()>=64)return;
        tabs.add(new Tab());
        select(tabs.size()-1);
    }
    public void select(int i){
        if(i<0||i>=tabs.size())return;
        if(i!=active){
            if(tablet)TabletAudio.stop();
            if(browser!=null) {
                tabs.get(active).url=currentUrl;
                title(active);
                browser.setFocus(false);
                browser.setSuspended(true);
            }
            active=i;
        }
        browser=tabs.get(i).live;
        if(browser!=null)tabs.get(i).used=++clock;
        currentUrl=tabs.get(i).url;
        obtain();activate();applyPreferences();trimTabs();
    }
    public void closeTab(int i){
        if(i<0||i>=tabs.size())return;
        if(i==active)if(tablet)TabletAudio.stop();
        Tab t=tabs.remove(i);
        if(t.live!=null)t.live.close(true);
        if(tabs.isEmpty()){if(tablet)MinePad.reset();browser=null;currentUrl="";active=0;return;}
        if(i==active){
            browser=null;
            active=Math.min(i,tabs.size()-1);
            select(active);
        } else if(i<active)active--;
    }
    public void trimTabs(){
        for(Tab t:tabs)if(t.live!=null && t.live.isSuspended())t.live.trimSurface(clock-t.used<=1);
        int limit=Math.max(1,dev.svvagga.webhub.config.ClientConfig.keepAliveScreens);
        while(tabs.size()>limit){
            int count=0,oldest=-1;
            for(int i=0;i<tabs.size();i++){
                Tab t=tabs.get(i);
                if(t.live==null) continue;
                count++;
                if(i!=active&&(oldest<0||t.used<tabs.get(oldest).used)) oldest=i;
            }
            if(count<=limit||oldest<0)return;
            Tab t=tabs.get(oldest);title(oldest);
            t.live.close(true);t.live=null;t.full=false;
        }
    }
    public boolean fullscreen(){return !tabs.isEmpty()&&tabs.get(active).full;}
    public static void fullscreen(org.cef.browser.CefBrowser cef,boolean state){
        net.minecraft.client.Minecraft.getInstance().execute(()->{
            for(var session:java.util.List.of(PERSONAL,PAD))for(Tab t:session.tabs)if(t.live!=null&&t.live.getCefBrowser()==cef)t.full=state;
        });
    }
    private double lastAspect=16.0/9;
    private int nativeWidth;
    public int widthFor(int nativePixels,double aspect) {
        lastAspect=aspect;
        nativeWidth=nativePixels;
        int choice=dev.svvagga.webhub.config.ClientConfig.personalWidth;
        
        return Math.max(160,Math.min((int)Math.min(3840,2160*aspect),choice>0?choice:nativePixels));
    }
    public void applyPreferences() {
        var b=browser;
        if(b==null)return;
        int w=widthFor(nativeWidth>0?nativeWidth:tablet?1280:net.minecraft.client.Minecraft.getInstance().getWindow().getWidth(),lastAspect);
        b.resize(w,Math.max(90,(int)Math.round(w/lastAspect)));
        applyZoom(b);
    }
    // Root zoom is document-local. Chromium's host zoom can leak into a wall on the same origin.
    private static void applyZoom(WDClientBrowser b) {
        int zoom=dev.svvagga.webhub.config.ClientConfig.personalZoom;
        b.runJS("(()=>{const root=document.documentElement;if(!root)return;"+
            "if(window.__whBaseZoom===undefined)window.__whBaseZoom=root.style.zoom;"+
            "root.style.zoom="+(zoom==100?"window.__whBaseZoom":"'"+zoom+"%'")+";})()","");
    }
    public static void attachFullscreen(WDClientBrowser b) {
        if(b.getBe()!=null || b.remoteTablet)return;
        applyZoom(b);
        fullscreen(b.getCefBrowser(),false);
        b.runJS("""
          (()=>{
            if(window.__whFullscreen)return;
            let previous=false;
            const update=()=>{
              const full=!!(document.fullscreenElement||document.webkitFullscreenElement||document.querySelector('.html5-video-player.ytp-fullscreen'));
              if(full===previous)return;
              previous=full;
              window.cefQuery({request:'WebHub_Fullscreen:'+(full?1:0),persistent:false,onSuccess(){},onFailure(){}});
            };
            window.__whFullscreen=update;
            document.addEventListener('fullscreenchange',update,true);
            document.addEventListener('webkitfullscreenchange',update,true);
            window.addEventListener('pagehide',()=>{previous=true;window.cefQuery({request:'WebHub_Fullscreen:0',persistent:false,onSuccess(){},onFailure(){}})});
            update();
            if(location.hostname.endsWith('youtube.com'))setInterval(update,500);
          })()
          ""","");
    }

    public WDClientBrowser get() {
        return browser;
    }

    public String currentUrl() {
        return currentUrl;
    }

    /** Default start page of the overlay browser (server blacklist still applies). */
    public static String defaultHome() {
        // beta-19: the per-client home page set in the settings hub wins
        String h = dev.svvagga.webhub.config.ClientConfig.browserHome;
        if (h == null || h.isEmpty())
            h = CommonConfig.Browser.homepage;
        return (h == null || h.isEmpty()) ? "https://www.google.com" : h;
    }

    /**
     * Returns the live browser, creating it on first use. Null while CEF is
     * still downloading/starting (the GUI retries every few ticks).
     */
    public WDClientBrowser obtain() {
        if(tabs.isEmpty())tabs.add(new Tab());
        Tab t=tabs.get(active);
        if (browser != null) return browser;
        t.used=++clock;

        if (!WDCef.isReady())
            return null;

        String home = t.url;
        if (WebHub.isSiteBlacklisted(home))
            home = WebHub.BLACKLIST_URL;

        WDClientBrowser b = WDBrowsers.createPrivateTab(home);
        if (b == null)
            return null; // CEF busy: retry later

        browser = b; t.live=b; t.url=home;
        currentUrl = home;
        trimTabs();

        return b;
    }

    /**
     * Schemes that must NEVER be accepted from the address bar. Without
     * this list, Util.addProtocol() would silently mask a hostile input
     * like "javascript:alert(1)" into the host "http://javascript/alert(1)"
     * - and, worse, any custom scheme would slip through the http/https
     * check after being re-written.
     */
    private static final java.util.Set<String> DENIED_SCHEMES = java.util.Set.of(
            "file", "javascript", "vbscript", "data", "blob", "about", "local", "ftp", "ws", "wss", "jar", "webhub", "mod");

    /**
     * Hard validation of a user-typed URL: only plain http/https. Our own
     * wd:// / mod:// pages are NOT accepted from the address bar of the
     * standalone browser. Returns false when rejected (the GUI shows it).
     */
    public static boolean isAllowedUrl(String url) {
        if (url == null)
            return false;

        String raw = url.trim();
        String low = raw.toLowerCase(Locale.ROOT);

        // an EXPLICIT scheme (a ':' before any '/'): reject everything that
        // is not exactly http/https
        int colon = low.indexOf(':');
        int slash = low.indexOf('/');
        if (colon > 0 && (slash < 0 || slash > colon)) {
            String scheme = low.substring(0, colon);

            if (DENIED_SCHEMES.contains(scheme))
                return false;

            if (!scheme.equals("http") && !scheme.equals("https"))
                return false;

            return true;
        }

        // no explicit scheme: "example.com" -> http://example.com (Util),
        // then the ordinary http/https check
        String u = Util.addProtocol(raw).toLowerCase(Locale.ROOT);
        return u.startsWith("http://") || u.startsWith("https://");
    }

    /**
     * Navigates the overlay browser to a validated user URL (http/https
     * only), applying the server blacklist. Returns false when rejected.
     */
    public boolean navigate(String rawUrl) {
        if (browser == null)
            return false;

        String url = Util.addProtocol(rawUrl == null ? "" : rawUrl.trim());
        if (!isAllowedUrl(url))
            return false;

        if (WebHub.isSiteBlacklisted(url))
            url = WebHub.BLACKLIST_URL;

        if(tablet)TabletAudio.stop();
        browser.loadURL(url);
        currentUrl = url;
        return true;
    }

    /** Goes home. Always allowed (the home page is not user input). */
    public void goHome() {
        if (browser == null)
            return;

        String home = defaultHome();
        if (WebHub.isSiteBlacklisted(home))
            home = WebHub.BLACKLIST_URL;

        if(tablet)TabletAudio.stop();
        browser.loadURL(home);
        currentUrl = home;
    }

    /** CEF address-change hook: keeps the address bar in sync (main frames only). */
    public static void noteUrl(org.cef.browser.CefBrowser cefBrowser, String url) {
        if(cefBrowser==null||url==null||url.isBlank()||url.startsWith("about:"))return;
        net.minecraft.client.Minecraft.getInstance().execute(()->{
            for(var session:java.util.List.of(PERSONAL,PAD))for(Tab t:session.tabs) if(t.live!=null&&t.live.getCefBrowser()==cefBrowser){
                if(!url.equals(t.live.getURL()))return;
                t.url=url;
                if(t.live==session.browser)session.currentUrl=url;
                return;
            }
        });
    }

    /** Steam-like minimize: the GUI closes, the browser (and its music) keeps running. */
    public void minimize() {
        if(browser!=null){
            browser.setFocus(false);
            if(!tablet || !MinePad.visible())browser.setSuspended(true);
        }
    }

    /** Re-attaches: the GUI is open again. */
    public void activate() {
        if (browser != null)
            browser.setSuspended(false);
    }

    /** Flushes painted frames into the texture (client tick, GUI open or audio-only run). */
    public void pump() {
        try {
            if (browser != null && !browser.isSuspended())
                browser.pump();
        } catch (Throwable t) {
            Log.warningEx("Standalone browser pump failed", t);
        }
    }

    /** Fully closes the overlay browser (client shutdown). */
    public static void clearSiteData() {
        PAD.shutdown();
        PERSONAL.shutdown();
        TabletAudio.privateMode();
    }

    public void shutdown() {
        if(tablet)MinePad.reset();
        if(tablet)TabletAudio.stop();
        for(Tab t:tabs) if(t.live!=null)t.live.close(true);
        tabs.clear();active=0;browser=null;currentUrl="";
    }
}
