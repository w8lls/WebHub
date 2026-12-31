package dev.svvagga.webhub.utilities;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.LevelAccessor;
import dev.svvagga.webhub.registry.BlockRegistry;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;

public abstract class Multiblock {
   public static final Multiblock.BlockOverride NULL_OVERRIDE = new Multiblock.BlockOverride(null, Multiblock.OverrideAction.NONE);

   public static void findOrigin(LevelAccessor world, Vector3i pos, BlockSide side, Multiblock.BlockOverride override) {
      if (override == null) {
         override = NULL_OVERRIDE;
      }

      MutableBlockPos bp = new MutableBlockPos();

      do {
         pos.add(side.left);
         pos.toBlock(bp);
      } while (override.apply(pos, world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()));

      pos.add(side.right);

      do {
         pos.add(side.down);
         pos.toBlock(bp);
      } while (override.apply(pos, world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()));

      pos.add(side.up);
   }

   public static Vector2i measure(LevelAccessor world, Vector3i origin, BlockSide side) {
      Vector2i ret = new Vector2i();
      Vector3i pos = origin.clone();
      MutableBlockPos bp = new MutableBlockPos();
      pos.toBlock(bp);

      do {
         pos.add(side.up);
         pos.toBlock(bp);
         ret.y++;
      } while (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get());

      pos.add(side.down);

      do {
         pos.add(side.right);
         pos.toBlock(bp);
         ret.x++;
      } while (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get());

      return ret;
   }

   public static Vector3i check(LevelAccessor world, Vector3i origin, Vector2i size, BlockSide side) {
      Vector3i pos = origin.clone();
      MutableBlockPos bp = new MutableBlockPos();

      for (int y = 0; y < size.y; y++) {
         for (int x = 0; x < size.x; x++) {
            pos.toBlock(bp);
            if (world.getBlockState(bp).getBlock() != BlockRegistry.SCREEN_BLOCk.get()) {
               return pos;
            }

            pos.add(side.forward);
            pos.toBlock(bp);
            if (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
               return pos;
            }

            pos.addMul(side.backward, 2);
            pos.toBlock(bp);
            if (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
               return pos;
            }

            pos.add(side.forward);
            pos.add(side.right);
         }

         pos.addMul(side.left, size.x);
         pos.add(side.up);
      }

      pos.set(origin);
      pos.add(side.left);

      for (int y = 0; y < size.y; y++) {
         pos.toBlock(bp);
         if (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
            return pos;
         }

         pos.add(side.up);
      }

      pos.set(origin);
      pos.addMul(side.right, size.x);

      for (int y = 0; y < size.y; y++) {
         pos.toBlock(bp);
         if (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
            return pos;
         }

         pos.add(side.up);
      }

      pos.set(origin);
      pos.add(side.down);

      for (int x = 0; x < size.x; x++) {
         pos.toBlock(bp);
         if (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
            return pos;
         }

         pos.add(side.right);
      }

      pos.set(origin);
      pos.addMul(side.up, size.y);

      for (int x = 0; x < size.x; x++) {
         pos.toBlock(bp);
         if (world.getBlockState(bp).getBlock() == BlockRegistry.SCREEN_BLOCk.get()) {
            return pos;
         }

         pos.add(side.right);
      }

      return null;
   }

   public static class BlockOverride {
      final Vector3i pos;
      final Multiblock.OverrideAction action;

      public BlockOverride(Vector3i p, Multiblock.OverrideAction act) {
         this.pos = p;
         this.action = act;
      }

      public boolean apply(Vector3i bp, boolean originalResult) {
         return this.action == Multiblock.OverrideAction.NONE || !bp.equals(this.pos) ? originalResult : this.action == Multiblock.OverrideAction.SIMULATE;
      }
   }

   public static enum OverrideAction {
      NONE,
      SIMULATE,
      IGNORE;
   }
}
