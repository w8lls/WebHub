package dev.svvagga.webhub.mixins;

import dev.svvagga.webhub.client.ClientProxy;
import dev.svvagga.webhub.client.TabletAudio;
import dev.svvagga.webhub.client.gui.GuiBrowserLicense;
import dev.svvagga.webhub.client.gui.GuiBrowserOverlay;
import dev.svvagga.webhub.config.ClientConfig;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class TitleBrowserMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void webhub$titleBrowser(long window,int action,KeyEvent key,CallbackInfo ci){
        Minecraft mc=Minecraft.getInstance();
        if(action!=GLFW.GLFW_PRESS || window!=mc.getWindow().handle() || mc.level!=null ||
           !(mc.screen instanceof TitleScreen title) || mc.getOverlay()!=null ||
           !ClientProxy.KEY_BROWSER.matches(key))return;
        TabletAudio.privateMode();
        mc.setScreen(ClientConfig.browserLicenseAccepted ? new GuiBrowserOverlay().fromTitle(title)
                                                        : new GuiBrowserLicense().fromTitle(title));
        ci.cancel();
    }
}
