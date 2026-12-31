package dev.svvagga.webhub.utilities.browser.handlers.js;

import com.google.gson.JsonObject;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefQueryCallback;

public abstract class JSQueryHandler {
   protected final String name;

   public JSQueryHandler(String name) {
      this.name = name;
   }

   public abstract boolean handle(CefBrowser var1, CefFrame var2, JsonObject var3, boolean var4, CefQueryCallback var5);

   public final String getName() {
      return this.name;
   }
}
