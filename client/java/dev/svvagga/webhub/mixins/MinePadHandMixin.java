/*
 * Hand selection and crouch pose adapted from the Forge MinePad renderer.
 * Copyright (C) 2018 BARBOTIN Nicolas. See LICENSE_webdisplays.txt.
 */
package dev.svvagga.webhub.mixins;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.item.Tablet;
import dev.svvagga.webhub.client.renderers.MinePadRenderer;
import dev.svvagga.webhub.config.ClientConfig;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class MinePadHandMixin {
    @Inject(method="renderArmWithItem",at=@At("HEAD"),cancellable=true)
    private void webhub$render(AbstractClientPlayer player,float partial,float pitch,InteractionHand hand,float swing,
        ItemStack stack,float equip,PoseStack pose,SubmitNodeCollector out,int light,CallbackInfo ci){
        boolean mainPad=player.getMainHandItem().getItem() instanceof Tablet;
        boolean offPad=player.getOffhandItem().getItem() instanceof Tablet;
        if(!mainPad&&!offPad)return;
        ci.cancel();
        if((hand==InteractionHand.MAIN_HAND)!=mainPad)return;
        MinePadRenderer.submit(pose,out,player,equip,swing,light);
    }
}
