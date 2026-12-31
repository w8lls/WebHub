package dev.svvagga.webhub.net;

import java.util.ArrayList;
import net.minecraft.network.FriendlyByteBuf;

public class Packet {
   private static final ArrayList<Runnable> runLater = new ArrayList<>();

   public Packet() {
   }

   public Packet(FriendlyByteBuf buf) {
   }

   public void write(FriendlyByteBuf buf) {
   }

   public void handle(PacketContext ctx) {
   }

   public boolean checkClient(PacketContext ctx) {
      return ctx.isClientSide();
   }

   public boolean checkServer(PacketContext ctx) {
      return !ctx.isClientSide();
   }

   public void respond(PacketContext ctx, Packet packet) {
      ctx.enqueueWork(() -> WDNetworkRegistry.INSTANCE.reply(ctx, packet));
   }

   public void respondLater(PacketContext ctx, Packet packet) {
      ctx.enqueueWork(() -> runLater.add(() -> {
         if (this.checkClient(ctx)) {
            WDNetworkRegistry.INSTANCE.sendToServer(packet);
         } else if (ctx.getSender() != null) {
            WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(ctx::getSender), packet);
         } else {
            WDNetworkRegistry.INSTANCE.reply(ctx, packet);
         }
      }));
   }

   public static void flushRunLater() {
      if (!runLater.isEmpty()) {
         for (Runnable runnable : runLater) {
            runnable.run();
         }

         runLater.clear();
      }
   }
}
