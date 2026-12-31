package dev.svvagga.webhub.entity;

import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.svvagga.webhub.data.RedstoneCtrlData;
import dev.svvagga.webhub.registry.TileRegistry;
import dev.svvagga.webhub.utilities.serialization.Util;

public class RedstoneControlBlockEntity extends AbstractPeripheralBlockEntity {
   private String risingEdgeURL = "";
   private String fallingEdgeURL = "";
   private boolean state = false;
   private String configuredBy = "";

   public RedstoneControlBlockEntity(BlockPos arg2, BlockState arg3) {
      super((BlockEntityType<?>)null, arg2, arg3);
   }

   @Override
   protected void loadAdditional(ValueInput in) {
      super.loadAdditional(in);
      this.risingEdgeURL = in.getStringOr("RisingEdgeURL", "");
      this.fallingEdgeURL = in.getStringOr("FallingEdgeURL", "");
      configuredBy = in.getStringOr("ConfiguredBy", "");
      this.state = in.getBooleanOr("Powered", false);
   }

   @Override
   protected void saveAdditional(ValueOutput out) {
      super.saveAdditional(out);
      out.putString("RisingEdgeURL", this.risingEdgeURL);
      out.putString("FallingEdgeURL", this.fallingEdgeURL);
      out.putString("ConfiguredBy", configuredBy);
      out.putBoolean("Powered", this.state);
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
               new RedstoneCtrlData(this.level.dimension().identifier(), this.getBlockPos(), this.risingEdgeURL, this.fallingEdgeURL)
                  .sendTo((ServerPlayer)player);
               return InteractionResult.SUCCESS;
            }
         }
      }
   }

   @Override
   public void onNeighborChange(Block neighborType, BlockPos neighborPos) {
      boolean hasPower = this.level.hasNeighborSignal(this.getBlockPos()) || this.level.hasNeighborSignal(this.getBlockPos().above());
      if (hasPower != this.state) {
         this.state = hasPower;
         if (this.state) {
            this.changeURL(this.risingEdgeURL);
         } else {
            this.changeURL(this.fallingEdgeURL);
         }
      }
   }

   public void setURLs(String r, String f, Player player) {
      configuredBy = player.getGameProfile().id().toString();
      this.risingEdgeURL = r.trim();
      this.fallingEdgeURL = f.trim();
      this.setChanged();
   }

   private void changeURL(String url) {
      if (!this.level.isClientSide() && !url.isEmpty()) {
         if (this.isScreenChunkLoaded()) {
            ScreenBlockEntity tes = this.getConnectedScreen();
            if (tes != null) {
               try {
                  var target = tes.getScreen(screenSide);
                  if (target == null || target.owner == null || !target.owner.uuid.toString().equals(configuredBy)) return;
                  tes.setScreenURL(this.screenSide, url);
               } catch (IOException var4) {
                  throw new RuntimeException(var4);
               }
            }
         }
      }
   }
}
