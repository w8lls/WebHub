package dev.svvagga.webhub.net.client_bound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.controls.ScreenControlRegistry;
import dev.svvagga.webhub.controls.builtin.FadeControl;
import dev.svvagga.webhub.controls.builtin.ClickControl;
import dev.svvagga.webhub.controls.builtin.KeyTypedControl;
import dev.svvagga.webhub.controls.builtin.ManageRightsAndUpdgradesControl;
import dev.svvagga.webhub.controls.builtin.MouseControl;
import dev.svvagga.webhub.controls.builtin.OwnerControl;
import dev.svvagga.webhub.controls.builtin.ScreenModifyControl;
import dev.svvagga.webhub.controls.builtin.ScrollControl;
import dev.svvagga.webhub.controls.builtin.SetURLControl;
import dev.svvagga.webhub.controls.builtin.TurnOffControl;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.BufferUtils;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class S2CMessageScreenUpdate extends Packet {
   ScreenControl control;
   BlockPos pos;
   BlockSide side;

   public S2CMessageScreenUpdate(BlockPos blockPos, BlockSide side) {
      this.pos = blockPos;
      this.side = side;
   }

   public S2CMessageScreenUpdate(FriendlyByteBuf buf) {
      super(buf);
      this.pos = buf.readBlockPos();
      this.side = (BlockSide)BufferUtils.readEnum(buf, i -> BlockSide.values()[i], (byte)1);
      this.control = ScreenControlRegistry.parse(buf);
   }

   public static S2CMessageScreenUpdate setURL(ScreenBlockEntity screen, BlockSide side, String weburl) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new SetURLControl(weburl, new Vector3i(screenUpdate.pos));
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate setResolution(ScreenBlockEntity screen, BlockSide side, Vector2i res) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new ScreenModifyControl(res);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate rotation(ScreenBlockEntity screen, BlockSide side, Rotation rot) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new ScreenModifyControl(rot);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate upgrade(ScreenBlockEntity screen, BlockSide side, boolean adding, ItemStack stack) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new ManageRightsAndUpdgradesControl(adding, stack);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate click(ScreenBlockEntity screen, BlockSide side, ClickControl.ControlType mouseMove, Vector2i pos) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new ClickControl(mouseMove, pos);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate mouse(ScreenBlockEntity screen, BlockSide side, MouseControl control) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = control;
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate type(ScreenBlockEntity screen, BlockSide side, String text) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new KeyTypedControl(text, screenUpdate.pos);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate scroll(ScreenBlockEntity screen, BlockSide side, Vector2i pos, double amount) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new ScrollControl(pos, amount);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate pictureFade(ScreenBlockEntity screen, BlockSide side, int av) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new FadeControl(av);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate owner(ScreenBlockEntity screen, BlockSide side, NameUUIDPair owner) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(screen.getBlockPos(), side);
      screenUpdate.control = new OwnerControl(owner);
      return screenUpdate;
   }

   public static S2CMessageScreenUpdate turnOff(BlockPos blockPos, BlockSide side) {
      S2CMessageScreenUpdate screenUpdate = new S2CMessageScreenUpdate(blockPos, side);
      screenUpdate.control = TurnOffControl.INSTANCE;
      return screenUpdate;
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

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkClient(ctx)) {
         ctx.enqueueWork(() -> {
            Level level = (Level)WebHub.PROXY.getWorld(ctx);
            if (level.getBlockEntity(this.pos) instanceof ScreenBlockEntity tes && this.control != null) {
               this.control.handleClient(this.pos, this.side, tes, ctx);
            }
         });
         ctx.setPacketHandled(true);
      }
   }
}
