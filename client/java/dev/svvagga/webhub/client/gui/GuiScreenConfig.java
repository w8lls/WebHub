/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */
package dev.svvagga.webhub.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.client.gui.controls.*;
import dev.svvagga.webhub.client.gui.style.Glass;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.server_bound.C2SMessageScreenCtrl;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.Util;

import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;

public final class GuiScreenConfig extends WDScreen {
    private final ScreenBlockEntity te;
    private final BlockSide side;
    private TextField rx, ry, fade;
    private Button apply, rotate, sensor, done, sync;
    private Rotation rotation;
    private boolean invalid;
    private int x,y;

    public GuiScreenConfig(ScreenBlockEntity te, BlockSide side) {
        super(Component.translatable("webhub.ui.config"));
        this.te=te;
        this.side=side;
    }

    @Override public void init() {
        super.init();
        controls.clear();
        var s=te.getScreen(side);
        if(s==null){onClose();return;}
        x=(width-292)/2;
        y=(height-178)/2;
        rx=addControl(new TextField(x+22,y+64,60,12,"").setPlain());
        ry=addControl(new TextField(x+112,y+64,60,12,"").setPlain());
        apply=addControl(new GlassButton(Glass.tr("apply"),x+190,y+58,88,24,1));
        rotate=addControl(new GlassButton("",x+14,y+91,112,22,0));
        fade=addControl(new TextField(x+240,y+96,31,12,"").setPlain());
        sync=addControl(new GlassButton(Glass.tr("sync"),x+14,y+117,264,20,3));
        sensor=addControl(new GlassButton(Glass.tr("detach"),x+14,y+142,168,22,0));
        done=addControl(new GlassButton(Glass.tr("finish"),x+190,y+142,88,22,1));
        updateResolution(s.resolution);
        updateRotation(s.rotation);
        updateFade(s.pictureFade);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        var s=te.getScreen(side);
        if(s==null||te.isRemoved()){onClose();return;}
        g.fill(0,0,width,height,0x80030A1C);
        Glass.panel(g,x,y,292,178);
        Glass.icon(g,"screen",x+21,y+18,0xFF8FDEFF);
        g.text(minecraft.font,Glass.tr("config"),x+36,y+14,0xFFFFFFFF,false);
        g.text(minecraft.font,Glass.tr("record")+(s.owner==null?"—":s.owner.name),x+16,y+33,0xFFBEEAFF,false);
        Glass.field(g,x+14,y+58,76,24,rx.isFieldFocused());
        Glass.field(g,x+104,y+58,76,24,ry.isFieldFocused());
        g.text(minecraft.font,"×",x+94,y+66,0xFFFFFFFF,false);
        g.text(minecraft.font,Glass.tr("fade"),x+135,y+98,0xFFBEEAFF,false);
        Glass.field(g,x+233,y+90,45,24,fade.isFieldFocused());
        sync.setVisible(!(invalid || fade.isFieldFocused()));
        if(invalid || fade.isFieldFocused())g.text(minecraft.font,Glass.tr(invalid?"fadeInvalid":"fadeHint"),
                x+16,y+123,invalid?0xFFFF9C9C:0xFFA8C9EC,false);
        sensor.setDisabled(s.upgrades.isEmpty());
        for(var control:controls)control.draw(g,mx,my,dt);
    }
    @GuiSubscribe public void onClick(Button.ClickEvent ev) {
        var src=ev.getSource();
        if(src==done){if(submit())onClose();return;}
        var s=te.getScreen(side);
        if(s==null)return;
        if(src==sync){
            dev.svvagga.webhub.client.MediaClient.capture(te,side);
            return;
        }
        if(src==apply)submit();
        if(src==rotate)send(new C2SMessageScreenCtrl(te,side,Rotation.values()[(rotation.ordinal()+1)%Rotation.values().length]));
        if(src==sensor&&!s.upgrades.isEmpty())send(new C2SMessageScreenCtrl(te,side,s.upgrades.getFirst()));
    }
    @GuiSubscribe public void onEnter(TextField.EnterPressedEvent ev){submit();}
    private void send(C2SMessageScreenCtrl packet){WDNetworkRegistry.INSTANCE.sendToServer(packet);}
    private boolean submit(){
        var s=te.getScreen(side);
        if(s==null)return true;
        try{
            int w=Integer.parseInt(rx.getText().trim()), h=Integer.parseInt(ry.getText().trim());
            int distance=Integer.parseInt(fade.getText().trim());
            if(w>0 && h>0 && distance>=0 && distance<=128) {
                if(distance!=s.pictureFade) send(C2SMessageScreenCtrl.pictureFade(te,side,distance));
                if(w!=s.resolution.x || h!=s.resolution.y) send(C2SMessageScreenCtrl.resolution(te,side,new Vector2i(w,h)));
                invalid=false;
                return true;
            }
        }catch(NumberFormatException ignored){}
        invalid=true;
        return false;
    }
    public void updateResolution(Vector2i res){rx.setText(""+res.x);ry.setText(""+res.y);}
    public void updateRotation(Rotation r){rotation=r;rotate.setLabel(Glass.tr("rotate")+" "+r.getAngleAsInt()+"°");}
    public void updateFade(int value){fade.setText(Integer.toString(value));invalid=false;}
    @Override public boolean isForBlock(BlockPos p,BlockSide s){return p.equals(te.getBlockPos())&&s==side;}
}
