package dev.svvagga.webhub.mixins;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge called BlockEntity#onLoad() when a block entity entered a level; the
 * vanilla hook is BlockEntity#setLevel.
 */
@Mixin(BlockEntity.class)
public class BlockEntitySetLevelMixin {
	@Inject(method = "setLevel", at = @At("TAIL"))
	public void wd$onSetLevel(Level level, CallbackInfo ci) {
		if (level != null && level.isClientSide() && (Object) this instanceof dev.svvagga.webhub.entity.ScreenBlockEntity sbe)
			sbe.onLoad();
	}
}
