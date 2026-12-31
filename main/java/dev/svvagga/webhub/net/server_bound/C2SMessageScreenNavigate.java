package dev.svvagga.webhub.net.server_bound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class C2SMessageScreenNavigate extends Packet {
   private BlockPos pos;
   private int sideOrd;
   private String url;

   public C2SMessageScreenNavigate() {
   }

   public C2SMessageScreenNavigate(ScreenBlockEntity tes, BlockSide side, String url) {
      this.pos = tes.getBlockPos();
      this.sideOrd = side.ordinal();
      this.url = url;
   }

   public C2SMessageScreenNavigate(FriendlyByteBuf buf) {
      super(buf);
      this.pos = buf.readBlockPos();
      this.sideOrd = buf.readVarInt();
      this.url = buf.readUtf(32767);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeBlockPos(this.pos);
      buf.writeVarInt(this.sideOrd);
      buf.writeUtf(dev.svvagga.webhub.utilities.serialization.Util.publicAddress(this.url == null ? "" : this.url), 32767);
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkServer(ctx)) {
         ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null && this.pos != null && this.url != null && !this.url.isEmpty()) {
               BlockSide side = BlockSide.fromInt(this.sideOrd);
               if (side != null && url.length() <= 8192 && sender.level().hasChunkAt(pos)) {
                  if (sender.level().getBlockEntity(this.pos) instanceof ScreenBlockEntity tes) {
                     tes.syncScreenURLFromClient(sender, side, this.url);
                  }
               }
            }
         });
         ctx.setPacketHandled(true);
      }
   }
}
