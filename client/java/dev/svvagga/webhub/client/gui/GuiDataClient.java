package dev.svvagga.webhub.client.gui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.svvagga.webhub.data.GuiData;
import dev.svvagga.webhub.data.KeyboardData;
import dev.svvagga.webhub.data.ScreenConfigData;
import dev.svvagga.webhub.data.SetURLData;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.Log;

public class GuiDataClient {
   public static Screen createGui(GuiData data, Screen old, Level world) {
      if (data instanceof SetURLData d) {
         return setURL(d, world);
      } else if (data instanceof ScreenConfigData d) {
         return screenConfig(d, old, world);
      } else if (data instanceof KeyboardData d) {
         return keyboard(d, world);
      }
      return null;
   }

   private static Screen setURL(SetURLData d, Level world) {
      // The create packet may precede the chunk update on first activation.
      return new GuiSetURL2(d.pos.toBlock(), d.side, d.url, d.isRemote ? d.remoteLocation : null);
   }

   private static Screen screenConfig(ScreenConfigData d, Screen old, Level world) {
      if (old != null && old instanceof GuiScreenConfig gsc && gsc.isForBlock(d.pos.toBlock(), d.side)) {
         return null;
      } else if (d.onlyUpdate) {
         return null;
      } else {
         BlockEntity te = world.getBlockEntity(d.pos.toBlock());
         if (te != null && te instanceof ScreenBlockEntity) {
            return new GuiScreenConfig((ScreenBlockEntity)te, d.side);
         } else {
            Log.error("TileEntity at %s is not a screen; can't open gui!", new Object[]{d.pos.toString()});
            return null;
         }
      }
   }

   private static Screen keyboard(KeyboardData d, Level world) {
      BlockEntity te = world.getBlockEntity(d.pos.toBlock());
      if (te != null && te instanceof ScreenBlockEntity) {
         return new GuiKeyboard((ScreenBlockEntity)te, d.side, new BlockPos(d.kbX, d.kbY, d.kbZ));
      } else {
         Log.error("TileEntity at %s is not a screen; can't open keyboard!", new Object[]{d.pos.toString()});
         return null;
      }
   }

}
