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

public class FadeControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:picture_fade");
   int distance;

   public FadeControl(int distance) {
      super(id);
      this.distance = distance;
   }

   public FadeControl(FriendlyByteBuf buf) {
      super(id);
      this.distance = buf.readVarInt();
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.distance);
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      this.checkPerms(16, permissionChecker, ctx.getSender());
      tes.setPictureFade(side, this.distance);
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      tes.setPictureFade(side, this.distance);
   }
}
