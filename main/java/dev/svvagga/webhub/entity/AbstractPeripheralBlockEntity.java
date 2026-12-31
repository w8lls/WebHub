package dev.svvagga.webhub.entity;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.svvagga.webhub.core.IPeripheral;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractPeripheralBlockEntity extends BlockEntity implements IPeripheral {
   protected Vector3i screenPos;
   protected BlockSide screenSide;

   public AbstractPeripheralBlockEntity(BlockEntityType<?> arg, BlockPos arg2, BlockState arg3) {
      super(arg, arg2, arg3);
   }

   protected void loadAdditional(ValueInput in) {
      super.loadAdditional(in);
      if (in.child("WDScreen").isPresent()) {
         ValueInput scr = in.childOrEmpty("WDScreen");
         this.screenPos = new Vector3i(scr.getIntOr("X", 0), scr.getIntOr("Y", 0), scr.getIntOr("Z", 0));
         this.screenSide = BlockSide.values()[scr.getByteOr("Side", (byte)0)];
      } else {
         this.screenPos = null;
         this.screenSide = null;
      }
   }

   protected void saveAdditional(ValueOutput out) {
      super.saveAdditional(out);
      if (this.screenPos != null && this.screenSide != null) {
         ValueOutput scr = out.child("WDScreen");
         scr.putInt("X", this.screenPos.x);
         scr.putInt("Y", this.screenPos.y);
         scr.putInt("Z", this.screenPos.z);
         scr.putByte("Side", (byte)this.screenSide.ordinal());
      }
   }

   public boolean connect(Level world_, BlockPos blockPos, BlockState blockState, Vector3i pos, BlockSide side) {
      BlockEntity te = world_.getBlockEntity(pos.toBlock());
      if (!(te instanceof ScreenBlockEntity)) {
         Log.error("TileEntityPeripheralBase.connect(): Tile entity at %s is not a screen!", new Object[]{pos.toString()});
         return false;
      } else if (((ScreenBlockEntity)te).getScreen(side) == null) {
         Log.error("TileEntityPeripheralBase.connect(): There is no screen at %s on side %s!", new Object[]{pos.toString(), side.toString()});
         return false;
      } else {
         this.screenPos = pos;
         this.screenSide = side;
         this.setChanged();
         return true;
      }
   }

   public boolean isLinked() {
      return this.screenPos != null && this.screenSide != null;
   }

   public boolean isScreenChunkLoaded() {
      if (this.screenPos != null && this.screenSide != null) {
         LevelChunk chunk = Objects.requireNonNull(this.getLevel()).getChunkSource().getChunk(this.screenPos.x >> 4, this.screenPos.z >> 4, true);
         return chunk != null && !chunk.isEmpty();
      } else {
         return true;
      }
   }

   @Nullable
   public ScreenBlockEntity getConnectedScreen() {
      if (this.screenPos != null && this.screenSide != null) {
         BlockEntity te = this.level.getBlockEntity(this.screenPos.toBlock());
         if (te instanceof ScreenBlockEntity && ((ScreenBlockEntity)te).getScreen(this.screenSide) != null) {
            return (ScreenBlockEntity)te;
         } else {
            this.screenPos = null;
            this.screenSide = null;
            this.setChanged();
            return null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   public ScreenBlockEntity getConnectedScreenEx() {
      if (this.screenPos != null && this.screenSide != null) {
         BlockEntity te = this.level.getBlockEntity(this.screenPos.toBlock());
         return te instanceof ScreenBlockEntity && ((ScreenBlockEntity)te).getScreen(this.screenSide) != null ? (ScreenBlockEntity)te : null;
      } else {
         return null;
      }
   }

   @Nullable
   public Vector3i getScreenPos() {
      return this.screenPos;
   }

   @Nullable
   public BlockSide getScreenSide() {
      return this.screenSide;
   }

   public void onNeighborChange(Block neighborType, BlockPos neighborPos) {
   }

   public InteractionResult onRightClick(Player player, InteractionHand hand) {
      return InteractionResult.PASS;
   }
}
