/*
 * WebHub - exclusive keyboard session packets.
 * The keyboard GUI heartbeats while open and releases when closed, so only
 * one player per screen side can type at the same time.
 */

package dev.svvagga.webhub.net.server_bound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.entity.KeyboardSessions;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class C2SMessageKbSession extends Packet {
    public static final int OP_HEARTBEAT = 0;
    public static final int OP_RELEASE = 1;

    private BlockPos pos;
    private int sideOrd;
    private int op;

    public C2SMessageKbSession() {
    }

    public C2SMessageKbSession(BlockPos pos, BlockSide side, int op) {
        this.pos = pos;
        this.sideOrd = side.ordinal();
        this.op = op;
    }

    public C2SMessageKbSession(FriendlyByteBuf buf) {
        super(buf);
        pos = buf.readBlockPos();
        sideOrd = buf.readVarInt();
        op = buf.readByte();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(sideOrd);
        buf.writeByte(op);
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

            switch (op) {
                case OP_HEARTBEAT -> KeyboardSessions.heartbeat(pos, side, player.getGameProfile().id());
                case OP_RELEASE -> KeyboardSessions.release(pos, side, player.getGameProfile().id());
            }
        });
        ctx.setPacketHandled(true);
    }
}
