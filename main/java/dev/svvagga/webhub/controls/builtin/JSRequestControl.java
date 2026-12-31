package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.JSServerRequest;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class JSRequestControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:js_req");
   int reqId;
   JSServerRequest reqType;
   Object[] data;

   public JSRequestControl(int reqId, JSServerRequest reqType, Object[] data) {
      super(id);
      this.reqId = reqId;
      this.reqType = reqType;
      this.data = data;
   }

   public JSRequestControl(FriendlyByteBuf buf) {
      super(id);
      this.reqId = buf.readInt();
      this.reqType = JSServerRequest.fromID(buf.readByte());
      if (this.reqType != null) {
         this.data = this.reqType.deserialize(buf);
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeInt(this.reqId);
      buf.writeByte(this.reqType.ordinal());
      if (!this.reqType.serialize(buf, this.data)) {
         throw new RuntimeException("Could not serialize CTRL_JS_REQUEST " + this.reqType);
      }
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      ServerPlayer player = ctx.getSender();
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      Log.warning("Ignoring JSRequestControl on client side", new Object[0]);
   }
}
