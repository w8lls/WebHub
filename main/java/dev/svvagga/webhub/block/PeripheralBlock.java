package dev.svvagga.webhub.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import dev.svvagga.webhub.core.BlockEntityFactory;
import dev.svvagga.webhub.core.DefaultPeripheral;
import dev.svvagga.webhub.entity.AbstractInterfaceBlockEntity;
import dev.svvagga.webhub.entity.AbstractPeripheralBlockEntity;
import dev.svvagga.webhub.entity.ServerBlockEntity;
import dev.svvagga.webhub.item.ItemLinker;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageCloseGui;
import dev.svvagga.webhub.utilities.Log;
import org.jetbrains.annotations.Nullable;

public class PeripheralBlock extends WDContainerBlock {
   DefaultPeripheral type;
   public static final MapCodec<PeripheralBlock> CODEC = simpleCodec(PeripheralBlock::new);

   public PeripheralBlock(DefaultPeripheral type) {
      super(Properties.ofFullCopy(Blocks.STONE).strength(1.5F, 10.0F).pushReaction(PushReaction.IGNORE));
      this.type = type;
   }

   public PeripheralBlock(DefaultPeripheral type, Properties properties) {
      super(properties);
      this.type = type;
   }

   public PeripheralBlock(Properties properties) {
      super(properties);
      this.type = DefaultPeripheral.LEGACY_SERVER;
   }

   protected MapCodec<? extends BaseEntityBlock> codec() {
      return CODEC;
   }

   @Nullable
   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      BlockEntityFactory<? extends BlockEntity> cls = this.type.getTEClass();
      if (cls == null) {
         return null;
      } else {
         try {
            return cls.create(pos, state);
         } catch (Throwable var5) {
            Log.errorEx("Couldn't instantiate peripheral TileEntity:", var5, new Object[0]);
            return null;
         }
      }
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
      if (player.isShiftKeyDown()) {
         return InteractionResult.FAIL;
      } else {
         BlockEntity te = world.getBlockEntity(pos);
         if (te instanceof AbstractPeripheralBlockEntity) {
            return ((AbstractPeripheralBlockEntity)te).onRightClick(player, InteractionHand.MAIN_HAND);
         } else if (te instanceof ServerBlockEntity) {
            ((ServerBlockEntity)te).onPlayerRightClick(player);
            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.FAIL;
         }
      }
   }

   protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      return (InteractionResult)(player.getItemInHand(hand).getItem() instanceof ItemLinker
         ? InteractionResult.FAIL
         : super.useItemOn(stack, state, world, pos, player, hand, hit));
   }

   public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return Shapes.block();
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
      if (!world.isClientSide()) {
         if (placer instanceof Player) {
            BlockEntity te = world.getBlockEntity(pos);
            if (te instanceof ServerBlockEntity) {
               ((ServerBlockEntity)te).setOwner((Player)placer);
            } else if (te instanceof AbstractInterfaceBlockEntity) {
               ((AbstractInterfaceBlockEntity)te).setOwner((Player)placer);
            }
         }
      }
   }

   protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block neighborType, Orientation orientation, boolean isMoving) {
      BlockEntity te = world.getBlockEntity(pos);
      if (te instanceof AbstractPeripheralBlockEntity) {
         ((AbstractPeripheralBlockEntity)te).onNeighborChange(neighborType, pos);
      }
   }

   public void playerDestroy(Level world, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
      if (!world.isClientSide()) {
         WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(world, pos)), new S2CMessageCloseGui(pos));
      }

      super.playerDestroy(world, player, pos, state, blockEntity, tool);
   }

   public void wasExploded(ServerLevel level, BlockPos pos, Explosion explosion) {
      this.playerDestroy(level, null, pos, level.getBlockState(pos), null, null);
   }

   public static PacketTarget.TargetPoint point(Player exclude, Level world, BlockPos bp) {
      return new PacketTarget.TargetPoint((ServerPlayer)exclude, bp.getX(), bp.getY(), bp.getZ(), 64.0, world.dimension());
   }

   public static PacketTarget.TargetPoint point(Level world, BlockPos bp) {
      return new PacketTarget.TargetPoint(bp.getX(), bp.getY(), bp.getZ(), 64.0, world.dimension());
   }
}
