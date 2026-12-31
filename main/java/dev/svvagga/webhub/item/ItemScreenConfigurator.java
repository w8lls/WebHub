package dev.svvagga.webhub.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.data.ScreenConfigData;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.Util;
import org.jetbrains.annotations.NotNull;

public class ItemScreenConfigurator extends Item implements WDItem {
   public ItemScreenConfigurator(Properties properties) {
      super(properties.stacksTo(1));
   }

   public InteractionResult useOn(UseOnContext context) {
      if (context.getPlayer().isShiftKeyDown() || !(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ScreenBlock)) {
         return InteractionResult.PASS;
      } else if (context.getLevel().isClientSide()) {
         return InteractionResult.SUCCESS;
      } else {
         Vector3i origin = new Vector3i(context.getClickedPos());
         BlockSide side = BlockSide.values()[context.getClickedFace().ordinal()];
         Multiblock.findOrigin(context.getLevel(), origin, side, null);
         BlockEntity te = context.getLevel().getBlockEntity(origin.toBlock());
         if (te != null && te instanceof ScreenBlockEntity) {
            ScreenData scr = ((ScreenBlockEntity)te).getScreen(side);
            if (scr == null) {
               Util.toast(context.getPlayer(), "turnOn", new Object[0]);
            } else {
               if (!dev.svvagga.webhub.entity.ScreenData.canControl(context.getPlayer())) {
                  Util.toast(context.getPlayer(), "restrictions");
                  return InteractionResult.CONSUME;
               }
               new ScreenConfigData(origin, side, scr).sendTo((ServerPlayer)context.getPlayer());
            }

            return InteractionResult.SUCCESS;
         } else {
            Util.toast(context.getPlayer(), "turnOn", new Object[0]);
            return InteractionResult.SUCCESS;
         }
      }
   }

   @Override
   public String getWikiName(@NotNull ItemStack is) {
      return is.getItem().getName(is).getString();
   }
}
