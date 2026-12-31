package dev.svvagga.webhub.mixins;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.svvagga.webhub.client.ClientProxy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Gui.class})
public class OverlayMixin {
   @Inject(
      at = {@At("TAIL")},
      method = {"extractCameraOverlays"}
   )
   public void preDrawCrosshair(GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.options != null) {
         dev.svvagga.webhub.client.renderers.MinePadRenderer.preview(guiGraphics);
         ClientProxy.renderCrosshair(minecraft.options, guiGraphics.guiWidth(), guiGraphics.guiHeight(), 0, guiGraphics);
      }
   }
}
