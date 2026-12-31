package dev.svvagga.webhub.core;

import java.util.function.Supplier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.svvagga.webhub.entity.KeyboardBlockEntity;
import dev.svvagga.webhub.entity.RedstoneControlBlockEntity;
import dev.svvagga.webhub.entity.RemoteControlBlockEntity;
import dev.svvagga.webhub.entity.ServerBlockEntity;
import dev.svvagga.webhub.registry.BlockRegistry;
import org.jetbrains.annotations.NotNull;

public enum DefaultPeripheral implements StringRepresentable {
   KEYBOARD("keyboard", "Keyboard", KeyboardBlockEntity::new, () -> (Block)BlockRegistry.KEYBOARD_BLOCK.get()),
   // Keep the keyboard property value order stable when decoding pre-WebHub states.
   LEGACY_REMOTE("remotectrl", "", null, () -> null),
   LEGACY_REDSTONE("redstonectrl", "", null, () -> null),
   LEGACY_SERVER("server", "", null, () -> null);

   private final String name;
   private final String wikiName;
   private final BlockEntityFactory<? extends BlockEntity> teClass;
   private final Supplier<? extends Block> bClass;

   private DefaultPeripheral(String name, String wname, BlockEntityFactory<? extends BlockEntity> factory, Supplier<? extends Block> supplier) {
      this.name = name;
      this.wikiName = wname;
      this.teClass = factory;
      this.bClass = supplier;
   }

   public Supplier<? extends Block> getBlockClass() {
      return this.bClass;
   }

   public static DefaultPeripheral fromMetadata(int meta) {
      return (meta & 3) == 3 ? values()[(meta >> 2 & 3 | 4) - 1] : values()[meta & 3];
   }

   public BlockEntityFactory<? extends BlockEntity> getTEClass() {
      return this.teClass;
   }

   public boolean hasFacing() {
      return this.ordinal() < 3;
   }

   public int toMetadata(int facing) {
      int ret = this.ordinal();
      if (ret < 3) {
         ret |= facing << 2;
      } else {
         ret = (ret + 1 & 3) << 2 | 3;
      }

      return ret;
   }

   @NotNull
   public String getSerializedName() {
      return "default_peripheral_" + this.name;
   }
}
