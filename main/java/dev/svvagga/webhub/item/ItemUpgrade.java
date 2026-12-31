package dev.svvagga.webhub.item;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import dev.svvagga.webhub.core.DefaultUpgrade;
import dev.svvagga.webhub.core.IUpgrade;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.data.BlockSide;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ItemUpgrade extends ItemMulti implements IUpgrade, WDItem {
   public final DefaultUpgrade type;

   public ItemUpgrade(DefaultUpgrade type) {
      super(DefaultUpgrade.class, new Properties());
      this.type = type;
   }

   public ItemUpgrade(DefaultUpgrade type, Properties properties) {
      super(DefaultUpgrade.class, properties);
      this.type = type;
   }

   @Override
   public void onInstall(@NotNull ScreenBlockEntity tes, @NotNull BlockSide screenSide, @Nullable Player player, @NotNull ItemStack is) {
   }

   @Override
   public boolean onRemove(@NotNull ScreenBlockEntity tes, @NotNull BlockSide screenSide, @Nullable Player player, @NotNull ItemStack is) {
      if (DefaultUpgrade.LASERMOUSE.matchesLaserMouse(is)) {
         tes.clearLaserUser(screenSide);
      }

      return false;
   }

   @Override
   public boolean isSameUpgrade(@NotNull ItemStack myStack, @NotNull ItemStack otherStack) {
      return myStack.getItem() instanceof ItemUpgrade upgrade0 && otherStack.getItem() instanceof ItemUpgrade upgrade1 ? upgrade0.type == upgrade1.type : false;
   }

   @Override
   public String getJSName(@NotNull ItemStack is) {
      return is.getItem() instanceof ItemUpgrade upgrade ? "webhub:" + upgrade.type.toString() : "webhub:null";
   }

   @Override
   public String getWikiName(@NotNull ItemStack is) {
      return is.getItem().getName(is).getString();
   }
}
