package dev.svvagga.webhub.sync;

import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.net.*;
import dev.svvagga.webhub.registry.ItemRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import java.net.URI;

/** No sample data. The authenticated sender and recipients are chosen by the server. */
public final class TabletPacket extends Packet {
    public static final int PICTURE=1, AUDIO=2, TURN=4;
    private static final int RANGE=8;
    private record Range(int load,int unload){}
    private static final Range DEFAULT_RANGE=new Range(50,64);
    private static final Map<ServerPlayer,Range> ranges=new WeakHashMap<>();
    public static TabletPacket range(UUID id,int load,int unload){
        return new TabletPacket(id,RANGE,load,"",unload,true);
    }
    public final UUID user;
    public final int flags,radius;
    public final String clip;
    public final double time;
    public final boolean paused;
    public TabletPacket(UUID user,int flags,int radius,String clip,double time,boolean paused){
        this.user=user;this.flags=flags;this.radius=flags==RANGE?radius:Math.clamp(radius,4,16);
        this.clip=clip;this.time=time;this.paused=paused;
    }
    public TabletPacket(FriendlyByteBuf buf){
        this(buf.readUUID(),buf.readUnsignedByte(),buf.readUnsignedByte(),buf.readUtf(768),buf.readDouble(),buf.readBoolean());
    }
    @Override public void write(FriendlyByteBuf b) {
        b.writeUUID(user);b.writeByte(flags);b.writeByte(radius);b.writeUtf(clip,768);b.writeDouble(time);b.writeBoolean(paused);
    }
    public static boolean allowed(String clip){
        if(clip.matches("vk:-?[0-9]{1,12}_[0-9]{1,12}"))return true;
        if(clip.matches("y[ts]:[A-Za-z0-9_-]{11}"))return true;
        if(clip.length()>768 || !clip.matches("https://[a-zA-Z0-9.-]+/[a-zA-Z0-9_./-]+[.](webm|mp4|ogv)"))return false;
        try{
            URI uri=URI.create(clip);
            String host=uri.getHost();
            return host!=null && host.matches(".+[.][A-Za-z]{2,}") && !host.endsWith(".local")
                && !host.endsWith(".localhost") && uri.normalize().equals(uri);
        }catch(IllegalArgumentException ex){return false;}
    }
    @Override public void handle(PacketContext ctx){
        // The range request uses the two numeric fields, never a caller-supplied recipient.
        if(flags==RANGE){
            if(ctx.isClientSide() || !clip.isEmpty() || radius<16 || radius>80 ||
                    !Double.isFinite(time) || time<=radius || time>96 || time!=(int)time)return;
            ctx.enqueueWork(()->{
                var viewer=ctx.getSender();
                if(viewer!=null)ranges.put(viewer,new Range(radius,(int)time));
            });
            ctx.setPacketHandled(true);return;
        }
        if(flags>7 || !Double.isFinite(time) || time<0 || time>31536000)return;
        if(flags==0 || flags==TURN){
            if(!clip.isEmpty() || time!=0 || !paused)return;
        }else if((flags&3)!=3 || !allowed(clip) || WebHub.isSiteBlacklisted(url()))return;
        ctx.enqueueWork(()->{
            if(ctx.isClientSide())WebHub.PROXY.tabletSound(this);
            else accept(ctx.getSender());
        });
        ctx.setPacketHandled(true);
    }
    public boolean youtube(){return clip.startsWith("yt:")||clip.startsWith("ys:");}
    public static String shortId(String url){
        if(url==null)return null;
        var match=java.util.regex.Pattern.compile("^https://(?:www[.]|m[.])?youtube[.]com/shorts/([A-Za-z0-9_-]{11})(?:[?#].*)?$").matcher(url);
        return match.matches()?"ys:"+match.group(1):null;
    }
    public String url(){return clip.startsWith("ys:")?"https://www.youtube.com/shorts/"+clip.substring(3):clip.startsWith("vk:")?"https://vkvideo.ru/video"+clip.substring(3):youtube()?"https://www.youtube.com/watch?v="+clip.substring(3):clip;}
    public static TabletPacket off(UUID id){return new TabletPacket(id,0,4,"",0,true);}
    private static final Map<ServerPlayer,Feed> live=new HashMap<>();
    private static final Map<ServerPlayer,Long> limits=new WeakHashMap<>();
    public static boolean carried(net.minecraft.world.entity.player.Player p){
        if(p==null || !p.isAlive() || p.isRemoved() || p.isSpectator())return false;
        if(p.getOffhandItem().is(ItemRegistry.TABLET.get()))return true;
        for(int i=0;i<9;i++)if(p.getInventory().getItem(i).is(ItemRegistry.TABLET.get()))return true;
        return false;
    }
    private static final class Feed {
        TabletPacket last;
        int silentTicks;
        final Set<ServerPlayer> viewers=new HashSet<>();
        void clear(UUID user){
            for(var other:viewers)if(!other.isRemoved())WDNetworkRegistry.sendToPlayer(off(user),other);
            viewers.clear();
        }
    }
    private void accept(ServerPlayer sender) {
        if(sender==null)return;
        var id=sender.getUUID();
        if(flags==0 || !carried(sender)){
            Feed old=live.remove(sender);
            if(old!=null)old.clear(id);
            return;
        }
        long now=System.nanoTime();
        if(now-limits.getOrDefault(sender,0L)<75_000_000L)return;
        limits.put(sender,now);
        Feed f=live.computeIfAbsent(sender,k->new Feed());
        f.last=new TabletPacket(id,flags,radius,clip,time,paused);
        f.silentTicks=0;
        f.viewers.removeIf(q->{
            int limit=clip.isEmpty()?radius:ranges.getOrDefault(q,DEFAULT_RANGE).unload();
            if(q.isRemoved() || q.level()!=sender.level() || q.distanceToSqr(sender)>limit*limit){
                if(!q.isRemoved())WDNetworkRegistry.sendToPlayer(off(id),q);
                return true;
            }
            return false;
        });
        for(var other:sender.level().players()){
            if(other==sender || other.isRemoved())continue;
            int load=clip.isEmpty()?radius:ranges.getOrDefault(other,DEFAULT_RANGE).load();
            if(!f.viewers.contains(other) && other.distanceToSqr(sender)>load*load)continue;
            f.viewers.add(other);
            WDNetworkRegistry.sendToPlayer(f.last,other);
        }
    }
    public static void tick(){
        live.entrySet().removeIf(entry->{
            var p=entry.getKey();
            if(carried(p) && ++entry.getValue().silentTicks<160)return false;
            entry.getValue().clear(p.getUUID());return true;
        });
    }
    public static void clear(){live.clear();limits.clear();ranges.clear();}
}
