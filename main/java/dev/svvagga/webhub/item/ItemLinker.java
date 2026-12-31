/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.item;

import dev.svvagga.webhub.utilities.ItemNBT;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.core.IPeripheral;
import dev.svvagga.webhub.core.ScreenRights;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.serialization.Util;
import dev.svvagga.webhub.utilities.math.Vector3i;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ItemLinker extends Item implements WDItem {
    public ItemLinker(Properties properties) {
        super(properties
                        .stacksTo(1)
//            .tab(WebHub.CREATIVE_TAB)
        );
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide())
            return InteractionResult.SUCCESS;

        if (!ScreenData.canControl(context.getPlayer())) return InteractionResult.CONSUME;
        ItemStack stack = context.getPlayer().getItemInHand(context.getHand());
        CompoundTag tag = ItemNBT.getTag(stack);

        if (tag != null) {
            if (tag.contains("ScreenX") && tag.contains("ScreenY") && tag.contains("ScreenZ") && tag.contains("ScreenSide")) {
                BlockState state = context.getLevel().getBlockState(context.getClickedPos());
                IPeripheral target;

                if (state.getBlock() instanceof IPeripheral)
                    target = (IPeripheral) state.getBlock();
                else {
                    BlockEntity te = context.getLevel().getBlockEntity(context.getClickedPos());
                    if (te == null || !(te instanceof IPeripheral)) {
                        if (context.getPlayer().isShiftKeyDown()) {
                            Util.toast(context.getPlayer(), ChatFormatting.GOLD, "linkAbort");
                            ItemNBT.setTag(stack, null);
                        } else
                            Util.toast(context.getPlayer(), "peripheral");

                        return InteractionResult.SUCCESS;
                    }

                    target = (IPeripheral) te;
                }

                Vector3i tePos = new Vector3i(tag.getIntOr("ScreenX", 0), tag.getIntOr("ScreenY", 0), tag.getIntOr("ScreenZ", 0));
                BlockSide scrSide = BlockSide.values()[tag.getByteOr("ScreenSide", (byte) 0)];

                if (target.connect(context.getLevel(), context.getClickedPos(), state, tePos, scrSide)) {
                    Util.toast(context.getPlayer(), ChatFormatting.AQUA, "linked");
                    // beta-18: advancements removed (admin-only mod)
                } else
                    Util.toast(context.getPlayer(), "linkError");

                ItemNBT.setTag(stack, null);
                return InteractionResult.SUCCESS;
            }
        }

        if (!(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ScreenBlock)) {
            Util.toast(context.getPlayer(), "notAScreen");
            return InteractionResult.SUCCESS;
        }

        Vector3i pos = new Vector3i(context.getClickedPos());
        BlockSide side = BlockSide.values()[context.getClickedFace().ordinal()];
        Multiblock.findOrigin(context.getLevel(), pos, side, null);

        BlockEntity te = context.getLevel().getBlockEntity(pos.toBlock());
        if (te == null || !(te instanceof ScreenBlockEntity)) {
            Util.toast(context.getPlayer(), "turnOn");
            return InteractionResult.SUCCESS;
        }

        ScreenData scr = ((ScreenBlockEntity) te).getScreen(side);
        if(scr == null)
            Util.toast(context.getPlayer(), "turnOn");
        else if ((scr.rightsFor(context.getPlayer()) & ScreenRights.MANAGE_UPGRADES) == 0)
            Util.toast(context.getPlayer(), "restrictions");
        else {
            tag = new CompoundTag();
            tag.putInt("ScreenX", pos.x);
            tag.putInt("ScreenY", pos.y);
            tag.putInt("ScreenZ", pos.z);
            tag.putByte("ScreenSide", (byte) side.ordinal());

            ItemNBT.setTag(stack, tag);
            Util.toast(context.getPlayer(), ChatFormatting.AQUA, "screenSet2");
        }

        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public String getWikiName(@NotNull ItemStack is) {
        return is.getItem().getName(is).getString();
    }
}
