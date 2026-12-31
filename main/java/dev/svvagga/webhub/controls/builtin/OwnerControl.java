package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class OwnerControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:set_owner");
   NameUUIDPair owner;

   public OwnerControl(NameUUIDPair pair) {
      super(id);
      this.owner = pair;
   }

   public OwnerControl(FriendlyByteBuf buf) {
      super(id);
      this.owner = new NameUUIDPair(buf);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      this.owner.writeTo(buf);
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      throw new RuntimeException("Cannot handle ownership theft packet from server");
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      tes.getScreen(side).owner = this.owner;
   }
}
