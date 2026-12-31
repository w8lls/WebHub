package dev.svvagga.webhub.controls;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.core.MissingPermissionException;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public abstract class ScreenControl {
   private final Identifier id;

   public ScreenControl(Identifier id) {
      this.id = id;
   }

   public abstract void write(FriendlyByteBuf var1);

   public abstract void handleServer(BlockPos var1, BlockSide var2, ScreenBlockEntity var3, PacketContext var4, Function<Integer, Boolean> var5) throws MissingPermissionException;

   public abstract void handleClient(BlockPos var1, BlockSide var2, ScreenBlockEntity var3, PacketContext var4);

   public void checkPerms(int perms, Function<Integer, Boolean> checker, ServerPlayer player) throws MissingPermissionException {
      if (!checker.apply(perms)) {
         throw new MissingPermissionException(perms, Objects.requireNonNull(player));
      }
   }

   public final Identifier getId() {
      return this.id;
   }
}
