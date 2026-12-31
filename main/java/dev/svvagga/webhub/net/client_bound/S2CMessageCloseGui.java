package dev.svvagga.webhub.net.client_bound;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class S2CMessageCloseGui extends Packet {
   private BlockPos blockPos;
   private BlockSide blockSide;

   public S2CMessageCloseGui(BlockPos bp) {
      this.blockPos = bp;
      this.blockSide = null;
   }

   public S2CMessageCloseGui(BlockPos bp, BlockSide side) {
      this.blockPos = bp;
      this.blockSide = side;
   }

   public S2CMessageCloseGui(FriendlyByteBuf buf) {
      super(buf);
      this.blockPos = new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
      byte b = buf.readByte();
      if (b <= 0) {
         this.blockSide = null;
      } else {
         this.blockSide = BlockSide.values()[b - 1];
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeInt(this.blockPos.getX());
      buf.writeInt(this.blockPos.getY());
      buf.writeInt(this.blockPos.getZ());
      if (this.blockSide == null) {
         buf.writeByte(0);
      } else {
         buf.writeByte(this.blockSide.ordinal() + 1);
      }
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkClient(ctx)) {
         ctx.enqueueWork(() -> {
            if (this.blockSide == null) {
               Arrays.stream(BlockSide.values()).forEach(s -> WebHub.PROXY.closeGui(this.blockPos, s));
            } else {
               WebHub.PROXY.closeGui(this.blockPos, this.blockSide);
            }
         });
         ctx.setPacketHandled(true);
      }
   }
}
