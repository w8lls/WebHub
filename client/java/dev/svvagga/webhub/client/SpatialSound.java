package dev.svvagga.webhub.client;

import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.net.server_bound.C2SMessageKbTeleport;
import dev.svvagga.webhub.utilities.browser.*;
import dev.svvagga.webhub.utilities.Log;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.cef.browser.CefBrowser;
import org.cef.handler.CefAudioHandler;
import org.cef.misc.*;
import org.lwjgl.system.MemoryUtil;
import java.util.concurrent.*;
import java.util.*;
import javax.sound.sampled.*;

/** Each client renders its own CEF audio. CEF's buffer expires on return from the audio callback. */
public final class SpatialSound implements CefAudioHandler {
    public static final SpatialSound INSTANCE=new SpatialSound();
    private static final Map<CefBrowser,Voice> screens=new ConcurrentHashMap<>();

    private static final ExecutorService OUTPUT=Executors.newCachedThreadPool(r -> {
        Thread t=new Thread(r,"WebHub audio"); t.setDaemon(true); return t;
    });

    static final class Voice {
        int rate, channels=1;
        volatile double left, right, alpha=1;
        volatile boolean closed;

        volatile long frames;
        double filtered, gl, gr;
        final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(8);
        boolean started;
        Voice(int rate) { this.rate=rate; }
        void locate(Vec3 position,double radius,boolean tablet) { locate(position,radius,tablet,1.5); }
        void locate(Vec3 position,double radius,boolean tablet,double near) {
            var mc=Minecraft.getInstance();
            if(mc.player==null || position==null) { silence();return; }
            var cam=mc.gameRenderer.getMainCamera();
            Vec3 delta=position.subtract(cam.position());
            double d=delta.length();
            if(d>=radius) { silence();return; }
            
            double t=Math.clamp((d-near)/(radius-near),0,1);
            double gain=1-t*t*(3-2*t);
            gain*=Math.clamp(ClientConfig.browserVolume/100.0,0,1);
            double yaw=Math.toRadians(cam.yRot());
            double pan=Math.clamp((-Math.cos(yaw)*delta.x-Math.sin(yaw)*delta.z)/Math.max(1,d),-1,1);
            left=gain*Math.sqrt(0.5-0.47*pan);
            right=gain*Math.sqrt(0.5+0.47*pan);
            // Smoothly lower cutoff from 20 kHz to 850 Hz.
            alpha=1-Math.exp(-2*Math.PI*20000*Math.pow(0.0425,t*t)/rate);
        }
        void silence() { left=right=0;queue.clear(); }
        void close() { closed=true;silence(); }
        synchronized void samples(int n,java.util.function.IntToDoubleFunction source) {
            if(closed || left+right<=0) return;
            if(!started){ started=true;OUTPUT.execute(this::play); }
            byte[] out=new byte[n*4];
            double l=left,r=right,a=alpha;
            for(int i=0;i<n;i++) {
                double sample=source.applyAsDouble(i);
                if(!Double.isFinite(sample)) sample=0;
                filtered+=a*(Math.clamp(sample,-1,1)-filtered);
                gl+=(l-gl)*0.008; gr+=(r-gr)*0.008;
                int vl=(int)(filtered*gl*32767),vr=(int)(filtered*gr*32767);
                out[i*4]=(byte)vl; out[i*4+1]=(byte)(vl>>8);
                out[i*4+2]=(byte)vr;out[i*4+3]=(byte)(vr>>8);
            }
            if(!queue.offer(out)){queue.poll();queue.offer(out);}
        }
        void play() {
            AudioFormat fmt=new AudioFormat(rate,16,2,true,false);
            try(SourceDataLine line=AudioSystem.getSourceDataLine(fmt)) {
                line.open(fmt,rate*4/10);line.start();
                while(!closed) {
                    var pcm=queue.poll(100,TimeUnit.MILLISECONDS);
                    if(pcm!=null&&!closed&&left+right>0) frames+=line.write(pcm,0,pcm.length)/4;
                    if(left+right<=0) line.flush();
                }
                line.stop();line.flush();
            } catch(Exception e){close();Log.warning("WebHub audio output unavailable: %s",e.getMessage());}
        }
    }

    public static void startHost(CefBrowser b,int rate){
        forget(b);screens.put(b,new Voice(Math.clamp(rate,8000,96000)));
    }
    public static void hostSamples(CefBrowser b,java.nio.FloatBuffer samples){
        Voice v=screens.get(b);
        if(v!=null)v.samples(samples.remaining(),samples::get);
    }
    @Override public boolean getAudioParameters(CefBrowser cef,CefAudioParameters params) {
        if(cef==null)return false;
        for(var b:WDBrowsers.liveBrowsers()) if(b.getCefBrowser()==cef && (b.getBe()!=null || b.remoteTablet)) {
            int rate=params==null?44100:params.sampleRate;
            Voice old=screens.put(cef,new Voice(Math.clamp(rate,8000,96000)));
            if(old!=null) old.close();
            return true;
        }
        return false; // personal tabs always play through native Chromium
    }
    @Override public void onAudioStreamStarted(CefBrowser b,CefAudioParameters p,int channels) {
        if(b==null)return; Voice v=screens.get(b);
        if(v!=null) {
            if(p!=null) v.rate=Math.clamp(p.sampleRate,8000,96000);
            v.channels=channels;
        }
    }
    @Override public void onAudioStreamPacket(CefBrowser b,DataPointer data,int n,long pts) {
        if(b==null)return; Voice v=screens.get(b);
        if(v==null || v.closed || v.left+v.right<=0 || data==null || n<=0 || n>16384 || v.channels<1) return;
        try {
            // CEF passes planar float**. No pointer or native buffer crosses this callback.
            var channels=MemoryUtil.memPointerBuffer(data.getAddress(),Math.min(2,v.channels));
            var l=MemoryUtil.memFloatBuffer(channels.get(0),n);
            var r=channels.capacity()>1?MemoryUtil.memFloatBuffer(channels.get(1),n):l;
            v.samples(n,i->(l.get(i)+r.get(i))*0.5);
        } catch(Throwable e){forget(b);}
    }
    @Override public void onAudioStreamStopped(CefBrowser b){forget(b);}
    @Override public void onAudioStreamError(CefBrowser b,String error){forget(b);}
    // Native CEF can signal stream shutdown after the browser was already unregistered.
    public static void forget(CefBrowser b){if(b==null)return; Voice v=screens.remove(b);if(v!=null)v.close();}
    public static void silence(CefBrowser b){if(b==null)return; Voice v=screens.get(b);if(v!=null)v.silence();}
    static void screen(WDClientBrowser b) {
        var be=b.getBe();
        var v=screens.get(b.getCefBrowser());
        if(v==null)return;
        var s=be==null||be.isRemoved()||be.getLevel()!=Minecraft.getInstance().level?null:be.getScreen(b.getSide());
        if(s==null||s.browser!=b||b.isSuspended()){v.silence();return;}
        v.locate(C2SMessageKbTeleport.screenCenter(be.getBlockPos(),s.side,s.size.x,s.size.y),46,false,s.autoVolume?4:12);
    }
    static void remote(WDClientBrowser b,Vec3 pos,int radius,boolean audio){
        var voice=screens.get(b.getCefBrowser());
        if(voice!=null){
            if(audio)voice.locate(pos,radius,true);
            else voice.silence();
        }
    }
    public static void tick(Minecraft mc) {
        for(var b:WDBrowsers.liveBrowsers())if(b.getBe()!=null)screen(b);
        TabletViews.tick(mc);
    }
    public static void clear(){
        screens.values().forEach(Voice::close);screens.clear();

    }
}
