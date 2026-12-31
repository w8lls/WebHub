package dev.svvagga.webhub.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.data.ServerData;
import dev.svvagga.webhub.registry.TileRegistry;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import dev.svvagga.webhub.utilities.serialization.Util;

public class ServerBlockEntity extends BlockEntity {
   private NameUUIDPair owner;

   public ServerBlockEntity(BlockPos arg2, BlockState arg3) {
      super((BlockEntityType)null, arg2, arg3);
   }

   protected void loadAdditional(ValueInput in) {
      super.loadAdditional(in);
      this.owner = Util.readOwnerFromNBT(in);
   }

   protected void saveAdditional(ValueOutput out) {
      super.saveAdditional(out);
      Util.writeOwnerToNBT(out, this.owner);
   }

   public void setOwner(Player ep) {
      this.owner = new NameUUIDPair(ep.getGameProfile());
      this.setChanged();
   }

   public void onPlayerRightClick(Player ply) {
      if (!this.level.isClientSide()) {
         if (WebHub.INSTANCE.miniservPort == 0) {
            Util.toast(ply, "noMiniserv", new Object[0]);
         } else if (this.owner != null && ply instanceof ServerPlayer) {
            new ServerData(this.getBlockPos(), this.owner).sendTo((ServerPlayer)ply);
         }
      }
   }
}
