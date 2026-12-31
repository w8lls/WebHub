package dev.svvagga.webhub.net;

import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;

public class NetworkEntry<T extends Packet> {
   final Class<T> clazz;
   final Function<FriendlyByteBuf, T> fabricator;

   public NetworkEntry(Class<T> clazz, Function<FriendlyByteBuf, T> fabricator) {
      this.clazz = clazz;
      this.fabricator = fabricator;
   }

   public void register(int indx) {
      WDNetworkRegistry.put(indx, this);
   }
}
