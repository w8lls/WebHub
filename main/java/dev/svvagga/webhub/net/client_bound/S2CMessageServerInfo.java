package dev.svvagga.webhub.net.client_bound;

import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;

public class S2CMessageServerInfo extends Packet {
   private int miniservPort;

   public S2CMessageServerInfo(int msPort) {
      this.miniservPort = msPort;
   }

   public S2CMessageServerInfo(FriendlyByteBuf buf) {
      super(buf);
      this.miniservPort = buf.readShort();
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeShort(this.miniservPort);
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkClient(ctx)) {
         try {
            WebHub.PROXY.setMiniservClientPort(this.miniservPort);
            Packet message = WebHub.PROXY.beginMiniservConnection();
            if (message != null) {
               this.respond(ctx, message);
            }

            ctx.setPacketHandled(true);
         } catch (Throwable var3) {
            var3.printStackTrace();
            throw new RuntimeException(var3);
         }
      }
   }
}
