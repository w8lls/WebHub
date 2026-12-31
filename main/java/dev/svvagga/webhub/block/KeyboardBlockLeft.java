package dev.svvagga.webhub.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import dev.svvagga.webhub.core.DefaultPeripheral;
import dev.svvagga.webhub.entity.KeyboardBlockEntity;
import dev.svvagga.webhub.item.ItemLinker;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageCloseGui;

public class KeyboardBlockLeft extends PeripheralBlock {
   public static final EnumProperty<DefaultPeripheral> TYPE = EnumProperty.create("type", DefaultPeripheral.class);
   public static final EnumProperty<Direction> FACING = EnumProperty.create(
      "facing", Direction.class, new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}
   );
   public static final VoxelShape[] KEYBOARD_AABBS = new VoxelShape[]{
      Shapes.box(0.0, 0.0, 0.1875, 1.0, 0.0625, 1.0),
      Shapes.box(0.0, 0.0, 0.0, 1.0, 0.0625, 0.8125),
      Shapes.box(0.1875, 0.0, 0.0, 1.0, 0.0625, 1.0),
      Shapes.box(0.0, 0.0, 0.0, 0.8125, 0.0625, 1.0)
   };
   private static final Property<?>[] properties = new Property[]{TYPE, FACING};

   public KeyboardBlockLeft() {
      super(DefaultPeripheral.KEYBOARD);
   }

   public KeyboardBlockLeft(Properties properties) {
      super(DefaultPeripheral.KEYBOARD, properties);
   }

   public static KeyboardBlockEntity getTileEntity(BlockState state, Level world, BlockPos pos) {
      if (state.getBlock() instanceof KeyboardBlockLeft) {
         BlockEntity te = world.getBlockEntity(pos);
         if (te instanceof KeyboardBlockEntity) {
            return (KeyboardBlockEntity)te;
         }
      }

      BlockPos relative = pos.relative(mapDirection(((Direction)state.getValue(FACING)).getOpposite()));
      BlockState ns = world.getBlockState(relative);
      if (ns.getBlock() instanceof PeripheralBlock) {
         BlockEntity te = world.getBlockEntity(relative);
         if (te instanceof KeyboardBlockEntity) {
            return (KeyboardBlockEntity)te;
         }
      }

      return null;
   }

   public static Direction mapDirection(Direction facing) {
      return switch (facing) {
         case NORTH -> Direction.EAST;
         case EAST -> Direction.SOUTH;
         case SOUTH -> Direction.WEST;
         case WEST -> Direction.NORTH;
         default -> facing;
      };
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(properties);
   }

   protected void entityInside(BlockState state, Level world, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean below) {
      double rpos = (entity.getY() - pos.getY()) * 16.0;
      if (!world.isClientSide() && rpos >= 1.0 && rpos <= 2.0 && Math.random() < 0.25) {
         KeyboardBlockEntity tek = getTileEntity(state, world, pos);
         if (tek != null) {
            tek.simulateCat(entity);
         }
      }
   }

   @Override
   protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
      KeyboardBlockEntity tek = getTileEntity(state, level, pos);
      return (InteractionResult)(tek != null ? tek.onRightClick(player, InteractionHand.MAIN_HAND) : InteractionResult.PASS);
   }

   @Override
   protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (player.getItemInHand(hand).getItem() instanceof ItemLinker) {
         return InteractionResult.PASS;
      } else {
         KeyboardBlockEntity tek = getTileEntity(state, level, pos);
         return (InteractionResult)(tek != null ? tek.onRightClick(player, hand) : InteractionResult.PASS);
      }
   }

   @Override
   public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return KEYBOARD_AABBS[((Direction)state.getValue(FACING)).ordinal() - 2];
   }

   protected VoxelShape getOcclusionShape(BlockState arg) {
      return Shapes.empty();
   }

   private static void removeRightPiece(BlockState state, Level world, BlockPos pos) {
      BlockPos relative = pos.relative(mapDirection((Direction)state.getValue(FACING)));
      BlockState ns = world.getBlockState(relative);
      if (ns.getBlock() instanceof KeyboardBlockRight) {
         world.setBlock(relative, Blocks.AIR.defaultBlockState(), 3);
      }
   }

   public static void remove(BlockState state, Level world, BlockPos pos, boolean setState, boolean drop) {
      removeRightPiece(state, world, pos);
      if (setState) {
         world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
      }

      WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(world, pos)), new S2CMessageCloseGui(pos));
   }

   protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
      if (!level.isClientSide()) {
         remove(state, level, pos, false, false);
      }

      super.affectNeighborsAfterRemoval(state, level, pos, moved);
   }
}
