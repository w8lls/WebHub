package dev.svvagga.webhub.mixins;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import dev.svvagga.webhub.client.LaserPointerClient;
import dev.svvagga.webhub.registry.ItemRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Inject(at = @At("HEAD"), method = "onButton", cancellable = true)
    public void prePress(long windowPointer, net.minecraft.client.input.MouseButtonInfo info, int action, CallbackInfo ci) {
        boolean flag = action == 1; // GLFW press
        Minecraft minecraft = Minecraft.getInstance();

        if (Minecraft.getInstance().screen == null) {
            if (
                    minecraft.player != null && minecraft.level != null &&
                            minecraft.player.getItemInHand(InteractionHand.MAIN_HAND).getItem().equals(ItemRegistry.LASER_POINTER.get()) &&
                            (minecraft.hitResult == null || minecraft.hitResult.getType() == HitResult.Type.BLOCK || minecraft.hitResult.getType() == HitResult.Type.MISS)
            ) {
                LaserPointerClient.press(flag, info.button());
                ci.cancel();
            }
        }
    }
}
