package dev.svvagga.webhub;

import net.fabricmc.api.ModInitializer;

public class WebHubFabric implements ModInitializer {
   public void onInitialize() {
      new WebHub().init();
      // Vanilla bypasses block use while sneaking with an item in either hand.
      net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,world,hand,hit) -> {
         if (hand==net.minecraft.world.InteractionHand.MAIN_HAND && player.isShiftKeyDown()
               && !player.isSpectator() && world.getBlockState(hit.getBlockPos()).getBlock() instanceof dev.svvagga.webhub.block.ScreenBlock
               && !(player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem))
            return dev.svvagga.webhub.block.ScreenBlock.handleScreenClickStatic(world,hit.getBlockPos(),player,hit,null,false);
         return net.minecraft.world.InteractionResult.PASS;
      });
      net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register(
            (level, player, pos, state, entity) ->
                  !(state.getBlock() instanceof dev.svvagga.webhub.block.ScreenBlock) || (player.isCreative() && dev.svvagga.webhub.entity.ScreenData.canControl(player)));
   }
}
