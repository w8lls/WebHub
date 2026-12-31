package dev.svvagga.webhub.net.client_bound;

import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.net.BufferUtils;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.Log;

public class S2CMessageMiniservKey extends Packet {
   private byte[] encryptedKey;

   public S2CMessageMiniservKey(byte[] key) {
      this.encryptedKey = key;
   }

   public S2CMessageMiniservKey(FriendlyByteBuf buf) {
      super(buf);
      this.encryptedKey = BufferUtils.readBytes(buf);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      BufferUtils.writeBytes(buf, this.encryptedKey);
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkClient(ctx)) {
         if (WebHub.PROXY.decryptMiniservKey(this.encryptedKey)) {
            Log.info("Successfully received and decrypted key, starting miniserv client...", new Object[0]);
            WebHub.PROXY.startMiniservClient();
         }

         ctx.setPacketHandled(true);
      }
   }
}
