package local;

import java.awt.*;
import net.runelite.api.Client;
import net.runelite.api.widgets.WidgetInfo;

/** Bound to the actual chat widget so stretched mode and fixed mode share input geometry. */
final class FieldGuide {
    private final Client client;
    private String last="";
    private String[] fields;
    private volatile Rectangle bounds=new Rectangle();
    private volatile boolean open;
    private static final Color PAPER=new Color(0xf4e8ce),GOLD=new Color(0xffcd77),STONE=new Color(0xc4b69e);
    FieldGuide(Client client){this.client=client;}
    boolean press(Point p){
        if(!open||!bounds.contains(p))return false;
        open=false;return true;
    }
    boolean dismiss(){
        if(!open)return false;
        open=false;return true;
    }
    private static void put(Graphics2D g,String text,int x,int y,int size,Color color){
        g.setFont(new Font("Segoe UI",Font.BOLD,size));g.setColor(color);g.drawString(text,x,y);
    }
    void render(Graphics2D raw){
        var w=client.getWidget(162,574);
        if(w!=null&&w.getText()!=null&&!w.getText().equals(last)){
            last=w.getText();
            fields=last.split("[|]",-1);
            open=fields.length==18;
        }
        if(!open)return;
        var chat=client.getWidget(WidgetInfo.CHATBOX_MESSAGES);
        if(chat==null||chat.isHidden())chat=client.getWidget(WidgetInfo.CHATBOX_PARENT);
        var area=chat==null?new Rectangle():chat.getBounds();
        int x=area.width>=420?area.x+2:6,y=area.width>=420?area.y+1:client.getCanvasHeight()-159;
        int width=area.width>=420?Math.min(area.width-4,510):498;
        bounds=new Rectangle(x,y,width,116);
        Graphics2D g=(Graphics2D)raw.create(x,y,width,116);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x191d1c));g.fillRect(0,0,width,116);
        g.setColor(new Color(0x363029));g.fillRect(0,0,width,24);
        g.setColor(new Color(0x947341));g.drawRect(0,0,width-1,115);g.drawLine(8,75,width-9,75);
        String[] f=fields;
        put(g,f[1]+"   /   "+f[2],9,17,14,GOLD);
        put(g,"HP "+f[3]+"     Max hit "+f[4],width-231,16,12,PAPER);
        put(g,"×",width-21,18,17,GOLD);
        put(g,"Atk "+f[8]+"     Str "+f[9]+"     Def "+f[10]+"     Ranged "+f[11]+"     Magic "+f[12],9,38,12,PAPER);
        put(g,"Slayer  "+String.format(java.util.Locale.US,"%,d",Integer.parseInt(f[16]))+" XP",width-146,38,12,GOLD);
        var bonuses=f[15].split(",");
        put(g,"Weak   "+f[13]+" "+java.util.Arrays.stream(bonuses).mapToInt(Integer::parseInt).min().orElse(0),9,55,12,new Color(0x99deb8));
        put(g,"Strong   "+f[14]+" +"+java.util.Arrays.stream(bonuses).mapToInt(Integer::parseInt).max().orElse(0),156,55,12,new Color(0xf3a58e));
        put(g,f[7],width-146,55,12,STONE);
        put(g,"Attack every "+f[5]+" ticks    /    Aggro "+f[6]+" tiles    /    Defence  "+f[15].replace(",","   "),9,70,11,STONE);
        put(g,"Drops",9,91,12,GOLD);
        String line="";int baseline=91;
        g.setFont(new Font("Segoe UI",Font.BOLD,12));
        for(String part:f[17].split("  /  ")){
            String more=line.isEmpty()?part:line+"  ·  "+part;
            if(!line.isEmpty()&&g.getFontMetrics().stringWidth(more)>width-66){
                put(g,line,54,baseline,12,PAPER);baseline+=16;line=part;
            }else line=more;
        }
        put(g,line,54,baseline,12,PAPER);
        g.dispose();
    }
}
