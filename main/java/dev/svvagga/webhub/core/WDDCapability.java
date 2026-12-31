package dev.svvagga.webhub.core;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public class WDDCapability {
   public static final AttachmentType<Boolean> FIRST_RUN =
      AttachmentRegistry.<Boolean>builder()
         .persistent(Codec.BOOL)
         .copyOnDeath()
         .initializer(() -> true)
         .buildAndRegister(Identifier.fromNamespaceAndPath("webhub", "first_run"));

   public static void touch() {
      if (FIRST_RUN == null) {
         throw new IllegalStateException("WDDCapability.FIRST_RUN failed to register");
      }
   }

   public static boolean isFirstRun(Player ply) {
      return (Boolean)ply.getAttachedOrElse(FIRST_RUN, true);
   }

   public static void clearFirstRun(Player ply) {
      ply.setAttached(FIRST_RUN, false);
   }
}
