package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class ModifyFriendListControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:mod_friend_list");
   boolean adding;
   NameUUIDPair friend;

   public ModifyFriendListControl(NameUUIDPair pair, boolean adding) {
      super(id);
      this.adding = adding;
      this.friend = pair;
   }

   public ModifyFriendListControl(FriendlyByteBuf buf) {
      super(id);
      this.adding = buf.readBoolean();
      this.friend = new NameUUIDPair(buf);
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.adding);
      this.friend.writeTo(buf);
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      ServerPlayer player = ctx.getSender();
      this.checkPerms(4, permissionChecker, ctx.getSender());
      if (this.adding) {
         tes.addFriend(player, side, this.friend);
      } else {
         tes.removeFriend(player, side, this.friend);
      }
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      Log.warning("Ignoring ModifyFriendListControl on client side", new Object[0]);
   }
}
