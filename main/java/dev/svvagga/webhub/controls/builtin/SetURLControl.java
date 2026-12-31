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
import dev.svvagga.webhub.utilities.math.Vector3i;

public class SetURLControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:set_url");
   String url;
   Vector3i remoteLocation;

   public SetURLControl(String url, Vector3i remoteLocation) {
      super(id);
      this.url = url;
      this.remoteLocation = remoteLocation;
   }

   public SetURLControl(FriendlyByteBuf buf) {
      super(id);
      this.url = buf.readUtf();
      if (buf.readBoolean()) {
         this.remoteLocation = new Vector3i(buf);
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeUtf(dev.svvagga.webhub.utilities.serialization.Util.publicAddress(this.url));
      buf.writeBoolean(this.remoteLocation != null);
      if (this.remoteLocation != null) {
         this.remoteLocation.writeTo(buf);
      }
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      this.checkPerms(1, permissionChecker, ctx.getSender());
      String checked = dev.svvagga.webhub.utilities.serialization.Util.screenAddress(this.url);
      if (checked == null) return;
      this.url = checked;

      try {
         tes.setScreenURL(side, this.url);
      } catch (Throwable var7) {
         var7.printStackTrace();
      }
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      try {
         tes.setScreenURL(side, this.url);
      } catch (Throwable var6) {
         var6.printStackTrace();
      }
   }
}
