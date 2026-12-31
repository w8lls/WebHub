package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.net.client_bound.S2CMessageScreenUpdate;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector2i;

public class MouseControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:mouse");
   MouseControl.ActionType action;
   Vector2i coord;
   int button;

   public MouseControl(MouseControl.ActionType action, Vector2i coord, int button) {
      super(id);
      this.action = action;
      this.coord = coord;
      this.button = button;
   }

   public MouseControl(FriendlyByteBuf buf) {
      super(id);
      this.action = MouseControl.ActionType.values()[buf.readByte()];
      this.button = buf.readByte();
      if (buf.readBoolean()) {
         this.coord = new Vector2i(buf);
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeByte(this.action.ordinal());
      buf.writeByte(this.button);
      buf.writeBoolean(this.coord != null);
      if (this.coord != null) {
         this.coord.writeTo(buf);
      }
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      ServerPlayer sender = ctx.getSender();
      if (sender != null && tes.getLevel() != null && !tes.getLevel().isClientSide()) {
         if (tes.getScreen(side) != null) {
            this.checkPerms(2, permissionChecker, sender);
            double driveRange2 = Math.max(16.0, (double)CommonConfig.Sync.watchRange);
            driveRange2 *= driveRange2;
            if (!(sender.distanceToSqr(tes.getBlockPos().getX() + 0.5, tes.getBlockPos().getY() + 0.5, tes.getBlockPos().getZ() + 0.5) > driveRange2)) {
               tes.sendInputRelay(S2CMessageScreenUpdate.mouse(tes, side, this), sender);
            }
         }
      }
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      this.apply(tes, side);
   }

   public void apply(ScreenBlockEntity tes, BlockSide side) {
      ClickControl.ControlType t;
      switch (this.action) {
         case MOVE:
            t = ClickControl.ControlType.MOVE;
            break;
         case DOWN:
            t = ClickControl.ControlType.DOWN;
            break;
         case UP:
            t = ClickControl.ControlType.UP;
            break;
         default:
            return;
      }

      tes.handleMouseEvent(side, t, this.coord, this.button);
   }

   public static enum ActionType {
      MOVE,
      DOWN,
      UP;
   }
}
