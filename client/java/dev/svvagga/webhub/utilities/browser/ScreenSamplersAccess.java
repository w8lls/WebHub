package dev.svvagga.webhub.utilities.browser;

import com.mojang.blaze3d.textures.GpuSampler;

public final class ScreenSamplersAccess {
   private ScreenSamplersAccess() {
   }

   public static GpuSampler browser() {
      return ScreenSamplers.browser();
   }

   public static GpuSampler plain() {
      return ScreenSamplers.plain();
   }
}
