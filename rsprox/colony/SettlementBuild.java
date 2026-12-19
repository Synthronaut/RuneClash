package colony;

import java.awt.*;
import java.awt.event.KeyEvent;
import net.runelite.api.widgets.JavaScriptCallback;
import java.util.ArrayList;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.widgets.Widget;

/** Build planner. The client owns the ghost only. Alter owns the actual geometry. */
final class SettlementBuild {
    private static final int GRAPHIC=5, TEXT=4; // widget types in the installed rev 228 API
    private static final Color GOLD=new Color(0xffcf78);
    private static final String[] OPS={"claim","survey","wall","repair","strike","remove","rename"};
    private static final String[] LABEL={"Claim","Survey","Wall","Repair","Breach","Salvage","Rename"};
    private static final String[] DIR={"West","North","East","South"};
    private final PartyControls p;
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
    // Rev 228 uses 161:83 (or 164:80 in bottom-line mode) for side tab 7.
    // Keep the client's real stone, selected background, frame and clipping.
    private Widget host, title, nameField, bounds, cost, detail, worker, confirm, confirmText;
    private final Widget[] pieces=new Widget[6], labels=new Widget[6];
    private Widget flag;
    private final ArrayList<Widget> arrows=new ArrayList<>();
    private int priorTab=3;
    private boolean appeared;
    private long switchAt;
    private volatile Rectangle[] otherTabs={};
    boolean otherTab(int x,int y){
        for(Rectangle r:otherTabs)if(r.contains(x,y))return true;
        return false;
    }
    void locate(){
        boolean normal=p.c.getWidget(161,42)!=null && !p.c.getWidget(161,42).isHidden();
        int group=normal?161:164;
        Widget tab=p.c.getWidget(group,normal?43:38);
        Widget glyph=p.c.getWidget(group,normal?50:44);
        if(tab==null||glyph==null){button=new Rectangle();return;}
        tab.setHidden(false);
        tab.setAction(0,"Build");tab.setName("");
        glyph.setHidden(false);
        if(glyph.getSpriteId()!=221||glyph.getWidth()!=25){
            glyph.setSpriteId(221);
            glyph.setPos(normal?7:103,5,0,0).setSize(25,25,0,0);
            glyph.revalidate();
        }
        button=tab.getBounds();
        if(!open)return;
        Widget parent=p.c.getWidget(group,normal?83:80);
        if(parent==null||parent.isHidden()){
            if(appeared)leave(false);
            else if(System.nanoTime()-switchAt>3_000_000_000L)leave(true);
            return;
        }
        appeared=true;
        panel=parent.getBounds();
        if(host!=parent || title==null || parent.getChild(title.getIndex())!=title){
            host=parent;
            createPanel();
        }
        ArrayList<Rectangle> row=new ArrayList<>();
        int start=normal?43:38;
        for(int i=start;i<start+7;i++){
            Widget stone=p.c.getWidget(group,i);
            if(stone!=null && stone!=tab && !stone.isHidden())row.add(stone.getBounds());
        }
        for(int i=0;i<7;i++){
            Widget stone=p.c.getWidget(group,(normal?59:52)+i);
            if(stone!=null && !stone.isHidden())row.add(stone.getBounds());
        }
        otherTabs=row.toArray(Rectangle[]::new);
        refresh();
    }
    private Widget child(int type,int x,int y,int w,int h){
        Widget n=host.createChild(-1,type);
        n.setPos(x,y,0,0).setSize(w,h,0,0);
        n.revalidate();
        return n;
    }
    private Widget picture(int sprite,int x,int y,int w,int h){
        return child(GRAPHIC,x,y,w,h).setSpriteId(sprite);
    }
    private Widget text(String value,int x,int y,int w,int h,int font,int color){
        Widget n=child(TEXT,x,y,w,h);
        n.setFontId(font).setTextColor(color).setTextShadowed(true).setXTextAlignment(1).setYTextAlignment(1);
        n.setText(value);
        return n;
    }
    private void action(Widget n,String label,int x,int y){
        n.setAction(0,label);
        n.setHasListener(true);
        n.setOnOpListener((JavaScriptCallback)e->{
            if(open && appeared)click(panel.x+x,panel.y+y,1);
        });
    }
    private void createPanel(){
        arrows.clear();
        title=text("Construction",0,1,190,19,496,0xff981f);
        nameField=text("",4,20,182,18,495,0xffdf83);
        action(nameField,"Edit settlement name",95,25);
        int[] items={-1,952,960,2347,1265,8794};
        for(int i=0;i<6;i++){
            int x=2+i%2*94,y=41+i/2*36;
            pieces[i]=picture(293,x,y,91,34);
            Widget art=i==0?picture(422,x+8,y+3,14,27):child(GRAPHIC,x+3,y+4,26,26);
            if(i==0)flag=art;
            else art.setItemId(items[i]).setItemQuantity(1).setItemQuantityMode(0);
            labels[i]=text(LABEL[i],x+28,y,61,34,495,0xff981f);
            action(pieces[i],LABEL[i],x+35,y+15);
            action(art,LABEL[i],x+35,y+15);
            action(labels[i],LABEL[i],x+35,y+15);
        }
        bounds=picture(1217,12,151,15,15);
        action(bounds,"Toggle boundary",18,157);
        action(text("Bounds",30,149,49,18,495,0xff981f),"Toggle boundary",18,157);
        worker=text("",78,149,109,18,494,0xffd68b);
        var left=picture(425,5,170,27,21);
        var right=picture(426,158,170,27,21);
        action(left,"Rotate left",18,181);
        action(right,"Rotate right",172,181);
        arrows.add(left);arrows.add(right);
        cost=text("",33,169,124,22,495,0xff981f);
        detail=text("",3,192,184,32,495,0xffffff);
        action(picture(293,2,227,75,32),"Cancel",30,241);
        action(text("Cancel",2,227,75,32,496,0xff981f),"Cancel",30,241);
        confirm=picture(293,80,227,108,32);
        confirmText=text("Confirm",80,227,108,32,496,0xff981f);
        action(confirm,"Confirm",145,241);
        action(confirmText,"Confirm",145,241);
    }
    private void refresh(){
        var actor=p.members[p.selected];
        title.setText("Construction  <col=ffff00>"+p.stats[p.selected].construction()+"</col>");
        nameField.setFontId(draft.length()>14?494:495);
        String line=editing?draft+"*":draft+(draft.length()>14?"":"  <col=ff981f>Edit</col>");
        nameField.setText(line);
        for(int i=0;i<6;i++){
            pieces[i].setSpriteId(i==tool?294:293);
            labels[i].setTextColor(i==tool?0xffffff:origin==null?0xa69b85:0xff981f);
            if(i==0){
                String label=origin==null?"Claim":"Relocate";
                labels[i].setText(label);
                pieces[i].setAction(0,label);labels[i].setAction(0,label);flag.setAction(0,label);
            }
        }
        worker.setText(actor.name()+"  <col=ff981f>"+(planning?"Paused":"...")+"</col>");
        bounds.setSpriteId(show?1217:1215);
        for(Widget n:arrows)n.setHidden(!wall());
        String amount=switch(tool){
            case 0 -> origin==null?"12 x 12   Free":"12 x 12   Move";
            case 1 -> "8 x 8   1 log";
            case 6 -> "Name settlement";
            default -> DIR[rot]+(tool==2||tool==3?"   1 log":"   [R]");
        };
        cost.setText(amount);
        boolean ok=planning && target!=null && valid() && preview==revision;
        String info=tool==0&&origin!=null?"Move resets surveys":"Select a tile";
        if(tool==6)info="Type a name and confirm";
        else if(tool==4)info="Two hits open a breach";
        else if(tool==5)info="Salvage a built wall";
        if(target!=null && tool!=6)info=p.ack<requested?"Checking site...":!ok?quote:
            target.x+", "+target.y+"   "+quote.split(",")[1]+" ticks"+(proposedPad==null?"":"<br>Teal marks your return");
        if(!hint.isEmpty())info=hint;
        detail.setText(info);
        detail.setTextColor(target!=null&&!ok?0xff9a72:0xffeca8);
        confirm.setSpriteId(ok?294:293);
        confirmText.setText(tool==0&&origin!=null?"Relocate":tool==6?"Rename":"Confirm");
        confirmText.setTextColor(ok?0xffffff:0xb4a68e);
    }
    void enter(){
        if(open||!p.ready||p.c.isMenuOpen())return;
        priorTab=p.c.getVarcIntValue(171);
        if(priorTab<0||priorTab>13||priorTab==7||priorTab==8)priorTab=3;
        if(p.send("tab",7,0)==0||p.send("build",1,0)==0)return;
        wasFree=p.free;p.free=true;p.patrol=false;p.calendarOpen=false;
        p.c.setWidgetSelected(false);
        draft=name;tool=origin==null?0:2;rot=0;hint="";target=null;editing=false;
        switchAt=System.nanoTime();appeared=false;open=true;
    }
    void leave(){leave(true);}
    void leave(boolean restore){
        if(!open||p.send("build",0,wasFree?1:0)==0)return;
        if(restore)p.send("tab",priorTab,0);
        p.free=wasFree;open=false;editing=false;target=null;appeared=false;
        otherTabs=new Rectangle[0];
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
            if(!appeared)return;
            if(b>=19 && b<40){
                editing=true;
                if(origin!=null){tool=6;target=origin;preview=revision;inspect();}
                return;
            }
            if(b>=41 && b<149){
                int i=(b-41)/36*2+(a>=95?1:0);
                if(origin==null && i!=0){hint="Plant the standard first";return;}
                tool=i;target=null;preview=revision;return;
            }
            if(b>=149&&b<168 && a<80){show=!show;return;}
            if(b>=168&&b<=192 && wall()){rot=(rot+(a<33?3:1))%4;inspect();return;}
            if(b>=226&&b<=261){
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
    // Only world-space previews belong in the scene overlay.
    void draw(Graphics2D src){
        if(!open || !appeared)return;
        Graphics2D g=(Graphics2D)src.create();
        try{
            Rectangle frame=panel;
            java.awt.geom.Area view=new java.awt.geom.Area(new Rectangle(p.left,p.top,p.right-p.left,p.bottom-p.top));
            view.subtract(new java.awt.geom.Area(new Rectangle(frame.x-26,frame.y-36,frame.width+52,frame.height+72)));
            g.clip(view);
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
        }finally{g.dispose();}
    }
}
