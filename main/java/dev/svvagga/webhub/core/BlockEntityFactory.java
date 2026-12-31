package dev.svvagga.webhub.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Vanilla's BlockEntityType.BlockEntitySupplier became private; the mod only
 * needs the functional shape, which lives here now.
 */
@FunctionalInterface
public interface BlockEntityFactory<T extends BlockEntity> {
	BlockEntity create(BlockPos pos, BlockState state);
}
