package dev.svvagga.webhub.core;

import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.item.ItemUpgrade;

public enum DefaultUpgrade {
   LASERMOUSE("lasermouse", "LaserMouse");

   public final String name;
   public final String wikiName;

   private DefaultUpgrade(String n, String wn) {
      this.name = n;
      this.wikiName = wn;
   }

   @Override
   public String toString() {
      return this.name;
   }

   protected static boolean matches(ItemStack stack, DefaultUpgrade upgrade) {
      return stack.getItem() instanceof ItemUpgrade upgrade1 ? upgrade1.type == upgrade : false;
   }

   public boolean matchesLaserMouse(ItemStack is) {
      return matches(is, LASERMOUSE);
   }
}
