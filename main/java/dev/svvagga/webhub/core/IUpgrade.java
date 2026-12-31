package dev.svvagga.webhub.core;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.data.BlockSide;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface IUpgrade {
   void onInstall(@NotNull ScreenBlockEntity var1, @NotNull BlockSide var2, @Nullable Player var3, @NotNull ItemStack var4);

   boolean onRemove(@NotNull ScreenBlockEntity var1, @NotNull BlockSide var2, @Nullable Player var3, @NotNull ItemStack var4);

   boolean isSameUpgrade(@NotNull ItemStack var1, @NotNull ItemStack var2);

   String getJSName(@NotNull ItemStack var1);
}
