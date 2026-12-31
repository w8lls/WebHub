package dev.svvagga.webhub.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge called BlockEntity#onChunkUnloaded() when the chunk unloaded; vanilla
 * removes the block entity through Level#removeBlockEntity.
 */
@Mixin(Level.class)
public class LevelRemoveBlockEntityMixin {
	@Inject(method = "removeBlockEntity", at = @At("HEAD"))
	public void wd$onRemoveBlockEntity(BlockPos pos, CallbackInfo ci) {
		Level self = (Level) (Object) this;
		if (self.isClientSide()) {
			BlockEntity be = self.getBlockEntity(pos);
			if (be instanceof dev.svvagga.webhub.entity.ScreenBlockEntity sbe)
				sbe.onChunkUnloaded();
		}
	}
}
