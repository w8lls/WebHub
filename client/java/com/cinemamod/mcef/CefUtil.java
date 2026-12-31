// CinemaMod Group (C) 2023. MCEF, LGPL-2.1-or-later. See licenses/MCEF.txt.
// Modified for WebHub by svvagga, 2026-12-27. Fabric 26.1.2 browser integration.
package com.cinemamod.mcef;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.CefSettings;
import org.cef.CefSettings.ColorType;

final class CefUtil {
   private static boolean init;
   private static CefApp cefAppInstance;
   private static CefClient cefClientInstance;

   private CefUtil() {
   }

   private static void setUnixExecutable(File file) {
      Set<PosixFilePermission> perms = new HashSet<>();
      perms.add(PosixFilePermission.OWNER_READ);
      perms.add(PosixFilePermission.OWNER_WRITE);
      perms.add(PosixFilePermission.OWNER_EXECUTE);

      try {
         Files.setPosixFilePermissions(file.toPath(), perms);
      } catch (IOException var3) {
         MCEF.getLogger().error("Failed to set " + file + " as executable.", var3);
      }
   }

   private static String[] appendSwitch(String[] switches, String add) {
      String[] out = new String[switches.length + 1];
      System.arraycopy(switches, 0, out, 0, switches.length);
      out[switches.length] = add;
      return out;
   }

   static boolean init() {
      MCEFPlatform platform = MCEFPlatform.getPlatform();
      if (platform.isLinux()) {
         File jcefHelperFile = new File(System.getProperty("mcef.libraries.path"), platform.getNormalizedName() + "/jcef_helper");
         setUnixExecutable(jcefHelperFile);
      } else if (platform.isMacOS()) {
         File mcefLibrariesPath = new File(System.getProperty("mcef.libraries.path"));
         File jcefHelperFile = new File(
            mcefLibrariesPath, platform.getNormalizedName() + "/jcef_app.app/Contents/Frameworks/jcef Helper.app/Contents/MacOS/jcef Helper"
         );
         File jcefHelperGPUFile = new File(
            mcefLibrariesPath, platform.getNormalizedName() + "/jcef_app.app/Contents/Frameworks/jcef Helper (GPU).app/Contents/MacOS/jcef Helper (GPU)"
         );
         File jcefHelperPluginFile = new File(
            mcefLibrariesPath, platform.getNormalizedName() + "/jcef_app.app/Contents/Frameworks/jcef Helper (Plugin).app/Contents/MacOS/jcef Helper (Plugin)"
         );
         File jcefHelperRendererFile = new File(
            mcefLibrariesPath,
            platform.getNormalizedName() + "/jcef_app.app/Contents/Frameworks/jcef Helper (Renderer).app/Contents/MacOS/jcef Helper (Renderer)"
         );
         setUnixExecutable(jcefHelperFile);
         setUnixExecutable(jcefHelperGPUFile);
         setUnixExecutable(jcefHelperPluginFile);
         setUnixExecutable(jcefHelperRendererFile);
      }

      String[] cefSwitches = new String[]{
         "--autoplay-policy=no-user-gesture-required",
         "--enable-widevine-cdm",
         "--disable-features=Prerender2,SpeculationRulesPrerender,NoStatePrefetch,BackForwardCache",
         "--disable-smooth-scrolling",
         "--disable-background-networking",
         "--renderer-process-limit=4",
         "--disable-dev-shm-usage"
      };
      if ("1".equals(System.getenv("WD_CEF_DISABLE_GPU"))) {
         MCEF.getLogger().info("CEF: disabling GPU compositing (WD_CEF_DISABLE_GPU=1)");
         cefSwitches = appendSwitch(cefSwitches, "--disable-gpu");
      }

      if (!CefApp.startup(cefSwitches)) {
         return false;
      } else {
         MCEFSettings settings = MCEF.getSettings();
         CefSettings cefSettings = new CefSettings();
         cefSettings.windowless_rendering_enabled = true;
         // No access to cookies or local storage from an older on-disk profile.
         // Since Chromium 120, process singleton ownership is keyed by the
         // root directory, even with no persistent profile. Isolate game instances.
         try{
            Path runtime=Files.createTempDirectory("webhub-cef-");
            runtime.toFile().deleteOnExit();
            cefSettings.root_cache_path=runtime.toAbsolutePath().normalize().toString();
         }catch(IOException e){return false;}
         cefSettings.cache_path = "";
         cefSettings.persist_session_cookies = false;
         cefSettings.log_severity = CefSettings.LogSeverity.LOGSEVERITY_DISABLE;
         cefSettings.background_color = cefSettings.new ColorType(0, 255, 255, 255);
         if (!Objects.equals(settings.getUserAgent(), "null")) {
            cefSettings.user_agent = settings.getUserAgent();
         } else {
            cefSettings.user_agent_product = "WebHub/2.1";
         }

         cefAppInstance = CefApp.getInstance(cefSwitches, cefSettings);
         cefClientInstance = cefAppInstance.createClient();
         init = true;
         return true;
      }
   }

   static void shutdown() {
      if (isInit()) {
         init = false;
         cefClientInstance.dispose();
         cefAppInstance.dispose();
      }
   }

   static boolean isInit() {
      return init;
   }

   static CefApp getCefApp() {
      return cefAppInstance;
   }

   static CefClient getCefClient() {
      return cefClientInstance;
   }
}
