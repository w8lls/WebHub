package dev.svvagga.webhub.net.server_bound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.controls.ScreenControlRegistry;
import dev.svvagga.webhub.controls.builtin.FadeControl;
import dev.svvagga.webhub.controls.builtin.JSRequestControl;
import dev.svvagga.webhub.controls.builtin.KeyTypedControl;
import dev.svvagga.webhub.controls.builtin.LaserControl;
import dev.svvagga.webhub.controls.builtin.ManageRightsAndUpdgradesControl;
import dev.svvagga.webhub.controls.builtin.ModifyFriendListControl;
import dev.svvagga.webhub.controls.builtin.MouseControl;
import dev.svvagga.webhub.controls.builtin.ScreenModifyControl;
import dev.svvagga.webhub.controls.builtin.SetURLControl;
import dev.svvagga.webhub.core.JSServerRequest;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.BufferUtils;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class C2SMessageScreenCtrl extends Packet {
   @Deprecated(
      forRemoval = true
   )
   public static final int CTRL_LASER_MOVE = 0;
   @Deprecated(
      forRemoval = true
   )
   public static final int CTRL_LASER_UP = 0;
   @Deprecated(
      forRemoval = true
   )
   public static final int CTRL_LASER_DOWN = 0;
   @Deprecated(
      forRemoval = true
   )
   public static final int CTRL_SET_RESOLUTION = 0;
   ScreenControl control;
   BlockPos pos;
   BlockSide side;

   public C2SMessageScreenCtrl() {
   }

   public C2SMessageScreenCtrl(ScreenBlockEntity screen, BlockSide side, ScreenControl control) {
      this.pos = screen.getBlockPos();
      this.side = side;
      this.control = control;
   }

   protected static C2SMessageScreenCtrl base(ScreenBlockEntity screen, BlockSide side) {
      C2SMessageScreenCtrl packet = new C2SMessageScreenCtrl();
      packet.pos = screen.getBlockPos();
      packet.side = side;
      return packet;
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl setURL(ScreenBlockEntity tes, BlockSide side, String url, Vector3i remoteLocation) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new SetURLControl(url, remoteLocation);
      return ret;
   }

   @Deprecated(
      forRemoval = true
   )
   public C2SMessageScreenCtrl(ScreenBlockEntity tes, BlockSide side, NameUUIDPair friend, boolean del) {
      this(tes, side, new ModifyFriendListControl(friend, !del));
   }

   @Deprecated(
      forRemoval = true
   )
   public C2SMessageScreenCtrl(ScreenBlockEntity tes, BlockSide side, int fr, int or) {
      this(tes, side, new ManageRightsAndUpdgradesControl(fr, or));
   }

   @Deprecated(
      forRemoval = true
   )
   public C2SMessageScreenCtrl(ScreenBlockEntity tes, BlockSide side, ItemStack toRem) {
      this(tes, side, new ManageRightsAndUpdgradesControl(false, toRem));
   }

   @Deprecated(
      forRemoval = true
   )
   public C2SMessageScreenCtrl(ScreenBlockEntity tes, BlockSide side, Rotation rot) {
      this(tes, side, new ScreenModifyControl(rot));
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl vec2(ScreenBlockEntity tes, BlockSide side, int ctrl, Vector2i vec) {
      throw new RuntimeException("Moved: look into ScreenControlRegistry");
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl resolution(ScreenBlockEntity tes, BlockSide side, Vector2i vec) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new ScreenModifyControl(vec);
      return ret;
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl type(ScreenBlockEntity tes, BlockSide side, String text, BlockPos soundPos) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new KeyTypedControl(text, soundPos);
      return ret;
   }

   public static C2SMessageScreenCtrl laserMove(ScreenBlockEntity tes, BlockSide side, Vector2i vec) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new LaserControl(LaserControl.ControlType.MOVE, vec);
      return ret;
   }

   public static C2SMessageScreenCtrl mouse(ScreenBlockEntity tes, BlockSide side, MouseControl control) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = control;
      return ret;
   }

   public static C2SMessageScreenCtrl laserDown(ScreenBlockEntity tes, BlockSide side, Vector2i vec, int button) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new LaserControl(LaserControl.ControlType.DOWN, vec, button);
      return ret;
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl laserUp(ScreenBlockEntity tes, BlockSide side, int button) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new LaserControl(LaserControl.ControlType.UP, null, button);
      return ret;
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl jsRequest(ScreenBlockEntity tes, BlockSide side, int reqId, JSServerRequest reqType, Object... data) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new JSRequestControl(reqId, reqType, data);
      return ret;
   }

   @Deprecated(
      forRemoval = true
   )
   public static C2SMessageScreenCtrl pictureFade(ScreenBlockEntity tes, BlockSide side, int av) {
      C2SMessageScreenCtrl ret = base(tes, side);
      ret.control = new FadeControl(av);
      return ret;
   }

   public C2SMessageScreenCtrl(FriendlyByteBuf buf) {
      super(buf);
      this.pos = buf.readBlockPos();
      this.side = (BlockSide)BufferUtils.readEnum(buf, i -> BlockSide.values()[i], (byte)1);
      this.control = ScreenControlRegistry.parse(buf);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeBlockPos(this.pos);
      BufferUtils.writeEnum(buf, this.side, (byte)1);
      buf.writeUtf(this.control == null ? "webhub:nop" : this.control.getId().toString());
      if (this.control != null) {
         this.control.write(buf);
      }
   }

   public void checkPermission(ServerPlayer sender, ScreenBlockEntity scr, int right) throws MissingPermissionException {
      int prights = scr.getScreen(this.side).rightsFor(sender);
      if ((prights & right) == 0) {
         throw new MissingPermissionException(right, sender);
      }
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkServer(ctx)) {
         ctx.enqueueWork(() -> {
            try {
               ServerPlayer sender = ctx.getSender();
               if (sender == null || sender.isSpectator()) return;
               Level level = sender.level();
               if (!level.hasChunkAt(pos)) return;
               if (level.getBlockEntity(this.pos) instanceof ScreenBlockEntity tes && this.control != null) {
                  var target = tes.getScreen(side);
                  if (target == null || !dev.svvagga.webhub.entity.ScreenData.canControl(sender)) return;
                  this.control.handleServer(this.pos, this.side, tes, ctx, perm -> {
                     try {
                        this.checkPermission(ctx.getSender(), tes, perm);
                        return true;
                     } catch (Throwable var5x) {
                        return false;
                     }
                  });
               }
            } catch (MissingPermissionException var5) {
               var5.printStackTrace();
            } catch (Throwable var6) {
            }
         });
         ctx.setPacketHandled(true);
      }
   }
}
