package dev.svvagga.webhub.config;

import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.config.annoconfg.AnnoCFG;
import dev.svvagga.webhub.config.annoconfg.annotation.format.CFGSegment;
import dev.svvagga.webhub.config.annoconfg.annotation.format.Comment;
import dev.svvagga.webhub.config.annoconfg.annotation.format.Config;
import dev.svvagga.webhub.config.annoconfg.annotation.format.Name;
import dev.svvagga.webhub.config.annoconfg.annotation.format.Translation;
import dev.svvagga.webhub.config.annoconfg.annotation.format.Config.Type;
import dev.svvagga.webhub.config.annoconfg.annotation.value.Default;
import dev.svvagga.webhub.config.annoconfg.annotation.value.IntRange;
import dev.svvagga.webhub.config.annoconfg.annotation.value.LongRange;

@Config(
   type = Type.COMMON
)
public class CommonConfig {

   @Name("join_message")
   @Comment({"Whether or not webhub should thank the user for using the mod"})
   @Translation("config.webhub.join_message")
   @Default(
      valueBoolean = true
   )
   public static boolean joinMessage = true;
   @Name("disable_ownership_thief")
   @Comment({"If true, the ownership thief item will be disabled"})
   @Translation("config.webhub.disable_thief")
   @Default(
      valueBoolean = false
   )
   public static boolean disableOwnershipThief = false;

   public static void init() {
   }

   public static void postLoad() {
      WebHub.INSTANCE.miniservPort = CommonConfig.MiniServ.miniservPort;
      WebHub.INSTANCE.miniservQuota = CommonConfig.MiniServ.miniservQuota * 1024L;
   }

   @Comment({"Options for the browsers (both the minePad and the screens)"})
   @CFGSegment("browser_options")
   public static class Browser {
      @Name("blacklist")
      @Comment({"The page which screens should open up to when turning on"})
      @Translation("config.webhub.blacklist")
      @Default(
         valueStr = ""
      )
      public static String[] blacklist = new String[0];
      @Name("home_page")
      @Comment({"The page which screens should open up to when turning on"})
      @Translation("config.webhub.home_page")
      @Default(
         valueStr = "mod://webhub/main.html"
      )
      public static String homepage = "mod://webhub/main.html";
   }

   @Comment({"Options for the miniserver"})
   @CFGSegment("mini_server")
   public static class MiniServ {
      @Name("miniserv_port")
      @Comment({"The port used by miniserv. 0 to disable"})
      @Translation("config.webhub.miniserv_port")
      @IntRange(
         minV = 0,
         maxV = 32767
      )
      @Default(
         valueI = 25566
      )
      public static int miniservPort = 25566;
      @Name("miniserv_quota")
      @Comment({"The amount of data that can be uploaded to miniserv, in KiB (so 1024 = 1 MiO)"})
      @Translation("config.webhub.miniserv_quota")
      @LongRange(
         minV = 0L,
         maxV = Long.MAX_VALUE
      )
      @Default(
         valueL = 1024L
      )
      public static long miniservQuota = 1024L;
   }

   @Comment({"Options for the in world screen blocks"})
   @CFGSegment("screen_options")
   public static class Screen {
      @Name("max_resolution_x")
      @Comment({"The maximum value screen's horizontal resolution, in pixels"})
      @Translation("config.webhub.max_res_x")
      @IntRange(
         minV = 1,
         maxV = Integer.MAX_VALUE
      )
      @Default(
         valueI = 1920
      )
      public static int maxResolutionX = 1920;
      @Name("max_resolution_y")
      @Comment({"The maximum value screen's vertical resolution, in pixels"})
      @Translation("config.webhub.max_res_y")
      @IntRange(
         minV = 1,
         maxV = Integer.MAX_VALUE
      )
      @Default(
         valueI = 1080
      )
      public static int maxResolutionY = 1080;
      @Name("max_width")
      @Comment({"The maximum width for the screen multiblock, in blocks"})
      @Translation("config.webhub.max_width")
      @IntRange(
         minV = 1,
         maxV = Integer.MAX_VALUE
      )
      @Default(
         valueI = 16
      )
      public static int maxScreenSizeX = 16;
      @Name("max_height")
      @Comment({"The maximum height for the screen multiblock, in blocks"})
      @Translation("config.webhub.max_height")
      @IntRange(
         minV = 1,
         maxV = Integer.MAX_VALUE
      )
      @Default(
         valueI = 16
      )
      public static int maxScreenSizeY = 16;
      @Name("resolution_scale")
      @Comment({"Default screen resolution: pixels per pixel of screen size", "Higher values give a sharper picture but cost more performance", "8 was the old 1.20 default (very blurry); 32 is the new default,", "already applied to NEW screens (existing screens can be changed", "in the screen's settings gui, fields Resolution X / Y)"})
      @IntRange(
         minV = 2,
         maxV = 64
      )
      @Default(
         valueI = 32
      )
      public static int resolutionScale = 32;
      @Name("auto_create_screens")
      @Comment({"Create the screen automatically when the last block of a complete rectangle is placed"})
      @Default(
         valueBoolean = true
      )
      public static boolean autoCreateScreens = true;
   }

   @CFGSegment("mirror_sync")
   public static class Sync {
      @Name("watch_range")
      @Comment("Maximum distance for driving a shared screen")
      @IntRange(minV = 16, maxV = 256)
      @Default(valueI = 50)
      public static int watchRange = 50;
   }
    // Bind only after Java has initialized all default field values.
   private static final AnnoCFG CFG = new AnnoCFG(CommonConfig.class);
}
