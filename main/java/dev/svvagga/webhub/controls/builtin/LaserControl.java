package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector2i;

public class LaserControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:laser");
   LaserControl.ControlType type;
   Vector2i coord;
   int button;

   public LaserControl(LaserControl.ControlType type, Vector2i coord) {
      this(type, coord, -1);
   }

   public LaserControl(LaserControl.ControlType type, Vector2i coord, int button) {
      super(id);
      this.type = type;
      this.coord = coord;
      this.button = button;
   }

   public LaserControl(FriendlyByteBuf buf) {
      super(id);
      this.type = LaserControl.ControlType.values()[buf.readByte()];
      if (!this.type.equals(LaserControl.ControlType.UP)) {
         this.coord = new Vector2i(buf);
      }

      if (!this.type.equals(LaserControl.ControlType.MOVE)) {
         this.button = buf.readInt();
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeByte(this.type.ordinal());
      if (this.coord != null) {
         this.coord.writeTo(buf);
      }

      if (this.type != LaserControl.ControlType.MOVE) {
         buf.writeInt(this.button);
      }
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      ServerPlayer sender = ctx.getSender();
      switch (this.type) {
         case MOVE:
            tes.laserDownMove(side, sender, this.coord, false, this.button);
            break;
         case DOWN:
            tes.laserDownMove(side, sender, this.coord, true, this.button);
            break;
         case UP:
            tes.laserUp(side, sender, this.button);
      }
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      if (this.coord != null) {
         tes.handleMouseEvent(side, ClickControl.ControlType.MOVE, this.coord, -1);
      }

      switch (this.type) {
         case DOWN:
            tes.handleMouseEvent(side, ClickControl.ControlType.DOWN, this.coord, this.button);
            break;
         case UP:
            tes.handleMouseEvent(side, ClickControl.ControlType.UP, this.coord, this.button);
      }
   }

   public static enum ControlType {
      MOVE,
      DOWN,
      UP;
   }
}
