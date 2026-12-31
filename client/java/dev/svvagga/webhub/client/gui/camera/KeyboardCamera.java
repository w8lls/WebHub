package dev.svvagga.webhub.client.gui.camera;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.client.gui.GuiKeyboard;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.mixins.CameraAccessor;
import dev.svvagga.webhub.utilities.data.BlockSide;

/**
 * beta-22: "camera to screen" fit.
 *
 * When the keyboard GUI opens, the RENDER camera (not the player!) is moved
 * onto a point perpendicular to the screen face, at a distance computed from
 * the monitor scale (block width/height) and the player's field of view, so
 * the screen fills the view exactly - like sitting in front of a real
 * monitor. The glide is animated with exponential smoothing; the player body
 * stays where it is (no teleport packets at all, which is also the cleanest
 * behavior on dedicated servers - nothing to be flagged by anti-cheat).
 *
 * The old beta-21 rotation-only override followed the focused page element
 * and skewed the unprojected cursor ray (rendered view and cursor math
 * disagreed -> "клава не туда фокусится"). With the exact fit the camera is
 * perpendicular and static, and GuiKeyboard.cursorRay() now unprojects from
 * THIS camera pose, so the browser cursor lands exactly under the real one.
 */
public class KeyboardCamera {
   private static ScreenBlockEntity tes;
   private static BlockSide side;
   private static final boolean[] mouseStatus = new boolean[2];

   // animated camera pose (what the renderer sees)
   private static Vec3 camPos = Vec3.ZERO;
   private static float camYaw;
   private static float camPitch;
   // glide state
   private static boolean camActive;
   private static boolean camSettled;
   private static long lastAnimNs;

   /** Called by GuiKeyboard on open/close. Re-focus resets the glide only when the screen actually changed. */
   public static void focus(ScreenBlockEntity screen, BlockSide side) {
      boolean same = screen != null && screen == tes && side == KeyboardCamera.side;
      tes = screen;
      KeyboardCamera.side = side;
      if (!same) {
         camActive = false;
         camSettled = false;
      }
   }

   /** Mouse button state on the screen (kept so drags pause nothing; kept for API compat). */
   public static void setMouse(int idx, boolean pressed) {
      mouseStatus[idx] = pressed;
   }

   /** true while this class owns the render camera (keyboard GUI open, first person). */
   public static boolean isActive() {
      return camActive;
   }

   /** true while the glide animation is still moving toward the screen. */
   public static boolean isAnimating() {
      return camActive && !camSettled;
   }

   public static Vec3 renderPos() {
      return camPos;
   }

   public static float renderYaw() {
      return camYaw;
   }

   public static float renderPitch() {
      return camPitch;
   }

   /**
    * Called by the camera mixin every frame from Camera#update, right before
    * the cull frustum is prepared. When the keyboard fit is active this
    * animates the camera onto the screen and writes pose + rotation into the
    * vanilla camera (so frustum, view matrices and everything derived from
    * them agree), returning true. Returns false to leave vanilla alone.
    */
   public static boolean overrideCamera(Camera camera) {
      try {
         Minecraft mc = Minecraft.getInstance();
         if (!ClientConfig.Input.keyboardCamera)
            return false;
         if (tes == null || side == null)
            return false;
         if (!(mc.screen instanceof GuiKeyboard))
            return false;
         if (mc.player == null || mc.level == null)
            return false;
         if (!mc.options.getCameraType().isFirstPerson())
            return false;

         ScreenData scr = tes.getScreen(side);
         if (scr == null)
            return false;

         Vec3 center = surfaceCenter(tes.getBlockPos(), side, scr.size.x, scr.size.y);
         Vec3 normal = new Vec3(side.forward.x, side.forward.y, side.forward.z);
         double dist = fitDistance(scr.size.x, scr.size.y, side);
         Vec3 targetPos = center.add(normal.scale(dist));
         float[] rot = anglesFrom(targetPos, center);

         // start the glide from wherever the camera currently is (the player's
         // eyes on the first frame after the GUI opened; our own pose later on)
         if (!camActive) {
            camPos = camera.position();
            camYaw = camera.yRot();
            camPitch = camera.xRot();
            camSettled = false;
            lastAnimNs = System.nanoTime();
            camActive = true;
         }

         // exponential smoothing towards the fit pose (~0.35s), wall-clock so
         // it behaves the same at any framerate
         long now = System.nanoTime();
         float dt = Math.min((now - lastAnimNs) / 1.0E9F, 0.1F);
         lastAnimNs = now;
         if (!camSettled) {
            float k = 1.0F - (float) Math.exp(-dt * 9.0);
            camPos = new Vec3(
                camPos.x + (targetPos.x - camPos.x) * k,
                camPos.y + (targetPos.y - camPos.y) * k,
                camPos.z + (targetPos.z - camPos.z) * k);
            camYaw = camYaw + (rot[1] - camYaw) * k;
            camPitch = camPitch + (rot[0] - camPitch) * k;

            double dp = camPos.distanceToSqr(targetPos);
            float dr = Math.abs(wrapDeg(rot[1] - camYaw)) + Math.abs(wrapDeg(rot[0] - camPitch));
            if (dp < 1.0E-4 && dr < 0.4F) {
               // converged: snap exactly so the fit is pixel-perfect
               camPos = targetPos;
               camYaw = rot[1];
               camPitch = rot[0];
               camSettled = true;
            }
         } else {
            // window resize / FOV change can move the target: keep chasing it
            if (camPos.distanceToSqr(targetPos) > 1.0E-4 || Math.abs(wrapDeg(rot[1] - camYaw)) > 0.05F || Math.abs(wrapDeg(rot[0] - camPitch)) > 0.05F)
               camSettled = false;
            camPos = targetPos;
            camYaw = rot[1];
            camPitch = rot[0];
         }

         CameraAccessor acc = (CameraAccessor) (Object) camera;
         acc.wd$setPosition(camPos);
         acc.wd$setRotation(camYaw, camPitch);
         return true;
      } catch (Throwable t) {
         // never let a camera override kill the frame
         return false;
      }
   }

   /**
    * Center of the multiblock screen PAGE (the browser surface), ON the
    * surface plane. The offsets mirror the beta-16 focal math (pxToHit ->
    * origin + right*(cx-1) + up*cy + faceOffset): the browser page is inset
    * 0.125 blocks from the face corner and pxToHit shifts cx by +1 on faces
    * whose right vector points along a positive world axis, so the center
    * lands at right*(sx/2 - 1 [+1 if right is positive]) + up*(sy/2
    * [-1 on ceiling/floor faces]).
    */
   private static Vec3 surfaceCenter(net.minecraft.core.BlockPos origin, BlockSide side, int sx, int sy) {
      boolean posRight = side.right.x > 0 || side.right.z > 0;
      double rShift = sx * 0.5 - 1.0 + (posRight ? 1.0 : 0.0);
      boolean ceilingOrFloor = side == BlockSide.TOP || side == BlockSide.BOTTOM;
      double uShift = sy * 0.5 - (ceilingOrFloor ? 1.0 : 0.0);

      double x = origin.getX() + side.right.x * rShift + side.up.x * uShift
          + Math.abs(side.forward.x) * 0.5 + side.forward.x * 0.5;
      double y = origin.getY() + side.right.y * rShift + side.up.y * uShift
          + Math.abs(side.forward.y) * 0.5 + side.forward.y * 0.5;
      double z = origin.getZ() + side.right.z * rShift + side.up.z * uShift
          + Math.abs(side.forward.z) * 0.5 + side.forward.z * 0.5;
      return new Vec3(x, y, z);
   }

   /**
    * Distance in front of the face so the monitor scale (sx by sy blocks)
    * exactly fills the player's field of view. Contain-fit: the larger
    * requirement wins, the other axis gets the slack. Clamped to stay at
    * least ~1.7 blocks out so the camera never ends up inside the keyboard
    * block that may stand right in front of the screen.
    */
   private static double fitDistance(int sx, int sy, BlockSide side) {
      Minecraft mc = Minecraft.getInstance();
      double fovV = mc.options.fov().get();
      if (fovV <= 1.0) fovV = 70.0; // 0.0 means AUTO (= default 70 degrees)
      double tanV = Math.tan(Math.toRadians(fovV) * 0.5);
      var win = mc.getWindow();
      double aspect = win.getHeight() > 0 ? win.getWidth() / (double) win.getHeight() : 1.7777;
      double tanH = tanV * aspect;

      double d;
      if (side.forward.y == 0) {
         // wall screen: width maps to the frustum's horizontal axis, height to vertical
         d = Math.max((sx * 0.5) / Math.max(1.0E-4, tanH), (sy * 0.5) / Math.max(1.0E-4, tanV));
      } else {
         // ceiling/floor screen: orientation between screen axes and frustum
         // axes depends on yaw, so fit conservatively on both axes
         d = Math.max(
             Math.max((sx * 0.5) / Math.max(1.0E-4, tanH), (sx * 0.5) / Math.max(1.0E-4, tanV)),
             Math.max((sy * 0.5) / Math.max(1.0E-4, tanH), (sy * 0.5) / Math.max(1.0E-4, tanV)));
      }

      d *= 1.06; // small margin so the edges never clip into the HUD
      return Math.max(d, 1.7);
   }

   /** pitch (xRot), yaw (yRot) that look from `from` at `to` - same math as EntityAnchorArgument lookAt. */
   private static float[] anglesFrom(Vec3 from, Vec3 to) {
      double dx = to.x - from.x;
      double dy = to.y - from.y;
      double dz = to.z - from.z;
      double horiz = Math.sqrt(dx * dx + dz * dz);
      float pitch = (float) (-(Math.atan2(dy, horiz) * 180.0 / Math.PI));
      float yaw = (float) ((Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0);
      return new float[]{pitch, yaw};
   }

   private static float wrapDeg(float a) {
      float r = a % 360.0F;
      if (r >= 180.0F) r -= 360.0F;
      if (r < -180.0F) r += 360.0F;
      return r;
   }
}
