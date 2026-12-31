package dev.svvagga.webhub.client.gui.controls;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.svvagga.webhub.client.gui.style.Glass;

public class GlassButton extends StyledButton {
    private final int tone;
    private long pressedUntil;
    public GlassButton(String text,int x,int y,int width,int h,int tone) {
        super(text,x,y,width);
        this.tone = tone;
        setHeight(h);
    }
    public boolean over(int mx,int my) {
        return mx>=getX() && mx<getX()+getWidth() && my>=getY() && my<getY()+getHeight();
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (isDisabled() || !isVisible() || !super.mouseClicked(x,y,button)) return false;
        pressedUntil = System.nanoTime()+120000000L;
        return true;
    }
    @Override public void draw(GuiGraphicsExtractor g,int mx,int my,float tick) {
        if (!isVisible()) return;
        boolean hover = !isDisabled() && over(mx,my);
        boolean press = !isDisabled() && System.nanoTime()<pressedUntil;
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        int bg = switch(tone) {
            case 1 -> hover ? 0xFFA8F5FF : 0xFF78D9FF;
            case 2 -> hover ? 0xFFB33855 : 0xFF512B45;
            case 3 -> hover ? 0xFF385980 : 0xFF172747;
            default -> hover ? 0xFF405F94 : 0xFF25395B;
        };
        if (isDisabled()) bg=0xFF192843;
        if (press) bg=tone==1?0xFF54B2E7:0xFF112447;
        Glass.round(g,x,y,w,h,hover?0xFFA7DDFF:tone==1?0xFFB9FAFF:0x664A689B);
        Glass.round(g,x+1,y+1,w-2,h-2,bg);
        if (!isDisabled() && !press) g.fill(x+4,y+1,x+w-4,y+2,0x35FFFFFF);
        int color=isDisabled()?0xFF7185A6:tone==1?0xFF062247:"saved".equals(getIcon())?0xFFFFDA74:0xFFF0F7FF;
        int cy=y+h/2+(press?1:0);
        if (getIcon()!=null) Glass.icon(g,getIcon(),x+w/2,cy,color);
        else {
            String label=getLabel();
            if (font.width(label)>w-8) label=font.plainSubstrByWidth(label,w-18)+"...";
            g.text(font,label,x+(w-font.width(label))/2,cy-4,color,false);
        }
    }
}
