package dev.svvagga.webhub.client;

import dev.svvagga.webhub.sync.TabletPacket;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.utilities.browser.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import java.util.*;

/** Bounded nearest-first decoder cache with separate preload, eviction and presentation radii. */
public final class TabletViews {
    private static final Map<UUID,TabletViews> feeds=new HashMap<>();
    private static Object connection;
    private static int sentRange;
    private static long nextRange;
    private TabletPacket state;
    private double distance;
    private boolean nearby;
    private long prewarmUntil;
    private long received,drawn,lastSync;
    private int silentTicks;
    private boolean stale(long now){return now-received>3_000_000_000L;}
    private WDClientBrowser browser;
    private void close(){
        if(browser!=null){
            SpatialSound.forget(browser.getCefBrowser());
            browser.close(true);browser=null;drawn=lastSync=0;nearby=false;
        }
    }
    public static void clear(){feeds.values().forEach(TabletViews::close);feeds.clear();connection=null;sentRange=0;nextRange=0;}
    public static void receive(TabletPacket p){
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.player.getUUID().equals(p.user))return;
        if(p.flags==0){
            var old=feeds.remove(p.user);
            if(old!=null)old.close();
            return;
        }
        var f=feeds.computeIfAbsent(p.user,k->new TabletViews());
        if(f.state!=null && !f.state.clip.equals(p.clip))f.close();
        f.state=p;
        f.received=System.nanoTime();f.silentTicks=0;
        if((p.flags&1)==0)f.drawn=0;
        if(f.browser!=null && (p.flags&2)==0)SpatialSound.silence(f.browser.getCefBrowser());
    }
    public static boolean showing(Player user){
        var f=feeds.get(user.getUUID());
        var viewer=Minecraft.getInstance().player;
        return f!=null && viewer!=null && (f.state.flags&TabletPacket.TURN)!=0 &&
                user.distanceToSqr(viewer)<=f.state.radius*f.state.radius;
    }
    public static WDClientBrowser visible(Player user){
        var f=feeds.get(user.getUUID());
        if(f==null || f.stale(System.nanoTime()) || f.state.clip.isEmpty() || Minecraft.getInstance().screen instanceof dev.svvagga.webhub.client.gui.GuiBrowserOverlay || (f.state.flags&1)==0 || user.distanceToSqr(Minecraft.getInstance().player)>f.state.radius*f.state.radius)return null;
        f.drawn=System.nanoTime();
        if(f.browser!=null && f.state.youtube() && !matches(f))return null;
        return f.browser;
    }
    private static boolean matches(TabletViews f){
        String address=f.browser.getURL(),url="https://www.youtube.com/watch?v="+f.state.clip.substring(3);
        if(("ys:"+f.state.clip.substring(3)).equals(TabletPacket.shortId(address)))return true;
        return address!=null && (address.equals(url)||address.startsWith(url+"&")||address.startsWith(url+"#"));
    }
    private long redirectAfter;
    public static void pump(){
        long now=System.nanoTime();
        for(var f:feeds.values())if(f.browser!=null && f.drawn!=0 && now-f.drawn<400000000L)f.browser.pump();
    }
    private static void sendRanges(Minecraft mc,long now){
        Object current=mc.getConnection();
        if(current==null || mc.player==null)return;
        if(connection!=current){connection=current;sentRange=0;nextRange=0;}
        ClientConfig.normalizeTablets();
        int load=ClientConfig.tabletPreload,unload=ClientConfig.tabletUnload;
        int code=(load<<8)|unload;
        if(code!=sentRange && now>=nextRange){
            WDNetworkRegistry.INSTANCE.sendToServer(TabletPacket.range(mc.player.getUUID(),load,unload));
            sentRange=code;nextRange=now+300_000_000L;
        }
    }
    private double priority(){
        // Nearby visible/audible tablets outrank prefetch. Two blocks of preference
        // for an existing decoder prevent churn when two owners walk side by side.
        return (distance<=state.radius*state.radius?0:128)+Math.sqrt(distance)-(browser!=null?2:0);
    }
    static void tick(Minecraft mc){
        long now=System.nanoTime();
        sendRanges(mc,now);
        if(feeds.isEmpty())return;
        var candidates=new ArrayList<TabletViews>();
        feeds.values().removeIf(f->{
            var p=f.state;
            var user=mc.level==null?null:mc.level.getPlayerByUUID(p.user);
            if(user==null || mc.player==null || user.isRemoved() || !user.isAlive() ||
                    ++f.silentTicks>=180){
                f.close();return true;
            }
            f.distance=user.distanceToSqr(mc.player);
            int unload=ClientConfig.tabletUnload;
            if(f.distance>unload*unload){f.close();return true;}
            int load=ClientConfig.tabletPreload;
            if(!p.clip.isEmpty() && (f.browser!=null || f.distance<=load*load))candidates.add(f);
            return false;
        });
        candidates.sort(Comparator.comparingDouble(TabletViews::priority));
        int count=Math.min(ClientConfig.tabletLimit,candidates.size());
        for(int i=count;i<candidates.size();i++)candidates.get(i).close();
        for(int i=0;i<count;i++){
            var f=candidates.get(i);
            var p=f.state;
            var user=mc.level.getPlayerByUUID(p.user);
            if(user==null){f.close();continue;}
            // A brief network or server stall silences the feed without throwing away its decoder.
            if(f.stale(now)){
                if(f.browser!=null)SpatialSound.silence(f.browser.getCefBrowser());
                continue;
            }
            boolean inRange=f.distance<=p.radius*p.radius;
            boolean audio=inRange && (p.flags&TabletPacket.AUDIO)!=0;
            if(inRange!=f.nearby){f.nearby=inRange;f.lastSync=0;}
            if(f.browser==null){
                f.browser=WDBrowsers.createBrowser((p.youtube()||p.clip.startsWith("vk:"))?p.url():"mod://webhub/player.html",false,true);
                if(f.browser==null)continue;
                f.browser.resize(960,540);
                f.prewarmUntil=now+5_000_000_000L;
                f.lastSync=f.received-1;f.redirectAfter=now+3_000_000_000L;
            }
            var b=f.browser;
            // Warm up rasterization before entering the visible radius. Keep the last
            // texture through a retreat. Hidden Chromium continues the media clock.
            if(f.distance<=(p.radius+6)*(p.radius+6) || now<f.prewarmUntil || !b.hasPaintedFrame()){
                b.showToChromium();b.markRendered();b.tabletDistance(f.distance);
            }else b.hideFromChromium();
            if(p.youtube()&&!matches(f)){
                SpatialSound.silence(b.getCefBrowser());
                // A SPA next-video navigation must never become the new source.
                String url=b.getURL();
                if(now>=f.redirectAfter && url!=null && (url.startsWith("https://www.youtube.com/watch?") || TabletPacket.shortId(url)!=null)){
                    b.loadURL(p.url());
                    f.redirectAfter=now+3_000_000_000L;
                }
                continue;
            }
            SpatialSound.remote(b,user.getEyePosition(),p.radius,audio);
            if(f.lastSync!=f.received){
                f.lastSync=f.received;
                double target=p.time+(p.paused?0:(now-f.received)/1e9);
                String init=(p.youtube()||p.clip.startsWith("vk:"))?PRESENT:"if(!v.src)v.src='"+p.clip+"';";
                b.runJS(FOLLOW.replace("MEDIA_INIT",init)
                        .replace("EXPECTED_ID",p.youtube()?p.clip.substring(3):"")
                        .replace("IS_SHORT",String.valueOf(p.clip.startsWith("ys:")))
                        .replace("IS_MUTED",String.valueOf(!audio))
                        .replace("IS_PAUSED",String.valueOf(p.paused))
                        .replace("POSITION",Double.toString(target)),"");
            }
        }
    }

    private static final String PRESENT=
            "if(root!==document&&!root.getElementById('wh-vk')){const st=document.createElement('style');st.id='wh-vk';"+
                    "st.textContent='video{visibility:visible!important;position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;object-fit:contain!important}';root.append(st);"+
                    "root.host.style.cssText='position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;z-index:2147483647!important'}"+
                    "if(document.querySelector('.ad-showing')){v.muted=true;return;}"+
                    "if(!v.hasAttribute('data-wh-video')){"+
                    "document.querySelectorAll('[data-wh-video]').forEach(x=>x.removeAttribute('data-wh-video'));"+
                    "v.setAttribute('data-wh-video','');"+
                    "if(!document.getElementById('wh-video-style')){const s=document.createElement('style');s.id='wh-video-style';"+
                    "s.textContent='body{margin:0!important;background:black!important;overflow:hidden!important}body *{visibility:hidden!important}"+
                    "body *:has(video[data-wh-video]){transform:none!important;contain:none!important;overflow:visible!important;clip-path:none!important}"+
                    "video[data-wh-video]{visibility:visible!important;position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;object-fit:contain!important;z-index:2147483647!important}';document.head.appendChild(s)}}";
    // Reconcile on each owner sample, including after a delayed load or local buffering.
    // The viewer never publishes the position of its own decoder.
    private static final String FOLLOW="""
        (()=>{
          const root=/(^|[.])vkvideo[.]ru$/i.test(location.hostname)?document.querySelector('.shadow-root-container')?.shadowRoot:document;
          if(!root)return;
          const id='EXPECTED_ID',short=IS_SHORT;
          const vs=[...root.querySelectorAll('video')];
          const playerOf=e=>e.closest('.html5-video-player');
          const v=(id&&vs.find(e=>playerOf(e)?.getVideoData?.()?.video_id===id))||
              vs.find(e=>e.readyState&&!e.paused)||vs.find(e=>e.readyState)||vs[0];
          if(!v)return;
          const now=performance.now(), state=window.__whFeed??={drift:0,last:-5000,repair:-8000};
          if(id){
            const player=playerOf(v);
            for(const other of vs)if(other!==v && !other.paused){other.muted=true;other.pause();}
            const wrong=()=>{
              const got=player?.getVideoData?.()?.video_id;
              const pageId=location.pathname.startsWith('/shorts/')?location.pathname.split('/')[2]:new URL(location.href).searchParams.get('v');
              return got && got!==id || pageId!==id;
            };
            if(!v.__whGuard){
              v.__whGuard=true;
              const guard=()=>{
                if(wrong()&&!document.querySelector('.ad-showing,.ad-interrupting')){
                  v.muted=true;v.pause();v.removeAttribute('data-wh-video');
                }
              };
              v.addEventListener('loadedmetadata',guard);
              v.addEventListener('play',guard);
              v.addEventListener('ended',()=>{if(short&&!wrong()&&!document.querySelector('.ad-showing'))v.currentTime=0;});
            }
            if(document.querySelector('.ad-showing,.ad-interrupting')){v.muted=true;return;}
            if(wrong()){
              v.muted=true;v.pause();v.removeAttribute('data-wh-video');
              if(now-state.repair>8000 && player?.loadVideoById){
                state.repair=now;player.loadVideoById(id,POSITION);
              }
              return;
            }
            if(short&&!v.loop)v.loop=true;
          }
          MEDIA_INIT
          if(v.controls)v.controls=false;
          if(v.muted!==IS_MUTED)v.muted=IS_MUTED;
          if(v.volume!==1)v.volume=1;
          if(IS_PAUSED && !v.paused)v.pause();
          if(!IS_PAUSED && v.paused && !v.seeking)v.play().catch(()=>{});
          if(v.readyState<2 || v.seeking || !Number.isFinite(v.duration))return;
          const target=Math.min(POSITION,v.duration),delta=Math.abs(v.currentTime-target);
          const drift=short?Math.min(delta,Math.abs(v.duration-delta)):delta;
          if(drift<2.1)state.drift=0;
          if(drift>2.7 && !state.drift)state.drift=now;
          if(now-state.last>1800 && (IS_PAUSED?delta>.18:
              drift>5 || drift>2.7 && now-state.drift>750)){
            v.currentTime=target;state.last=now;state.drift=0;
          }
        })()
        """;
}
