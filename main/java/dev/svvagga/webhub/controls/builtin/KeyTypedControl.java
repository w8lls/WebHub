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

public class KeyTypedControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:type");
   String text;
   BlockPos soundPos;

   public KeyTypedControl(String text, BlockPos soundPos) {
      super(id);
      this.text = text;
      this.soundPos = soundPos;
   }

   public KeyTypedControl(FriendlyByteBuf buf) {
      super(id);
      this.text = buf.readUtf();
      this.soundPos = buf.readBlockPos();
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.text);
      buf.writeBlockPos(this.soundPos);
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      this.checkPerms(2, permissionChecker, ctx.getSender());
      tes.type(side, this.text, this.soundPos, ctx.getSender());
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      tes.type(side, this.text, this.soundPos);
   }
}
