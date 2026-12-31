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

public class ClickControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:click");
   ClickControl.ControlType type;
   Vector2i coord;

   public ClickControl(ClickControl.ControlType type, Vector2i coord) {
      this(type, coord, -1);
      this.type = type;
   }

   public ClickControl(ClickControl.ControlType type, Vector2i coord, int button) {
      super(id);
      this.coord = coord;
   }

   public ClickControl(FriendlyByteBuf buf) {
      super(id);
      this.type = ClickControl.ControlType.values()[buf.readByte()];
      this.coord = new Vector2i(buf);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeByte(this.type.ordinal());
      this.coord.writeTo(buf);
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      throw new RuntimeException("Cannot call click control on server");
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      if (this.coord != null) {
         tes.handleMouseEvent(side, ClickControl.ControlType.MOVE, this.coord, -1);
      }

      tes.handleMouseEvent(side, this.type, this.coord, 1);
   }

   public static enum ControlType {
      CLICK,
      MOVE,
      DOWN,
      UP;
   }
}
