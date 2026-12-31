package dev.svvagga.webhub.controls.builtin;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.controls.ScreenControl;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.BufferUtils;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

@Deprecated
public class ManageRightsAndUpdgradesControl extends ScreenControl {
   public static final Identifier id = Identifier.parse("webhub:mod_rights_upgrades");
   ManageRightsAndUpdgradesControl.ControlType type;
   boolean adding;
   ItemStack toRemove;
   private int friendRights;
   private int otherRights;

   public ManageRightsAndUpdgradesControl(boolean adding, ItemStack toRemove) {
      super(id);
      this.adding = adding;
      this.type = ManageRightsAndUpdgradesControl.ControlType.UPGRADES;
      this.toRemove = toRemove;
   }

   public ManageRightsAndUpdgradesControl(int friendRights, int otherRights) {
      super(id);
      this.type = ManageRightsAndUpdgradesControl.ControlType.RIGHTS;
      this.friendRights = friendRights;
      this.otherRights = otherRights;
   }

   public ManageRightsAndUpdgradesControl(FriendlyByteBuf buf) {
      super(id);
      this.type = ManageRightsAndUpdgradesControl.ControlType.values()[buf.readByte()];
      switch (this.type) {
         case RIGHTS:
            this.friendRights = buf.readInt();
            this.otherRights = buf.readInt();
            break;
         case UPGRADES:
            this.adding = buf.readBoolean();
            this.toRemove = BufferUtils.readItem(buf);
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeByte(this.type.ordinal());
      switch (this.type) {
         case RIGHTS:
            buf.writeInt(this.friendRights);
            buf.writeInt(this.otherRights);
            break;
         case UPGRADES:
            buf.writeBoolean(this.adding);
            BufferUtils.writeItem(buf, this.toRemove);
      }
   }

   @Override
   public void handleServer(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx, Function<Integer, Boolean> permissionChecker) throws MissingPermissionException {
      ServerPlayer player = ctx.getSender();
      switch (this.type) {
         case RIGHTS:
            ScreenData scr = tes.getScreen(side);
            if (scr == null) {
               return;
            }

            int fr = scr.owner != null && scr.owner.uuid.equals(player.getGameProfile().id()) ? this.friendRights : scr.friendRights;
            int or = (scr.rightsFor(player) & 8) == 0 ? scr.otherRights : this.otherRights;
            if (scr.friendRights != fr || scr.otherRights != or) {
               tes.setRights(player, side, fr, or);
            }
            break;
         case UPGRADES:
            this.checkPerms(16, permissionChecker, ctx.getSender());
            if (this.adding) {
               throw new RuntimeException("Cannot add an upgrade from the client");
            }

            tes.removeUpgrade(side, this.toRemove, player);
      }
   }

   @Override
   public void handleClient(BlockPos pos, BlockSide side, ScreenBlockEntity tes, PacketContext ctx) {
      ServerPlayer player = ctx.getSender();
      switch (this.type) {
         case RIGHTS:
            ScreenData scr = tes.getScreen(side);
            int fr = this.friendRights;
            int or = this.otherRights;
            if (scr.friendRights != fr || scr.otherRights != or) {
               tes.setRights(player, side, fr, or);
            }
            break;
         case UPGRADES:
            if (this.adding) {
               tes.addUpgrade(side, this.toRemove, player, true);
            } else {
               tes.removeUpgrade(side, this.toRemove, player);
            }
      }
   }

   public static enum ControlType {
      RIGHTS,
      UPGRADES;
   }
}
