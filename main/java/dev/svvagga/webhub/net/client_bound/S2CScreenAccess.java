package dev.svvagga.webhub.net.client_bound;

import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import java.util.WeakHashMap;

public final class S2CScreenAccess extends Packet {
    private static final WeakHashMap<ServerPlayer,Boolean> sent = new WeakHashMap<>();
    private final boolean manage;
    private S2CScreenAccess(boolean manage){this.manage=manage;}
    public S2CScreenAccess(FriendlyByteBuf buf){this(buf.readBoolean());}
    @Override public void write(FriendlyByteBuf buf){buf.writeBoolean(manage);}
    @Override public void handle(PacketContext ctx){
        if(!checkClient(ctx))return;
        ctx.enqueueWork(()->ScreenData.clientManage=manage);
        ctx.setPacketHandled(true);
    }
    public static void refresh(ServerPlayer player){
        boolean allowed=ScreenData.canControl(player);
        Boolean old=sent.put(player,allowed);
        if(old==null || old!=allowed){
            if(!allowed)dev.svvagga.webhub.sync.MediaPacket.clearKeyboardUsers(player);
            WDNetworkRegistry.sendToPlayer(new S2CScreenAccess(allowed),player);
        }
    }
}
