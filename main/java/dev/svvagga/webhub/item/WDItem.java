package dev.svvagga.webhub.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.WebHub;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface WDItem {
   static void addInformation(@Nullable List<String> tt) {
      if (tt != null && WebHub.PROXY.isShiftDown()) {
         tt.add(ChatFormatting.GRAY + Component.translatable("item.webhub.wiki").getString());
      }
   }

   String getWikiName(@NotNull ItemStack var1);
}
