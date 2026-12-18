package colony;

import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.widgets.Widget;

/** Build planner. The client owns the ghost only. Alter owns the actual geometry. */
final class SettlementBuild {
    private static final Color GOLD=new Color(0xffcf78), IVORY=new Color(0xffeac3), DIM=new Color(0xc4aa84);
    private static final String[] OPS={"claim","survey","wall","repair","strike","remove","rename"};
    private static final String[] LABEL={"Standard","Survey","Wall","Repair","Breach","Dismantle","Rename"};
    private static final String[] DIR={"West","North","East","South"};
    private static final int W=228,H=322;
    private final PartyControls p;
    private BufferedImage icon;
    volatile Rectangle button=new Rectangle(), panel=new Rectangle();
    volatile boolean open,editing;
    boolean planning,show=true;
    Point origin,pad,target;
    final ArrayList<Point> plots=new ArrayList<>();
    String name="Haven",draft="",hint="";
    long revision,preview,requested;
    String quote="-";
    Point proposedPad;
    int tool,rot;
    private boolean wasFree;
    SettlementBuild(PartyControls p){this.p=p;}
    private Point point(String s){
        if(s.equals("-"))return null;
        String[] a=s.split(",");
        return new Point(Integer.parseInt(a[0]),Integer.parseInt(a[1]));
    }
    void read(String data,boolean fresh){
        String[] a=data.split(":",-1);
        if(a.length<8||!"site3".equals(a[0]))return;
        if(fresh){open=editing=false;target=null;}
        revision=Long.parseLong(a[1]);
        name=a[3];origin=point(a[4]);pad=point(a[5]);planning="1".equals(a[6]);
        quote=a.length>8?a[8]:"-";
        proposedPad=quote.startsWith("OK,")?point(quote.split(",",3)[2]):null;
        plots.clear();
        if(!a[7].isEmpty())for(String t:a[7].split(";"))plots.add(point(t));
    }
    void locate(Widget friends,Widget chat){
        if(friends==null||friends.isHidden())friends=p.c.getWidget(164,40);
        if(friends==null||friends.isHidden()){button=new Rectangle();return;}
        Rectangle b=friends.getBounds();
        Rectangle a=chat==null?null:chat.getBounds();
        if(a==null||a.isEmpty()||Math.abs(a.y-b.y)>5||Math.abs(a.x+a.width-b.x)>5)
            a=new Rectangle(b.x-b.width,b.y,b.width,b.height);
        button=a;
        if(icon==null)try{
            icon=ImageIO.read(p.folder.resolve("../../runelite/runelite-client/src/main/resources/skill_icons/construction.png").normalize().toFile());
        }catch(Exception ignored){icon=new BufferedImage(1,1,2);}
    }
    void enter(){
        if(open||!p.ready||p.c.isMenuOpen())return;
        if(p.send("build",1,0)==0)return;
        wasFree=p.free;p.free=true;p.patrol=false;p.calendarOpen=false;
        p.c.setWidgetSelected(false);
        draft=name;tool=origin==null?0:2;rot=0;hint="";target=null;editing=false;open=true;
    }
    void leave(){
        if(p.send("build",0,wasFree?1:0)==0)return;
        p.free=wasFree;open=false;editing=false;target=null;
    }
    private void inspect(){
        if(target!=null)requested=p.send("look:"+OPS[tool]+":"+rot+":"+preview+":Haven",target.x,target.y);
    }
    private boolean valid(){return requested>0 && p.ack>=requested && quote.startsWith("OK,");}
    void key(int code,char ch){
        if(!open)return;
        if(code==KeyEvent.VK_ESCAPE){if(editing)editing=false;else leave();return;}
        if(editing){
            if(code==KeyEvent.VK_ENTER)editing=false;
            else if(code==KeyEvent.VK_BACK_SPACE && !draft.isEmpty())draft=draft.substring(0,draft.length()-1);
            else if(draft.length()<20 && String.valueOf(ch).matches("[A-Za-z0-9 -]"))draft+=ch;
        }else if(code==KeyEvent.VK_R && wall()){rot=(rot+1)%4;inspect();}
    }
    boolean wall(){return tool>=2 && tool<=5;}
    void click(int x,int y,int btn){
        if(!open){if(button.contains(x,y))enter();return;}
        if(btn==3){if(target!=null){target=null;hint="";}else leave();return;}
        if(button.contains(x,y)){leave();return;}
        int a=x-panel.x,b=y-panel.y;
        editing=false;hint="";
        if(panel.contains(x,y)){
            if(b<33 && a>194){leave();return;}
            if(b>=42 && b<70){editing=true;return;}
            if(b>=78 && b<190){
                int i=(b-78)/28*2+(a>=114?1:0);
                if(i==7){show=!show;return;}
                if(origin==null && i!=0){hint="Plant the standard first";return;}
                tool=i;target=i==6?origin:null;preview=revision;editing=i==6;inspect();return;
            }
            if(b>=193&&b<=219 && wall()){rot=(rot+1)%4;inspect();return;}
            if(b>=274&&b<=305){
                if(a<78){leave();return;}
                if(target==null||!planning){hint="Pick a tile first";return;}
                if(!valid())return;
                if(preview!=revision){target=null;hint="Site changed. Pick again.";return;}
                String label=draft.trim().replace(' ','_');
                if(!label.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,19}")){hint="Enter a settlement name";return;}
                if(p.send("site:"+OPS[tool]+":"+rot+":"+preview+":"+label,target.x,target.y)>0)leave();
            }
            return;
        }
        if(tool==6||!p.inViewport(x,y)||p.overHud(x,y))return;
        target=p.pickTile(x,y);preview=revision;inspect();
        if(target==null)hint="Choose a visible tile";
    }
    private Polygon tile(int x,int y){
        LocalPoint t=LocalPoint.fromWorld(p.c,x,y);
        return t==null?null:Perspective.getCanvasTilePoly(p.c,t);
    }
    private void perimeter(Graphics2D g,Point a,int n,Color c){
        if(a==null)return;
        g.setColor(c);
        for(int i=-n;i<n;i++)for(int j=-n;j<n;j++){
            if(i!=-n&&j!=-n&&i!=n-1&&j!=n-1)continue;
            Polygon poly=tile(a.x+i,a.y+j);
            if(poly!=null)g.fill(poly);
        }
    }
    private void stone(Graphics2D g,int x,int y,int w,int h,String text,boolean lit){
        g.setPaint(new GradientPaint(x,y,new Color(lit?0x88552a:0x514332),x,y+h,new Color(lit?0x512a16:0x2a211a)));
        g.fillRect(x,y,w,h);g.setColor(lit?GOLD:new Color(0x887052));g.drawRect(x,y,w-1,h-1);
        g.setColor(lit?IVORY:DIM);g.drawString(text,x+(w-g.getFontMetrics().stringWidth(text))/2,y+h/2+4);
    }
    void draw(Graphics2D src){
        Graphics2D g=(Graphics2D)src.create();
        try{
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            var mouse=p.c.getMouseCanvasPosition();
            Rectangle b=button;
            boolean hover=mouse!=null&&b.contains(mouse.getX(),mouse.getY());
            g.setFont(new Font("Dialog",Font.BOLD,11));
            if(!b.isEmpty()){
                stone(g,b.x,b.y,b.width,b.height,"",open||hover);
                if(icon!=null&&icon.getWidth()>1)g.drawImage(icon,b.x+(b.width-24)/2,b.y+(b.height-24)/2,24,24,null);
                else {g.setColor(GOLD);g.drawString("Build",b.x+1,b.y+20);}
                if(hover&&!open)stone(g,b.x,b.y-25,60,23,"Build",true);
            }
            if(!open)return;
            if(show){
                perimeter(g,origin,6,new Color(96,222,194,78));
                for(Point t:plots)perimeter(g,t,4,new Color(96,222,194,78));
            }
            if(target!=null){
                boolean known=p.work.known(target.x,target.y) && valid();
                if(known && proposedPad!=null){
                    var padTile=tile(proposedPad.x,proposedPad.y);
                    if(padTile!=null){g.setColor(new Color(50,244,207,174));g.fill(padTile);}
                }
                if(tool<2)perimeter(g,target,tool==0?6:4,new Color(255,191,65,108));
                Polygon poly=tile(target.x,target.y);
                if(poly!=null){
                    g.setColor(known?new Color(255,190,54,115):new Color(240,50,20,165));g.fill(poly);
                    g.setColor(GOLD);g.draw(poly);
                    if(wall()&&poly.npoints>=4){
                        int i=rot,j=(rot+1)%4;
                        g.setStroke(new BasicStroke(5));g.drawLine(poly.xpoints[i],poly.ypoints[i],poly.xpoints[j],poly.ypoints[j]);
                        g.setStroke(new BasicStroke(1));
                    }
                }
            }
            panel=new Rectangle(Math.max(4,b.isEmpty()?p.right-W-8:b.x+b.width-W/6-8),Math.max(5,(b.isEmpty()?p.bottom-43:b.y)-H-4),W,H);
            if(panel.x+W>p.right)panel.x=p.right-W-5;
            g.translate(panel.x,panel.y);
            g.setColor(new Color(0x160f0b));g.fillRect(0,0,W,H);
            g.setPaint(new GradientPaint(0,0,new Color(0x49372a),0,H,new Color(0x211b16)));
            g.fillRect(3,3,W-6,H-6);g.setColor(new Color(0xab804f));g.drawRect(3,3,W-7,H-7);
            g.setColor(GOLD);g.setFont(new Font("Serif",Font.BOLD,18));g.drawString("Build",13,27);
            g.setFont(new Font("Dialog",Font.BOLD,11));g.setColor(DIM);
            g.drawString(planning?"PAUSED   /   WASD":"Pausing...",76,25);g.drawString("X",205,25);
            stone(g,11,42,206,27,editing?draft+"|":draft+"  ·  Edit",editing);
            for(int i=0;i<8;i++){
                String label=i==7?(show?"Bounds: on":"Bounds: off"):i==0&&origin!=null?"Relocate":LABEL[i];
                stone(g,11+i%2*104,78+i/2*28,102,25,label,tool==i);
            }
            String cost=switch(tool){
                case 0->origin==null?"Free stake   /   12 x 12":"Resets surveys · keeps walls";
                case 1->"1 log   /   8 x 8 frontier";
                case 2,3->"1 log    /    R   "+DIR[rot];
                case 4,5->"R   Rotate    /    "+DIR[rot];
                default->"Click the name to edit";
            };
            stone(g,11,194,206,25,cost,wall());
            g.setColor(IVORY);g.drawString(p.members[p.selected].name()+"   ·   "+(target==null?"Pick a tile":target.x+", "+target.y),13,240);
            g.setColor(GOLD);
            String info=tool==4?"Two hits open a breach":tool==0?"Keep a clear return path":"Worker must reach the site";
            if(target!=null)info=p.ack<requested?"Checking site...":valid()?
                (proposedPad!=null?"Teal: return tile  /  ":"Work: ")+quote.split(",")[1]+" ticks":quote;
            if(!hint.isEmpty())info=hint;
            if(g.getFontMetrics().stringWidth(info)>201)g.setFont(new Font("Dialog",Font.PLAIN,10));
            g.drawString(info,13,260);
            g.setFont(new Font("Dialog",Font.BOLD,11));
            stone(g,11,275,64,30,"Cancel",false);
            stone(g,79,275,138,30,tool==0&&origin!=null?"Move standard":"Confirm",target!=null&&planning&&valid());
        }finally{g.dispose();}
    }
}
