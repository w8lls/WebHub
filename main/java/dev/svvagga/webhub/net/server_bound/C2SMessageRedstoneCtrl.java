package dev.svvagga.webhub.net.server_bound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.svvagga.webhub.entity.RedstoneControlBlockEntity;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.Util;

public class C2SMessageRedstoneCtrl extends Packet implements Runnable {
   private Player player;
   private Vector3i pos;
   private String risingEdgeURL;
   private String fallingEdgeURL;

   public C2SMessageRedstoneCtrl() {
   }

   public C2SMessageRedstoneCtrl(Vector3i p, String r, String f) {
      this.pos = p;
      this.risingEdgeURL = r;
      this.fallingEdgeURL = f;
   }

   public C2SMessageRedstoneCtrl(FriendlyByteBuf buf) {
      super(buf);
      this.pos = new Vector3i(buf);
      this.risingEdgeURL = buf.readUtf();
      this.fallingEdgeURL = buf.readUtf();
   }

   @Override
   public void run() {
      Level world = this.player.level();
      BlockPos blockPos = this.pos.toBlock();
      double maxRange = this.player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE).getValue();
      if (!(this.player.distanceToSqr(blockPos.getX(), blockPos.getY(), blockPos.getZ()) > maxRange * maxRange)) {
         BlockEntity te = world.getBlockEntity(blockPos);
         if (te != null && te instanceof RedstoneControlBlockEntity redCtrl) {
            if (!redCtrl.isScreenChunkLoaded()) {
               Util.toast(this.player, "chunkUnloaded", new Object[0]);
            } else {
               ScreenBlockEntity tes = redCtrl.getConnectedScreen();
               if (tes != null) {
                  if ((tes.getScreen(redCtrl.getScreenSide()).rightsFor(this.player) & 1) != 0) {
                     redCtrl.setURLs(this.risingEdgeURL, this.fallingEdgeURL, player);
                  }
               }
            }
         }
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      this.pos.writeTo(buf);
      buf.writeUtf(this.risingEdgeURL);
      buf.writeUtf(this.fallingEdgeURL);
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkServer(ctx)) {
         this.player = ctx.getSender();
         ctx.enqueueWork(this);
         ctx.setPacketHandled(true);
      }
   }
}
