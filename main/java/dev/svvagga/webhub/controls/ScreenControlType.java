package dev.svvagga.webhub.controls;

import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;

public class ScreenControlType<T extends ScreenControl> {
   Class<T> clazz;
   Function<FriendlyByteBuf, ScreenControl> deserializer;

   public ScreenControlType(Class<T> clazz, Function<FriendlyByteBuf, ScreenControl> deserializer) {
      this.clazz = clazz;
      this.deserializer = deserializer;
   }
}
