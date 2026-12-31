package dev.svvagga.webhub.client;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFClient;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import dev.svvagga.webhub.cef.WDCef;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler;
import dev.svvagga.webhub.utilities.browser.handlers.WDRouter;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.handler.CefLoadHandler.ErrorCode;

public class WDClientHooks {
   // The native host owns scheme and message handlers before it opens any view.
   public static void init(){}
   public static void registerRouterForRunningBrowsers(){}
   public static void registerBrowserHooks(WDClientBrowser b){}
   public static void resetLoadRetries(){}
   public static void forget(CefBrowser browser){
      SpatialSound.forget(browser);
      DisplayHandler.lastTitles.remove(browser);
   }
}
