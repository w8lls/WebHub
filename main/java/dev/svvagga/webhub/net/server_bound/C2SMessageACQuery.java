package dev.svvagga.webhub.net.server_bound;

import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageACResult;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class C2SMessageACQuery extends Packet implements Runnable {
   private ServerPlayer player;
   private String beginning;
   private boolean matchExact;

   public C2SMessageACQuery(String beg, boolean exact) {
      this.beginning = beg;
      this.matchExact = exact;
   }

   public C2SMessageACQuery(FriendlyByteBuf buf) {
      super(buf);
      this.beginning = buf.readUtf();
      this.matchExact = buf.readBoolean();
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.beginning);
      buf.writeBoolean(this.matchExact);
   }

   @Override
   public void run() {
      GameProfile[] profiles = WebHub.PROXY.getOnlineGameProfiles();
      NameUUIDPair[] result;
      if (this.matchExact) {
         result = Arrays.stream(profiles).filter(gp -> gp.name().equalsIgnoreCase(this.beginning)).map(NameUUIDPair::new).toArray(NameUUIDPair[]::new);
      } else {
         String lBeg = this.beginning.toLowerCase();
         result = Arrays.stream(profiles).filter(gp -> gp.name().toLowerCase().startsWith(lBeg)).map(NameUUIDPair::new).toArray(NameUUIDPair[]::new);
      }

      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> this.player), new S2CMessageACResult(result));
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkServer(ctx)) {
         this.player = ctx.getSender();
         ctx.enqueueWork(this);
         ctx.setPacketHandled(true);
      }
   }
}
