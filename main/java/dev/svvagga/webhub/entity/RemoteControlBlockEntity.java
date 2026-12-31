package dev.svvagga.webhub.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import dev.svvagga.webhub.data.SetURLData;
import dev.svvagga.webhub.registry.TileRegistry;
import dev.svvagga.webhub.utilities.serialization.Util;

public class RemoteControlBlockEntity extends AbstractPeripheralBlockEntity {
   public RemoteControlBlockEntity(BlockPos arg2, BlockState arg3) {
      super((BlockEntityType<?>)null, arg2, arg3);
   }

   @Override
   public InteractionResult onRightClick(Player player, InteractionHand hand) {
      if (this.level.isClientSide()) {
         return InteractionResult.SUCCESS;
      } else if (!this.isScreenChunkLoaded()) {
         Util.toast(player, "chunkUnloaded", new Object[0]);
         return InteractionResult.SUCCESS;
      } else {
         ScreenBlockEntity tes = this.getConnectedScreen();
         if (tes == null) {
            Util.toast(player, "notLinked", new Object[0]);
            return InteractionResult.SUCCESS;
         } else {
            ScreenData scr = tes.getScreen(this.screenSide);
            if ((scr.rightsFor(player) & 1) == 0) {
               Util.toast(player, "restrictions", new Object[0]);
               return InteractionResult.SUCCESS;
            } else {
               new SetURLData(this.screenPos, this.screenSide, scr.url, this.getBlockPos()).sendTo((ServerPlayer)player);
               return InteractionResult.SUCCESS;
            }
         }
      }
   }
}
