package dev.svvagga.webhub.mixins;

import dev.svvagga.webhub.client.OverlayBrowser;
import dev.svvagga.webhub.item.Tablet;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class PadDropMixin {
    @Unique private boolean webhub$droppingPad;
    @Inject(method="drop",at=@At("HEAD"))
    private void webhub$beforeDrop(boolean all,CallbackInfoReturnable<Boolean> ci){
        webhub$droppingPad=((LocalPlayer)(Object)this).getMainHandItem().getItem() instanceof Tablet;
    }
    @Inject(method="drop",at=@At("RETURN"))
    private void webhub$afterDrop(boolean all,CallbackInfoReturnable<Boolean> ci){
        if(webhub$droppingPad && ci.getReturnValueZ())OverlayBrowser.PAD.shutdown();
    }
}
