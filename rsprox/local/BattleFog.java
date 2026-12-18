package local;

import java.awt.*;
import java.awt.geom.*;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.callback.Hooks;
import net.runelite.client.ui.overlay.*;

/** Team sight is determined by the simulation, not by the camera distance. */
final class BattleFog extends Overlay implements Hooks.RenderableDrawListener {
    private final Client client;
    private final TacticalMap map;
    private final int[] rows=new int[31];
    private int bx,by;
    private String last="";
    private boolean valid;
    final Overlay minimap=new Overlay(){
        { setLayer(OverlayLayer.ABOVE_WIDGETS);setPosition(OverlayPosition.DYNAMIC); }
        public Dimension render(Graphics2D g){
            if(!valid||client.getGameState()!=GameState.LOGGED_IN||client.getLocalPlayer()==null)return null;
            var center=client.getLocalPlayer().getLocalLocation();
            var o=Perspective.localToMinimap(client,center);
            var a=Perspective.localToMinimap(client,new LocalPoint(center.getX()+1280,center.getY()));
            var b=Perspective.localToMinimap(client,new LocalPoint(center.getX(),center.getY()+1280));
            if(o==null||a==null||b==null)return null;
            var copy=(Graphics2D)g.create();
            copy.clip(new Ellipse2D.Double(o.getX()-71,o.getY()-71,142,142));
            copy.transform(new AffineTransform((a.getX()-o.getX())*.1,(a.getY()-o.getY())*.1,
                (b.getX()-o.getX())*.1,(b.getY()-o.getY())*.1,o.getX(),o.getY()));
            copy.translate((bx-client.getBaseX())-center.getX()/128.,(by-client.getBaseY())-center.getY()/128.);
            var p=new Path2D.Double(Path2D.WIND_EVEN_ODD);
            p.append(new Rectangle(-90,-90,200,200),false);
            for(int y=0;y<31;y++){
                int x=0;
                while(x<31){
                    if((rows[y]&(1<<x))==0){x++;continue;}
                    int first=x++;
                    while(x<31&&(rows[y]&(1<<x))!=0)x++;
                    p.append(new Rectangle(first,y,x-first,1),false);
                }
            }
            copy.setColor(new Color(8,13,23,164));copy.fill(p);copy.dispose();
            return null;
        }
    };
    BattleFog(Client c,TacticalMap map){client=c;this.map=map;setLayer(OverlayLayer.ABOVE_SCENE);setPosition(OverlayPosition.DYNAMIC);}
    void read(){
        var w=client.getWidget(162,572);
        if(w==null)return;
        String wire=w.getText();
        if(wire==null||wire.equals(last))return;
        var f=wire.split(",");
        if(f.length!=3||f[2].length()!=248)return;
        try{
            bx=Integer.parseInt(f[0])-15;by=Integer.parseInt(f[1])-15;
            for(int i=0;i<31;i++)rows[i]=Integer.parseInt(f[2],8*i,8*i+8,16);
            if(!valid)System.out.println("RuneClash: team visibility received.");
            last=wire;valid=true;
        }catch(NumberFormatException ignored){valid=false;}
    }
    public boolean draw(Renderable r,boolean ui){
        if(!valid||!(r instanceof Actor actor)||actor==client.getLocalPlayer())return true;
        var point=actor.getWorldLocation();
        int x=point.getX()-bx,y=point.getY()-by;
        int size=r instanceof NPC n && n.getComposition()!=null?n.getComposition().getSize():1;
        for(int i=Math.max(0,y);i<Math.min(31,y+size);i++)
            for(int j=Math.max(0,x);j<Math.min(31,x+size);j++)if((rows[i]&(1<<j))!=0)return true;
        return false;
    }
    // The server's local actor mask is 31x31. Beyond it the flat home
    // courtyard can still be lit by the team's full surface mask. Project
    // one strip per row, avoiding hundreds of extra tile polygons per frame.
    private void courtyard(Path2D fog){
        int x0=map.homeSide()==0?2480:2282,y0=map.homeSide()==0?2986:3184;
        int baseX=client.getBaseX(),baseY=client.getBaseY();
        int end=Math.min(x0+38,baseX+103);
        for(int y=Math.max(y0,baseY+1);y<Math.min(y0+38,baseY+103);y++){
            int start=-1;
            for(int x=Math.max(x0,baseX+1);x<=end;x++){
                boolean outside=x<bx || x>=bx+31 || y<by || y>=by+31;
                if(x<end && outside && map.visibleSurface(x,y)){
                    if(start<0)start=x;
                }else if(start>=0){
                    int l=(start-baseX)*128,r=(x-baseX)*128,b=(y-baseY)*128;
                    var a=Perspective.localToCanvas(client,new LocalPoint(l,b),0);
                    var c=Perspective.localToCanvas(client,new LocalPoint(l,b+128),0);
                    var d=Perspective.localToCanvas(client,new LocalPoint(r,b+128),0);
                    var e=Perspective.localToCanvas(client,new LocalPoint(r,b),0);
                    if(a!=null && c!=null && d!=null && e!=null){
                        fog.moveTo(a.getX(),a.getY());fog.lineTo(c.getX(),c.getY());
                        fog.lineTo(d.getX(),d.getY());fog.lineTo(e.getX(),e.getY());fog.closePath();
                    }
                    start=-1;
                }
            }
        }
    }
    public Dimension render(Graphics2D g){
        if(client.getGameState()!=GameState.LOGGED_IN)return null;
        read();
        if(!valid)return null;
        var area=new Rectangle(client.getViewportXOffset(),client.getViewportYOffset(),client.getViewportWidth(),client.getViewportHeight());
        var fog=new Path2D.Float(Path2D.WIND_EVEN_ODD);
        fog.append(area,false);
        courtyard(fog);
        int sx=bx-client.getBaseX(),sy=by-client.getBaseY();
        for(int y=0;y<31;y++)for(int x=0;x<31;x++){
            if((rows[y]&(1<<x))==0||x+sx<1||x+sx>102||y+sy<1||y+sy>102)continue;
            var tile=Perspective.getCanvasTilePoly(client,LocalPoint.fromScene(sx+x,sy+y));
            if(tile!=null)fog.append(tile,false);
        }
        var copy=(Graphics2D)g.create();
        copy.clip(area);
        copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
        copy.setColor(new Color(9,16,27,134));
        copy.fill(fog);copy.dispose();
        return null;
    }
}
