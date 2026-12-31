package dev.svvagga.webhub.utilities.browser;

import com.cinemamod.mcef.MCEFBrowser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dev.svvagga.webhub.cef.WDCef;
import dev.svvagga.webhub.client.WDClientHooks;
import dev.svvagga.webhub.utilities.browser.handlers.js.JSQueryHandler;

public class WDBrowsers {
   private static volatile List<WDClientBrowser> snapshot=List.of();
   private static final Set<WDClientBrowser> LIVE = new HashSet<>();

   public static WDClientBrowser createBrowser(String url, boolean transparent) {
      return createBrowser(url,transparent,false);
   }
   public static WDClientBrowser createBrowser(String url, boolean transparent,boolean viewer) {
      return createBrowser(url,transparent,viewer,false);
   }

   public static WDClientBrowser createPrivateTab(String url) {
      return createBrowser(url,false,false,true);
   }

   private static WDClientBrowser createBrowser(String url,boolean transparent,boolean viewer,boolean isolated) {
      MCEFBrowser osr = WDCef.createBrowser(url, transparent,isolated);
      if (osr == null) {
         return null;
      } else {
         WDClientBrowser browser = new WDClientBrowser(osr);
         browser.remoteTablet=viewer;
         WDClientHooks.registerBrowserHooks(browser);
         registerQueries(browser);
         synchronized (LIVE) {
            LIVE.add(browser);
         snapshot=List.copyOf(LIVE);
         }
         // beta-21: page environment (volume + player name) right away
         if(isolated) WDPageInjector.inject(browser);
         return browser;
      }
   }

   /** Unregisters a browser (called when it is closed). */
   public static void unregister(WDClientBrowser browser) {
      synchronized (LIVE) {
         LIVE.remove(browser);
         snapshot=List.copyOf(LIVE);
      }
   }

   /** Snapshot of the currently live browsers (screens, GUIs, overlay). */
   public static List<WDClientBrowser> liveBrowsers() {
      return snapshot;
   }

   public static void registerQueries(WDClientBrowser browser) {
      Map<String, JSQueryHandler> handlerMap = browser.queryHandlers();
      JSQueryHandler handler = browser.focusedElement();
      handlerMap.put(handler.getName(), handler);
      handler = browser.pointerLockElement();
      handlerMap.put(handler.getName(), handler);
   }
}

