// CinemaMod Group (C) 2023. MCEF, LGPL-2.1-or-later. See licenses/MCEF.txt.
// Modified for WebHub by svvagga, 2026-12-27. Fabric 26.1.2 browser integration.
package com.cinemamod.mcef;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import dev.svvagga.webhub.client.WDClientHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MCEF {
   public static final Logger LOGGER = LoggerFactory.getLogger("MCEF");
   public static final String JAVA_CEF_COMMIT = "2af1f7618b6923f14ccb0e54e93c63edd49635cb";
   private static MCEFSettings settings;
   private static MCEFApp app;
   private static MCEFClient client;

   public static Logger getLogger() {
      return LOGGER;
   }

   public static MCEFSettings getSettings() {
      if (settings == null) {
         settings = new MCEFSettings();

         try {
            settings.load();
         } catch (IOException var1) {
            var1.printStackTrace();
         }
      }

      return settings;
   }

   /** In-process JNI startup is forbidden in WebHub 33. */
   public static boolean initialize() { return false; }

   public static MCEFApp getApp() {
      assertInitialized();
      return app;
   }

   public static MCEFClient getClient() {
      assertInitialized();
      return client;
   }

   public static MCEFBrowser createBrowser(String url, boolean transparent) {
      assertInitialized();
      MCEFBrowser browser = new MCEFBrowser(client, url, transparent, false);
      browser.setCloseAllowed();
      browser.createImmediately();
      return browser;
   }

   public static boolean isInitialized() {
      return client != null;
   }

   public static void shutdown() {
      if (isInitialized()) {
         CefUtil.shutdown();
         client = null;
         app = null;
      }
   }

   private static void assertInitialized() {
      if (!isInitialized()) {
         throw new RuntimeException("Chromium Embedded Framework was never initialized.");
      }
   }

   public static String getJavaCefCommit() { return JAVA_CEF_COMMIT; }
}
