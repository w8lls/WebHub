package dev.svvagga.webhub.utilities.browser;

import net.fabricmc.loader.api.FabricLoader;
import dev.svvagga.webhub.config.ClientConfig;
import net.minecraft.client.Minecraft;
import dev.svvagga.webhub.utilities.Log;

/** Exposes the player name and applies the configured WebHub volume to each page. */
public final class WDPageInjector {

    private WDPageInjector() {
    }

    private static String modVersion() {
        try {
            return FabricLoader.getInstance().getModContainer("webhub")
                    .map(c -> c.getMetadata().getVersion().getFriendlyString())
                    .orElse("unknown");
        } catch (Throwable t) {
            return "unknown";
        }
    }

    /** Builds the full environment script from the current client config. */
    public static String buildJs() {return buildJs(false);}
    private static String buildJs(boolean shared) {
        double vol = shared?1.0:Math.max(0, Math.min(100, ClientConfig.browserVolume)) / 100.0;

        String playerName = "";
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null)
                playerName = mc.player.getName().getString();
        } catch (Throwable t) {
            // identity is cosmetic; never let it break the injection
        }

        String jsName = playerName.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "");

        return "(function(){\n" +
                "  try {\n" +
                "    window.__wdEnv = {volume: " + vol + ", player: '" + jsName +
                "', version: '" + modVersion() + "', platform: 'minecraft'};\n" +
                "    if (!" + shared + " && window.__wdVolInit === undefined) {\n" +
                "      window.__wdVolInit = true;\n" +
                "      const shorts=()=>/(^|[.])youtube[.]com$/i.test(location.hostname)&&location.pathname.startsWith('/shorts/');\n"+
                """
                      // Keep the player's logical volume distinct from Chromium's playback gain.
                      const nativeVolume=Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype,'volume');
                      const levels=new WeakMap();
                      function scale(el) {
                        const gain=levels.get(el)*window.__wdEnv.volume;
                        if(Math.abs(nativeVolume.get.call(el)-gain)>1e-7)nativeVolume.set.call(el,gain);
                      }
                      function attach(el) {
                        if(!levels.has(el)){
                          const initial=el.volume;
                          Object.defineProperty(el,'volume',{
                            configurable:true,
                            get(){return levels.get(this)},
                            set(value){
                              const v=Number(value);
                              if(!Number.isFinite(v)||v<0||v>1)return nativeVolume.set.call(this,value);
                              levels.set(this,v);
                              scale(this);
                            }
                          });
                          levels.set(el,initial);
                        }
                        scale(el);
                      }
                      function apply(){
                        const isShort=shorts(), V=window.__wdEnv.volume;
                        for(const el of document.querySelectorAll('video,audio')){
                          try {
                            if(isShort && el instanceof HTMLVideoElement){
                              attach(el);
                              continue;
                            }
                            if(levels.has(el)){
                              delete el.volume;
                              levels.delete(el);
                              delete el.__whLastVolume;
                            }
                            if(el.__whLastVolume!==V && Math.abs(el.volume-V)>.001)el.volume=V;
                            el.__whLastVolume=V;
                          }catch(e){}
                        }
                      }
                      window.__wdApply=apply;
                      setInterval(apply,1000);
                      window.addEventListener('load',apply);
                      document.addEventListener('yt-navigate-finish',apply,true);
                      for(const type of ['loadedmetadata','playing','emptied'])
                        document.addEventListener(type,()=>{if(shorts())apply()},true);
                      document.addEventListener('play',apply,true);
                """ +
                "    }\n" +
                "    if (window.__wdApply) window.__wdApply(); if (typeof window.onWebHubEnv === 'function') window.onWebHubEnv(window.__wdEnv);\n" +
                "  } catch (e) {}\n" +
                "})();";
    }

    /** Injects the environment script into one browser. */
    public static void inject(WDClientBrowser browser) {
        if(browser!=null && browser.remoteTablet)return;
        if (browser == null)
            return;

        try {
            browser.executeJavaScript(buildJs(browser.getBe()!=null), "", 0);
            browser.invalidateVolume();
        } catch (Throwable t) {
            Log.warningEx("Could not inject page environment", t);
        }
    }

    /** Re-applies the volume to every live browser (called on config change). */
    public static void applyVolumeToAll() {
        for (WDClientBrowser b : WDBrowsers.liveBrowsers()) {
            if (b.getBe() != null) dev.svvagga.webhub.client.MediaClient.volume(b);
            else if(!b.remoteTablet)b.setPageVolume(ClientConfig.browserVolume);
        }
    }
}
