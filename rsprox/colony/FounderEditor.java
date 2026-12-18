import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;

/** New World draft. Native text fields sit above a single scaled, illustrated skill sheet. */
final class FounderEditor extends JPanel {
    private static final String[] SKILLS={"Attack","Defence","Strength","Hitpoints","Ranged","Prayer","Magic",
        "Cooking","Woodcutting","Fletching","Fishing","Firemaking","Crafting","Smithing","Mining","Herblore",
        "Agility","Thieving","Slayer","Farming","Runecraft","Hunter","Construction","Total level"};
    private static final int[] ORDER={0,3,14,2,16,13,1,15,10,4,17,7,5,12,11,6,9,8,20,18,19,22,21,23};
    private static final String[] JOBS={"Forester","Angler","Builder","Miner","Wanderer"};
    private static final String[] KIT={"a log","a small fishing net","a hammer","a bronze pickaxe","a bronze sword"};
    private static final int[][] PRESETS={{8,22,11},{10,7,16},{22,8,11},{14,13,16},{0,2,1}};
    private static final int BUDGET=20000, W=1160, H=700;
    private static final int[] XP=new int[26];
    static {
        int points=0;
        for(int i=1;i<25;i++){
            points+=(int)(i+300*Math.pow(2.0,i/7.0));
            XP[i+1]=points/4;
        }
    }
    private static final Color GOLD=new Color(0xffcf77), CREAM=new Color(0xf6e6c6), TAN=new Color(0xd4b98e);
    private static final Font BOOK=new Font("Georgia",Font.BOLD,18);
    private static final Font BODY=new Font("SansSerif",Font.PLAIN,14);
    private final Font game;
    private final BufferedImage[] icons=new BufferedImage[24];
    private final BufferedImage sky=RefugeArt.skyline();
    private final TexturePaint grain=new TexturePaint(RefugeArt.grain(),new Rectangle(0,0,192,192));
    private final JTextField name=new JTextField("Rowan"),world;
    private final Runnable back,create;
    private record Draft(int job,int affinity,int first,int second,int[] levels){}
    private final Deque<Draft> history=new ArrayDeque<>();
    private Draft draft;
    private int choosing=-1,hover=-1,side=0;
    private String error="";
    private double scale;
    private int dx,dy;

    FounderEditor(Path here,JTextField world,Runnable back,Runnable create){
        this.world=world;this.back=back;this.create=create;
        Path art=here.resolve("../../runelite/runelite-client/src/main/resources").normalize();
        Font font=BOOK;
        try{
            font=Font.createFont(Font.TRUETYPE_FONT,art.resolve("net/runelite/client/ui/runescape_bold.ttf").toFile());
        }catch(Exception ignored){}
        game=font;
        for(int i=0;i<icons.length;i++){
            String file=i==23?"overall":SKILLS[i].toLowerCase(Locale.ROOT);
            try{icons[i]=ImageIO.read(art.resolve("skill_icons/"+file+".png").toFile());}
            catch(java.io.IOException ignored){}
        }
        setLayout(null);setBackground(new Color(0x130e0c));
        for(var field:new JTextField[]{name,world}){
            field.setBorder(BorderFactory.createEmptyBorder(0,9,0,8));
            field.setBackground(new Color(0x1d1713));field.setForeground(CREAM);field.setCaretColor(GOLD);
            field.setSelectionColor(new Color(0x714022));add(field);
        }
        preset(0);
        var mouse=new MouseAdapter(){
            public void mouseMoved(MouseEvent e){point(e,false);}
            public void mouseExited(MouseEvent e){hover=-1;side=0;repaint();}
            public void mousePressed(MouseEvent e){if(SwingUtilities.isLeftMouseButton(e))point(e,true);}
        };
        addMouseListener(mouse);addMouseMotionListener(mouse);
    }
    @Override public void doLayout(){
        scale=Math.min(getWidth()/(double)W,getHeight()/(double)H);
        dx=(int)((getWidth()-W*scale)/2);dy=(int)((getHeight()-H*scale)/2);
        position(name,200);position(world,248);
    }
    private void position(JTextField f,int y){
        f.setBounds(dx+(int)Math.round(134*scale),dy+(int)Math.round(y*scale),
            (int)Math.round(203*scale),(int)Math.round(32*scale));
        f.setFont(BODY.deriveFont(Font.BOLD,(float)Math.max(12,scale*15)));
    }
    private static int[] baseline(){
        int[] a=new int[23];Arrays.fill(a,1);a[3]=10;return a;
    }
    private void change(Draft next){
        if(draft!=null)history.push(draft);
        draft=next;choosing=-1;error="";repaint();
    }
    private void preset(int job){
        int[] s=PRESETS[job],a=baseline();
        a[s[0]]=job==2?25:20;a[s[1]]=job==2?20:15;a[s[2]]=job==2?15:10;
        change(new Draft(job,s[0],s[0],s[1],a));
    }
    private void roll(Random r){
        int j=r.nextInt(JOBS.length),a=PRESETS[j][0],b;
        do{b=r.nextInt(23);}while(b==a);
        int[] levels=baseline();
        levels[a]=18+r.nextInt(8);levels[b]=12+r.nextInt(10);
        change(new Draft(j,a,a,b,levels));
    }
    private int remaining(){return BUDGET+XP[10]-Arrays.stream(draft.levels).map(l->XP[l]).sum();}
    private int cost(int i,int delta){
        int l=draft.levels[i];
        if(l+delta<(i==3?10:1)||l+delta>25)return Integer.MAX_VALUE;
        return XP[l+delta]-XP[l];
    }
    private void adjust(int i,int delta){
        if(cost(i,delta)>remaining())return;
        int[] l=draft.levels.clone();l[i]+=delta;
        change(new Draft(draft.job,draft.affinity,draft.first,draft.second,l));
    }
    private void choose(int i){
        int a=draft.affinity,f=draft.first,s=draft.second;
        if(choosing==0)a=i;
        if(choosing==1){if(i==s)s=f;f=i;}
        if(choosing==2){if(i==f)f=s;s=i;}
        change(new Draft(draft.job,a,f,s,draft.levels));
    }
    private void undo(){
        if(!history.isEmpty())draft=history.pop();
        error="";choosing=-1;repaint();
    }
    void error(String msg){error=msg;repaint();}
    void write(Properties props){
        String n=name.getText().trim();
        if(!n.matches("[A-Za-z][A-Za-z0-9 ]{0,11}"))throw new IllegalArgumentException("Name must start with a letter. Use 1–12 letters, digits or spaces.");
        if(remaining()<0||draft.first==draft.second)throw new IllegalArgumentException("Check your level choices.");
        props.setProperty("founder.name",n);
        props.setProperty("founder.background",JOBS[draft.job]);
        props.setProperty("founder.affinity",""+draft.affinity);
        props.setProperty("founder.focus",draft.first+","+draft.second);
        props.setProperty("founder.xp",Arrays.stream(draft.levels).mapToObj(l->""+XP[l]).collect(java.util.stream.Collectors.joining(",")));
        props.setProperty("hpSummary",draft.levels[3]+"/"+draft.levels[3]);
    }
    private void point(MouseEvent e,boolean click){
        int x=(int)((e.getX()-dx)/scale),y=(int)((e.getY()-dy)/scale);
        int old=hover,prev=side;
        hover=-1;side=0;
        if(x>=390&&x<1128&&y>=203&&y<571){
            int col=(x-390)/246,row=(y-203)/46,k=ORDER[row*3+col],u=(x-390)%246;
            if(k!=23&&u<240&&(y-203)%46<41){
                hover=k;side=u>=205?1:u>=132&&u<165?-1:0;
                if(click){
                    if(choosing>=0)choose(k);
                    else if(side!=0)adjust(k,side);
                }
            }
        }
        if(y>=18&&y<=44&&x>=34&&x<=165)hover=24;
        if(y>=333&&y<=368&&x>=42&&x<=338)hover=x<85?25:x>=296?26:-1;
        if(y>=478&&y<598&&x>=42&&x<=338)hover=27+(y-478)/40;
        if(y>=157&&y<=193&&x>=727&&x<853)hover=34;
        if(y>=637&&y<=683){
            if(x>=24&&x<158)hover=30;
            if(x>=168&&x<280)hover=31;
            if(x>=290&&x<373)hover=32;
            if(x>=888&&x<=1136)hover=33;
        }
        if(click)switch(hover){
            case 24 -> back.run();
            case 25,26 -> preset(Math.floorMod(draft.job+(hover==25?-1:1),JOBS.length));
            case 27,28,29 -> {choosing=choosing==hover-27?-1:hover-27;error="";}
            case 30 -> roll(new Random());
            case 31 -> preset(draft.job);
            case 32 -> undo();
            case 33 -> create.run();
            case 34 -> change(new Draft(draft.job,draft.affinity,draft.first,draft.second,baseline()));
        }
        if(old!=hover||side!=prev||click){
            setCursor(Cursor.getPredefinedCursor((hover>=24||hover>=0&&(side!=0||choosing>=0))?Cursor.HAND_CURSOR:Cursor.DEFAULT_CURSOR));
            repaint();
        }
    }
    private static String number(int n){return String.format(Locale.US,"%,d",n);}
    private void text(Graphics2D g,String s,int x,int y,Font font,Color color){
        g.setFont(font);g.setColor(new Color(0x190e08));g.drawString(s,x+1,y+1);
        g.setColor(color);g.drawString(s,x,y);
    }
    private void centered(Graphics2D g,String s,int x,int y,Font font,Color color){
        text(g,s,x-g.getFontMetrics(font).stringWidth(s)/2,y,font,color);
    }
    private void panel(Graphics2D g,int x,int y,int w,int h,boolean gold,boolean bright){
        g.setPaint(new GradientPaint(x,y,new Color(bright?0x81522a:gold?0x583a1b:0x43392f),x,y+h,
            new Color(bright?0x482609:gold?0x342212:0x261e19)));
        g.fillRect(x,y,w,h);
        g.setPaint(grain);g.fillRect(x,y,w,h);
        g.setColor(new Color(0x0a0705));g.drawRect(x-1,y-1,w+1,h+1);
        g.setColor(new Color(gold?0xd8a043:0x796044));g.drawRect(x,y,w-1,h-1);
        g.setColor(new Color(gold?0x996124:0x584837));g.drawLine(x+1,y+1,x+w-2,y+1);
        g.setColor(new Color(0x1b110b));g.drawLine(x+1,y+h-2,x+w-2,y+h-2);
    }
    private void frame(Graphics2D g,int x,int w){
        panel(g,x,143,w,476,false,false);
        g.setColor(new Color(0x211914));g.fillRect(x+6,149,w-12,464);
        g.setPaint(grain);g.fillRect(x+6,149,w-12,464);
        g.setColor(new Color(0x88704d));g.drawRect(x+6,149,w-13,463);
        for(int a:new int[]{x+6,x+w-7})for(int b:new int[]{149,612}){
            g.setColor(new Color(0x5a3820));g.fillPolygon(new int[]{a-6,a,a+6,a},new int[]{b,b-6,b,b+6},4);
            g.setColor(new Color(0xca9956));g.drawPolygon(new int[]{a-6,a,a+6,a},new int[]{b,b-6,b,b+6},4);
            g.fillRect(a-1,b-1,3,3);
        }
    }
    private void icon(Graphics2D g,int i,int x,int y){
        var im=icons[i];if(im!=null)g.drawImage(im,x-im.getWidth()/2,y-im.getHeight()/2,null);
    }
    private void button(Graphics2D g,String s,int id,int x,int w){
        panel(g,x,637,w,46,hover==id||id==33,id==33);
        centered(g,s,x+w/2,666,game.deriveFont(id==33?22f:18f),id==33?GOLD:CREAM);
    }
    private void skill(Graphics2D g,int i,int x,int y,int left){
        boolean focus=choosing>=0&&hover==i;
        panel(g,x,y,240,41,i==draft.affinity||focus,focus);
        icon(g,i,x+20,y+20);
        Font label=game.deriveFont(17f);
        if(i==23){
            text(g,"Total level",x+40,y+26,label,TAN);
            centered(g,""+Arrays.stream(draft.levels).sum(),x+185,y+27,game.deriveFont(21f),GOLD);
            return;
        }
        text(g,SKILLS[i],x+38,y+26,label,i==draft.affinity?GOLD:CREAM);
        if(i==draft.affinity)text(g,"★",x+2,y+12,BODY.deriveFont(12f),GOLD);
        centered(g,""+draft.levels[i],x+185,y+27,game.deriveFont(21f),GOLD);
        for(int sign:new int[]{-1,1}){
            boolean available=cost(i,sign)<=left;
            int bx=x+(sign<0?134:206);
            boolean hot=available&&i==hover&&side==sign;
            panel(g,bx,y+6,28,29,hot,hot);
            centered(g,sign<0?"−":"+",bx+14,y+27,BODY.deriveFont(Font.BOLD,18f),
                available?GOLD:new Color(0x897863));
        }
    }
    @Override protected void paintComponent(Graphics raw){
        super.paintComponent(raw);
        if(scale<=0)return;
        var g=(Graphics2D)raw.create();
        g.translate(dx,dy);g.scale(scale,scale);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setPaint(grain);g.fillRect(0,0,W,H);
        g.drawImage(sky,0,0,W,144,null);
        text(g,"‹  Back to worlds",34,35,BOOK.deriveFont(15f),hover==24?CREAM:GOLD);
        text(g,"The fall of Lumbridge",33,78,BOOK.deriveFont(36f),CREAM);
        text(g,"The breach took the town. You survived. Find food, gather timber and seek out others.",35,104,BODY,CREAM);
        text(g,"Every death is permanent. Your colony survives as long as one of you does.",35,125,BODY,TAN);
        frame(g,24,332);frame(g,370,766);
        int left=remaining();
        text(g,"Your survivor",43,181,BOOK,GOLD);
        text(g,"Name",43,222,BODY,CREAM);
        text(g,"World",43,270,BODY,CREAM);
        panel(g,132,198,207,36,false,false);panel(g,132,246,207,36,false,false);
        text(g,"Background",43,314,BOOK,GOLD);
        panel(g,42,333,296,35,false,false);
        centered(g,"‹",62,358,BOOK.deriveFont(26f),hover==25?CREAM:GOLD);
        centered(g,"›",316,358,BOOK.deriveFont(26f),hover==26?CREAM:GOLD);
        centered(g,JOBS[draft.job],190,357,game.deriveFont(21f),CREAM);
        text(g,"You carry a bronze axe, a trout,",43,390,BODY,TAN);
        text(g,"a tinderbox and "+KIT[draft.job]+".",43,410,BODY,TAN);
        text(g,"Specialties",43,444,BOOK,GOLD);
        text(g,"Pick a slot, then choose a skill on the right.",43,465,BODY.deriveFont(13f),TAN);
        int[] assigned={draft.affinity,draft.first,draft.second};
        for(int k=0;k<3;k++){
            int y=478+k*40;
            panel(g,42,y,296,35,k==choosing||k==0,choosing==k||hover==k+27);
            text(g,k==0?"★ Affinity":"   Focus "+k,54,y+23,BODY.deriveFont(Font.BOLD,14f),k==0?GOLD:TAN);
            icon(g,assigned[k],169,y+17);
            text(g,SKILLS[assigned[k]],192,y+23,game.deriveFont(17f),CREAM);
        }
        text(g,"Starting skills",391,182,BOOK,GOLD);
        text(g,"Level 25 maximum",561,181,BODY,TAN);
        panel(g,727,158,126,34,hover==34,hover==34);
        centered(g,"Clear levels",790,181,game.deriveFont(17f),CREAM);
        String xp=number(left)+" / 20,000 XP left";
        Font amount=BOOK.deriveFont(18f);
        text(g,xp,1120-g.getFontMetrics(amount).stringWidth(xp),182,amount,GOLD);
        for(int n=0;n<24;n++)skill(g,ORDER[n],390+n%3*246,203+n/3*46,left);
        String note="Use + to buy a level and − to refund it. Hitpoints starts at level 10 for free.";
        if(hover>=0&&hover<23){
            int up=cost(hover,1),down=cost(hover,-1);
            note=SKILLS[hover]+"   /   "+(up==Integer.MAX_VALUE?"Level cap":("Next level costs "+number(up)+" XP"))
                +"   /   "+(down==Integer.MAX_VALUE?"Starting level":"Lowering refunds "+number(-down)+" XP");
        }
        if(choosing>=0)note=choosing==0?"Choose your natural affinity. It will be marked in gold.":"Choose a training focus. Your two focuses must be different.";
        text(g,note,391,594,BODY,hover>=0&&hover<23||choosing>=0?GOLD:TAN);
        button(g,"Randomize",30,24,134);button(g,"Preset",31,168,112);button(g,"Undo",32,290,83);
        String help=switch(hover){
            case 25,26,31 -> "Changing background or preset resets your starting levels.";
            case 27 -> "Your affinity marks your natural talent. All skills stay open.";
            case 28,29 -> "Your focuses mark the two skills you plan to train.";
            case 34 -> "Refund all starting levels. Keep your background and gear.";
            case 30 -> "Roll a new background and levels. The world stays the same.";
            default -> "Start alone. Explore Draynor to find your first companion.";
        };
        text(g,error.isEmpty()?help:error,392,665,BODY.deriveFont(13f),error.isEmpty()?TAN:new Color(0xff9776));
        button(g,"Enter Gielinor",33,888,248);
        g.dispose();
    }
    void focusName(){SwingUtilities.invokeLater(()->{name.requestFocusInWindow();name.selectAll();});}
    private void testPress(int x,int y){
        dispatchEvent(new MouseEvent(this,MouseEvent.MOUSE_PRESSED,System.currentTimeMillis(),0,
            dx+(int)Math.round(x*scale),dy+(int)Math.round(y*scale),1,false,MouseEvent.BUTTON1));
    }
    void checkLayout(){
        if(scale<=0 || !getBounds().contains(name.getBounds()) || !getBounds().contains(world.getBounds()))
            throw new AssertionError("Draft fields outside menu");
        int before=remaining();
        testPress(785,174);
        if(remaining()!=BUDGET||draft.levels[3]!=10)throw new AssertionError("Clear levels");
        undo();
        testPress(610,222);
        if(remaining()!=before-XP[2]||draft.levels[0]!=2)throw new AssertionError("Level up button");
        testPress(539,222);
        if(remaining()!=before)throw new AssertionError("Level refund button");
        testPress(160,578);testPress(454,222);
        if(draft.second!=0)throw new AssertionError("Focus 2 click");
        testPress(330,656);
        if(draft.second!=22)throw new AssertionError("Focus undo");
        testPress(311,350);
        if(draft.job!=1)throw new AssertionError("Background change");
        undo();
        testPress(65,656);
        if(remaining()<0)throw new AssertionError("Randomize");
        undo();
        hover=-1;
    }
    void checkDraft(){
        if(Arrays.stream(icons).anyMatch(Objects::isNull)||game==BOOK)throw new AssertionError("RuneLite art missing");
        checkLayout();
        preset(2);
        if(remaining()!=5277)throw new AssertionError("Builder cost "+remaining());
        adjust(22,1);
        if(draft.levels[22]!=25)throw new AssertionError("cap");
        adjust(22,-1);undo();
        if(remaining()!=5277)throw new AssertionError("Undo");
        for(int i=0;i<25;i++)adjust(0,1);
        if(remaining()<0||cost(0,1)<=remaining())throw new AssertionError("Budget");
        preset(0);name.setText("Aster");adjust(8,1);
        // Spend beyond the former 16,000 limit to verify the server contract.
        for(int i=1;i<25;i++)adjust(14,1);
        if(remaining()!=3575)throw new AssertionError("Level cost "+remaining());
    }
}
