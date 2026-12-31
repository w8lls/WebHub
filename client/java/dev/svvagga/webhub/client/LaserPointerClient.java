package dev.svvagga.webhub.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.controls.builtin.ClickControl;
import dev.svvagga.webhub.controls.builtin.MouseControl;
import dev.svvagga.webhub.core.DefaultUpgrade;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.server_bound.C2SMessageScreenCtrl;
import dev.svvagga.webhub.registry.BlockRegistry;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;

public class LaserPointerClient {
   private static ScreenBlockEntity pointedScreen;
   private static BlockSide pointedScreenSide;
   private static Vector2i lastSentPos;
   private static long lastMoveMs;
   private static boolean mouseDown = false;
   private static boolean left;
   private static boolean middle;
   private static boolean right;

   private static boolean hitThisTick;
   public static void tick(Minecraft mc) {
      hitThisTick=false;
      BlockHitResult result = ClientProxy.raycast(64.0);
      BlockPos bpos = result.getBlockPos();
      if (result.getType() == Type.BLOCK && mc.level.getBlockState(bpos).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
         Vector3i pos = new Vector3i(result.getBlockPos());
         BlockSide side = BlockSide.values()[result.getDirection().ordinal()];
         Multiblock.findOrigin(mc.level, pos, side, null);
         ScreenBlockEntity te = (ScreenBlockEntity)mc.level.getBlockEntity(pos.toBlock());
         if (te != null && te.hasUpgrade(side, DefaultUpgrade.LASERMOUSE)) {
            ScreenData scr = te.getScreen(side);
            boolean interactive = scr != null && dev.svvagga.webhub.entity.ScreenData.canControl(mc.player) && scr.browser != null;
            if (interactive) {
               te.clientInteract(result, true, hit -> laserClick(te, side, hit));
            }
         }
      }
      if(!hitThisTick)deselectScreen();
   }

   public static void deselect(Minecraft mc) {
      left=right=middle=false;
      deselectScreen();
   }

   private static void laserClick(ScreenBlockEntity tes, BlockSide side, Vector2i hit) {
      hitThisTick=true;
      tes.handleMouseEvent(side, ClickControl.ControlType.MOVE, hit, -1);
      if (pointedScreen == tes && pointedScreenSide == side) {
         boolean moved = lastSentPos == null || hit.x != lastSentPos.x || hit.y != lastSentPos.y;
         long now = System.currentTimeMillis();
         if (moved && now - lastMoveMs >= 50L) {
            lastMoveMs = now;
            lastSentPos = new Vector2i(hit.x, hit.y);
            WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.mouse(tes, side, new MouseControl(MouseControl.ActionType.MOVE, hit, -1)));
         }
      } else {
         deselectScreen();
         pointedScreen = tes;
         pointedScreenSide = side;
         lastSentPos = new Vector2i(hit.x, hit.y);
         lastMoveMs = System.currentTimeMillis();
         WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.mouse(tes, side, new MouseControl(MouseControl.ActionType.MOVE, hit, -1)));
      }
   }

   private static void deselectScreen() {
      if (pointedScreen != null && pointedScreenSide != null) {
         var old=pointedScreen.getScreen(pointedScreenSide);
         if(old!=null && old.browser!=null)old.browser.sendMouseMove(-1,-1);
         pointedScreen = null;
         pointedScreenSide = null;
         lastSentPos = null;
      }
   }

   public static void press(boolean press, int button) {
      if (button <= 1 && ClientConfig.Input.switchButtons) {
         button = 1 - button;
      }

      if (button == 0) {
         left = press;
      } else if (button == 1) {
         right = press;
      } else if (button == 2) {
         middle = press;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         BlockHitResult result = ClientProxy.raycast(64.0);
         if (result != null && result.getType() == Type.BLOCK) {
            Vector3i pos = new Vector3i(result.getBlockPos());
            BlockSide side = BlockSide.values()[result.getDirection().ordinal()];
            Multiblock.findOrigin(mc.level, pos, side, null);
            if (mc.level.getBlockEntity(pos.toBlock()) instanceof ScreenBlockEntity te) {
               if (te.getScreen(side) != null && dev.svvagga.webhub.entity.ScreenData.canControl(mc.player) && te.hasUpgrade(side, DefaultUpgrade.LASERMOUSE)) {
                  int finalButton = button;
                  te.clientInteract(
                     result,
                     false,
                     hit -> {
                        te.handleMouseEvent(side, ClickControl.ControlType.MOVE, hit, -1);
                        te.handleMouseEvent(side, press ? ClickControl.ControlType.DOWN : ClickControl.ControlType.UP, hit, finalButton);
                        if (press) {
                           WDNetworkRegistry.INSTANCE
                              .sendToServer(C2SMessageScreenCtrl.mouse(te, side, new MouseControl(MouseControl.ActionType.DOWN, hit, finalButton)));
                        } else {
                           WDNetworkRegistry.INSTANCE
                              .sendToServer(C2SMessageScreenCtrl.mouse(te, side, new MouseControl(MouseControl.ActionType.UP, hit, finalButton)));
                        }
                     }
                  );
               }
            }
         }
      }
   }

   public static boolean isOn() {
      return ClientProxy.mouseOn || left || right || middle;
   }
}
