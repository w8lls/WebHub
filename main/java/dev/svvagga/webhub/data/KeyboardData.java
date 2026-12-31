package dev.svvagga.webhub.data;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;

public class KeyboardData extends GuiData {
   public Vector3i pos;
   public BlockSide side;
   public int kbX;
   public int kbY;
   public int kbZ;

   public KeyboardData() {
   }

   public KeyboardData(ScreenBlockEntity tes, BlockSide side, BlockPos kbPos) {
      this.pos = new Vector3i(tes.getBlockPos());
      this.side = side;
      this.kbX = kbPos.getX();
      this.kbY = kbPos.getY();
      this.kbZ = kbPos.getZ();
   }

   @Override
   public String getName() {
      return "Keyboard";
   }

   @Override
   public void serialize(FriendlyByteBuf buf) {
      buf.writeInt(this.pos.x);
      buf.writeInt(this.pos.y);
      buf.writeInt(this.pos.z);
      buf.writeByte(this.side.ordinal());
      buf.writeInt(this.kbX);
      buf.writeInt(this.kbY);
      buf.writeInt(this.kbZ);
   }

   @Override
   public void deserialize(FriendlyByteBuf buf) {
      this.pos = new Vector3i(buf.readInt(), buf.readInt(), buf.readInt());
      this.side = BlockSide.values()[buf.readByte()];
      this.kbX = buf.readInt();
      this.kbY = buf.readInt();
      this.kbZ = buf.readInt();
   }
}
