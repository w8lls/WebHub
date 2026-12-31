package dev.svvagga.webhub.mixins;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import dev.svvagga.webhub.client.gui.camera.KeyboardCamera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * beta-22 "camera to screen" fit: while the keyboard GUI is bound to a
 * screen, KeyboardCamera#overrideCamera moves the RENDER camera onto a point
 * perpendicular to the screen face at a distance computed from the monitor
 * scale and the player FOV, so the screen fills the view exactly. The player
 * body never moves (client-only camera, server-neutral).
 *
 * Injected in Camera#update right BEFORE prepareCullFrustum: alignWithEntity
 * has already run (so we can override its result) and the frustum is built
 * AFTER us from our position and rotation, so chunk culling stays correct
 * even with the camera detached from the player. Also touches setPosition +
 * setRotation through the accessor - both matrix caches are invalidated by
 * setRotation internally.
 */
@Mixin(Camera.class)
public class CameraMixin {

    @Inject(
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;prepareCullFrustum(Lorg/joml/Matrix4fc;Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)V",
                    shift = At.Shift.BEFORE
            ),
            method = "update(Lnet/minecraft/client/DeltaTracker;)V"
    )
    private void wd$cameraToScreen(DeltaTracker deltaTracker, CallbackInfo ci) {
        try {
            KeyboardCamera.overrideCamera((Camera) (Object) this);
        } catch (Throwable t) {
            // never let a camera override kill the frame
        }
    }
}
