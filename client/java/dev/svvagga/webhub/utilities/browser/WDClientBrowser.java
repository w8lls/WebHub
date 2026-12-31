package dev.svvagga.webhub.utilities.browser;

import com.cinemamod.mcef.MCEFBrowser;
import com.cinemamod.mcef.MCEFPlatform;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.client.CursorMapper;

import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.handlers.js.JSQueryHandler;
import dev.svvagga.webhub.utilities.browser.handlers.js.queries.ElementCenterQuery;
import dev.svvagga.webhub.utilities.data.BlockSide;
import org.cef.browser.CefBrowser;

public class WDClientBrowser implements WDBrowser, MCEFBrowser.FrameSink {
   public boolean remoteTablet;
   private static final AtomicInteger TEXTURE_COUNTER = new AtomicInteger();
   public static volatile long minFrameIntervalMs = 20L;
   public static volatile long mispositionedFrames;
   public static volatile long textureRecreations;
   private final MCEFBrowser osr;
   private final CefBrowser cef;
   private BrowserTexture texture;
   private Identifier textureId;
   private int texWidth = -1;
   private int texHeight = -1;
   private boolean useDirectUpload = true;
   private long lastUploadMs;
   private boolean framePending;
   private int directFailures;
   private volatile boolean visible = true;
   private volatile boolean suspended;
   ElementCenterQuery focusedEl = new ElementCenterQuery("ActiveElement", "document.activeElement");
   ElementCenterQuery pointerLockEl = new ElementCenterQuery("PointerElement", "document.pointerLockElement")
      .addAdditional("unadjust", "document.webhub__unadjustPointerMotion");
   HashMap<String, JSQueryHandler> handlerHashMap = new HashMap<>();
   ScreenBlockEntity be;
   BlockSide side;
   private boolean focused;

   public WDClientBrowser(MCEFBrowser osr) {
      this.osr = osr;
      this.cef = osr;
      osr.setFrameSink(this);
   }

   @Override
   public void onFrame(ByteBuffer frame, int width, int height, boolean sizeChanged) {
      this.onFrame(frame, width, height, sizeChanged, 0, 0, width, height);
   }

   @Override
   public void onFrame(ByteBuffer frame, int width, int height, boolean sizeChanged, int dx, int dy, int dw, int dh) {
      if (shouldSkipPaint()) return;
      try {
         if (this.texture == null || this.texWidth != width || this.texHeight != height) {
            this.recreateTexture(width, height);
            textureRecreations++;
            dx = 0;
            dy = 0;
            dw = width;
            dh = height;
         }

         this.doUpload(frame, width, height, sizeChanged, dx, dy, dw, dh);
      } catch (Throwable var6) {
         Log.warningEx("Could not process a browser frame", var6, new Object[0]);
      }
   }

   private long distanceInterval;
   private volatile boolean closed;
   private volatile int volume = -1;
   public void invalidateVolume() { volume = -1; }
   public void setPageVolume(int percent) {
      if (volume == percent) return;
      volume = percent;
      runJS("if(window.__wdEnv){window.__wdEnv.volume=" + percent/100.0 + ";window.__wdApply?.()}","");
   }

   private int detail=255;
   public int detail(){return detail;}
   public void setDistance(double squared, int fade) {
      // Hold full detail up to the configured distance. Ramp to regular mip selection over 5 blocks.
      detail=fade==0 ? 255 : (int)(255*Math.clamp(1-(Math.sqrt(squared)-fade)/5.0,0,1));
      if(texture!=null)texture.setMipSampling(detail<255);
      distanceInterval = squared > 36*36 ? 200 : squared > 20*20 ? 83 : squared > 12*12 ? 41 : 0;
   }

   public void tabletDistance(double squared) {
      // At eight blocks the held mesh occupies only a few dozen pixels. Retain the viewer
      // surface, but throttle distant updates independently of all nearby screens.
      distanceInterval=squared>144?50:squared>64?40:0;
   }
   public boolean dueNow() { return System.currentTimeMillis()-lastUploadMs>=interval(); }
   private volatile long interactiveUntil;
   private long interval() { return interactiveUntil!=0 && System.nanoTime()<interactiveUntil?0:Math.max(minFrameIntervalMs, distanceInterval); }

   private void doUpload(ByteBuffer frame, int width, int height, boolean sizeChanged, int dx, int dy, int dw, int dh) {
      if (!this.suspended && (this.visible || this.be == null || sizeChanged)) {
         long now = System.currentTimeMillis();
         if (!sizeChanged && now - this.lastUploadMs < interval()) {
            this.framePending = true;
         } else {
            if (framePending) { dx = dy = 0; dw = width; dh = height; }
            this.framePending = false;
            this.uploadFrame(frame, width, height, dx, dy, dw, dh);
         }
      } else {
         this.framePending = true;
      }
   }

   /** true once at least one CEF frame reached the GPU (the view area of the
    * standalone browser shows a loading spinner until this becomes true). */
   private volatile boolean hasFrame;
   public volatile boolean sensitiveField, surfaceError;

   public boolean hasPaintedFrame() {
      return this.hasFrame;
   }

   public void pump() {
      if (this.framePending && !shouldSkipPaint()) {
         if (System.currentTimeMillis() - this.lastUploadMs >= interval()) {
            this.framePending = false;

            try {
               this.osr.uploadLatestFrame(this);
            } catch (Throwable var2) {
               Log.warningEx("Could not flush a deferred browser frame", var2, new Object[0]);
            }
         }
      }
   }

   private void recreateTexture(int width, int height) {
      releaseTexture();
      this.texture = new BrowserTexture("WebHub browser " + TEXTURE_COUNTER.incrementAndGet(), width, height, be != null);
      this.texture.setMipSampling(detail<255);
      this.textureId = Identifier.fromNamespaceAndPath("webhub", "browser/browser_" + TEXTURE_COUNTER.get());
      Minecraft.getInstance().getTextureManager().register(this.textureId, this.texture);
      this.texWidth = width;
      this.texHeight = height;
   }

   private void uploadFrame(ByteBuffer bgra, int width, int height, int dx, int dy, int dw, int dh) {
      try {
         int need = width * height * 4;
         if (bgra.remaining() < need) {
            if (bgra.capacity() < need) {
               return;
            }

            mispositionedFrames++;
            bgra.limit(bgra.capacity());
            bgra.position(0);
            bgra.limit(need);
         } else if (bgra.position() != 0) {
            mispositionedFrames++;
            bgra.position(0);
         }

         boolean uploaded = false;
         if (this.useDirectUpload) {
            try {
               if (this.texture.getTexture() instanceof GlTexture) {
                  this.texture.uploadFrameBGRA(bgra, width, height, dx, dy, dw, dh);
                  uploaded = true;
                  this.directFailures = 0;
               }
            } catch (Throwable var16) {
               if (++this.directFailures >= 5) {
                  this.useDirectUpload = false;
                  Log.warningEx("Direct browser texture upload keeps failing - switching to the fallback path", var16, new Object[0]);
               } else {
                  Log.warningEx("Direct browser texture upload failed (" + this.directFailures + "/5)", var16, new Object[0]);
               }
            }
         }

         if (!uploaded) {
            NativeImage image = new NativeImage(width, height, false);
            IntBuffer in = bgra.asIntBuffer();

            for (int y = 0; y < height; y++) {
               for (int x = 0; x < width; x++) {
                  int argb = in.get(y * width + x);
                  image.setPixelABGR(x, y, argb & -16711936 | argb >> 16 & 0xFF | (argb & 0xFF) << 16);
               }
            }

            try {
               RenderSystem.getDevice().createCommandEncoder().writeToTexture(this.texture.getTexture(), image);
               this.texture.regenerateMipmaps();
               this.lastUploadMs = System.currentTimeMillis();
               this.hasFrame = true;
            } finally {
               image.close();
            }

            return;
         }

         this.lastUploadMs = System.currentTimeMillis();
         this.hasFrame = true;
      } catch (Throwable var17) {
         Log.warningEx("Could not update the browser texture", var17, new Object[0]);
      }
   }

   public float imageAspect(){return texHeight>0?(float)texWidth/texHeight:16f/9;}
   public Identifier getTextureId() {
      return this.textureId;
   }

   public void markRendered() {
      this.visible = true;
      this.lastRenderedMs = System.currentTimeMillis();
      this.showToChromium(); // beta-24: back in view -> resume Chromium raster
   }

   /**
    * beta-24: the tick when the screen last entered the render range
    * (markRendered). The visibility sweep hides Chromium rendering of
    * screens nobody has rendered for a few seconds.
    */
   public volatile long lastRenderedMs;

   /**
    * beta-24: Chromium-level visibility. setWindowVisibility(false) tells
    * Chromium the page is hidden: it stops compositing/rasterizing entirely
    * (the main CPU cost of OSR) while the page state and AUDIO keep running.
    * Used for off-screen world screens, keep-alive cached browsers and the
    * minimized standalone browser.
    */
   private volatile boolean cefHidden;

   public void showToChromium() {
      if (this.cefHidden) {
         this.cefHidden = false;

         try {
            this.osr.setWindowVisibility(true);
            this.osr.refresh();
            
         } catch (Throwable ignored) {
         }

         // request a fresh frame once Chromium is awake again
         this.framePending = true;
      }
   }

   public void hideFromChromium() {
      if (!this.cefHidden) {
         this.cefHidden = true;

         try {
            this.osr.setWindowVisibility(false);
            
         } catch (Throwable ignored) {
         }
      }
   }

   public boolean isHiddenFromChromium() {
      return this.cefHidden;
   }

   public void setAlwaysRepaint(boolean always) {
      this.visible = always;
   }

   public void setSuspended(boolean suspended) {
      if (this.suspended == suspended) return;
      this.suspended = suspended;
      if (suspended && be != null) { dev.svvagga.webhub.client.SpatialSound.silence(cef); }

      // beta-24: a suspended browser (keep-alive cache, minimized overlay)
      // paints into the void - hide it from Chromium entirely, audio keeps
      // playing in hidden pages
      if (suspended) {
         this.hideFromChromium();
         // Only small, recently used personal tabs retain a GPU surface.
         hiddenAt=System.nanoTime();
         if(be!=null || texWidth*(long)texHeight>2_100_000)releaseTexture();
         osr.releaseFrameBuffer();
      } else {
         this.showToChromium();
      }

      if (!suspended) {
         this.framePending = true;
      }
   }

   private long hiddenAt;
   public void trimSurface(boolean recent){
      if(suspended && texture!=null && (!recent || System.nanoTime()-hiddenAt>8_000_000_000L))releaseTexture();
      if((be!=null || remoteTablet) && cefHidden && hasFrame && System.currentTimeMillis()-lastRenderedMs>5000){
         releaseTexture();
         osr.releaseFrameBuffer();
      }
   }

   public boolean isSuspended() {
      return this.suspended;
   }

   public boolean shouldSkipPaint() {
      return closed || suspended || cefHidden || (!visible && be != null);
   }

   /**
    * beta-24: true when Chromium may stop rasterizing this browser:
    * a world screen nobody has rendered for a while (and nobody streams).
    * GUI browsers (overlay, minePad) are never auto-hidden by the sweep,
    * and a browser that has not painted its first frame yet never gets
    * hidden either (it must wake up to produce that frame at all).
    */
   public boolean isUnwatchedScreen(long now, long maxIdleMs) {
      if (this.suspended || this.be == null || this.side == null)
         return false; // suspended ones are already hidden via setSuspended

      return (cefHidden || this.hasFrame) && now - this.lastRenderedMs > maxIdleMs;
   }

   @Override
   public void close(boolean force) {
      if (closed) return;
      closed = true;
      WDBrowsers.unregister(this);
      dev.svvagga.webhub.client.WDClientHooks.forget(cef);
      releaseTexture();
      osr.close();
   }

   // Extracted render states may reference an old texture until the draw pass, even
   // if Chromium already delivered its replacement (notably on fullscreen resize).
   // The queue is owned by the render thread. Never retire the current frame's IDs.
   private static final java.util.ArrayDeque<Identifier> retired=new java.util.ArrayDeque<>();
   private static int previous;
   public static void retireTextures(boolean flush){
      int count=flush?retired.size():previous;
      while(count-->0){
         Identifier id=retired.removeFirst();
         dev.svvagga.webhub.client.renderers.ScreenRenderer.forget(id);
         dev.svvagga.webhub.client.renderers.MinePadRenderer.forget(id);
         Minecraft.getInstance().getTextureManager().release(id);
      }
      previous=retired.size();
   }

   private void releaseTexture() {
      Identifier id=textureId;
      texture=null;
      textureId=null;
      hasFrame=false;
      if(id!=null)Minecraft.getInstance().execute(()->retired.addLast(id));
   }

   public void refreshTexture() {
      if (closed || texture == null) return;
      releaseTexture();
      framePending = true;
      if(!shouldSkipPaint()) osr.refresh();
   }

   public MCEFBrowser getOsrBrowser() {
      return this.osr;
   }

   public CefBrowser getCefBrowser() {
      return this.cef;
   }

   public HashMap<String, JSQueryHandler> queryHandlers() {
      return this.handlerHashMap;
   }

   public ElementCenterQuery focusedElement() {
      return this.focusedEl;
   }

   public ElementCenterQuery pointerLockElement() {
      return this.pointerLockEl;
   }

   @Override
   public void setBe(ScreenBlockEntity blockEntity, BlockSide side) {
      this.be = blockEntity;
      this.side = side;
   }

   @Override
   public ScreenBlockEntity getBe() {
      return this.be;
   }

   @Override
   public BlockSide getSide() {
      return this.side;
   }

   @Override
   public void loadURL(String url) {
      this.cef.loadURL(url);
   }

   @Override
   public void executeJavaScript(String code, String url, int line) {
      this.cef.executeJavaScript(code, url, line);
   }

   @Override
   public void runJS(String code, String frameUrl) {
      this.cef.executeJavaScript(code, frameUrl, 0);
   }

   @Override
   public boolean isPageLoading() {
      return this.cef.isLoading();
   }

   private int requestedWidth,requestedHeight;
   @Override
   public void resize(int width, int height) {
      double q = be == null ? 1.0 : dev.svvagga.webhub.config.ClientConfig.browserScale;
      double factor=Math.min(q, Math.min(3840.0/width, 2160.0/height));
      if(width==requestedWidth && height==requestedHeight && osr.getDeviceScaleFactor()==factor)return;
      requestedWidth=width; requestedHeight=height;
      osr.setDeviceScaleFactor(factor);
      this.osr.resize(width, height);
   }

   @Override
   public void setFocus(boolean focus) {
      if (this.focused != focus) {
         this.focused = focus;
         this.osr.setFocus(focus);
      }
   }

   @Override
   public String getURL() {
      return this.cef.getURL();
   }

   @Override
   public void sendMouseMove(int x, int y) {
      this.osr.sendMouseMove(x, y);
   }

   @Override
   public void sendMousePress(int x, int y, int button) {
      this.osr.sendMousePress(x, y, button);
   }

   @Override
   public void sendMouseRelease(int x, int y, int button) {
      this.osr.sendMouseRelease(x, y, button);
   }

   @Override
   public void sendMouseScroll(int x, int y, double amount) {
      if(be==null)interactiveUntil=System.nanoTime()+160000000L;
      this.osr.sendMouseWheel(x, y, amount, 0);
      if(be==null)pollInput();
   }
   private long lastPoll;
   public void pollInput(){
      long now=System.nanoTime();
      if(interactiveUntil!=0 && now<interactiveUntil && now-lastPoll>=3000000L && !shouldSkipPaint()){
         lastPoll=now;
         dev.svvagga.webhub.cef.WDCef.pumpMessageLoop();
      }
   }

   @Override
   public void sendKeyPress(int key, int scancode, int modifiers) {
      this.osr.sendKeyPress(key, scancode, modifiers);
   }

   @Override
   public void sendKeyRelease(int key, int scancode, int modifiers) {
      this.osr.sendKeyRelease(key, scancode, modifiers);
   }

   @Override
   public void sendKeyTyped(char chr, int modifiers) {
      if (MCEFPlatform.getPlatform().isWindows() && isPrintable(chr)) {
         String lit = WebHub.GSON.toJson(String.valueOf(chr));
         this.osr.executeJavaScript("try{document.execCommand('insertText',false," + lit + ")}catch(e){}", "", 0);
      } else {
         this.osr.sendKeyTyped(chr, modifiers);
      }
   }

   private static boolean isPrintable(char c) {
      return c >= ' ' && c != 127 && !Character.isISOControl(c);
   }

   @Override
   public int getCursorOrdinal() {
      return CursorMapper.ordinalOf(this.osr.getCursorOrdinalId());
   }
}
