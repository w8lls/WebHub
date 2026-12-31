package dev.svvagga.webhub.utilities.browser;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.renderer.texture.AbstractTexture;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.utilities.Log;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

public final class BrowserTexture extends AbstractTexture {
   private static final int GL_TEXTURE_2D = 3553;
   private static final int GL_BGRA = 32993;
   private static final int GL_UNSIGNED_BYTE = 5121;
   private static final int GL_SRGB8_ALPHA8 = 35907;
   private static final int GL_UNPACK_ROW_LENGTH = 3314;
   private static final int GL_UNPACK_SKIP_PIXELS = 3316;
   private static final int GL_UNPACK_SKIP_ROWS = 3315;
   final int width;
   final int height;
   private final int mipLevels;
   private boolean mipSampling;
   private boolean dirty;

   void setMipSampling(boolean enabled) {
      mipSampling=enabled;
      if (enabled && dirty) regenerateMipmaps();
   }


   public BrowserTexture(String label, int width, int height, boolean world) {
      this.width = width;
      this.height = height;
      int m = Math.max(width, height);
      int log2 = 31 - Integer.numberOfLeadingZeros(Math.max(1, m));
      this.mipLevels = world && ClientConfig.screenSmooth ? Math.min(1 + log2, 8) : 1;
      GpuTexture tex = RenderSystem.getDevice().createTexture(() -> label, 5, TextureFormat.RGBA8, width, height, 1, this.mipLevels);
      this.texture = tex;
      this.textureView = RenderSystem.getDevice().createTextureView(tex);
      // beta-19: pixel-sharp pages look better with NEAREST when the user
      // turns smoothing off; the default stays linear (smooth)
      FilterMode f = ClientConfig.screenSmooth ? FilterMode.LINEAR : FilterMode.NEAREST;
      this.sampler = RenderSystem.getSamplerCache()
         .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, f, f, false);
      this.applyStorage();

   }

   private void applyStorage() {
      if (this.texture instanceof GlTexture glTex && ClientConfig.screenSRGB) {
         try {
            GlStateManager._bindTexture(glTex.glId());

            for (int i = 0; i < this.mipLevels; i++) {
               int w = Math.max(1, this.width >> i);
               int h = Math.max(1, this.height >> i);
               GL11C.glTexImage2D(3553, i, 35907, w, h, 0, 32993, 5121, 0L);
            }
         } catch (Throwable var5) {
            Log.warningEx("Could not switch the browser texture to sRGB storage", var5, new Object[0]);
         }
      }
   }

   public void uploadFrameBGRA(ByteBuffer bgra, int w, int h) {
      this.uploadFrameBGRA(bgra, w, h, 0, 0, w, h);
   }

   /**
    * beta-19: partial upload of just the dirty region of the CEF frame.
    * UNPACK_ROW_LENGTH keeps the row stride of the full frame, SKIP_* select
    * the sub-rectangle - no CPU copy is needed at all.
    */
   public void uploadFrameBGRA(ByteBuffer bgra, int w, int h, int dx, int dy, int dw, int dh) {
      if (this.texture instanceof GlTexture glTex) {
         // OSR may report an entire video as dirty even for a static
         // background. Compare full-width strips, keeping native partial
         // updates and high-motion pages on the original fast path.
         int stride=w*4, size=stride*h;
         boolean full=dx==0 && dy==0 && dw==w && dh==h;
         boolean track=full && size>=512*1024 && size<=8*1024*1024 && cooldown==0;
         if(cooldown>0)cooldown--;
         if(track && previous!=null && valid){
            int end=h;
            ByteBuffer input=bgra.duplicate();
            while(dy+32<=end && same(input,dy*stride,(dy+32)*stride))dy+=32;
            while(end-32>=dy && same(input,(end-32)*stride,end*stride))end-=32;
            if(dy==end || same(input,dy*stride,end*stride))return;
            dh=end-dy;
            if(dh*4>h*3){
               if(++busy>=3){cooldown=60;busy=0;track=false;}
            }else busy=0;
         }
         valid=false;
         GlStateManager._bindTexture(glTex.glId());
         // The game can leave non-zero pixel unpack offsets even for full frames.
         GlStateManager._pixelStore(GL_UNPACK_ROW_LENGTH,w);
         GlStateManager._pixelStore(GL_UNPACK_SKIP_PIXELS,dx);
         GlStateManager._pixelStore(GL_UNPACK_SKIP_ROWS,dy);
         try {
            GlStateManager._texSubImage2D(GL_TEXTURE_2D,0,dx,dy,dw,dh,GL_BGRA,GL_UNSIGNED_BYTE,bgra);
         } finally {
            GlStateManager._pixelStore(GL_UNPACK_ROW_LENGTH,0);
            GlStateManager._pixelStore(GL_UNPACK_SKIP_PIXELS,0);
            GlStateManager._pixelStore(GL_UNPACK_SKIP_ROWS,0);
         }
         if(track){
            if(previous==null) previous=ByteBuffer.allocateDirect(size);
            previous.clear().put(dy*stride,bgra,dy*stride,dh*stride);
            valid=true;
         }
         this.regenerateMipmaps();
      } else {
         throw new IllegalStateException("browser texture is not a GL texture");
      }
   }

   void regenerateMipmaps() {
      if (mipLevels<=1) return;
      if (!mipSampling) {dirty=true;return;}
      dirty=false;
      if (this.texture instanceof GlTexture glTex) {
         try {
            GlStateManager._bindTexture(glTex.glId());
            GL30C.glGenerateMipmap(3553);
         } catch (Throwable var3) {
            Log.warningEx("Could not regenerate browser texture mipmaps", var3, new Object[0]);
         }
      }
   }

   private ByteBuffer previous;
   private boolean valid;
   private int busy,cooldown;
   private boolean same(ByteBuffer input,int from,int to){
      previous.clear().limit(to).position(from);
      return input.clear().limit(to).position(from).mismatch(previous)==-1;
   }

   public void close() {
      if(previous!=null){
         previous=null;
      }
      super.close();
   }
}
