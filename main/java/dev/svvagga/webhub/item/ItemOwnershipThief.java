package dev.svvagga.webhub.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.utilities.ItemNBT;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ItemOwnershipThief extends Item implements WDItem {
   public ItemOwnershipThief(Properties properties) {
      super(properties.stacksTo(1));
   }

   @NotNull
   public InteractionResult useOn(UseOnContext context) {
      if (!(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ScreenBlock))
         return InteractionResult.PASS;
      if (!context.getLevel().isClientSide() && context.getPlayer() != null) {
         Vector3i origin=new Vector3i(context.getClickedPos());
         BlockSide side=BlockSide.values()[context.getClickedFace().ordinal()];
         Multiblock.findOrigin(context.getLevel(),origin,side,null);
         ScreenData screen=context.getLevel().getBlockEntity(origin.toBlock()) instanceof ScreenBlockEntity te ? te.getScreen(side) : null;
         context.getPlayer().sendOverlayMessage(net.minecraft.network.chat.Component.translatable("webhub.ui.record")
               .append(screen==null||screen.owner==null?"—":screen.owner.name));
      }
      return InteractionResult.SUCCESS;
   }

   @Nullable
   @Override
   public String getWikiName(@NotNull ItemStack is) {
      return "Ownership_Thief";
   }
}
