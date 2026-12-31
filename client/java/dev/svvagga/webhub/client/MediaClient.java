package dev.svvagga.webhub.client;

import net.minecraft.client.Minecraft;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.sync.MediaPacket;
import dev.svvagga.webhub.utilities.browser.*;
import org.cef.browser.CefBrowser;
import java.util.*;

/** All world access runs on Minecraft's client thread. Never attach the personal overlay. */
public final class MediaClient {
    private static int ticks;
    private static final String SCRIPT = """
        (() => {
          if (window.__wdPlayer) { window.__wdRefresh?.(); return; }
          function checkField() {
            const field=document.activeElement;
            const secret=field && (field.matches('iframe,input[type=password]') ||
              /pass|pwd|token|secret|credential|one-time-code|cc-|session|cookie/i.test(
              [field.name,field.id,field.autocomplete].join(' ')));
            window.cefQuery({request:'WebHub_Media:field'+(secret?'1':'0'),
                             persistent:false,onSuccess(){},onFailure(){}});
          }
          document.addEventListener('focusin',checkField,true);
          document.addEventListener('focusout',()=>queueMicrotask(checkField),true);
          window.addEventListener('blur',()=>setTimeout(checkField,0));
          checkField();
          let media, page=location.href, target, timer, sent=false, buffered=false, since=0,
              lastSeek=-Infinity, lastPlay=-Infinity, adjust=0, intent=0, hold=0, leaving=false;
          const now=()=>performance.now();
          const usable=()=>media?.isConnected && media.readyState && Number.isFinite(media.duration)
                         && media.duration>0 && !media.mediaKeys && !document.querySelector('.ad-showing,.ad-interrupting');
          const attached=new WeakSet();
          function vkRoot(){
            return /(^|[.])vkvideo[.]ru$/i.test(location.hostname)?
              document.querySelector('.shadow-root-container')?.shadowRoot:null;
          }
          function owns(node,v){return !!node && !!v && (node.contains(v)||v.getRootNode().host===node)}
          const full=()=>!!document.fullscreenElement||!!document.querySelector('[data-wh-full]');
          function send(kind){
            if(leaving || (kind && (!usable() || media.seeking)))return false;
            const at=kind?media.currentTime:0;
            window.cefQuery({request:'WebHub_Media:'+kind+':'+at+':'+(media?.paused?1:0)+':'+(full()?1:0),
                             persistent:false,onSuccess(){},onFailure(){}});
            return true;
          }
          function expand(on){
            const old=document.querySelector('[data-wh-full]');
            if(!on && document.fullscreenElement){
              document.exitFullscreen().catch(()=>{});
            }
            if(old && (!on || !owns(old,media) || document.fullscreenElement)){
              old.shadowRoot?.getElementById('wh-screen-inner')?.remove();
              old.removeAttribute('data-wh-full');
              document.getElementById('wh-screen-style')?.remove();
              window.dispatchEvent(new Event('resize'));
            }
            if(!on || document.fullscreenElement || owns(old,media) || media.tagName!=='VIDEO')return;
            const player=media.getRootNode().host||media.closest('#movie_player,.html5-video-player,.videoplayer,.video_player,.vkuiVideo')||media;
            player.setAttribute('data-wh-full','');
            if(player.shadowRoot){
              const style=document.createElement('style');style.id='wh-screen-inner';
              style.textContent='*:has(video){transform:none!important;contain:none!important;overflow:visible!important;clip-path:none!important}video{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;object-fit:contain!important;background:black!important}';
              player.shadowRoot.append(style);
            }
            let style=document.getElementById('wh-screen-style');
            if(!style){
              style=document.createElement('style');style.id='wh-screen-style';
              style.textContent='html,body{overflow:hidden!important;background:#000!important}'+
                'body *:has([data-wh-full]){transform:none!important;contain:none!important;filter:none!important;clip-path:none!important;overflow:visible!important;isolation:auto!important;z-index:auto!important}'+
                '[data-wh-full]{position:fixed!important;inset:0!important;z-index:2147483647!important;background:#000!important;margin:0!important;max-width:none!important;max-height:none!important;width:100vw!important;height:100vh!important}'+
                'video[data-wh-full],[data-wh-full] video{width:100vw!important;height:100vh!important;top:0!important;left:0!important;object-fit:contain!important}';
              document.documentElement.append(style);
            }
            window.dispatchEvent(new Event('resize'));
          }
          function normal(){
            if(adjust && media && media.playbackRate===adjust)media.playbackRate=1;
            adjust=0;
          }
          // A YouTube renderer can stay alive after losing its media source.
          // Only repair a previously playing public video on this same page.
          let playedId='',emptySince=0,retried=false;
          function recoverEmpty(){
            if(!target || target.paused || !media || document.hidden || now()<hold ||
               media.mediaKeys || media.srcObject || document.querySelector('.ad-showing,.ad-interrupting') ||
               !['https://youtube.com','https://www.youtube.com'].includes(location.origin) ||
               location.pathname!=='/watch' || !/^[?]v=[a-zA-Z0-9_-]{11}$/.test(location.search)){
              emptySince=0;return;
            }
            const player=media.closest('.html5-video-player'), id=new URL(location.href).searchParams.get('v');
            if(media.readyState>=3 && !media.paused && player?.getVideoData?.()?.video_id===id){
              playedId=id;emptySince=0;return;
            }
            if(retried || playedId!==id || media.readyState!==0 || !media.paused || media.ended){
              emptySince=0;return;
            }
            if(!emptySince)emptySince=now();
            if(now()-emptySince<15000 || !player?.loadVideoById)return;
            const actual=player.getVideoData?.()?.video_id;
            if(actual && actual!==id)return;
            retried=true;
            const at=target.at+(now()-target.start)/1000;
            try{player.loadVideoById(id,at);send(0);}catch{}
          }
          function pick(){
            if(page!==location.href){
              playedId='';emptySince=0;retried=false;
              expand(false);normal();page=location.href;target=null;sent=false;clearTimeout(timer);intent=hold=since=0;
            }
            const root=vkRoot();
            if(root)watch(root);
            if(!root && /(^|[.])vkvideo[.]ru$/i.test(location.hostname)){media=null;return;}
            let videos=Array.from((root||document).querySelectorAll('video')).filter(e=>e.clientWidth && e.clientHeight);
            videos.sort((a,b)=>b.clientWidth*b.clientHeight-a.clientWidth*a.clientHeight);
            const v=videos.find(e=>e.classList.contains('html5-main-video'))||
                videos.find(e=>!e.paused)||videos[0]||document.querySelector('audio');
            if(media!==v){
              normal();media=v;since=0;buffered=false;lastSeek=-Infinity;
              if(target)target.fresh=true;
            }
          }
          function apply(){
            pick();
            if(leaving)return;
            if(target && media && now()>=hold)expand(target.full);
            recoverEmpty();
            if(!usable())return;
            if(!target){
              if(!sent && media.readyState>=2 && send(1))sent=true;
              return;
            }
            const t=now();
            if(t<hold)return;
            const s=target;

            if(s.paused){normal();if(!media.paused)media.pause();}
            if(media.seeking){buffered=true;return;}
            let at=s.at+(s.paused?0:(t-s.start)/1000);
            at=media.loop?at%media.duration:Math.min(media.duration,at);
            let d=at-media.currentTime;
            if(media.loop && Math.abs(d)>media.duration/2)d-=Math.sign(d)*media.duration;
            let distance=Math.abs(d);
            // Only explicit transport edits override the 3 s tolerance.
            if(distance<=3){since=0;normal();}
            if(!s.paused && media.paused && !media.ended && t-lastPlay>1000){
              lastPlay=t;media.play().catch(()=>{});
            }
            if(!s.fresh && media.readyState<3 && !s.paused && !media.ended){buffered=true;normal();return;}
            if(distance>3 && !since)since=t;
            const must=s.transport && distance>.18;
            const catchUp=distance>3 && (s.fresh || buffered || t-since>1400);
            if(must || catchUp && t-lastSeek>3500){
              const smooth=!must&&!s.paused&&!s.fresh&&!buffered&&distance<=4.5 &&
                !media.ended && (media.playbackRate===1||adjust) && !media.currentSrc.startsWith('blob:') && t-since<12000;
              if(smooth){
                const rate=d>0?1.12:.88;
                try{media.playbackRate=rate;if(media.playbackRate===rate)adjust=rate;}catch{}
                if(adjust)return;
              }
              normal();
              if(media.seekable.length){
                try{media.currentTime=at;lastSeek=t;since=0;}catch{return;}
              }else return;
            }
            buffered=s.fresh=s.transport=false;
          }
          window.__wdPlayer=(at,paused,expanded,revision,transport)=>{
            pick();
            const same=target?.revision===revision;
            if(same && now()<hold)return;
            if(!same){since=0;normal();}
            target={at,paused,full:expanded,revision,start:now(),fresh:!same||target.fresh,
                    transport:(!same && transport)||!!target?.transport};
            if(!same)hold=0;
            apply();
          };
          function change(kind){
            hold=now()+1600;normal();clearTimeout(timer);
            timer=setTimeout(()=>{if(!send(kind))hold=0;},80);
          }
          window.__wdCapture=()=>{pick();if(!send(4))window.cefQuery({request:'WebHub_Media:restore',persistent:false,onSuccess(){},onFailure(){}})};
          window.__wdInput=()=>{intent=now()+1500;hold=now()+350};
          document.addEventListener('keydown',e=>{
            if(e.isTrusted && e.key==='Escape' && document.fullscreenElement)document.exitFullscreen().catch(()=>{});
          },true);
          for(const ev of ['pointerdown','pointerup','keydown','click'])
            document.addEventListener(ev,e=>{if(e.isTrusted)window.__wdInput()},true);
          document.addEventListener('fullscreenchange',()=>{
            if((now()<intent||document.fullscreenElement||target?.full) && !media?.seeking)change(6);
          },true);
          function watch(root){
            if(attached.has(root))return;
            attached.add(root);
            for(const ev of ['waiting','playing','play','pause','seeking','seeked','canplay','loadedmetadata']){
            root.addEventListener(ev,e=>{
              if(e.target!==media)return;
              if(ev==='waiting'){buffered=true;normal();return;}
              if(ev==='pause' && media.readyState<3 && !media.ended)return;
              if(ev==='seeking'&&now()<intent)hold=now()+2200;
              if(['play','pause','seeked'].includes(ev) && now()<intent && !document.hidden &&
                 !media.ended && (ev!=='pause'||!media.seeking)){change(2);return;}
              if(ev==='playing'||ev==='canplay')apply();
            },true);
          }
          }
          watch(document);
          window.addEventListener('pagehide',()=>{leaving=true;normal()});
          window.addEventListener('pageshow',()=>{leaving=false;send(0)});
          window.__wdRefresh=()=>{send(0);apply()};
          send(0);setInterval(apply,250);setInterval(()=>{send(0);if(!target)sent=false},2500);
        })();
        """;
    public static void attach(WDClientBrowser b) {
        if (!active(b)) return;
        b.runJS(SCRIPT,"");
        volume(b);
    }

    private static boolean active(WDClientBrowser b) {
        var be=b.getBe();
        if (be==null || b.isSuspended() || b.getSide()==null || be.isRemoved()
                || be.getLevel()!=Minecraft.getInstance().level) return false;
        var screen=be.getScreen(b.getSide());
        return screen!=null && screen.browser==b;
    }

    public static void event(CefBrowser source, String data) {
        if(data.equals("field1") || data.equals("field0")){
            Minecraft.getInstance().execute(()->{
                for(var b:WDBrowsers.liveBrowsers())
                    if(b.getCefBrowser()==source && b.getBe()!=null)b.sensitiveField=data.endsWith("1");
            });
            return;
        }
        if(data.equals("restore")){
            Minecraft.getInstance().execute(()->{
                for(var b:WDBrowsers.liveBrowsers())if(b.getCefBrowser()==source&&active(b))
                    WDNetworkRegistry.INSTANCE.sendToServer(new MediaPacket(MediaPacket.RESYNC,b.getBe().getBlockPos(),b.getSide(),"",0,false));
            });
            return;
        }
        if (data.length()>48) return;
        String[] parts=data.split(":");
        if (parts.length!=4) return;
        final double at;
        final int kind;
        try { kind=Integer.parseInt(parts[0]); at=Double.parseDouble(parts[1]); }
        catch(NumberFormatException ignored) {return;}
        if (kind<0 || (kind>2 && kind!=MediaPacket.RESYNC && kind!=MediaPacket.LAYOUT) || !Double.isFinite(at) || at<0) return;
        Minecraft.getInstance().execute(()->{
            if (Minecraft.getInstance().getConnection()==null) return;
            if(kind!=MediaPacket.REQUEST && !dev.svvagga.webhub.entity.ScreenData.canControl(Minecraft.getInstance().player))return;
            for (var b:WDBrowsers.liveBrowsers()) {
                if (b.getCefBrowser()!=source || !active(b)) continue;
                var be=b.getBe();
                var screen=be.getScreen(b.getSide());
                if (screen.url==null || screen.url.length()>8192 || !screen.url.equals(b.getURL())) return;
                WDNetworkRegistry.INSTANCE.sendToServer(new MediaPacket(kind,be.getBlockPos(),b.getSide(),
                        screen.url,at,parts[2].equals("1"),parts[3].equals("1"),System.nanoTime(),0,0));
                return;
            }
        });
    }
    private static Object connection;
    private static long best,offset,sampled;
    private static final Map<WDClientBrowser,Long> delivered=new WeakHashMap<>();

    public static void capture(ScreenBlockEntity be,dev.svvagga.webhub.utilities.data.BlockSide side){
        var s=be.getScreen(side);
        if(s!=null && s.browser instanceof WDClientBrowser b && active(b)){
            b.runJS("window.__wdCapture?.()","");
            return;
        }
        WDNetworkRegistry.INSTANCE.sendToServer(new MediaPacket(MediaPacket.RESYNC,be.getBlockPos(),side,"",0,false));
    }
    public static void receive(MediaPacket packet) {
        var current=Minecraft.getInstance().getConnection();
        if(current!=connection){connection=current;best=sampled=0;delivered.clear();}
        long now=System.nanoTime(),rtt=now-packet.echo;
        if(packet.echo!=0 && rtt>=0 && rtt<10_000_000_000L &&
                (best==0 || rtt<best || now-sampled>30_000_000_000L)){
            best=rtt;sampled=now;offset=now-rtt/2-packet.stamp;
        }
        var world=Minecraft.getInstance().level;
        if (world==null || !(world.getBlockEntity(packet.pos) instanceof ScreenBlockEntity be)) return;
        var scr=be.getScreen(packet.side);
        if(scr==null)return;
        if(packet.kind==MediaPacket.RESTORE && (!packet.url.equals(scr.url) ||
                scr.browser instanceof WDClientBrowser actual && !packet.url.equals(actual.getURL()))){
            try{be.setScreenURL(packet.side,packet.url);}catch(java.io.IOException ignored){}
            return; // New main frame requests a current position when media becomes ready.
        }
        if (scr.browser instanceof WDClientBrowser b && active(b) && packet.url.equals(scr.url)
                && packet.url.equals(b.getURL()))
        {
            if(delivered.getOrDefault(b,Long.MIN_VALUE)>packet.stamp)return;
            delivered.put(b,packet.stamp);
            double age=best==0?0:Math.clamp((now-offset-packet.stamp)*1e-9,0,15);
            double at=packet.seconds+(packet.paused?0:age);
            b.runJS("window.__wdPlayer?.("+at+","+packet.paused+","+packet.expanded+","+packet.revision+","+
                    (packet.kind==MediaPacket.RESTORE || packet.kind!=MediaPacket.LAYOUT && packet.echo==0)+");","");
        }
    }

    public static void tick(Minecraft mc) {
        if (++ticks%10==0) for(var b:WDBrowsers.liveBrowsers()) if(active(b)) {
            volume(b);
            // Media can be playable long before LoadEnd (slow recommendations, images etc.).
            // Install once per main document. Keep the existing LoadEnd hook as a fallback.
            if(b.isPageLoading() && ticks%20==0)
                b.runJS("if(!window.__wdPlayer && document.documentElement && typeof window.cefQuery==='function'){"+SCRIPT+"}","");
        }
    }
    public static void volume(WDClientBrowser b) {
        if (!active(b)) return;
        SpatialSound.screen(b);
        // Shared audio is scaled once, in the local PCM mixer.
    }
}
