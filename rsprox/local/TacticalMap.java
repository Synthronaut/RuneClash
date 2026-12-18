package local;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.zip.Inflater;
import javax.imageio.ImageIO;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.ui.overlay.*;

final class TacticalMap extends Overlay implements net.runelite.client.input.KeyListener {
    private static final Color GOLD=new Color(0xffcc76),INK=new Color(0x181c1c),PAPER=new Color(0xf4e6c6),
        DIM=new Color(0xc1b79f),YOU=new Color(0xffe988),ALLY=new Color(0x6fd6fd),FOE=new Color(0xff7368),GREEN=new Color(0x93df9f);
    private static final Set<Integer> ROUTES=Set.of(23,26,29,31,34,36,41,43,47,54,57,64,70,73,75,
        95,96,97,98,99,100,101,102,111,112,115,116,119,120,123,124,131,132,134,135,137,138,147,150,154,156,157,158,159,160,161,162,164,165,166);
    private static final int[][] LADDERS={{2487,3197},{2312,3010},{2472,3032},{2327,3175},{2405,3104},{2394,3103},
        {3127,9853},{2952,9666},{3112,9688},{2967,9831},{3045,9760},{3034,9759}};
    private record Site(int x,int y,String tag,String hint,Color color){}
    private final List<Site> sites=new ArrayList<>();
    private final FieldGuide guide;
    private String score="";
    private String[] state={};
    private final Client client;
    private final BufferedImage[] land=new BufferedImage[2], shaded=new BufferedImage[2];
    private final BitSet seen=new BitSet(115200);
    private String last="",bits="";
    private int serial,side,wild,duel,channel,ready,rapid;
    private volatile boolean open,below,handled;
    private final List<net.runelite.api.widgets.Widget> spells=new ArrayList<>();
    private static final Comparator<net.runelite.api.widgets.Widget> ORDER=
        Comparator.comparingInt(net.runelite.api.widgets.Widget::getRelativeY).thenComparingInt(net.runelite.api.widgets.Widget::getRelativeX);
    private volatile Rectangle panel=new Rectangle(),button=new Rectangle();
    private final List<Mark> dots=new ArrayList<>();
    private record Mark(char kind,int x,int y,String name,int hp,String mode){}
    TacticalMap(Client c)throws Exception{
        client=c;guide=new FieldGuide(c);
        Color ore=new Color(0xe0bf8a),boss=new Color(0xefafff);
        for(int sign:new int[]{1,-1}){
            int ox=sign==1?2400:2399,oy=sign==1?3104:3103;
            sites.add(new Site(ox+sign*88,oy-sign*92,"Core","Right-click Attack with a vanguard for full damage.",GOLD));
            sites.add(new Site(ox+sign*94,oy-sign*112,"Box","Gallery   ·   Jewellery box and larder",GOLD));
            sites.add(new Site(ox+sign*112,oy-sign*94,"Pool","Garden   ·   Rejuvenation pool and herb patch",GREEN));
            sites.add(new Site(ox+sign*93,oy+sign*93,sign==1?"Ashpeak":"Snowmelt",sign==1?"Lava dragons   ·   K'ril and the Beast":"Highland court   ·   Commander Zilyana",boss));
            sites.add(new Site(ox+sign*62,oy-sign*30,"Ember","Fire giant   ·   Gold, mithril, nature runes",ore));
            sites.add(new Site(ox+sign*30,oy-sign*62,"Rime","Ice giant   ·   Gold, mithril, nature runes",ore));
            sites.add(new Site(ox+sign*44,oy-sign*75,"Grove",sign==1?"Wild grove   ·   Timber and yew logs":"Demon camp   ·   Timber and yew logs",GREEN));
            sites.add(new Site(ox+sign*75,oy-sign*44,"Grove",sign==1?"Wild grove   ·   Timber and yew logs":"Demon camp   ·   Timber and yew logs",GREEN));
            sites.add(new Site(ox+sign*101,oy-sign*73,"Fish","Net or rod   ·   Shrimps and trout",ALLY));
            sites.add(new Site(ox+sign*72,oy-sign*101,"Fish","Net or rod   ·   Shrimps and trout",ALLY));
            sites.add(new Site(ox+sign*65,oy+sign*20,"Rune",sign==1?"Dragons   ·   Runite":"Highland guardians   ·   Runite",ore));
            sites.add(new Site(ox+sign*20,oy+sign*65,"Rune",sign==1?"Dragons   ·   Runite":"Highland guardians   ·   Runite",ore));
            sites.add(new Site(ox+sign*52,oy+sign*52,sign==1?"NE":"SW","Siege ford   ·   Intercept the enemy here",GOLD));
            sites.add(new Site(3040+sign*65,9760,"Gems","Gem gallery   ·   Sapphires, emeralds, rubies, diamonds",ore));
            sites.add(new Site(3040,9760+sign*65,"Gems","Gem gallery   ·   Gems and magpie implings",ore));
            sites.add(new Site(3040+sign*90,9760+sign*90,sign==1?"Crypt":"Grotto","Deep lair   ·   Escalating bosses",boss));
            sites.add(new Site(3040+sign*55,9760-sign*55,sign==1?"Apes":"Kings",sign==1?"Monkey guard camp   ·   Ba-Ba":"Drowned halls   ·   Dagannoth Kings",boss));
            sites.add(new Site(ox+sign*76,oy-sign*69,sign==1?"Pasture":"Cinders",sign==1?"Yaks, stags and baby implings":"Goblins, imps and baby implings",GREEN));
        }
        sites.add(new Site(2400,3104,"Island","The central island   ·   Escalating bosses",boss));
        sites.add(new Site(3040,9760,"Vault","Dragon vault   ·   Fire cape",boss));
        setPosition(OverlayPosition.DYNAMIC);setLayer(OverlayLayer.ABOVE_WIDGETS);
        for(int i=0;i<2;i++)try(var stream=getClass().getResourceAsStream("map"+i+".png")){
            land[i]=ImageIO.read(Objects.requireNonNull(stream));
            int size=land[i].getWidth();
            shaded[i]=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);
        }
    }
    private void toggle(){
        if(!open)below=dots.stream().anyMatch(m->m.kind=='Y'&&m.y>9000);
        open=!open;
    }
    void click(MenuOptionClicked e){
        if(client.getGameState()==GameState.LOGGED_IN && e.getParam1()==((160<<16)|53)){
            e.consume();toggle();
        }
    }
    final MouseAdapter mouse=new MouseAdapter(){
        @Override public MouseEvent mousePressed(MouseEvent e){
            if(client.getGameState()!=GameState.LOGGED_IN)return e;
            Rectangle b=panel;
            if(open&&b.contains(e.getPoint())){
                int x=e.getX()-b.x,y=e.getY()-b.y;
                if(y<40){
                    if(x>b.width-42)open=false;
                    else if(x>b.width-238)below=x>b.width-146;
                }
            }else if(!open&&guide.press(e.getPoint())){ /* dismiss */ }
            else if(button.contains(e.getPoint()))toggle();
            else return e;
            handled=true;e.consume();return e;
        }
        @Override public MouseEvent mouseReleased(MouseEvent e){
            if(handled){handled=false;e.consume();}
            return e;
        }
    };
    public void keyPressed(KeyEvent e){if(e.getKeyCode()==KeyEvent.VK_ESCAPE&&(open||guide.dismiss())){open=false;e.consume();}}
    public void keyTyped(KeyEvent e){}
    public void keyReleased(KeyEvent e){}
    // The standard client repopulates these widgets whenever the spell filters change.
    void filterBook(){
        var book=client.getWidget(218,3);
        if(book!=null&&!book.isHidden()&&book.getWidth()>0){
            spells.clear();
            for(int i=4;i<=192;i++){
                var w=client.getWidget(218,i);
                if(w==null||w.isSelfHidden())continue;
                if(ROUTES.contains(i)){w.setHidden(true);continue;}
                spells.add(w);
            }
            // Keep the order and sprite size chosen by the native spell filters.
            spells.sort(ORDER);
            if(!spells.isEmpty()){
                int cell=Math.max(24,spells.get(0).getWidth());
                int cols=Math.max(1,book.getWidth() / cell);
                int rows=(spells.size()+cols-1)/cols;
                int gap=Math.max(0,Math.min(5,(book.getHeight()-rows*cell)/Math.max(1,rows)));
                for(int i=0;i<spells.size();i++){
                    var w=spells.get(i);
                    w.setRelativeX((2*(i%cols)+1)*book.getWidth()/(2*cols)-w.getWidth()/2);
                    w.setRelativeY(i/cols*(cell+gap)+gap/2);
                }
            }
        }
        var globe=client.getWidget(160,53);
        if(globe!=null)globe.setAction(0,"Battle map");
    }
    int homeSide(){return side;}
    boolean visibleSurface(int x,int y){
        return x>=2280 && x<2520 && y>=2984 && y<3224 && seen.get((y-2984)*240+x-2280);
    }
    private static int num(String s){return Integer.parseInt(s);}
    void accept(String value)throws Exception{
        if(value==null||value.isEmpty()||value.equals(last))return;
        String[] parts=value.split("[|]");
        String[] head=parts[0].split(",");
        if(parts.length<2||head.length!=7)return;
        int token=num(head[0]);side=num(head[1]);wild=num(head[2]);duel=num(head[3]);channel=num(head[4]);ready=num(head[5]);rapid=num(head[6]);
        if(!bits.equals(parts[1])){
            Inflater z=new Inflater();
            try{
                z.setInput(Base64.getDecoder().decode(parts[1]));
                byte[] data=new byte[14400];
                z.inflate(data);
                if(!z.finished())throw new IllegalArgumentException("Sight mask truncated");
                seen.clear();seen.or(BitSet.valueOf(data));
            }finally{z.end();}
            for(int layer=0;layer<2;layer++){
                int n=land[layer].getWidth();
                for(int y=0;y<n;y++)for(int x=0;x<n;x++){
                    int rgb=land[layer].getRGB(x,n-1-y);
                    if(!seen.get((layer==0?0:57600)+y*n+x))
                        rgb=(((rgb&0xfefefe)>>1)+0x050811);
                    shaded[layer].setRGB(x,n-1-y,rgb);
                }
            }
            bits=parts[1];
        }
        dots.clear();
        for(int i=2;i<parts.length;i++){
            String[] f=parts[i].split(",",-1);
            if(f.length>=4)dots.add(new Mark(f[0].charAt(0),num(f[1]),num(f[2]),f[3],f.length>4?num(f[4]):0,f.length>5?f[5]:""));
        }
        if(token!=serial){serial=token;toggle();}
        if(last.isEmpty())System.out.println("RuneClash: battle map ready.");
        last=value;
    }
    private static String time(int n){return ((n*6+9)/10)+"s";}
    private String combat(){
        if(channel>0)return "Teleporting  "+time(channel);
        if(wild+duel==0)return rapid==1?"Clear   •   Rapid Heal":dots.stream().anyMatch(m->m.kind=='Y'&&m.hp>=100)?"Clear   •   Full HP":"Clear   •   Recovering";
        return (wild>0?"PvE "+time(wild):"")+(wild>0&&duel>0?"   /   ":"")+(duel>0?"PvP "+time(duel):"");
    }
    private String recall(){return wild+duel>0?"Travel locked":ready>0?"Travel "+time(ready):channel>0?"Stand still":"Fort Recall";}
    private static void text(Graphics2D g,String value,int x,int y,int size,Color col){
        g.setFont(new Font("Segoe UI",Font.BOLD,size));g.setColor(Color.BLACK);g.drawString(value,x+1,y+1);
        g.setColor(col);g.drawString(value,x,y);
    }
    private static void marker(Graphics2D g,int x,int y,char kind,Color color,int r){
        Shape s=switch(kind){
            case 'Y' -> new Polygon(new int[]{x,x+r+1,x,x-r-1},new int[]{y-r-2,y+r,y+r/2,y+r},4);
            case 'E','K','B' -> new Polygon(new int[]{x,x+r,x,x-r},new int[]{y-r,y,y+r,y},4);
            case 'T','X','L' -> new Rectangle(x-r,y-r,r*2,r*2);
            default -> new Ellipse2D.Double(x-r,y-r,2*r,2*r);
        };
        g.setColor(INK);g.setStroke(new BasicStroke(3));g.draw(s);
        g.setColor(color);g.fill(s);g.setStroke(new BasicStroke(1));
        if(kind=='B'){g.setColor(INK);g.fillOval(x-2,y-2,4,4);}
    }
    private static Color color(Mark m){
        return switch(m.kind){
            case 'Y' -> YOU;
            case 'E','X','W' -> FOE;
            case 'A','T','V' -> ALLY;
            case 'B' -> m.name.startsWith("Ally")?ALLY:m.name.startsWith("Enemy")?FOE:m.name.equals("Unlit")?GREEN:m.name.equals("?")?DIM:GOLD;
            case 'K' -> new Color(0xea9afe);
            default -> new Color(0xffb66a);
        };
    }
    private void actors(Graphics2D g){
        for(var p:client.getPlayers()){
            Mark m=null;
            for(Mark candidate:dots)if("YAE".indexOf(candidate.kind)>=0 && candidate.name.equalsIgnoreCase(p.getName())){m=candidate;break;}
            if(m==null)continue;
            Color c=color(m);
            if(p!=client.getLocalPlayer()){
                var pt=Perspective.localToMinimap(client,p.getLocalLocation());
                if(pt!=null)marker(g,pt.getX(),pt.getY(),m.kind,c,3);
            }
            String name=p==client.getLocalPlayer()?"You":m.name;
            g.setFont(new Font("Segoe UI",Font.BOLD,12));
            var pos=p.getCanvasTextLocation(g,name,p.getLogicalHeight()+62);
            if(pos!=null)text(g,name,pos.getX(),pos.getY(),12,c);
        }
    }
    void chart(Graphics2D g,int w,int h,int mx,int my){
        int size=Math.max(190,Math.min(630,Math.min(w-244,h-106)));
        int width=size+216,height=size+84,x=(w-width)/2,y=(h-height)/2;
        panel=new Rectangle(x,y,width,height);
        g.setColor(new Color(13,17,20,248));g.fillRect(x,y,width,height);
        g.setColor(new Color(0x9b8051));g.drawRect(x,y,width,height);
        text(g,"Battle map",x+15,y+27,19,GOLD);
        int right=x+width;
        g.setColor(new Color(0x514332));g.fillRect(right-(below?146:238),y+7,below?104:92,29);
        text(g,"Surface",right-216,y+27,13,below?DIM:GOLD);
        text(g,"Underworld",right-132,y+27,13,below?GOLD:DIM);
        text(g,"×",right-28,y+28,21,DIM);
        int n=240,bx=below?2920:2280,by=below?9640:2984,trim=0;
        int left=x+13,top=y+45,rx=left+size+14;
        g.drawImage(shaded[below?1:0],left,top,left+size,top+size,trim,trim,n+trim,n+trim,null);
        g.setColor(new Color(0x847350));g.drawRect(left,top,size,size);
        String hover="Dim ground is outside allied sight.";
        // Terrain landmarks are public. Live markers are still filtered by the server.
        for(var s:sites)if((s.y>9000)==below){
            if(invasion()&&("Core".equals(s.tag)||"Box".equals(s.tag)||"Pool".equals(s.tag))&&(s.x>=2400?0:1)!=side)continue;
            int u=left+(int)((s.x-bx+.5)*size/n),v=top+size-(int)((s.y-by+.5)*size/n);
            int tw=g.getFontMetrics(new Font("Segoe UI",Font.BOLD,11)).stringWidth(s.tag);
            int px=Math.max(left+3,Math.min(left+size-tw-4,u-tw/2));
            int label=v-19<top?v+5:v-19;
            g.setColor(new Color(18,21,22,207));g.fillRoundRect(px-2,label,tw+5,14,4,4);
            text(g,s.tag,px,label+11,11,s.color);
            marker(g,u,v,'K',s.color,3);
            if(Math.hypot(u-mx,v-my)<8||new Rectangle(px-2,label,tw+5,14).contains(mx,my))hover=invasion()&&s.tag.equals("Core")?"Your core   ·   Keep the raiders away":invasion()&&s.hint.contains("einforce")?"Boss lair   ·   Equipment and rare materials":s.hint;
        }
        for(int[] l:LADDERS)if((l[1]>9000)==below){
            int u=left+(int)((l[0]-bx+.5)*size/n),v=top+size-(int)((l[1]-by+.5)*size/n);
            marker(g,u,v,'L',PAPER,3);
            if(Math.hypot(mx-u,my-v)<8)hover=below?"Ladder to surface":"Ladder to underworld";
        }
        
        int row=top+40;
        text(g,side==0?"SARADOMIN":"ZAMORAK",rx,top+14,14,ALLY);
        for(Mark m:dots)if(m.kind=='Y'||m.kind=='A'){
            text(g,m.kind=='Y'?m.name+" (you)":m.name,rx,row,12,color(m));
            text(g,m.mode,rx+130,row,11,m.mode.equals("Clear")?GREEN:GOLD);
            g.setColor(new Color(0x443b31));g.fillRect(rx,row+5,166,4);
            g.setColor(color(m));g.fillRect(rx,row+5,166*m.hp/100,4);
            row+=30;
        }
        for(int pass=0;pass<5;pass++)for(Mark m:dots){
            int layer=m.kind=='Y'?4:"AE".indexOf(m.kind)>=0?3:m.kind=='D'?2:m.kind=='N'?0:1;
            if(layer!=pass||(m.y>9000)!=below)continue;
            int u=left+(int)((m.x-bx+.5)*size/n),v=top+size-(int)((m.y-by+.5)*size/n);
            int r=m.kind=='N'?2:m.kind=='Y'?7:m.kind=='D'?8:m.kind=='B'||m.kind=='K'?6:5;
            marker(g,u,v,m.kind,color(m),r);
            if(m.kind=='B'&&(m.name.startsWith("Ally")||m.name.startsWith("Enemy")))text(g,m.name.split(" ")[1],u+6,v,11,color(m));
            if(Math.hypot(mx-u,my-v)<r+5)hover=switch(m.kind){
                case 'D' -> m.name;
                case 'B' -> "Beacon  •  "+(m.name.equals("?")?"Unscouted":m.name);
                case 'T' -> "Allied defence";
                case 'X' -> "Enemy defence";
                case 'Y','A','E' -> m.name+"  •  "+m.hp+"% HP";
                default -> m.name;
            };
        }
        if(state.length==12){
            row+=5;
            if(invasion()){
                text(g,"DEFEND YOUR CORE",rx,row,12,GOLD);row+=19;
                text(g,"Core  "+state[side+1]+" / 1200",rx,row,13,ALLY);row+=17;
                text(g,"Waves cleared  "+state[10],rx,row,12,PAPER);row+=17;
                text(g,objective(),rx,row,12,GOLD);row+=17;
                text(g,"Boss wave every fifth round.",rx,row,11,DIM);row+=15;
                text(g,"Upgrade defences on site.",rx,row,11,DIM);row+=15;
            }else{
            text(g,"DESTROY THEIR CORE",rx,row,12,GOLD);row+=18;
            text(g,"Saradomin  "+state[1]+" / 1200",rx,row,12,side==0?ALLY:FOE);row+=17;
            text(g,"Zamorak      "+state[2]+" / 1200",rx,row,12,side==1?ALLY:FOE);row+=22;
            text(g,"Wave  "+(state[5].equals("0")?"NE":"SW")+"   ·   "+time(num(state[4])),rx,row,12,PAPER);row+=17;
            text(g,"Extra waves  "+state[10]+"   ·   Fires  "+state[11],rx,row,11,DIM);row+=19;
            text(g,objective(),rx,row,12,GOLD);row+=16;
            if(row<top+size-24){
                text(g,"Hunts boost one wave.",rx,row,11,DIM);row+=14;
                text(g,"Boss kills boost two.",rx,row,11,DIM);row+=14;
            }
            }
        }
        int dy=Math.min(22,(top+size-row-9)/7);
        if(dy>11){
            row+=10;
            String[] labels={"You","Ally","Enemy","Beacon","Monster / boss","Defence","Ladder"};
            Color[] colors={YOU,ALLY,FOE,GOLD,new Color(0xea9afe),ALLY,PAPER};
            for(int i=0;i<labels.length;i++){
                marker(g,rx+6,row-4,"YAEBKTL".charAt(i),colors[i],4);
                text(g,labels[i],rx+20,row,12,DIM);row+=dy;
            }
        }
        text(g,hover,left,top+size+25,12,PAPER);
        text(g,combat(),rx,top+size+24,12,wild+duel>0?FOE:GREEN);
    }
    private boolean invasion(){return state.length==12&&state[5].equals("-1");}
    private String objective(){
        if(invasion())return state[6].equals("Prepare")?"Next wave in "+time(num(state[4])):state[7]+" / "+state[8]+" left";
        return num(state[9])<0?state[6]+"  "+state[7]+"/"+state[8]:(num(state[9])==side?"Hunt won":"Hunt lost")+"   "+time(500-num(state[0])%500);
    }
    private void scoreboard(Graphics2D g,int x,int y,int w,int h){
        if(state.length!=12)return;
        int secs=num(state[0])*6/10;
        String clock=(secs/60)+":"+String.format(java.util.Locale.ROOT,"%02d",secs%60);
        int won=num(state[3]);
        if(won>=0){
            int u=w/2-176,v=h/2-72;
            g.setColor(new Color(17,19,20,249));g.fillRect(u,v,352,144);
            g.setColor(GOLD);g.drawRect(u,v,352,144);
            text(g,won==side?"Victory":"Defeat",u+22,v+39,26,won==side?GOLD:FOE);
            text(g,invasion()?"Your core has fallen":(won==0?"Saradomin":"Zamorak")+" destroyed the enemy core",u+22,v+66,15,PAPER);
            text(g,clock+(invasion()?"    ·    Waves survived  "+state[10]:"    ·    Remaining core HP  "+state[won+1]),u+22,v+90,13,DIM);
            text(g,"Close the game and reopen to draft again.",u+22,v+120,12,GOLD);
            return;
        }
        g.setColor(new Color(15,18,19,220));g.fillRect(x,y,313,38);
        text(g,clock,x+8,y+14,11,PAPER);
        text(g,"Home  "+state[side+1],x+61,y+14,11,ALLY);
        text(g,invasion()?"Cleared  "+state[10]:"Enemy  "+state[2-side],x+142,y+14,11,FOE);
        text(g,"Fires "+state[11],x+255,y+14,11,DIM);
        text(g,invasion()?"Invasion  "+state[9]:"Wave  "+(state[5].equals("0")?"NE":"SW")+"  "+time(num(state[4]))+(num(state[10])>0?"  +1":""),x+8,y+30,12,GOLD);
        text(g,objective(),x+142,y+30,12,PAPER);
    }
    public Dimension render(Graphics2D raw){
        if(client.getGameState()!=GameState.LOGGED_IN||client.getLocalPlayer()==null){open=false;return null;}
        var widget=client.getWidget(162,573);
        if(widget!=null)try{accept(widget.getText());}catch(Exception bad){return null;}
        if(last.isEmpty())return null;
        var g=(Graphics2D)raw.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        int w=client.getCanvasWidth(),h=client.getCanvasHeight();
        actors(g);
        var status=client.getWidget(162,575);
        if(status!=null&&!score.equals(status.getText())&&status.getText()!=null){
            score=status.getText();state=score.split("[|]");
        }
        if(open)chart(g,w,h,client.getMouseCanvasPosition().getX(),client.getMouseCanvasPosition().getY());
        else{
            int x=Math.max(139,(w-530)/2),y=32;
            g.setColor(new Color(15,18,19,215));g.fillRoundRect(x,y,313,29,6,6);
            button=new Rectangle(x,y,85,29);
            text(g,"Battle map",x+9,y+19,12,GOLD);
            text(g,combat(),x+90,y+19,12,wild+duel>0?FOE:GREEN);
            text(g,recall(),x+225,y+19,11,DIM);
            guide.render(g);
            scoreboard(g,x,y+28,w,h);
        }
        g.dispose();return null;
    }
}
