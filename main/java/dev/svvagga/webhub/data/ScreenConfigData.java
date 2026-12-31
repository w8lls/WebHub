package dev.svvagga.webhub.data;

import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.BufferUtils;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageOpenGui;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class ScreenConfigData extends GuiData {
   public boolean onlyUpdate;
   public Vector3i pos;
   public BlockSide side;
   public NameUUIDPair[] friends;
   public int friendRights;
   public int otherRights;

   public ScreenConfigData() {
   }

   public ScreenConfigData(Vector3i pos, BlockSide side, ScreenData scr) {
      this.pos = pos;
      this.side = side;
      this.friends = scr.friends.toArray(new NameUUIDPair[0]);
      this.friendRights = scr.friendRights;
      this.otherRights = scr.otherRights;
      this.onlyUpdate = false;
   }

   @Override
   public String getName() {
      return "ScreenConfig";
   }

   public ScreenConfigData updateOnly() {
      this.onlyUpdate = true;
      return this;
   }

   public void sendTo(PacketTarget.TargetPoint tp) {
      WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> tp), new S2CMessageOpenGui(this));
   }

   @Override
   public void serialize(FriendlyByteBuf buf) {
      buf.writeBoolean(this.onlyUpdate);
      BufferUtils.writeVec3i(buf, this.pos);
      BufferUtils.writeEnum(buf, this.side, (byte)1);
      BufferUtils.writeArray(buf, this.friends, nameUUIDPair -> nameUUIDPair.writeTo(buf));
      buf.writeInt(this.friendRights);
      buf.writeInt(this.otherRights);
   }

   @Override
   public void deserialize(FriendlyByteBuf buf) {
      this.onlyUpdate = buf.readBoolean();
      this.pos = BufferUtils.readVec3i(buf);
      this.side = (BlockSide)BufferUtils.readEnum(buf, v -> BlockSide.values()[v], (byte)1);
      this.friends = (NameUUIDPair[])BufferUtils.readArray(buf, new NameUUIDPair[0], () -> new NameUUIDPair(buf));
      this.friendRights = buf.readInt();
      this.otherRights = buf.readInt();
   }
}
