package dev.svvagga.webhub.utilities.browser.handlers;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import dev.svvagga.webhub.utilities.browser.handlers.js.JSQueryHandler;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefMessageRouterHandlerAdapter;

public class WDRouter extends CefMessageRouterHandlerAdapter {
   public static final String PREFIX = "WebHub_";
   public static final WDRouter INSTANCE = new WDRouter();
   private static boolean exists = false;
   final CopyOnWriteArrayList<WDRouter.QueryData> awaitingQueries = new CopyOnWriteArrayList<>();
   private static final Gson gson = new Gson();

   public WDRouter() {
      if (exists) {
         throw new RuntimeException("Can only have one WD message router.");
      } else {
         exists = true;
      }
   }

   public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request, boolean persistent, CefQueryCallback callback) {
      try {
         return this.doOnQuery(browser, frame, queryId, request, persistent, callback);
      } catch (Throwable var11) {
         Throwable t = var11;
         Log.warning("CEF query rejected (%s)", var11.getClass().getSimpleName());

         try {
            callback.failure(-1, "Query failed: " + t);
         } catch (Throwable var10) {
         }

         return true;
      }
   }

   private boolean doOnQuery(CefBrowser browser, CefFrame frame, long queryId, String request, boolean persistent, CefQueryCallback callback) {
      if (!request.startsWith("WebHub_")) {
         return false;
      } else {
         request = request.substring("WebHub_".length());
         if (request.startsWith("Tablet:")) {
            if(frame!=null && frame.isMain()) dev.svvagga.webhub.client.TabletAudio.packet(browser,request.substring(7));
            callback.success("");return true;
         }
         if(request.startsWith("Fullscreen:")) {
            if(frame!=null && frame.isMain()) dev.svvagga.webhub.client.OverlayBrowser.fullscreen(browser,request.equals("Fullscreen:1"));
            callback.success("");return true;
         }
         if (request.startsWith("Media:")) {
            if (frame != null && frame.isMain())
               dev.svvagga.webhub.client.MediaClient.event(browser, request.substring(6));
            callback.success("");
            return true;
         }

         // beta-21: built-in page actions (WebOS dashboard tiles)
         if (request.equals("OpenSettings") || request.equals("OpenBrowser")) {
            if(frame==null || !frame.isMain() || !"mod://webhub/main.html".equals(frame.getURL()))return false;
            boolean settings = request.equals("OpenSettings");
            net.minecraft.client.Minecraft.getInstance().execute(() -> {
               try {
                  if (settings) {
                     net.minecraft.client.Minecraft.getInstance().setScreen(new dev.svvagga.webhub.client.gui.GuiSettings());
                  } else if (dev.svvagga.webhub.config.ClientConfig.browserLicenseAccepted) {
                     net.minecraft.client.Minecraft.getInstance().setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserOverlay());
                  } else {
                     net.minecraft.client.Minecraft.getInstance().setScreen(new dev.svvagga.webhub.client.gui.GuiBrowserLicense());
                  }
               } catch (Throwable t) {
                  Log.warningEx("Could not open the page requested UI", t);
               }
            });
            callback.success("");
            return true;
         }

         WDRouter.QueryData target = null;

         for (WDRouter.QueryData awaitingQuery : this.awaitingQueries) {
            if (browser == awaitingQuery.browser && request.startsWith(awaitingQuery.type)) {
               String requestData = request.substring(awaitingQuery.type.length());
               target = awaitingQuery;
               awaitingQuery.consumer.accept(requestData, callback);
               break;
            }
         }

         if (target != null) {
            this.awaitingQueries.remove(target);
            callback.success("");
         } else {
            if (browser instanceof WDClientBrowser wdBrowser) {
               Map<String, JSQueryHandler> handlerMap = wdBrowser.queryHandlers();
               int i0 = request.indexOf(40);
               int i1 = request.indexOf(123);
               if (i0 == -1) {
                  i0 = i1;
               }

               if (i1 == -1) {
                  i1 = i0;
               }

               if (i1 == -1) {
                  if (handlerMap.containsKey(request)) {
                     if (!handlerMap.get(request).handle(browser, frame, null, persistent, callback)) {
                        callback.failure(-1, "Query " + queryId + " completed, but wasn't marked as successful.");
                     }

                     return true;
                  }
               } else {
                  int min = Math.min(i0, i1);
                  String text = request.substring(0, min);
                  if (handlerMap.containsKey(text)) {
                     JsonObject obj = null;
                     if (request.charAt(min) == '{') {
                        obj = (JsonObject)gson.fromJson(request.substring(min), JsonObject.class);
                     }

                     if (!handlerMap.get(text).handle(browser, frame, obj, persistent, callback)) {
                        callback.failure(-1, "Query " + queryId + " completed, but wasn't marked as successful.");
                     }

                     return true;
                  }
               }
            }

            callback.failure(-1, "Query " + queryId + " completed, but there was no active request waiting for the result.");
         }

         return true;
      }
   }

   public WDRouter.Task<JsonObject> requestJson(CefBrowser screen, String queryType, String script) {
      JsonObject[] obj = new JsonObject[1];
      WDRouter.QueryData qd = new WDRouter.QueryData(screen, queryType, (data, context) -> obj[0] = (JsonObject)gson.fromJson(data, JsonObject.class));
      this.awaitingQueries.add(qd);
      screen.executeJavaScript(script, "", 0);
      return new WDRouter.Task<>(qd, CompletableFuture.supplyAsync(() -> {
         long deadline = System.currentTimeMillis() + 2000L;

         while (obj[0] == null && System.currentTimeMillis() < deadline && !Thread.currentThread().isInterrupted()) {
            try {
               Thread.sleep(1L);
            } catch (InterruptedException var4x) {
               Thread.currentThread().interrupt();
               break;
            }
         }

         return obj[0];
      }));
   }

   class QueryData {
      CefBrowser browser;
      String type;
      BiConsumer<String, CefQueryCallback> consumer;

      public QueryData(CefBrowser browser, String type, BiConsumer<String, CefQueryCallback> consumer) {
         Objects.requireNonNull(WDRouter.this);
         Objects.requireNonNull(WDRouter.this);
         super();
         this.browser = browser;
         this.type = type;
         this.consumer = consumer;
      }
   }

   public class Task<T> {
      WDRouter.QueryData qd;
      CompletableFuture<T> wrapped;

      public Task(WDRouter.QueryData qd, CompletableFuture<T> wrapped) {
         Objects.requireNonNull(WDRouter.this);
         Objects.requireNonNull(WDRouter.this);
         super();
         this.qd = qd;
         this.wrapped = wrapped;
      }

      public void cancel() {
         this.wrapped.cancel(true);
         WDRouter.this.awaitingQueries.remove(this.qd);
      }

      public WDRouter.Task<T> thenAccept(Consumer<T> consumer) {
         this.wrapped.thenAccept(consumer);
         return this;
      }
   }
}
