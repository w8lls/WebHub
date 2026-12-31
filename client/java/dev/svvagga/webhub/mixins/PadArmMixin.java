package dev.svvagga.webhub.mixins;

import dev.svvagga.webhub.item.Tablet;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class PadArmMixin {
    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",at=@At("TAIL"))
    private void webhub$grip(AvatarRenderState state,CallbackInfo ci){
        var model=(PlayerModel)(Object)this;
        if(!(state.rightHandItemStack.getItem() instanceof Tablet) && !(state.leftHandItemStack.getItem() instanceof Tablet))return;
        var level=net.minecraft.client.Minecraft.getInstance().level;
        if(level==null || !(level.getEntity(state.id) instanceof net.minecraft.world.entity.player.Player user))return;
        float amount=dev.svvagga.webhub.client.renderers.MinePadRenderer.turn(user);
        float lift=(float)Math.toRadians(-65-14*amount);
        model.rightArm.xRot=model.leftArm.xRot=lift;
        // Move the fists to the rim, clear of the active pixels.
        model.rightArm.yRot=(float)Math.toRadians(10);
        model.leftArm.yRot=-model.rightArm.yRot;
        model.rightArm.zRot=model.leftArm.zRot=0;
    }
}
