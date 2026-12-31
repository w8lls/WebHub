package dev.svvagga.webhub.net.client_bound;

import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class S2CMessageACResult extends Packet {
   private static NameUUIDPair[] result;

   public S2CMessageACResult(NameUUIDPair[] pairs) {
      result = pairs;
   }

   public S2CMessageACResult(FriendlyByteBuf buf) {
      super(buf);
      int cnt = buf.readByte();
      result = new NameUUIDPair[cnt];

      for (int i = 0; i < cnt; i++) {
         result[i] = new NameUUIDPair(buf);
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeByte(result.length);

      for (NameUUIDPair pair : result) {
         pair.writeTo(buf);
      }
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkClient(ctx)) {
         ctx.enqueueWork(() -> WebHub.PROXY.onAutocompleteResult(result));
         ctx.setPacketHandled(true);
      }
   }
}
