package dev.svvagga.webhub.mixins;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.svvagga.webhub.client.ClientProxy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Gui.class})
public class CrosshairMixin {
   @Inject(
      method = {"extractCrosshair"},
      at = {@At("HEAD")},
      cancellable = true
   )
   public void hideCrosshair(GuiGraphicsExtractor gg, DeltaTracker deltaTracker, CallbackInfo ci) {
      if (ClientProxy.hideCrosshair) {
         ci.cancel();
      }
   }
}
