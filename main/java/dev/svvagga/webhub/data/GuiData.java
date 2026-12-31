package dev.svvagga.webhub.data;

import java.util.HashMap;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageOpenGui;

public abstract class GuiData {
   private static final HashMap<String, GuiData.GuiType> dataTable = new HashMap<>();

   public static GuiData read(String name, FriendlyByteBuf buf) {
      GuiData.GuiType type = dataTable.get(name);
      GuiData data = type.create();
      data.deserialize(buf);
      return data;
   }

   public static Class<? extends GuiData> classOf(String name) {
      return dataTable.get(name).clazz;
   }

   public abstract String getName();

   public void sendTo(ServerPlayer player) {
      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> player), new S2CMessageOpenGui(this));
   }

   public abstract void serialize(FriendlyByteBuf var1);

   public abstract void deserialize(FriendlyByteBuf var1);

   static {
      dataTable.put("SetURL", new GuiData.GuiType(SetURLData.class, SetURLData::new));
      dataTable.put("ScreenConfig", new GuiData.GuiType(ScreenConfigData.class, ScreenConfigData::new));
      dataTable.put("Keyboard", new GuiData.GuiType(KeyboardData.class, KeyboardData::new));
      dataTable.put("RedstoneCtrl", new GuiData.GuiType(RedstoneCtrlData.class, RedstoneCtrlData::new));
      dataTable.put("Server", new GuiData.GuiType(ServerData.class, ServerData::new));
   }

   protected static class GuiType {
      Class<? extends GuiData> clazz;
      Supplier<GuiData> constructor;

      public GuiType(Class<? extends GuiData> clazz, Supplier<GuiData> constructor) {
         this.clazz = clazz;
         this.constructor = constructor;
      }

      public GuiData create() {
         return this.constructor.get();
      }
   }
}
