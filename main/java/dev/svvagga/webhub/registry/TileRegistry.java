package dev.svvagga.webhub.registry;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import dev.svvagga.webhub.entity.KeyboardBlockEntity;
import dev.svvagga.webhub.entity.RedstoneControlBlockEntity;
import dev.svvagga.webhub.entity.RemoteControlBlockEntity;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ServerBlockEntity;

public class TileRegistry {
   public static final RegistryObject<BlockEntityType<ScreenBlockEntity>> SCREEN_BLOCK_ENTITY = RegistryObject.of(
      BuiltInRegistries.BLOCK_ENTITY_TYPE,
      "screen",
      FabricBlockEntityTypeBuilder.create(ScreenBlockEntity::new, new Block[]{(Block)BlockRegistry.SCREEN_BLOCk.get()}).build()
   );
   public static final RegistryObject<BlockEntityType<?>> KEYBOARD = RegistryObject.of(
      BuiltInRegistries.BLOCK_ENTITY_TYPE,
      "kb_left",
      FabricBlockEntityTypeBuilder.create(KeyboardBlockEntity::new, new Block[]{(Block)BlockRegistry.KEYBOARD_BLOCK.get()}).build()
   );
   public static void init() {
   }
}
