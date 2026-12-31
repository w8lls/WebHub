package dev.svvagga.webhub.mixins;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LevelChunk.class})
public abstract class LevelChunkUnloadMixin {
   @Inject(
      method = {"clearAllBlockEntities"},
      at = {@At("HEAD")}
   )
   private void wd$markChunkUnload(CallbackInfo ci) {
      Level lvl = ((LevelChunk)(Object)this).level;
      if (lvl != null && lvl.isClientSide()) {
         for (BlockEntity be : ((ChunkAccess)(Object)this).blockEntities.values()) {
            if (be instanceof ScreenBlockEntity sbe) {
               sbe.markClientChunkUnload();
            }
         }
      }
   }
}
