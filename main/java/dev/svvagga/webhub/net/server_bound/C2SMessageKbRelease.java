/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-18: tells the server that the sender closed the keyboard GUI, so the
 * 1-player keyboard slot of the screen side is released. The server also
 * auto-expires slots (disconnect / death / walked away), this packet is
 * just the clean, instant path when the player simply exits the mode.
 */

package dev.svvagga.webhub.net.server_bound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class C2SMessageKbRelease extends Packet {
    private BlockPos pos;
    private int sideOrd;

    public C2SMessageKbRelease() {
    }

    public C2SMessageKbRelease(ScreenBlockEntity tes, BlockSide side) {
        pos = tes.getBlockPos();
        sideOrd = side.ordinal();
    }

    public C2SMessageKbRelease(FriendlyByteBuf buf) {
        super(buf);
        pos = buf.readBlockPos();
        sideOrd = buf.readVarInt();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(sideOrd);
    }

    @Override
    public void handle(PacketContext ctx) {
        if (!checkServer(ctx))
            return;

        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null || pos == null)
                return;

            BlockSide side = BlockSide.fromInt(sideOrd);
            if (side == null)
                return;

            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof ScreenBlockEntity tes)
                tes.releaseKeyboardUser(side, player);
        });
        ctx.setPacketHandled(true);
    }
}
