package dev.svvagga.webhub.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.utilities.Log;

public class ClientNet {
   public static volatile long debugC2SSent;
   public static volatile long debugC2SDropped;
   public static volatile long debugC2SErrors;
   public static volatile long debugC2SInWorldDrops;
   private static volatile boolean warnedInWorldDrop;

   public static void init() {
      WDNetworkRegistry.setClientSender(
         packet -> {
            if (Minecraft.getInstance().getConnection() == null) {
               debugC2SDropped++;
               Minecraft mc = Minecraft.getInstance();
               if (mc.player != null && mc.level != null) {
                  debugC2SInWorldDrops++;
                  if (!warnedInWorldDrop) {
                     warnedInWorldDrop = true;
                     Log.warning(
                        "WD packet guard: dropping "
                           + packet.getClass().getSimpleName()
                           + " while the world is still loaded (connection==null)! Input would feel dead.",
                        new Object[0]
                     );
                  }
               }
            } else {
               Integer id = WDNetworkRegistry.packetId(packet);
               if (id == null) {
                  Log.error("WDNetworkRegistry: unregistered packet " + packet.getClass().getName(), new Object[0]);
               } else {
                  try {
                     ClientPlayNetworking.send(new WDNetworkRegistry.C2SPayload(id, WDNetworkRegistry.encodePacket(packet)));
                     debugC2SSent++;
                  } catch (Throwable var3) {
                     debugC2SErrors++;
                     Log.warningEx("Client send failed (game keeps running)", var3, new Object[0]);
                  }
               }
            }
         }
      );
      ClientPlayNetworking.registerGlobalReceiver(
         WDNetworkRegistry.S2CPayload.TYPE, (payload, fctx) -> WDNetworkRegistry.dispatch(payload.id(), payload.data(), new PacketContext() {
            public ServerPlayer getSender() {
               return null;
            }

            public void enqueueWork(Runnable r) {
               fctx.client().execute(r);
            }

            public void setPacketHandled(boolean b) {
            }

            public boolean isClientSide() {
               return true;
            }
         })
      );
   }
}
