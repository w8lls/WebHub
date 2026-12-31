package dev.svvagga.webhub.mixins;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.svvagga.webhub.client.renderers.MinePadRenderer;
import dev.svvagga.webhub.item.Tablet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class ThirdPadMixin {
    @Inject(method="submitArmWithItem",at=@At("HEAD"),cancellable=true)
    @SuppressWarnings({"rawtypes","unchecked"})
    private void webhub$pad(ArmedEntityRenderState state,ItemStackRenderState itemState,ItemStack stack,HumanoidArm arm,PoseStack ps,SubmitNodeCollector out,int light,CallbackInfo ci){
        if(!(state instanceof AvatarRenderState avatar))return;
        if(!(avatar.rightHandItemStack.getItem() instanceof Tablet) && !(avatar.leftHandItemStack.getItem() instanceof Tablet))return;
        if(!(((ItemInHandLayer)(Object)this).getParentModel() instanceof net.minecraft.client.model.player.PlayerModel model))return;
        var level=Minecraft.getInstance().level;
        if(level==null || !(level.getEntity(avatar.id) instanceof Player user))return;
        // A two-handed grip has one physical body, even if both slots hold tablets.
        if(!(stack.getItem() instanceof Tablet) || (arm==HumanoidArm.LEFT && avatar.rightHandItemStack.getItem() instanceof Tablet)){
            ci.cancel();return;
        }
        ps.pushPose();
        MinePadRenderer.held(ps,out,light,user,model);
        ps.popPose();
        ci.cancel();
    }
}
