package dev.svvagga.webhub.cef;

import com.cinemamod.mcef.MCEFBrowser;
import dev.svvagga.webhub.client.*;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.*;
import dev.svvagga.webhub.utilities.browser.handlers.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import net.minecraft.client.Minecraft;
import org.cef.browser.CefFrame;
import org.cef.callback.CefQueryCallback;

/** Keeps the existing MCEF surface contract. No native JCEF handle is created. */
final class HostBrowser extends MCEFBrowser {
    final int id;
    private volatile String url;
    private volatile boolean closed,painted;
    private boolean focused;
    private int loading=1,cursor;
    private double zoom;
    private long birth=System.nanoTime();
    private ByteBuffer upload;
    // Small remote tablets use a latest-frame mailbox. Acknowledge the IPC read
    // without waiting a whole Minecraft frame. Never recycle the image in use by the GPU.
    private static final class Mailbox {
        ByteBuffer pending, spare;
        int w,h;
    }
    private volatile Mailbox mailbox=new Mailbox();
    private void postViewer(WDCef.Run run,ByteBuffer image,int w,int h){
        var box=mailbox;
        boolean schedule;
        synchronized(box){
            schedule=box.pending==null;
            if(schedule){box.pending=box.spare;box.spare=null;}
            if(box.pending==null||box.pending.capacity()!=w*h*4)box.pending=ByteBuffer.allocateDirect(w*h*4);
            box.pending.clear().put(image.duplicate()).flip();
            box.w=w;box.h=h;
        }
        if(schedule)Minecraft.getInstance().execute(()->{
            if(closed||!WDCef.active(run)||box!=mailbox)return;
            ByteBuffer latest;int fw,fh;
            synchronized(box){latest=box.pending;box.pending=null;fw=box.w;fh=box.h;}
            try{
                onPaint(this,false,null,latest,fw,fh);
                if(!painted)Log.info("CEF surface %d first frame %dx%d",id,fw,fh);
                painted=true;timedOut=false;
                if(getSink() instanceof WDClientBrowser v)v.surfaceError=false;
            }finally{synchronized(box){box.spare=latest;}}
        });
        if(WDCef.active(run))cmd(24);
    }
    private int width,height;
    private final boolean personal;
    private boolean visible=true;
    private int requestedWidth,requestedHeight;
    private boolean timedOut;
    void restore(){
        if(closed)return;
        birth=System.nanoTime();painted=false;timedOut=false;width=height=0;upload=null;mailbox=new Mailbox();
        text(personal?1:2,url);
        if(requestedWidth>0)resize(requestedWidth,requestedHeight);
        setWindowVisibility(visible);setZoomLevel(zoom);setFocus(focused);
    }
    HostBrowser(int id,String url,boolean personal){super(null,url,false,false);this.id=id;this.url=url;this.personal=personal;}
    void text(int op,String s){if(!closed)WDCef.send(op,id,s.getBytes(StandardCharsets.UTF_8));}
    private void cmd(int op,int... ints){
        if(closed)return;
        var p=ByteBuffer.allocate(4*ints.length).order(ByteOrder.LITTLE_ENDIAN);
        for(int i:ints)p.putInt(i);
        WDCef.send(op,id,p.array());
    }
    void checkFirstFrame(){
        if(closed||painted||timedOut||!visible)return;
        if(getSink() instanceof WDClientBrowser view && view.shouldSkipPaint()){birth=System.nanoTime();return;}
        if(System.nanoTime()-birth>45_000_000_000L)viewError(45);
    }
    private void viewError(int code){
        timedOut=true;
        Log.error("CEF surface "+id+" unavailable, reason="+code+" (host kept alive)");
        if(getSink() instanceof WDClientBrowser v)v.surfaceError=true;
    }
    // The host waits for op 24 before sending another patch for this surface.
    // Keep an intact BGRA backing image, with no render-thread lock around pipe I/O.
    void paint(DataInputStream s,int size,WDCef.Run run)throws IOException{
        int w=WDCef.le(s),h=WDCef.le(s),x=WDCef.le(s),y=WDCef.le(s),dw=WDCef.le(s),dh=WDCef.le(s);
        if(w<1||h<1||w>4096||h>4096||x<0||y<0||dw<=0||dh<=0||dw>w-x||dh>h-y||size!=24+4*dw*dh)
            throw new IOException("invalid frame region");
        if(closed){s.skipNBytes(size-24);return;}
        if(upload==null||width!=w||height!=h){
            if(dw!=w||dh!=h)throw new IOException("missing first frame");
            upload=ByteBuffer.allocateDirect(w*h*4);
            width=w;height=h;
        }
        var image=upload;
        image.clear();
        // Pack full-width rows in larger reads, but never read across a protocol record.
        int batch=dw==w?Math.max(1,run.scratch.length/(4*w)):1;
        for(int row=0;row<dh;row+=batch){
            int bytes=4*dw*Math.min(batch,dh-row);
            s.readFully(run.scratch,0,bytes);
            image.put(4*((y+row)*w+x),run.scratch,0,bytes);
            run.lastRead=System.nanoTime();
        }
        if(getSink() instanceof WDClientBrowser viewer && viewer.remoteTablet && w*h<=960*540){
            if(!closed && WDCef.active(run))postViewer(run,image,w,h);
            return;
        }
        Minecraft.getInstance().execute(()->{
            if(closed||!WDCef.active(run))return;
            try{
                var region=(dw==w&&dh==h)?null:new java.awt.Rectangle[]{new java.awt.Rectangle(x,y,dw,dh)};
                onPaint(this,false,region,image,w,h);
                if(!painted)Log.info("CEF surface %d first frame %dx%d",id,w,h);
                painted=true;timedOut=false;
                if(getSink() instanceof WDClientBrowser v)v.surfaceError=false;
            }finally{if(WDCef.active(run))cmd(24);}
        });
    }
    void event(int op,byte[] data){
        if(closed)return;
        ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int n=data.length==4?b.getInt(0):0;
        if(op==8){SpatialSound.startHost(this,n);return;}
        if(op==9){SpatialSound.hostSamples(this,b.asFloatBuffer());return;}
        if(op==12){SpatialSound.forget(this);return;}
        Minecraft.getInstance().execute(()->{
            if(closed)return;
            switch(op){
                case 2 -> {if(getSink() instanceof WDClientBrowser view && view.getBe()!=null)view.sensitiveField=true;url=new String(data,StandardCharsets.UTF_8);DisplayHandler.INSTANCE.onAddressChange(this,main,url);}
                case 3 -> DisplayHandler.INSTANCE.onTitleChange(this,new String(data,StandardCharsets.UTF_8));
                case 4 -> {loading=n;if((n&1)!=0 && getSink() instanceof WDClientBrowser v && v.getBe()!=null)v.sensitiveField=true;}
                case 5 -> {
                    for(var view:WDBrowsers.liveBrowsers())if(view.getCefBrowser()==this){
                        WDPageInjector.inject(view);
                        if(view.getBe()!=null)MediaClient.attach(view);else OverlayBrowser.attachFullscreen(view);
                        break;
                    }
                }
                case 6 -> WDRouter.INSTANCE.onQuery(this,main,0,new String(data,StandardCharsets.UTF_8),false,ACK);
                case 7 -> OverlayBrowser.fullscreen(this,n!=0);
                case 10 -> cursor=n;
                case 16 -> viewError(n);
                case 11 -> {if(n!=-3)Log.warning("CEF navigation error %d",n);}
            }
        });
    }
    private static final CefQueryCallback ACK=new CefQueryCallback(){
        public void success(String s){} public void success(ByteBuffer b){}
        public void failure(int code,String reason){} public boolean isPersistent(){return false;}
    };
    private final CefFrame main=new CefFrame(){
        public boolean isMain(){return true;}
        public boolean isValid(){return !closed;}
        public boolean isFocused(){return focused;}
        public String getName(){return "";}
        public String getURL(){return url;}
        public String getIdentifier(){return String.valueOf(id);}
        public CefFrame getParent(){return null;}
        public void dispose(){}
        public void executeJavaScript(String s,String u,int i){text(6,s);}
        private void edit(String name){text(6,"document.execCommand('"+name+"')");}
        public void cut(){edit("cut");} public void copy(){edit("copy");}public void paste(){edit("paste");}
        public void selectAll(){edit("selectAll");}public void undo(){edit("undo");}public void redo(){edit("redo");}
    };
    @Override public CefFrame getMainFrame(){return main;}
    @Override public CefFrame getFocusedFrame(){return main;}
    @Override public int getIdentifier(){return id;}
    @Override public String getURL(){return url;}
    @Override public void loadURL(String u){if(u!=null){url=u;text(5,u);}}
    @Override public void executeJavaScript(String code,String ignored,int line){text(6,code);}
    @Override public void setFocus(boolean f){focused=f;cmd(7,f?1:0);}
    @Override public void resize(int w,int h){requestedWidth=w;requestedHeight=h;cmd(4,w,h,(int)Math.round(1000*getDeviceScaleFactor()));}
    @Override public void setWindowVisibility(boolean f){if(f&&!visible)birth=System.nanoTime();visible=f;cmd(8,f?1:0);}
    @Override public void refresh(){cmd(9);}
    @Override public boolean canGoBack(){return (loading&2)!=0;}
    @Override public boolean canGoForward(){return (loading&4)!=0;}
    @Override public boolean isLoading(){return (loading&1)!=0;}
    @Override public void goBack(){cmd(10);}
    @Override public void goForward(){cmd(11);}
    @Override public void reload(){cmd(12);}
    @Override public void reloadIgnoreCache(){cmd(12);}
    @Override public void stopLoad(){cmd(13);}
    @Override public double getZoomLevel(){return zoom;}
    @Override public void setZoomLevel(double z){zoom=z;cmd(14,(int)(100*z));}
    @Override public int getCursorOrdinalId(){return cursor;}
    @Override public void sendMouseMove(int x,int y){cmd(15,x,y);}
    @Override public void sendMousePress(int x,int y,int button){cmd(16,x,y,button);}
    @Override public void sendMouseRelease(int x,int y,int button){cmd(17,x,y,button);}
    @Override public void sendMouseWheel(int x,int y,double steps,int mods){cmd(18,x,y,(int)Math.round(120*steps));}
    @Override public void sendKeyPress(int k,long scan,int mods){cmd(19,k,(int)scan,mods);}
    @Override public void sendKeyRelease(int k,long scan,int mods){cmd(20,k,(int)scan,mods);}
    @Override public void sendKeyTyped(char c,int mods){cmd(21,c,0,mods);}
    @Override public void close(boolean force){close();}
    @Override public void close(){
        if(closed)return;
        cmd(3);closed=true;WDCef.views.remove(id);SpatialSound.forget(this);releaseFrameBuffer();
    }
}
