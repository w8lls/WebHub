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
import dev.svvagga.webhub.utilities.math.Vector2i;

public class ScrollControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:scroll");
   Vector2i coord;
   double amount;

   public ScrollControl(Vector2i coord, double amount) {
      super(id);
      this.coord = coord;
      this.amount = amount;
   }

   public ScrollControl(FriendlyByteBuf buf) {
      super(id);
      this.coord = new Vector2i(buf);
      this.amount = buf.readDouble();
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      if (this.coord != null) {
         this.coord.writeTo(buf);
      }

      buf.writeDouble(this.amount);
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      tes.scrollScreen(side, ctx.getSender(), this.coord, this.amount);
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      tes.scrollScreen(side, null, this.coord, this.amount);
   }
}
