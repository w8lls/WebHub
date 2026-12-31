// CinemaMod Group (C) 2023. MCEF, LGPL-2.1-or-later. See licenses/MCEF.txt.
// Modified for WebHub by svvagga, 2026-12-27. Fabric 26.1.2 browser integration.
package com.cinemamod.mcef;

import java.awt.Point;
import java.awt.Rectangle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefBrowserOsr;
import org.cef.callback.CefDragData;
import org.cef.event.CefKeyEvent;
import org.cef.handler.CefScreenInfo;
import org.cef.event.CefMouseEvent;
import org.cef.event.CefMouseWheelEvent;
import org.lwjgl.system.MemoryUtil;

public class MCEFBrowser extends CefBrowserOsr {
   private volatile MCEFBrowser.FrameSink sink;
   private volatile ByteBuffer frameBuffer;
   private volatile int frameWidth = -1;
   private volatile int frameHeight = -1;
   private final AtomicBoolean frameInFlight = new AtomicBoolean(false);
   private int cefCursorType;
   private final MCEFDragContext dragContext = new MCEFDragContext();
   private boolean browserControls = true;
   private int btnMask = 0;
   private double deviceScaleFactor = 1.0;
   private boolean missed;
   private boolean shadowValid;
   private int lastPaintWidth = -1;
   private int lastPaintHeight = -1;


   public MCEFBrowser(MCEFClient client, String url, boolean transparent, boolean autoDSF) {
      this(client,url,transparent,autoDSF,null);
   }

   public MCEFBrowser(MCEFClient client, String url, boolean transparent, boolean autoDSF, org.cef.browser.CefRequestContext context) {
      super(client==null?null:client.getHandle(), url, transparent, context, new org.cef.CefBrowserSettings());
      this.deviceScaleFactor = 1.0;
   }

   public void setFrameSink(MCEFBrowser.FrameSink sink) {
      this.sink = sink;
   }

   public int getCursorOrdinalId() {
      return this.cefCursorType;
   }

   public double getDeviceScaleFactor() {
      return this.deviceScaleFactor > 0.0 ? this.deviceScaleFactor : 1.0;
   }

   public void setDeviceScaleFactor(double deviceScaleFactor) {
      this.deviceScaleFactor = deviceScaleFactor;
   }

   public int scaleX(int x) {
      return x;
   }

   public int scaleY(int y) {
      return y;
   }

   public boolean usingBrowserControls() {
      return this.browserControls;
   }

   public MCEFBrowser useBrowserControls(boolean browserControls) {
      this.browserControls = browserControls;
      return this;
   }

   public MCEFDragContext getDragContext() {
      return this.dragContext;
   }

   /**
    * beta-23: reports our device scale factor to Chromium. The browser rect
    * stays in logical (CSS) pixels while the painted buffer comes back at
    * physical pixels (logical * factor) - in-world screens get a genuinely
    * sharper picture instead of a downscaled one.
    */
   public boolean getScreenInfo(CefBrowser browser, CefScreenInfo screenInfo) {
      boolean handled = super.getScreenInfo(browser, screenInfo);
      if (screenInfo != null) {
         screenInfo.device_scale_factor = this.getDeviceScaleFactor();
         return true;
      }

      return handled;
   }

   public void resize(int width, int height) {
      width = this.scaleX(width);
      height = this.scaleY(height);
      this.browser_rect_.setBounds(0, 0, width, height);
      this.wasResized(width, height);
   }

   public void sendKeyPress(int keyCode, long scanCode, int modifiers) {
      if (this.browserControls) {
         if (modifiers == 2) {
            if (keyCode == 82) {
               this.reload();
               return;
            }

            if (keyCode == 61) {
               if (this.getZoomLevel() < 9.0) {
                  this.setZoomLevel(this.getZoomLevel() + 1.0);
               }

               return;
            }

            if (keyCode == 45) {
               if (this.getZoomLevel() > -9.0) {
                  this.setZoomLevel(this.getZoomLevel() - 1.0);
               }

               return;
            }

            if (keyCode == 48) {
               this.setZoomLevel(0.0);
               return;
            }
         } else if (modifiers == 4) {
            if (keyCode == 263 && this.canGoBack()) {
               this.goBack();
               return;
            }

            if (keyCode == 262 && this.canGoForward()) {
               this.goForward();
               return;
            }
         }
      }

      CefKeyEvent e = new CefKeyEvent(1, keyCode, (char)keyCode, modifiers);
      e.scancode = scanCode;
      this.sendKeyEvent(e);
   }

   public void sendKeyRelease(int keyCode, long scanCode, int modifiers) {
      if (this.browserControls) {
         if (modifiers == 2) {
            if (keyCode == 82) {
               return;
            }

            if (keyCode == 61) {
               return;
            }

            if (keyCode == 45) {
               return;
            }

            if (keyCode == 48) {
               return;
            }
         } else if (modifiers == 4) {
            if (keyCode == 263 && this.canGoBack()) {
               return;
            }

            if (keyCode == 262 && this.canGoForward()) {
               return;
            }
         }
      }

      CefKeyEvent e = new CefKeyEvent(0, keyCode, (char)keyCode, modifiers);
      e.scancode = scanCode;
      this.sendKeyEvent(e);
   }

   public void sendKeyTyped(char c, int modifiers) {
      if (this.browserControls) {
         if (modifiers == 2) {
            if (c == 'R') {
               return;
            }

            if (c == '=') {
               return;
            }

            if (c == '-') {
               return;
            }

            if (c == '0') {
               return;
            }
         } else if (modifiers == 4) {
            if (c == 263 && this.canGoBack()) {
               return;
            }

            if (c == 262 && this.canGoForward()) {
               return;
            }
         }
      }

      CefKeyEvent e = new CefKeyEvent(2, c, c, modifiers);
      this.sendKeyEvent(e);
   }

   public void sendMouseMove(int mouseX, int mouseY) {
      mouseX = this.scaleX(mouseX);
      mouseY = this.scaleY(mouseY);
      CefMouseEvent e = new CefMouseEvent(503, mouseX, mouseY, 0, 0, this.dragContext.getVirtualModifiers(this.btnMask));
      this.sendMouseEvent(e);
      if (this.dragContext.isDragging()) {
         this.dragTargetDragOver(new Point(mouseX, mouseY), 0, this.dragContext.getMask());
      }
   }

   public void sendMousePress(int mouseX, int mouseY, int button) {
      mouseX = this.scaleX(mouseX);
      mouseY = this.scaleY(mouseY);
      if (button == 1) {
         button = 2;
      } else if (button == 2) {
         button = 1;
      }

      if (button == 0) {
         this.btnMask |= 16;
      } else if (button == 1) {
         this.btnMask |= 32;
      } else if (button == 2) {
         this.btnMask |= 64;
      }

      CefMouseEvent e = new CefMouseEvent(1, mouseX, mouseY, 1, button, this.btnMask);
      this.sendMouseEvent(e);
   }

   public void sendMouseRelease(int mouseX, int mouseY, int button) {
      mouseX = this.scaleX(mouseX);
      mouseY = this.scaleY(mouseY);
      if (button == 1) {
         button = 2;
      } else if (button == 2) {
         button = 1;
      }

      if (button == 0 && (this.btnMask & 16) != 0) {
         this.btnMask ^= 16;
      } else if (button == 1 && (this.btnMask & 32) != 0) {
         this.btnMask ^= 32;
      } else if (button == 2 && (this.btnMask & 64) != 0) {
         this.btnMask ^= 64;
      }

      CefMouseEvent e = new CefMouseEvent(0, mouseX, mouseY, 1, button, this.btnMask);
      this.sendMouseEvent(e);
      if (this.dragContext.isDragging() && button == 0) {
         this.finishDragging(mouseX, mouseY);
      }
   }

   public void sendMouseWheel(int mouseX, int mouseY, double amount, int modifiers) {
      mouseX = this.scaleX(mouseX);
      mouseY = this.scaleY(mouseY);
      if (this.browserControls && (modifiers & 2) != 0) {
         if (amount > 0.0) {
            if (this.getZoomLevel() < 9.0) {
               this.setZoomLevel(this.getZoomLevel() + 1.0);
            }
         } else if (this.getZoomLevel() > -9.0) {
            this.setZoomLevel(this.getZoomLevel() - 1.0);
         }
      } else {
         if (amount < 0.0) {
            amount = Math.floor(amount);
         } else {
            amount = Math.ceil(amount);
         }

         amount *= 3.0;
         CefMouseWheelEvent e = new CefMouseWheelEvent(0, mouseX, mouseY, amount, modifiers);
         this.sendMouseWheelEvent(e);
      }
   }

   public boolean startDragging(CefBrowser browser, CefDragData dragData, int mask, int x, int y) {
      x = this.scaleX(x);
      y = this.scaleY(y);
      this.dragContext.startDragging(dragData, mask);
      this.dragTargetDragEnter(this.dragContext.getDragData(), new Point(x, y), this.btnMask, this.dragContext.getMask());
      return false;
   }

   public void updateDragCursor(CefBrowser browser, int operation) {
      super.updateDragCursor(browser, operation);
   }

   public void finishDragging(int x, int y) {
      x = this.scaleX(x);
      y = this.scaleY(y);
      this.dragTargetDrop(new Point(x, y), this.btnMask);
      this.dragTargetDragLeave();
      this.dragContext.stopDragging();
   }

   public void cancelDrag() {
      this.dragTargetDragLeave();
      this.dragContext.stopDragging();
   }

   public void refresh() { invalidate(); }

   public synchronized void onPaint(CefBrowser browser, boolean popup, Rectangle[] dirtyRects, ByteBuffer buffer, int width, int height) {
      if (!popup && this.sink != null) {
         if (!(this.sink instanceof WDClientBrowser wcb && wcb.shouldSkipPaint())) {
            if (!this.frameInFlight.compareAndSet(false,true)){missed=true;return;}
            {


               try {
                  long length = 4L*width*height;
                  if (width<=0 || height<=0 || length>buffer.remaining()) {
                     this.frameInFlight.set(false);
                     return;
                  }

                  int bytes=(int)length;
                  boolean full=missed || width!=lastPaintWidth || height!=lastPaintHeight;
                  missed=false;
                  if(Minecraft.getInstance().isSameThread() && buffer.isDirect() && buffer.position()==0
                        && sink instanceof WDClientBrowser target && (full || target.dueNow())) {
                     int[] rect=full?null:unionDirtyRects(dirtyRects,width,height);
                     frameWidth=lastPaintWidth=width; frameHeight=lastPaintHeight=height;
                     shadowValid=false;
                     if(frameBuffer!=null && frameBuffer.capacity()!=bytes){frameBuffer=null;}
                     if(rect==null)target.onFrame(buffer,width,height,full);
                     else target.onFrame(buffer,width,height,false,rect[0],rect[1],rect[2],rect[3]);
                     frameInFlight.set(false);
                     return;
                  }
                  if (this.frameBuffer == null || this.frameWidth != width || this.frameHeight != height || this.frameBuffer.capacity() < bytes) {
                     // Queued callbacks may retain a slice. Drop the reference, let the JVM release it.

                     this.frameBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.LITTLE_ENDIAN);
                     this.frameWidth = width;
                     this.frameHeight = height;
                  }

                  if (buffer.remaining() < bytes) { frameInFlight.set(false); return; }
                  this.frameBuffer.clear();
                  MemoryUtil.memCopy(MemoryUtil.memAddress(buffer), MemoryUtil.memAddress(frameBuffer), bytes);
                  shadowValid=true;

                  MCEFBrowser.FrameSink sink = this.sink;
                  int w = this.frameWidth;
                  int h = this.frameHeight;
                  boolean sizeChanged = full;
                  this.lastPaintWidth = w;
                  this.lastPaintHeight = h;

                  // beta-19: union of the CEF dirty rects - only that region of
                  // the texture gets re-uploaded (huge GPU bandwidth save on
                  // mostly-static pages). Full frame when unknown/oversized.
                  int[] dirty = unionDirtyRects(dirtyRects, w, h);
                  final int dx = dirty == null ? 0 : dirty[0];
                  final int dy = dirty == null ? 0 : dirty[1];
                  final int dw = dirty == null ? w : dirty[2];
                  final int dh = dirty == null ? h : dirty[3];

                  ByteBuffer fbuf = this.frameBuffer;
                  Minecraft.getInstance().execute(() -> {
                     try {
                        if (sink != null && sink == this.sink && fbuf != null && fbuf == this.frameBuffer) {
                           sink.onFrame(fbuf, w, h, sizeChanged, dx, dy, dw, dh);
                        }
                     } catch (Throwable var10) {
                        Log.warningEx("Browser frame upload failed - frame skipped", var10, new Object[0]);
                     } finally {
                        this.frameInFlight.set(false);
                     }
                  });
               } catch (Throwable var21) {
                  this.frameInFlight.set(false);
                  Log.warningEx("CEF paint handling failed - paint skipped", var21, new Object[0]);
               }
            }
         }
      }
   }

   public int[] lastFrameSize() {
      return this.frameWidth > 0 && this.frameHeight > 0 ? new int[]{this.frameWidth, this.frameHeight} : null;
   }

   public int[] copyLastFrame(byte[] dst) {
      int w = this.frameWidth;
      int h = this.frameHeight;
      ByteBuffer buf = this.frameBuffer;
      if (!shadowValid || w <= 0 || h <= 0 || dst == null || dst.length < w * h * 4 || buf == null) {
         return null;
      } else if (!this.frameInFlight.compareAndSet(false, true)) {
         return null;
      } else {
         Object t;
         try {
            if (buf == this.frameBuffer && this.frameWidth == w && this.frameHeight == h) {
               buf.position(0).limit(w * h * 4);
               buf.get(dst, 0, w * h * 4);
               buf.position(0).limit(w * h * 4);
               return new int[]{w, h};
            }

            t = null;
         } catch (Throwable var10) {
            return null;
         } finally {
            this.frameInFlight.set(false);
         }

         return (int[])t;
      }
   }

   private static int[] unionDirtyRects(java.awt.Rectangle[] rects, int w, int h) {
      if (rects == null || rects.length == 0)
         return null;

      int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
      for (java.awt.Rectangle r : rects) {
         if (r == null || r.isEmpty())
            continue;
         int rx0 = Math.max(0, r.x), ry0 = Math.max(0, r.y);
         int rx1 = Math.min(w, r.x + r.width), ry1 = Math.min(h, r.y + r.height);
         if (rx0 >= rx1 || ry0 >= ry1)
            continue;
         x0 = Math.min(x0, rx0);
         y0 = Math.min(y0, ry0);
         x1 = Math.max(x1, rx1);
         y1 = Math.max(y1, ry1);
      }

      if (x1 < 0 || y1 < 0)
         return null;

      // skip the optimization when the update covers most of the frame:
      // the partial upload machinery costs more than it saves
      long area = (long)(x1 - x0) * (long)(y1 - y0);
      if (area * 10L >= (long)w * (long)h * 8L)
         return null;

      return new int[]{x0, y0, x1 - x0, y1 - y0};
   }

   public MCEFBrowser.FrameSink getSink() {
      return this.sink;
   }

   public boolean onCursorChange(CefBrowser browser, int cursorType) {
      cursorType = this.dragContext.getVirtualCursor(cursorType);
      this.cefCursorType = cursorType;
      return super.onCursorChange(browser, cursorType);
   }

   public void uploadLatestFrame(MCEFBrowser.FrameSink sink) {
      int w = this.frameWidth;
      int h = this.frameHeight;
      ByteBuffer buf = this.frameBuffer;
      if (shadowValid && buf != null && w > 0 && h > 0) {
         if (this.frameInFlight.compareAndSet(false, true)) {
            try {
               if (buf == this.frameBuffer && this.frameWidth == w && this.frameHeight == h) {
                  buf.position(0).limit(w * h * 4);
                  sink.onFrame(buf, w, h, true);
                  return;
               }
            } finally {
               this.frameInFlight.set(false);
            }
         }
      }
   }



   public synchronized void releaseFrameBuffer() {
      if (this.frameBuffer != null) {
         
         this.frameBuffer = null;
      }

      shadowValid=false;
      this.frameWidth = -1;
      this.frameHeight = -1;
      this.lastPaintWidth = -1;
      this.lastPaintHeight = -1;
   }

   public void close() {
      this.sink = null;
      this.releaseFrameBuffer();
      super.close(true);
   }

   protected void finalize() throws Throwable {
      this.releaseFrameBuffer();
      super.finalize();
   }

   public interface FrameSink {
      void onFrame(ByteBuffer var1, int var2, int var3, boolean var4);

      /** Frame with the union of the CEF dirty rects (full frame when unknown). */
      default void onFrame(ByteBuffer buf, int width, int height, boolean sizeChanged, int dx, int dy, int dw, int dh) {
         onFrame(buf, width, height, sizeChanged);
      }
   }
}

