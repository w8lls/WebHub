package dev.svvagga.webhub.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CreativeModeTab.Row;
import net.minecraft.world.level.ItemLike;

public class WDTabs {
   public static final RegistryObject<CreativeModeTab> EXAMPLE_TAB = RegistryObject.of(
      BuiltInRegistries.CREATIVE_MODE_TAB,
      "main",
      CreativeModeTab.builder(Row.TOP, 0)
         .title(Component.translatable("itemGroup.webhub"))
         .icon(() -> new ItemStack((ItemLike)ItemRegistry.SCREEN.get()))
         .displayItems((params, output) -> {
            output.accept((ItemLike)ItemRegistry.SCREEN.get());
            output.accept((ItemLike)ItemRegistry.KEYBOARD.get());
            output.accept((ItemLike)ItemRegistry.LINKER.get());
            output.accept(ItemRegistry.TABLET.get());
            output.accept((ItemLike)ItemRegistry.OWNERSHIP_THEIF.get());
            output.accept((ItemLike)ItemRegistry.CONFIGURATOR.get());
            output.accept((ItemLike)ItemRegistry.LASER_POINTER.get());

            for (int i = 0; i < ItemRegistry.countUpgrades(); i++) {
               output.accept((ItemLike)ItemRegistry.getUpgradeItem(i).get());
            }
         })
         .build()
   );

   public static void init() {
   }
}
