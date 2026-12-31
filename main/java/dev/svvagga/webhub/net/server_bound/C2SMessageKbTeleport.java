package dev.svvagga.webhub.net.server_bound;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class C2SMessageKbTeleport extends Packet {
   private BlockPos pos;
   private int sideOrd;

   public C2SMessageKbTeleport() {
   }

   public C2SMessageKbTeleport(ScreenBlockEntity tes, BlockSide side) {
      this.pos = tes.getBlockPos();
      this.sideOrd = side.ordinal();
   }

   public C2SMessageKbTeleport(FriendlyByteBuf buf) {
      super(buf);
      this.pos = buf.readBlockPos();
      this.sideOrd = buf.readVarInt();
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeBlockPos(this.pos);
      buf.writeVarInt(this.sideOrd);
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkServer(ctx)) {
         ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null && this.pos != null) {
               BlockSide side = BlockSide.fromInt(this.sideOrd);
               if (side != null) {
                  if (player.level().getBlockEntity(this.pos) instanceof ScreenBlockEntity tes) {
                     ScreenData scr = tes.getScreen(side);
                     if (scr != null && ScreenData.canControl(player)) {
                        Vec3 center = screenCenter(tes.getBlockPos(), side, scr.size.x, scr.size.y);
                        if (player.distanceToSqr(center) > 2304.0) {
                           rotateOnly(player, center);
                        } else {
                           this.doTeleport(player, center, side, scr.size.x, scr.size.y);
                        }
                     }
                  }
               }
            }
         });
         ctx.setPacketHandled(true);
      }
   }

   public static Vec3 screenCenter(BlockPos origin, BlockSide side, int sx, int sy) {
      double x = origin.getX() + 0.5 + (side.right.x * (sx - 1) + side.up.x * (sy - 1)) * 0.5;
      double y = origin.getY() + 0.5 + (side.right.y * (sx - 1) + side.up.y * (sy - 1)) * 0.5;
      double z = origin.getZ() + 0.5 + (side.right.z * (sx - 1) + side.up.z * (sy - 1)) * 0.5;
      return new Vec3(x, y, z);
   }

   private void doTeleport(ServerPlayer player, Vec3 center, BlockSide side, int sx, int sy) {
      double dist = Mth.clamp(Math.max(sx, sy) * 0.8 + 1.2, 2.5, 6.0);
      double feetX;
      double feetY;
      double feetZ;
      double eyeX;
      double eyeY;
      double eyeZ;
      if (side.forward.y == 0) {
         feetX = center.x + side.forward.x * dist;
         feetZ = center.z + side.forward.z * dist;
         feetY = findGround(player, feetX, center.y, feetZ);
         if (feetY == -2.1474836E9F) {
            rotateOnly(player, center);
            return;
         }

         eyeX = feetX;
         eyeY = feetY + 1.62;
         eyeZ = feetZ;
      } else {
         eyeX = center.x;
         eyeZ = center.z;
         eyeY = center.y + side.forward.y * dist;
         feetY = eyeY - 1.62;
         feetX = eyeX;
         feetZ = eyeZ;
      }

      if (!isFree(player, feetX, feetY, feetZ)) {
         double far = dist * 1.6;
         double fx2 = center.x + side.forward.x * far;
         double fz2 = center.z + side.forward.z * far;
         double fy2;
         if (side.forward.y == 0) {
            fy2 = findGround(player, fx2, center.y, fz2);
            if (fy2 == -2.1474836E9F) {
               rotateOnly(player, center);
               return;
            }
         } else {
            fy2 = center.y + side.forward.y * far - 1.62;
         }

         if (!isFree(player, fx2, fy2, fz2)) {
            rotateOnly(player, center);
            return;
         }

         feetX = fx2;
         feetY = fy2;
         feetZ = fz2;
         eyeX = fx2;
         eyeY = fy2 + 1.62;
         eyeZ = fz2;
      }

      double dx = center.x - eyeX;
      double dy = center.y - eyeY;
      double dz = center.z - eyeZ;
      double dxz = Math.sqrt(dx * dx + dz * dz);
      float pitch = (float)(-Mth.atan2(dy, dxz) * (180.0 / Math.PI));
      float yaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
      yaw = Mth.wrapDegrees(yaw);
      pitch = Mth.wrapDegrees(pitch);
      player.setDeltaMovement(0.0, 0.0, 0.0);
      player.fallDistance = 0.0;
      player.teleportTo(player.level(), feetX, feetY, feetZ, Set.of(), yaw, pitch, true);
   }

   private static void rotateOnly(ServerPlayer player, Vec3 center) {
      double dx = center.x - player.getX();
      double dy = center.y - (player.getY() + 1.62);
      double dz = center.z - player.getZ();
      double dxz = Math.sqrt(dx * dx + dz * dz);
      float pitch = (float)(-Mth.atan2(dy, dxz) * (180.0 / Math.PI));
      float yaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
      yaw = Mth.wrapDegrees(yaw);
      pitch = Mth.wrapDegrees(pitch);
      player.setDeltaMovement(0.0, 0.0, 0.0);
      player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), yaw, pitch, false);
   }

   private static double findGround(ServerPlayer player, double x, double centerY, double z) {
      int bx = Mth.floor(x);
      int bz = Mth.floor(z);
      int startY = Mth.floor(centerY) - 1;

      for (int y = startY; y >= startY - 6 && y >= player.level().getMinY(); y--) {
         BlockPos bp = new BlockPos(bx, y, bz);
         BlockState ground = player.level().getBlockState(bp);
         if (!ground.isAir() && ground.isCollisionShapeFullBlock(player.level(), bp)) {
            BlockPos above = bp.above();
            BlockState feet = player.level().getBlockState(above);
            BlockState head = player.level().getBlockState(above.above());
            if (feet.isAir() && head.isAir()) {
               return y + 1;
            }
         }
      }

      return -2.1474836E9F;
   }

   private static boolean isFree(ServerPlayer player, double x, double feetY, double z) {
      int bx = Mth.floor(x);
      int feet = Mth.floor(feetY);
      int bz = Mth.floor(z);

      for (int y = feet; y <= feet + 1; y++) {
         BlockPos bp = new BlockPos(bx, y, bz);
         BlockState st = player.level().getBlockState(bp);
         if (!st.isAir()) {
            return false;
         }
      }

      return true;
   }
}
