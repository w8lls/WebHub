package dev.svvagga.webhub.block.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import dev.svvagga.webhub.block.KeyboardBlockLeft;
import dev.svvagga.webhub.registry.BlockRegistry;

public class KeyboardItem extends BlockItem {
   public KeyboardItem(Block arg, Properties arg2) {
      super(arg, arg2);
   }

   protected boolean placeBlock(BlockPlaceContext arg, BlockState arg2) {
      Direction facing = arg.getHorizontalDirection();
      arg2 = (BlockState)arg2.setValue(KeyboardBlockLeft.FACING, facing);
      Direction d = KeyboardBlockLeft.mapDirection(facing);
      if (this.isValid(arg.getClickedPos(), arg.getLevel(), arg2, d)) {
         Block kbRight = (Block)BlockRegistry.blockKbRight.get();
         BlockState rightState = kbRight.defaultBlockState();
         rightState = (BlockState)rightState.setValue(KeyboardBlockLeft.FACING, facing);
         return !arg.getLevel().setBlock(arg.getClickedPos().relative(d), rightState, 11) ? false : arg.getLevel().setBlock(arg.getClickedPos(), arg2, 11);
      } else if (this.isValid(arg.getClickedPos().relative(d.getOpposite(), 2), arg.getLevel(), arg2, d)) {
         Block kbRight = (Block)BlockRegistry.blockKbRight.get();
         BlockState rightState = kbRight.defaultBlockState();
         rightState = (BlockState)rightState.setValue(KeyboardBlockLeft.FACING, facing);
         return !arg.getLevel().setBlock(arg.getClickedPos(), rightState, 11)
            ? false
            : arg.getLevel().setBlock(arg.getClickedPos().relative(d.getOpposite()), arg2, 11);
      } else {
         return false;
      }
   }

   private boolean isValid(BlockPos pos, Level level, BlockState state, Direction d) {
      return level.getBlockState(pos.relative(d)).isAir();
   }
}
