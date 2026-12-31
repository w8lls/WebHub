package dev.svvagga.webhub.utilities.browser.handlers;

import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.client.ClientProxy;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.handlers.js.Scripts;
import org.cef.CefSettings;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandler;

public class DisplayHandler implements CefDisplayHandler {
   public static final CefDisplayHandler INSTANCE = new DisplayHandler();

   @Override
   public void onAddressChange(CefBrowser browser, CefFrame cefFrame, String url) {
      // HARDENING (beta-10): this runs on the CEF IPC thread. ANY exception
      // escaping a CEF callback is fatal for the whole game (uncaught on a
      // native-attached thread), so nothing here is allowed to throw - not
      // even a ConcurrentModificationException from iterating the live
      // screenTracking list while the client thread mutates it (snapshot!).
      try {
         doOnAddressChange(browser, cefFrame, url);
      } catch (Throwable t) {
         Log.warningEx("onAddressChange failed (game keeps running)", t);
      }

      if (browser != null)
         browser.executeJavaScript(Scripts.POINTER_LOCK, "WebHub", 0);
   }

   private void doOnAddressChange(CefBrowser browser, CefFrame cefFrame, String url) {
      ClientProxy proxy = (ClientProxy)WebHub.PROXY;
      if (browser != null) {
         long t = System.currentTimeMillis();

         // beta-18: the standalone overlay browser tracks its own URL for
         // the address bar (it is not a screen; the screen sync ignores it)
         if (cefFrame != null && cefFrame.isMain())
            dev.svvagga.webhub.client.OverlayBrowser.noteUrl(browser, url);

         if (cefFrame != null && cefFrame.isMain()) {
            net.minecraft.client.Minecraft.getInstance().execute(() -> {
               for (var wd : dev.svvagga.webhub.utilities.browser.WDBrowsers.liveBrowsers()) {
                  if (wd.getCefBrowser() == browser && wd.getBe() != null && !wd.isSuspended()
                          && url != null && url.equals(wd.getURL()))
                     wd.getBe().updateClientSideURL(wd, url);
               }
            });
         }
      }
   }

   /** Latest page title per browser (used by the self-test readback). */
   public static final java.util.Map<CefBrowser, String> lastTitles = new java.util.concurrent.ConcurrentHashMap<>();

   @Override
   public void onTitleChange(CefBrowser cefBrowser, String s) {
      if (s != null && cefBrowser!=null && !s.contains("?") && !s.contains("#") && !s.contains("://"))
         lastTitles.put(cefBrowser, s.substring(0,Math.min(160,s.length())));
   }

   @Override
   public boolean onTooltip(CefBrowser cefBrowser, String s) {
      return false;
   }

   @Override
   public void onStatusMessage(CefBrowser cefBrowser, String s) {
   }

   @Override
   public boolean onConsoleMessage(CefBrowser cefBrowser, CefSettings.LogSeverity logSeverity, String s, String s1, int i) {
      return true; // Page-controlled messages and source URLs are private.
   }

   @Override
   public boolean onCursorChange(CefBrowser cefBrowser, int i) {
      return false;
   }
   @Override public void onFullscreenModeChange(CefBrowser browser, boolean active){dev.svvagga.webhub.client.OverlayBrowser.fullscreen(browser,active);}
}
