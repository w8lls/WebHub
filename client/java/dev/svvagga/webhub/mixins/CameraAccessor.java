package dev.svvagga.webhub.mixins;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes Camera#setRotation and Camera#setPosition (protected) for the
 * beta-22 camera-to-screen fit.
 */
@Mixin(Camera.class)
public interface CameraAccessor {

    @Invoker("setRotation")
    void wd$setRotation(float yaw, float pitch);

    @Invoker("setPosition")
    void wd$setPosition(Vec3 pos);
}
