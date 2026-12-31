package dev.svvagga.webhub.registry;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.PushReaction;
import dev.svvagga.webhub.block.KeyboardBlockLeft;
import dev.svvagga.webhub.block.KeyboardBlockRight;
import dev.svvagga.webhub.block.PeripheralBlock;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.core.DefaultPeripheral;

public class BlockRegistry {
   public static final RegistryObject<ScreenBlock> SCREEN_BLOCk = RegistryObject.ofBlock(
      "screen", new ScreenBlock(RegistryObject.blockProps("screen", Properties.ofFullCopy(Blocks.STONE)))
   );
   public static final RegistryObject<KeyboardBlockLeft> KEYBOARD_BLOCK = RegistryObject.ofBlock(
      "kb_left",
      new KeyboardBlockLeft(RegistryObject.blockProps("kb_left", Properties.ofFullCopy(Blocks.STONE).strength(1.5F, 10.0F).pushReaction(PushReaction.IGNORE)))
   );
   public static final RegistryObject<KeyboardBlockRight> blockKbRight = RegistryObject.ofBlock(
      "kb_right", new KeyboardBlockRight(RegistryObject.blockProps("kb_right", Properties.ofFullCopy(Blocks.STONE).strength(1.5F, 10.0F)))
   );
   public static void init() {
   }
}
