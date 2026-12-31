package dev.svvagga.webhub.registry;

import java.util.Locale;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import dev.svvagga.webhub.block.item.KeyboardItem;
import dev.svvagga.webhub.core.DefaultUpgrade;
import dev.svvagga.webhub.item.ItemLaserPointer;
import dev.svvagga.webhub.item.ItemLinker;
import dev.svvagga.webhub.item.ItemOwnershipThief;
import dev.svvagga.webhub.item.ItemScreenConfigurator;
import dev.svvagga.webhub.item.ItemUpgrade;

public class ItemRegistry {
   public static final RegistryObject<Item>[] UPGRADE_ITEMS = new RegistryObject[DefaultUpgrade.values().length];
   public static final RegistryObject<Item> CONFIGURATOR;
   public static final RegistryObject<Item> OWNERSHIP_THEIF;
   public static final RegistryObject<Item> LINKER;
   public static final RegistryObject<Item> LASER_POINTER;
   public static final RegistryObject<Item> SCREEN;
   public static final RegistryObject<Item> KEYBOARD;
   public static final RegistryObject<Item> TABLET;

   public static void init() {
   }

   public static RegistryObject<Item> getUpgradeItem(int index) {
      return UPGRADE_ITEMS[index];
   }

   public static int countUpgrades() {
      return UPGRADE_ITEMS.length;
   }

   static {
      DefaultUpgrade[] defaultUpgrades = DefaultUpgrade.values();

      for (int i = 0; i < defaultUpgrades.length; i++) {
         DefaultUpgrade upgrade = defaultUpgrades[i];
         String name = "upgrade_" + upgrade.name().toLowerCase(Locale.ROOT);
         UPGRADE_ITEMS[i] = RegistryObject.ofItem(name, new ItemUpgrade(upgrade, RegistryObject.itemProps(name, new Properties())));
      }

      CONFIGURATOR = RegistryObject.ofItem("screencfg", new ItemScreenConfigurator(RegistryObject.itemProps("screencfg", new Properties())));
      OWNERSHIP_THEIF = RegistryObject.ofItem("ownerthief", new ItemOwnershipThief(RegistryObject.itemProps("ownerthief", new Properties())));
      LINKER = RegistryObject.ofItem("linker", new ItemLinker(RegistryObject.itemProps("linker", new Properties())));
      LASER_POINTER = RegistryObject.ofItem("laserpointer", new ItemLaserPointer(RegistryObject.itemProps("laserpointer", new Properties())));
      SCREEN = RegistryObject.ofItem("screen", new BlockItem((Block)BlockRegistry.SCREEN_BLOCk.get(), RegistryObject.itemProps("screen", new Properties())));
      KEYBOARD = RegistryObject.ofItem(
         "keyboard", new KeyboardItem((Block)BlockRegistry.KEYBOARD_BLOCK.get(), RegistryObject.itemProps("keyboard", new Properties()))
      );
      TABLET = RegistryObject.ofItem("minepad", new dev.svvagga.webhub.item.Tablet(RegistryObject.itemProps("minepad",new Properties()).stacksTo(1)));
   }
}
