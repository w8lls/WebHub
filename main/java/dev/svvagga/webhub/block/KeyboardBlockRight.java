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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import dev.svvagga.webhub.core.IPeripheral;
import dev.svvagga.webhub.entity.KeyboardBlockEntity;
import dev.svvagga.webhub.item.ItemLinker;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageCloseGui;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;

public class KeyboardBlockRight extends Block implements IPeripheral {
   public static final EnumProperty<Direction> FACING = KeyboardBlockLeft.FACING;

   public KeyboardBlockRight() {
      super(Properties.ofFullCopy(Blocks.STONE).strength(1.5F, 10.0F));
   }

   public KeyboardBlockRight(Properties properties) {
      super(properties);
   }

   private static void removeLeftPiece(BlockState state, Level world, BlockPos pos) {
      BlockPos relative = pos.relative(KeyboardBlockLeft.mapDirection(((Direction)state.getValue(FACING)).getOpposite()));
      BlockState ns = world.getBlockState(relative);
      if (ns.getBlock() instanceof KeyboardBlockLeft) {
         world.setBlock(relative, Blocks.AIR.defaultBlockState(), 3);
      }
   }

   public static void remove(BlockState state, Level world, BlockPos pos, boolean setState, boolean drop) {
      removeLeftPiece(state, world, pos);
      if (setState) {
         world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
      }

      WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> PeripheralBlock.point(world, pos)), new S2CMessageCloseGui(pos));
   }

   protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
      if (!level.isClientSide()) {
         remove(state, level, pos, false, false);
      }

      super.affectNeighborsAfterRemoval(state, level, pos, moved);
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING});
   }

   public boolean isCollisionShapeFullBlock(BlockState state, BlockGetter level, BlockPos pos) {
      return false;
   }

   public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return KeyboardBlockLeft.KEYBOARD_AABBS[((Direction)state.getValue(FACING)).ordinal() - 2];
   }

   public boolean connect(Level world, BlockPos pos, BlockState state, Vector3i scrPos, BlockSide scrSide) {
      KeyboardBlockEntity keyboard = KeyboardBlockLeft.getTileEntity(state, world, pos);
      return keyboard != null && keyboard.connect(world, pos, state, scrPos, scrSide);
   }

   protected void entityInside(BlockState state, Level world, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean below) {
      double rpos = (entity.getY() - pos.getY()) * 16.0;
      if (!world.isClientSide() && rpos >= 1.0 && rpos <= 2.0 && Math.random() < 0.25) {
         KeyboardBlockEntity tek = KeyboardBlockLeft.getTileEntity(state, world, pos);
         if (tek != null) {
            tek.simulateCat(entity);
         }
      }
   }

   protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
      KeyboardBlockEntity tek = KeyboardBlockLeft.getTileEntity(state, level, pos);
      return (InteractionResult)(tek != null ? tek.onRightClick(player, InteractionHand.MAIN_HAND) : InteractionResult.PASS);
   }

   protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (player.getItemInHand(hand).getItem() instanceof ItemLinker) {
         return InteractionResult.PASS;
      } else {
         KeyboardBlockEntity tek = KeyboardBlockLeft.getTileEntity(state, level, pos);
         return (InteractionResult)(tek != null ? tek.onRightClick(player, hand) : InteractionResult.PASS);
      }
   }

   protected VoxelShape getOcclusionShape(BlockState arg) {
      return Shapes.empty();
   }
}
