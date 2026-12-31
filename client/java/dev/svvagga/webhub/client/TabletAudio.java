package dev.svvagga.webhub.client;

import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.registry.ItemRegistry;
import dev.svvagga.webhub.sync.TabletPacket;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import net.minecraft.client.Minecraft;
import org.cef.browser.CefBrowser;
import java.util.*;

/** Only the current public media element of PAD can publish a sanitized source. Pose is independent. */
public final class TabletAudio {
    private static volatile WDClientBrowser source;
    private static String token, page;
    private static long next, nextPose;
    private static int silentTicks;
    public static boolean tablet;
    public static boolean unsupported;
    private static boolean turned, announced;
    private static String clip;
    public record Crop(float x,float y,float width,float height){}
    private static Crop crop;
    private static long sample;
    public static Crop preview(){
        return showing() && clip!=null && source!=null && source==OverlayBrowser.PAD.get()
            && Objects.equals(page,source.getURL()) && System.nanoTime()-sample<800_000_000L ? crop:null;
    }
    private static void setCrop(String[] fields){
        crop=null;
        float x=Float.parseFloat(fields[3]),y=Float.parseFloat(fields[4]),w=Float.parseFloat(fields[5]),h=Float.parseFloat(fields[6]);
        if(x>=0 && y>=0 && w>.01f && h>.01f && x+w<=1.0001f && y+h<=1.0001f){
            crop=new Crop(x,y,w,h);
            sample=System.nanoTime();
        }
    }
    public static boolean showing(){return turned;}
    public static boolean sharing(){return clip!=null;}
    public static boolean held(){
        var player=Minecraft.getInstance().player;
        return player!=null && player.isAlive() && !player.isSpectator() && player.isHolding(ItemRegistry.TABLET.get());
    }
    // This selects the personal browser UI. It must not change playback on PAD.
    public static void privateMode(){tablet=false;}
    public static void turn(){
        if(!held() || !MinePad.powered())return;
        turned=!turned;
        next=nextPose=0;
        if(!turned && clip==null)withdraw();
    }
    private static void send(TabletPacket p){
        var mc=Minecraft.getInstance();
        if(mc.getConnection()!=null && mc.player!=null){
            WDNetworkRegistry.INSTANCE.sendToServer(p);
            announced=p.flags!=0;
        }
    }
    private static void withdraw(){
        clip=null;crop=null;silentTicks=0;
        var mc=Minecraft.getInstance();
        if(announced && mc.player!=null)send(TabletPacket.off(mc.player.getUUID()));
        announced=false;nextPose=0;
    }
    public static void stop(){
        withdraw();
        source=null;page=null;token=null;next=0;
    }
    public static void powerOff(){turned=false;stop();}
    public static void packet(CefBrowser cef,String message){
        var b=source;
        if(b==null || b.getCefBrowser()!=cef || message.length()>900)return;
        var mc=Minecraft.getInstance();
        mc.execute(()->{
            if(source!=b || !message.startsWith(token+":") || !TabletPacket.carried(mc.player) ||
                 !MinePad.powered() || !ClientConfig.tabletPublic || b!=OverlayBrowser.PAD.get() ||
                 !Objects.equals(page,b.getURL()))return;
            if(message.equals(token+":wait")){crop=null;return;}
            String[] fields=message.substring(token.length()+1).split("[|]");
            if(fields.length!=7 || !TabletPacket.allowed(fields[0]) || !fields[0].equals(publicId(page))){
                if(clip!=null)withdraw();
                unsupported=true;return;
            }
            try{
                double position=Double.parseDouble(fields[1]);
                if(!Double.isFinite(position)||position<0)return;
                setCrop(fields);
                clip=fields[0];unsupported=false;silentTicks=0;
                send(new TabletPacket(mc.player.getUUID(),TabletPacket.PICTURE|TabletPacket.AUDIO|
                        (turned?TabletPacket.TURN:0),ClientConfig.tabletRadius,clip,position,fields[2].equals("true")));
            }catch(IllegalArgumentException ignored){}
        });
    }
    private static final java.util.regex.Pattern YT=java.util.regex.Pattern.compile(
        "^https://(?:www[.]|m[.])?youtube[.]com/(?:watch[?]v=|shorts/)([a-zA-Z0-9_-]{11})(?:[?&#].*)?$");
    private static final java.util.regex.Pattern VK=java.util.regex.Pattern.compile(
        "^https://(?:www[.])?vkvideo[.]ru/video(-?[0-9]+_[0-9]+)$");
    private static String publicId(String url){
        if(url==null || url.length()>2048)return null;
        var yt=YT.matcher(url);
        if(yt.matches())return (url.contains("/shorts/")?"ys:":"yt:")+yt.group(1);
        var vk=VK.matcher(url);
        if(vk.matches())return "vk:"+vk.group(1);
        return url.startsWith("https://") && TabletPacket.allowed(url)?url:null;
    }
    public static void tick(Minecraft mc){
        if(!MinePad.powered() || !TabletPacket.carried(mc.player)){
            if(source!=null || turned || announced)powerOff();
            return;
        }
        var active=OverlayBrowser.PAD.get();
        if(source!=null && (!ClientConfig.tabletPublic || active!=source || !Objects.equals(page,source.getURL())))stop();
        if(source==null && ClientConfig.tabletPublic && active!=null && publicId(active.getURL())!=null){
            source=active;page=source.getURL();token=UUID.randomUUID().toString();
        }
        long now=System.nanoTime();
        // Count missed game ticks, not wall time spent in a stalled render loop.
        // Explicit revocation (privacy, power, item or source change) never waits.
        if(clip!=null && ++silentTicks>=120)withdraw();
        if(source!=null && now>=next){
            next=now+300_000_000L;
            source.runJS(PROBE.replace("TOKEN",token),"");
        }
        if(clip==null && turned && now>=nextPose){
            nextPose=now+500_000_000L;
            send(new TabletPacket(mc.player.getUUID(),TabletPacket.TURN,ClientConfig.tabletRadius,"",0,true));
        }
    }
    private static final String PROBE="""
        (()=>{
          const post=data=>window.cefQuery({request:'WebHub_Tablet:TOKEN:'+data,persistent:false,onSuccess(){},onFailure(){}});
          const yt=/^(www[.]|m[.])?youtube[.]com$/i.test(location.hostname);
          const vk=/^(www[.])?vkvideo[.]ru$/i.test(location.hostname);
          if(document.querySelector('input[type=password],input[autocomplete=one-time-code]'))return post('private');
          if(yt){
            const details=window.ytInitialPlayerResponse?.videoDetails;
            if(window.ytcfg?.get?.('LOGGED_IN')!==false || details?.isPrivate || details?.isUnlisted ||
               window.ytInitialPlayerResponse?.microformat?.playerMicroformatRenderer?.isUnlisted ||
               document.querySelector('ytd-topbar-menu-button-renderer #avatar-btn img[src]'))return post('private');
          }else if(vk){
            if(window.vk?.id!==0 && !document.querySelector('a[href*="login"],[data-testid="unauth_header_login"]'))return post('private');
            if(Number(window.vk?.id)>0)return post('private');
          }else{
            // A direct file has to be independently accessible without the tab's credentials.
            if(!(document instanceof HTMLDocument) || !document.querySelector('body > video'))return post('private');
            if(window.__whAnonymous===undefined){
              window.__whAnonymous=false;
              fetch(location.href,{method:'HEAD',credentials:'omit',redirect:'error',cache:'no-store'})
                .then(r=>window.__whAnonymous=r.ok && r.headers.get('content-type')?.startsWith('video/')).catch(()=>{});
            }
            if(!window.__whAnonymous)return post('private');
          }
          const root=/^(www[.])?vkvideo[.]ru$/i.test(location.hostname)?document.querySelector('.shadow-root-container')?.shadowRoot:document;
          if(!root)return post('wait');
          const all=Array.from(root.querySelectorAll('video')).filter(e=>e.readyState && e.clientWidth && !e.mediaKeys&&!e.srcObject);
          const shorts=/^(www[.]|m[.])?youtube[.]com$/i.test(location.hostname)&&location.pathname.startsWith('/shorts/');
          const active=shorts && document.querySelector('ytd-reel-video-renderer[is-active],ytm-reel-item-renderer[is-active]');
          const v=(shorts && all.find(e=>e.closest('.html5-video-player')?.getVideoData?.()?.video_id===location.pathname.split('/')[2]))
            ||(active?all.find(e=>active.contains(e)):all.find(e=>!e.paused)||all[0]);
          if(!v || !Number.isFinite(v.duration) || document.querySelector('.ad-showing,.ad-interrupting'))return post('wait');
          if(v.ended)return post(shorts?'wait':'end');
          let id=v.currentSrc;
          if(/(^|[.])youtube[.]com$/i.test(location.hostname))
          {
             const requested=shorts?location.pathname.split('/')[2]:new URL(location.href).searchParams.get('v');
             const data=v.closest('.html5-video-player')?.getVideoData?.();
             const actual=data?.video_id;
             if(data?.isPrivate || data?.isUnlisted)return post('private');
             if(!requested || actual!==requested)return post('wait');
             id=(shorts?'ys:':'yt:')+requested;
          }
          if(/^(www[.])?vkvideo[.]ru$/i.test(location.hostname)){
             const m=/^[/]video(-?[0-9]+_[0-9]+)$/.exec(location.pathname);
             if(m)id='vk:'+m[1];
          }
          const r=v.getBoundingClientRect(),scale=Math.min(r.width/v.videoWidth,r.height/v.videoHeight);
          const w=scale*v.videoWidth,h=scale*v.videoHeight;
          const x=r.left+(r.width-w)/2,y=r.top+(r.height-h)/2;
          const box=x>=-1&&y>=-1&&x+w<=innerWidth+1&&y+h<=innerHeight+1?
            [Math.max(0,x)/innerWidth,Math.max(0,y)/innerHeight,Math.min(w,innerWidth)/innerWidth,Math.min(h,innerHeight)/innerHeight]:[0,0,0,0];
          post([id,v.currentTime,v.paused,...box].join('|'));
        })()
        """;
}
