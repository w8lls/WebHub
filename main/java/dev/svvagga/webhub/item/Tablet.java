package dev.svvagga.webhub.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import dev.svvagga.webhub.WebHub;

public final class Tablet extends Item {
    public Tablet(Properties properties) { super(properties); }
    @Override public InteractionResult use(Level world, Player user, InteractionHand hand) {
        if (world.isClientSide()) WebHub.PROXY.openTablet(user.isShiftKeyDown());
        return InteractionResult.SUCCESS;
    }
}
