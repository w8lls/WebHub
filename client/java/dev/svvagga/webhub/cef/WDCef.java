package dev.svvagga.webhub.cef;

import com.cinemamod.mcef.*;
import dev.svvagga.webhub.client.*;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** No JNI fallback. The host must attest an empty renderer before receiving any navigation. */
public final class WDCef {
    private static volatile boolean ready,failed,stopping;
    private static boolean reported;
    static final class Run {
        final BlockingQueue<byte[]> commands=new ArrayBlockingQueue<>(512);
        volatile Process host;
        volatile Thread writer;
        volatile long pong=System.nanoTime(),lastRead=pong,started=pong;
        volatile long pendingPing;
        final byte[] scratch=new byte[131072];
        volatile boolean verified,closed;
    }
    private static volatile Run run;
    private static int retries;
    private static final CompletableFuture<Boolean> startup=new CompletableFuture<>();
    private static final AtomicInteger ids=new AtomicInteger();
    static final ConcurrentMap<Integer,HostBrowser> views=new ConcurrentHashMap<>();
    private WDCef(){}
    public static synchronized void init(){
        if(stopping || run!=null&&!run.closed)return;
        var r=new Run();run=r;failed=false;reported=false;
        Thread.ofPlatform().daemon().name("WebHub CEF").start(()->launch(r));
        CompletableFuture.delayedExecutor(90,TimeUnit.SECONDS).execute(()->{
            if(!r.verified)fail(r,"startup timeout");
        });
    }
    private static void launch(Run r){
        try{
            var platform=MCEFPlatform.getPlatform();
            Path dir=FabricLoader.getInstance().getGameDir().resolve("mods/mcef-libraries/webhub-158-sandbox-35").toAbsolutePath().normalize();
            Files.createDirectories(dir);
            MCEFDownloader.prepare(dir,platform,null);
            Path root=dir.resolve(platform.getNormalizedName());
            if(r.closed||stopping)return;
            var pb=new ProcessBuilder(root.resolve("webhub.exe").toString()).directory(root.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
            // Do not export launcher secrets or Java options to Chromium.
            pb.environment().keySet().removeIf(k->!java.util.Set.of("SYSTEMROOT","WINDIR","TEMP","TMP","USERPROFILE","LOCALAPPDATA","APPDATA","PROGRAMDATA","PROGRAMFILES","PROGRAMFILES(X86)","SYSTEMDRIVE").contains(k.toUpperCase(java.util.Locale.ROOT)));
            Process host=r.host=pb.start();
            host.onExit().thenAccept(p->fail(r,"process exit"));
            if(r.closed||stopping){host.destroy();return;}
            r.writer=Thread.ofPlatform().daemon().name("WebHub commands").start(()->{
                try(var out=host.getOutputStream()){
                    while(true){
                        var pkt=r.commands.take();out.write(pkt);out.flush();
                        if(pkt[0]==0)return;
                    }
                }catch(Exception e){fail(r,"writer "+e.getClass().getSimpleName());}
            });
            try(var in=new DataInputStream(new BufferedInputStream(host.getInputStream(),131072))){
                while(true){
                    int op=le(in),id=le(in),size=le(in);
                    if(r.closed||run!=r)return;
                    if(size<0||size>(op==17?67108888:262144))throw new IOException();
                    if(op==17){
                        if(size<28)throw new IOException();
                        var b=views.get(id);
                        if(b==null)in.skipNBytes(size);
                        else b.paint(in,size,r);
                        r.lastRead=System.nanoTime();
                        continue;
                    }
                    byte[] data=new byte[size];in.readFully(data);r.lastRead=System.nanoTime();
                    if(op==15&&id==0&&size==4&&data[0]==(byte)158){r.pong=System.nanoTime();r.pendingPing=0;}
                    else if(op==14&&id==0){
                        String line=new String(data,StandardCharsets.US_ASCII);
                        if(!line.matches("[0-9]+ (0|4096) restricted job"))throw new IOException();
                        Log.info("CEF renderer PID, integrity RID, restrictions: %s",line);
                    }else if(op==0&&id==0&&size==4&&data[0]==(byte)158&&!ready&&!failed&&!stopping){
                        if(r.closed||run!=r)return;
                        r.verified=true;r.pong=System.nanoTime();
                        Log.info("CEF 158 sandbox probe passed");
                        Minecraft.getInstance().execute(()->activate(r));
                    }else if(ready){
                        var b=views.get(id);
                        if(b!=null)b.event(op,data);
                    }
                }
            }
        }catch(Exception|LinkageError e){fail(r,"reader/startup "+e.getClass().getSimpleName());}
    }
    static int le(DataInputStream s)throws IOException{return Integer.reverseBytes(s.readInt());}
    static void send(int op,int id,byte[] data){
        Run r=run;
        if(!ready||r==null||r.closed||data.length>1048576)return;
        var p=ByteBuffer.allocate(12+data.length).order(ByteOrder.LITTLE_ENDIAN);
        p.putInt(op).putInt(id).putInt(data.length).put(data);
        if(!r.commands.offer(p.array()))fail(r,"command queue full");
    }
    private static synchronized void activate(Run r){
        if(!r.verified||run!=r||r.closed||stopping)return;
        ready=true;
        r.pong=r.started=r.lastRead=System.nanoTime();
        Thread.ofPlatform().daemon().name("WebHub IPC monitor").start(()->monitor(r));
        for(var b:views.values())b.restore();
        startup.complete(true);
    }
    static boolean active(Run r){return !stopping && run==r && !r.closed && r.verified && ready;}
    // A render tick is not a clock. A slow render, paused client or suspended JVM must
    // not kill a live, attested host. Time only a ping actually submitted by this run.
    private static void monitor(Run r){
        long previous=System.nanoTime();
        while(active(r)){
            try{Thread.sleep(2000);}catch(InterruptedException e){Thread.currentThread().interrupt();return;}
            if(!active(r))return;
            long now=System.nanoTime(),sent=r.pendingPing;
            if(now-previous>8_000_000_000L){sent=0;r.pendingPing=0;}
            previous=now;
            if(sent==0){
                r.pendingPing=now;
                send(23,0,new byte[0]);
            }else if(now-sent>25_000_000_000L && now-r.lastRead>20_000_000_000L && sent==r.pendingPing){
                fail(r,"IPC heartbeat timeout, lastReadMs="+(now-r.lastRead)/1000000+" queued="+r.commands.size());
                return;
            }
        }
    }
    private static synchronized void fail(Run r,String reason){
        if(r==null||stopping||r.closed||r!=run)return;
        r.closed=true;ready=false;failed=true;startup.complete(null);
        Process p=r.host;
        if(r.writer!=null)r.writer.interrupt();
        Log.error("CEF sandbox host unavailable. Web content disabled. Cause: "+reason);
        Minecraft.getInstance().execute(()->{
            TabletAudio.stop();
            for(var b:views.values())SpatialSound.forget(b);
        });
        Thread.ofPlatform().daemon().name("WebHub host monitor").start(()->{
            try{
                if(p==null)return;
                boolean killed=!p.waitFor(750,TimeUnit.MILLISECONDS);
                if(killed){p.destroy();if(!p.waitFor(4,TimeUnit.SECONDS))return;}
                int code=p.exitValue();
                Log.error("CEF host PID "+p.pid()+" exit="+code+" ("+Integer.toHexString(code)+") clientStopped="+killed+
                    " lastPongMs="+(System.nanoTime()-r.pong)/1000000);
                if(!r.verified || (!killed && (code==41 || code==40 || code==10 || code==16)))return;
                if(System.nanoTime()-r.started>120_000_000_000L)retries=0;
                if(++retries>3)return;
                Thread.sleep(1000L<<(retries-1));
                Minecraft.getInstance().execute(()->{
                    if(!stopping&&run==r){Log.info("CEF recovery: verifying new sandbox");init();}
                });
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        });
    }
    public static void finishStartup(){
        var mc=Minecraft.getInstance();
        if(failed&&!reported&&mc.player!=null){
            reported=true;mc.player.sendOverlayMessage(Component.translatable("webhub.sandbox.error"));
        }
        Run r=run;
        if(!ready||r==null)return;
        for(var b:views.values())b.checkFirstFrame();
    }
    public static boolean isReady(){return ready;}
    public static boolean isFailed(){return failed;}
    public static CompletableFuture<Boolean> future(){return startup;}
    public static void pumpMessageLoop(){} // native host owns its UI thread
    public static MCEFBrowser createBrowser(String url,boolean transparent,boolean personal){
        if(!ready)return null;
        try{
            var b=new HostBrowser(ids.incrementAndGet(),url,personal);
            views.put(b.id,b);
            b.text(personal?1:2,url);
            return b;
        }catch(RuntimeException|LinkageError e){Log.error("CEF view creation "+e.getClass().getSimpleName());return null;}
    }
    public static void shutdown(){
        stopping=true;
        if(ready)send(0,0,new byte[0]);
        ready=false;
        var p=run==null?null:run.host;
        if(p!=null)try{if(!p.waitFor(5,TimeUnit.SECONDS))p.destroy();}catch(InterruptedException e){p.destroy();Thread.currentThread().interrupt();}
    }
}

