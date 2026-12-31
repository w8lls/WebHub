package dev.svvagga.webhub.utilities.browser;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import java.util.OptionalDouble;
import dev.svvagga.webhub.utilities.Log;
import org.lwjgl.opengl.GL33C;

final class ScreenSamplers {
   private static volatile GpuSampler browserSampler;
   private static volatile GpuSampler plainSampler;

   private ScreenSamplers() {
   }

   static GpuSampler browser() {
      if (!dev.svvagga.webhub.config.ClientConfig.screenSmooth)
         return RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE,
               AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, false);
      GpuSampler s = browserSampler;
      if (s == null) {
         synchronized (ScreenSamplers.class) {
            if (browserSampler == null) {
               int max = 4;

               try {
                  float hw = GL33C.glGetFloat(34047);
                  if (hw >= 1.0F) {
                     max = Math.min(8, (int)hw);
                  }
               } catch (Throwable var6) {
               }

               try {
                  browserSampler = RenderSystem.getDevice()
                     .createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, max, OptionalDouble.empty());
                  Log.info("Browser screen sampler ready (anisotropy " + max + ", mipmaps on, smooth close-up)", new Object[0]);
               } catch (Throwable var5) {
                  Log.warningEx("Could not create the anisotropic screen sampler, falling back to bilinear", var5, new Object[0]);
                  browserSampler = RenderSystem.getSamplerCache()
                     .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, true);
               }
            }

            s = browserSampler;
         }
      }

      return s;
   }

   static GpuSampler plain() {
      GpuSampler s = plainSampler;
      if (s == null) {
         s = plainSampler = RenderSystem.getSamplerCache()
            .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
      }

      return s;
   }
}

