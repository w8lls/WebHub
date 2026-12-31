package dev.svvagga.webhub.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import dev.svvagga.webhub.utilities.Log;
import org.cef.callback.CefCallback;
import org.cef.handler.CefResourceHandler;
import org.cef.misc.IntRef;
import org.cef.misc.StringRef;
import org.cef.network.CefRequest;
import org.cef.network.CefResponse;

public class WDModScheme extends org.cef.handler.CefResourceHandlerAdapter {
   private String contentType = null;
   private InputStream is = null;
   private final String url;

   public WDModScheme(String url) {
      this.url = url;
   }

   private boolean openStream() {
      String rest = this.url;
      int schemeEnd = rest.indexOf("://");
      if (schemeEnd >= 0) {
         rest = rest.substring(schemeEnd + 3);
      }

      int cut = rest.indexOf(63);
      if (cut >= 0) {
         rest = rest.substring(0, cut);
      }

      cut = rest.indexOf(35);
      if (cut >= 0) {
         rest = rest.substring(0, cut);
      }

      int pos = rest.indexOf(47);
      if (pos < 0) {
         Log.warning("Invalid local resource address");
         return false;
      } else {
         String mod = removeSlashes(rest.substring(0, pos));
         String loc = removeSlashes(rest.substring(pos + 1));
         if (mod.equals("webhub") && !loc.contains("..") && loc.indexOf(92)<0 && !loc.isEmpty() && mod.charAt(0) != '.' && loc.charAt(0) != '.') {
            ClassLoader cl = WDModScheme.class.getClassLoader();
            String modLc = mod.toLowerCase(Locale.US);
            String locLc = loc.toLowerCase(Locale.US);
            this.is = cl.getResourceAsStream("assets/" + modLc + "/html/" + locLc);
            if (this.is == null) {
               this.is = cl.getResourceAsStream("assets/" + modLc + "/" + locLc);
            }

            if (this.is == null) {
               Log.warning("Local resource unavailable");
               return false;
            } else {
               this.contentType = null;
               pos = loc.lastIndexOf(46);
               if (pos >= 0 && pos < loc.length() - 2) {
                  this.contentType = WDScheme.mapMime(loc.substring(pos + 1));
               }

               return true;
            }
         } else {
            Log.warning("Invalid local resource address");
            return false;
         }
      }
   }

   private static String removeSlashes(String loc) {
      int i = 0;

      while (i < loc.length() && loc.charAt(i) == '/') {
         i++;
      }

      return loc.substring(i);
   }

   private void fillHeaders(CefResponse cefResponse, IntRef contentLength) {
      if (this.contentType != null) {
         cefResponse.setMimeType(this.contentType);
      }

      cefResponse.setStatus(this.is != null ? 200 : 404);
      cefResponse.setStatusText(this.is != null ? "OK" : "Not Found");
      contentLength.set(0);
   }

   private boolean readChunk(byte[] output, int bytesToRead, IntRef bytesRead) {
      if (this.is == null) {
         bytesRead.set(0);
         return false;
      } else {
         try {
            int ret = this.is.read(output, 0, bytesToRead);
            if (ret <= 0) {
               this.is.close();
               this.is = null;
               bytesRead.set(0);
               return false;
            } else {
               bytesRead.set(ret);
               return true;
            }
         } catch (IOException var71) {
            Log.errorEx("WDModScheme read error", var71, new Object[0]);

            try {
               this.is.close();
            } catch (Throwable var6) {
            }

            this.is = null;
            return false;
         }
      }
   }

   public boolean processRequest(CefRequest cefRequest, CefCallback cefCallback) {
      boolean ok = this.openStream();
      if (!ok) {
         cefCallback.cancel();
         return false;
      } else {
         cefCallback.Continue();
         return true;
      }
   }

   public void getResponseHeaders(CefResponse cefResponse, IntRef contentLength, StringRef redirect) {
      this.fillHeaders(cefResponse, contentLength);
   }

   public boolean readResponse(byte[] output, int bytesToRead, IntRef bytesRead, CefCallback cefCallback) {
      return this.readChunk(output, bytesToRead, bytesRead);
   }

   public void cancel() {
      try {
         if (this.is != null) {
            this.is.close();
         }
      } catch (Throwable var2) {
      }

      this.is = null;
   }
}
