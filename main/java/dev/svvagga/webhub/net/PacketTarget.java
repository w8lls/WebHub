package dev.svvagga.webhub.net;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import dev.svvagga.webhub.utilities.WDFabricHooks;

public class PacketTarget {
   private final Consumer<Packet> sender;
   public static final PacketTarget.Distributor PLAYER = new PacketTarget.Distributor(sup -> {
      ServerPlayer ply = (ServerPlayer)sup.get();
      return packet -> WDNetworkRegistry.sendToPlayer(packet, ply);
   });
   public static final PacketTarget.Distributor NEAR = new PacketTarget.Distributor(sup -> {
      PacketTarget.TargetPoint tp = (PacketTarget.TargetPoint)sup.get();
      return packet -> {
         MinecraftServer srv = WDFabricHooks.currentServer();
         if (srv != null) {
            for (ServerPlayer ply : srv.getPlayerList().getPlayers()) {
               if (ply.level().dimension() == tp.dim() && (tp.excluded() == null || ply != tp.excluded())) {
                  double dx = ply.getX() - tp.x();
                  double dy = ply.getY() - tp.y();
                  double dz = ply.getZ() - tp.z();
                  if (!(dx * dx + dy * dy + dz * dz > tp.r2())) {
                     WDNetworkRegistry.sendToPlayer(packet, ply);
                  }
               }
            }
         }
      };
   });

   private PacketTarget(Consumer<Packet> sender) {
      this.sender = sender;
   }

   public void send(Packet packet) {
      this.sender.accept(packet);
   }

   private static PacketTarget of(Consumer<Packet> sender) {
      return new PacketTarget(sender);
   }

   public static final class Distributor {
      private final Function<Supplier<?>, Consumer<Packet>> factory;

      Distributor(Function<Supplier<?>, Consumer<Packet>> factory) {
         this.factory = factory;
      }

      public PacketTarget with(Supplier<?> sup) {
         return PacketTarget.of(this.factory.apply(sup));
      }
   }

   public record TargetPoint(Player excluded, double x, double y, double z, double r2, ResourceKey<Level> dim) {
      public TargetPoint(double x, double y, double z, double r2, ResourceKey<Level> dim) {
         this(null, x, y, z, r2, dim);
      }
   }
}
