package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class TurnOffControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:deactivate");
   public static final TurnOffControl INSTANCE = new TurnOffControl();

   public TurnOffControl() {
      super(id);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      throw new RuntimeException("Cannot handle deactivation packet from server");
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      if (side != null) {
         WebHub.PROXY.closeGui(pos, side);
         tes.disableScreen(side);
      } else {
         for (BlockSide value : BlockSide.values()) {
            WebHub.PROXY.closeGui(pos, value);
            tes.disableScreen(value);
         }
      }
   }
}
