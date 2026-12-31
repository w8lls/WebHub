package dev.svvagga.webhub.net.client_bound;

import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.data.GuiData;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.Log;

public class S2CMessageOpenGui extends Packet {
   private GuiData data;

   public S2CMessageOpenGui(GuiData data) {
      this.data = data;
   }

   public S2CMessageOpenGui(FriendlyByteBuf buf) {
      super(buf);
      String name = buf.readUtf();
      this.data = GuiData.read(name, buf);
      Class<? extends GuiData> cls = GuiData.classOf(name);
      if (cls == null) {
         Log.error("Could not create GuiData of type %s because it doesn't exist!", new Object[]{name});
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.data.getName());
      this.data.serialize(buf);
   }

   @Override
   public void handle(PacketContext context) {
      if (this.checkClient(context)) {
         context.enqueueWork(() -> WebHub.PROXY.displayGui(this.data));
         context.setPacketHandled(true);
      }
   }
}
