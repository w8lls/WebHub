package dev.svvagga.webhub.utilities.browser.handlers.js.queries;

import com.google.gson.JsonObject;
import dev.svvagga.webhub.utilities.browser.WDBrowser;
import dev.svvagga.webhub.utilities.browser.handlers.js.JSQueryHandler;
import dev.svvagga.webhub.utilities.math.Vector2i;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefQueryCallback;

public class GetSizeQuery extends JSQueryHandler {
   public GetSizeQuery() {
      super("GetSize");
   }

   public boolean handle(CefBrowser browser, CefFrame frame, JsonObject data, boolean persistent, CefQueryCallback callback) {
      if (browser instanceof WDBrowser wdBrowser && wdBrowser.getSide() != null) {
         Vector2i sz = wdBrowser.getBe().getScreen(wdBrowser.getSide()).size;
         callback.success("{\"x\":" + sz.x + ",\"y\":" + sz.y + "}");
         return true;
      } else {
         callback.failure(404, "Screen has been removed.");
         return true;
      }
   }
}
