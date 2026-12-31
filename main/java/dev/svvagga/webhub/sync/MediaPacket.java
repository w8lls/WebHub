package dev.svvagga.webhub.sync;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.*;
import dev.svvagga.webhub.utilities.data.BlockSide;

/** Bidirectional control packet. Clients request or propose, only servers send snapshots. */
public final class MediaPacket extends Packet {
    public static final int REQUEST=0, INITIAL=1, CHANGE=2, SNAPSHOT=3, RESYNC=4, RESTORE=5, LAYOUT=6;
    static final Set<ScreenBlockEntity> screens = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final Map<ServerPlayer,Long> requests = new WeakHashMap<>();
    public static void register(ScreenBlockEntity screen) { screens.add(screen); }
    public static void unregister(ScreenBlockEntity screen) { screens.remove(screen); }
    public static void clear() { screens.clear(); requests.clear(); }
    public static void clearKeyboardUsers(ServerPlayer player) {
        requests.remove(player);
        for (var screen : screens) screen.releaseKeyboardUsers(player);
    }

    public final int kind;
    public final BlockPos pos;
    public final BlockSide side;
    public final String url;
    public final double seconds;
    public final boolean paused, expanded;
    public final long stamp, echo, revision;

    public MediaPacket(int kind, BlockPos pos, BlockSide side, String url, double time, boolean paused) {
        this(kind,pos,side,url,time,paused,false,System.nanoTime(),0,0);
    }
    public MediaPacket(int kind, BlockPos pos, BlockSide side, String url, double time, boolean paused,
                       boolean expanded, long stamp, long echo, long revision) {
        this.stamp=stamp; this.echo=echo; this.expanded=expanded; this.revision=revision;
        this.kind=kind; this.pos=pos; this.side=side; this.url=url; this.seconds=time; this.paused=paused;
    }
    public MediaPacket(FriendlyByteBuf buf) {
        this(buf.readUnsignedByte(), buf.readBlockPos(), BlockSide.fromInt(buf.readUnsignedByte()),
                buf.readUtf(8192), buf.readDouble(), buf.readBoolean(),buf.readBoolean(),buf.readLong(),buf.readLong(),buf.readLong());
    }
    @Override public void write(FriendlyByteBuf buf) {
        buf.writeByte(kind); buf.writeBlockPos(pos); buf.writeByte(side.ordinal());
        buf.writeUtf(url.isEmpty()?"":dev.svvagga.webhub.utilities.serialization.Util.publicAddress(url),8192).writeDouble(seconds).writeBoolean(paused)
                .writeBoolean(expanded).writeLong(stamp).writeLong(echo).writeLong(revision);
    }
    @Override public void handle(PacketContext ctx) {
        if (side == null || !Double.isFinite(seconds) || seconds > 31536000 || seconds < 0) return;
        if (ctx.isClientSide()) {
            if (kind == SNAPSHOT || kind == RESTORE || kind==LAYOUT) ctx.enqueueWork(() -> WebHub.PROXY.receiveMedia(this));
        } else if (kind <= CHANGE || kind==RESYNC || kind==LAYOUT) ctx.enqueueWork(() -> accept(ctx.getSender()));
        ctx.setPacketHandled(true);
    }

    private void accept(ServerPlayer sender) {
        if (sender == null || !sender.level().hasChunkAt(pos)) return;
        double r = kind == REQUEST ? 160 : CommonConfig.Sync.watchRange;
        if (sender.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)>r*r) return;
        if (!(sender.level().getBlockEntity(pos) instanceof ScreenBlockEntity be)) return;
        var screen=be.getScreen(side);
        if (screen == null || screen.url==null || screen.url.length()>8192) return;
        if(kind!=REQUEST && !dev.svvagga.webhub.entity.ScreenData.canControl(sender))return;
        if(!url.equals(screen.url) && !(kind==RESYNC && url.isEmpty()))return;
        Playback state=screen.playback;
        long now=System.nanoTime();
        // Token bucket per connection, permitting an initial burst on entering a room.
        long next = Math.max(requests.getOrDefault(sender,now), now);
        if (next-now > 1_000_000_000L) return;
        requests.put(sender,next+25_000_000L);
        if(!screen.syncGroup.isEmpty() && ScreenGroups.refresh(be,screen))return;
        if(kind==RESYNC){
            if(url.isEmpty() && state.lastResync!=0 && now-state.lastResync<500_000_000L)return;
            state.lastResync=now;
        }
        // An empty RESYNC is only a request to re-send the server snapshot.
        boolean capture=kind==RESYNC && !url.isEmpty() && url.equals(screen.url);
        boolean write=capture || kind==LAYOUT || kind==CHANGE || kind==INITIAL && state.position()<0;
        if(write){
            if(kind!=LAYOUT || state.position()<0)state.set(seconds,paused);
            state.expanded=expanded;
            state.revision++;
            state.lastChange=now;
            be.setChanged();
        }
        if(state.position()<0 && kind!=RESYNC)return;
        if(write || kind==RESYNC){
            if(write)ScreenGroups.publish(be,screen);
            for(var viewer:net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(be))
                reply(viewer,state,screen.url,viewer==sender);
        }else reply(sender,state,screen.url,true);
    }
    private void reply(ServerPlayer viewer,Playback state,String source,boolean direct){
        long sampled=System.nanoTime();
        var snapshot=new MediaPacket(kind==RESYNC?RESTORE:kind==LAYOUT?LAYOUT:SNAPSHOT,pos,side,source,
                Math.max(0,state.position()),state.paused,state.expanded,sampled,direct?stamp:0,state.revision);
        WDNetworkRegistry.sendToPlayer(snapshot,viewer);
    }
}
