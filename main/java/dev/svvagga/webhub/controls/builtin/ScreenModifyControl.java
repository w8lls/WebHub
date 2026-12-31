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
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;

public class ScreenModifyControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:mod_screen");
   ScreenModifyControl.ControlType type;
   Vector2i res;
   Rotation rotation;

   public ScreenModifyControl(Vector2i res) {
      super(id);
      this.type = ScreenModifyControl.ControlType.RESOLUTION;
      this.res = res;
   }

   public ScreenModifyControl(Rotation rotation) {
      super(id);
      this.type = ScreenModifyControl.ControlType.ROTATION;
      this.rotation = rotation;
   }

   public ScreenModifyControl(FriendlyByteBuf buf) {
      super(id);
      this.type = ScreenModifyControl.ControlType.values()[buf.readByte()];
      if (this.type.equals(ScreenModifyControl.ControlType.RESOLUTION)) {
         this.res = new Vector2i(buf);
      } else {
         this.rotation = Rotation.values()[buf.readByte()];
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeByte(this.type.ordinal());
      if (this.res != null) {
         this.res.writeTo(buf);
      } else if (this.rotation != null) {
         buf.writeByte(this.rotation.ordinal());
      }
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      this.checkPerms(32, permissionChecker, ctx.getSender());
      switch (this.type) {
         case RESOLUTION:
            tes.setResolution(side, this.res);
            break;
         case ROTATION:
            tes.setRotation(side, this.rotation);
      }
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      switch (this.type) {
         case RESOLUTION:
            tes.setResolution(side, this.res);
            break;
         case ROTATION:
            tes.setRotation(side, this.rotation);
      }
   }

   public static enum ControlType {
      RESOLUTION,
      ROTATION;
   }
}
