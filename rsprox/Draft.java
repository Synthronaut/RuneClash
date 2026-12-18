import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** A local draft runs before starting the network client. The game reads the same kit table. */
public final class Draft extends JPanel {
    record Pick(String name,int side,int kit,int mode){}
    record Kit(String group,String title,String description,String[] skills,String[] gear,String[] supplies){}
    static final Color INK=new Color(0x131716),LINE=new Color(0x554a36),TEXT=new Color(0xede1c6),
        MUTED=new Color(0xbcb497),GOLD=new Color(0xe9bc67),DARK=new Color(0x100f0b);
    static final Color[] ACCENT=Arrays.stream(new String[]{"D4A574","90BF91","A6B5FB","D4C982","E39A64","D38479"}).map(x->new Color(Integer.parseInt(x,16))).toArray(Color[]::new);
    static Font font(int px){return new Font("Segoe UI",Font.PLAIN,px);}
    static Font title(int px){return new Font("Georgia",Font.BOLD,px);}
    static void smooth(Graphics2D g){
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }
    static void diamond(Graphics2D g,int x,int y,int r,Color color){
        g.setColor(color);g.fillPolygon(new int[]{x,x+r,x,x-r},new int[]{y-r,y,y+r,y},4);
    }
    static void label(Graphics2D g,String t,int x,int y,Font f,Color c){
        g.setFont(f);g.setColor(c);g.drawString(t,x,y);
    }
    static void centered(Graphics2D g,String t,int x,int y,Font f,Color c){
        label(g,t,x-g.getFontMetrics(f).stringWidth(t)/2,y,f,c);
    }
    static void box(Graphics2D g,int w,int h,Color edge,Color top,Color bottom){
        g.setPaint(new GradientPaint(0,0,top,w/3f,h,bottom));g.fillRect(0,0,w,h);
        g.setColor(edge);g.drawRect(0,0,w-1,h-1);
        g.setColor(new Color(255,231,151,18));g.drawRect(3,3,w-7,h-7);
    }
    static int id(String stack){return Integer.parseInt(stack.split("x")[0]);}
    final Path here;
    final java.util.List<Kit> kits=new ArrayList<>();
    final Map<Integer,BufferedImage> art=new HashMap<>();
    final Map<Integer,String> names=new HashMap<>();
    final JTextField name=new JTextField();
    final JLabel status=new JLabel();
    JButton enter;
    final JPanel cards=new JPanel(new GridLayout(2,2,12,12));
    final JPanel tabs=new JPanel(new GridLayout(1,6,7,0));
    final JPanel sides=new JPanel(new GridLayout(1,2,7,0));
    final JPanel modes=new JPanel(new GridLayout(1,4,6,0));
    final String[] modeNames={"Sandbox","5v5 bots","Base defence","Defence + bots"};
    final String[] help={"Explore both forts and test the original siege.","Four allies and five rivals. Escort your vanguard to break the enemy core.",
        "Defend your core alone. Build before the first raid and survive as long as you can.",
        "Hold both gates with four allies. Bosses arrive every fifth wave."};
    int side,selected,mode=1;
    Pick result;
    boolean busy;
    static Pick choose(Path root) throws Exception{
        Pick[] pick=new Pick[1];
        var done=new java.util.concurrent.CountDownLatch(1);
        SwingUtilities.invokeAndWait(()->{
            try{
                Draft panel=new Draft(root);
                JFrame frame=new JFrame("RuneClash  |  Match draft");
                frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){pick[0]=panel.result;done.countDown();}});
                frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
                frame.setContentPane(panel);frame.pack();frame.setResizable(false);
                frame.setLocationRelativeTo(null);
                frame.getRootPane().setDefaultButton(panel.enter);
                frame.setVisible(true);frame.toFront();panel.name.requestFocusInWindow();
            }catch(IOException e){throw new UncheckedIOException(e);}
        });
        done.await();return pick[0];
    }
    Draft(Path root)throws IOException{
        here=root;
        for(String row:Files.readAllLines(root.resolve("kits.txt"))){
            var f=row.split("[|]");
            kits.add(new Kit(f[0],f[1],f[2],f[3].split(","),f[4].split(","),f[5].split(",")));
        }
        for(String line:Files.readAllLines(root.resolve("kit-art/items.txt"))){
            int space=line.indexOf(' ');
            if(space<1||!Character.isDigit(line.charAt(0)))continue;
            int n=Integer.parseInt(line.substring(0,space));
            names.put(n,line.substring(space+1));
            File file=root.resolve("kit-art/"+n+".png").toFile();
            if(file.isFile())art.put(n,ImageIO.read(file));
        }
        setPreferredSize(new Dimension(1096,686));setLayout(null);
        Path profile=root.resolve("local-draft.txt");
        if(Files.isRegularFile(profile)){
            var saved=Files.readAllLines(profile);
            if((saved.size()==3||saved.size()==4)&&saved.get(1).matches("[01]")&&saved.get(2).matches("[0-9]|1[0-9]|2[0-3]")){
                name.setText(saved.get(0));side=Integer.parseInt(saved.get(1));selected=Integer.parseInt(saved.get(2));
                if(saved.size()==4&&saved.get(3).matches("[0-3]"))mode=Integer.parseInt(saved.get(3));
            }
        }
        name.setBackground(new Color(0x101514));name.setForeground(TEXT);name.setCaretColor(GOLD);
        name.setFont(font(18));name.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),new EmptyBorder(1,12,2,8)));
        addAt(name,374,42,236,42);
        for(JPanel p:new JPanel[]{sides,tabs,cards})p.setOpaque(false);
        addAt(sides,634,42,434,42);addAt(tabs,28,113,1040,43);addAt(cards,28,175,676,422);
        addAt(new Summary(),722,175,346,422);
        for(int i=0;i<6;i++)tabs.add(new Choice(i,0));
        for(int i=0;i<2;i++)sides.add(new Choice(i,1));
        for(int i=0;i<4;i++)cards.add(new Choice(i,2));
        status.setForeground(MUTED);status.setFont(font(14));
        modes.setOpaque(false);addAt(modes,28,604,676,37);
        for(int i=0;i<4;i++)modes.add(new Choice(i,3));
        status.setText(help[mode]);addAt(status,30,641,680,25);
        JButton launch=new JButton(){
            protected void paintComponent(Graphics raw){
                var g=(Graphics2D)raw;smooth(g);
                box(g,getWidth(),getHeight(),GOLD,getModel().isRollover()?new Color(0xffda82):new Color(0xf3c676),new Color(0xb47a34));
                centered(g,busy?"Joining match...":"Enter battlefield   ›",173,33,title(20),DARK);
            }
        };
        launch.setBorder(null);launch.setFocusable(true);launch.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        launch.addActionListener(e->submit());addAt(launch,722,613,346,49);
        name.addActionListener(e->submit());
        enter=launch;
    }
    private void submit(){
        if(busy)return;
        var text=name.getText().trim().replaceAll(" +"," ");
        if(!text.matches("[A-Za-z0-9][A-Za-z0-9 ]{0,11}")){
            status.setForeground(new Color(0xffaa81));status.setText("Choose a name of 1–12 letters, numbers or spaces.");name.requestFocusInWindow();return;
        }
        try{Files.write(here.resolve("local-draft.txt"),List.of(text,""+side,""+selected,""+mode));}
        catch(IOException ex){status.setText("Could not save this name locally.");return;}
        result=new Pick(text,side,selected,mode);busy=true;
        var parent=SwingUtilities.getWindowAncestor(this);
        if(parent!=null)parent.dispose();
    }
    void addAt(Component c,int x,int y,int w,int h){add(c);c.setBounds(x,y,w,h);}
    protected void paintComponent(Graphics raw){
        var g=(Graphics2D)raw;smooth(g);
        box(g,getWidth(),getHeight(),LINE,new Color(0x242822),new Color(0x101414));
        g.setColor(new Color(0x4a4434));g.drawLine(28,100,1068,100);
        diamond(g,29,100,3,GOLD);diamond(g,1067,100,3,GOLD);
        label(g,"RuneClash",28,57,title(36),GOLD);
        label(g,"R U N E C L A S H    /    D R A F T",31,81,font(12),MUTED);
        label(g,"PLAYER NAME",374,32,font(12).deriveFont(Font.BOLD),MUTED);
        label(g,"CHOOSE YOUR TEAM",634,32,font(12).deriveFont(Font.BOLD),MUTED);
    }
    class Choice extends JButton{
        final int idx,kind;
        Choice(int n,int k){
            idx=n;kind=k;
            setBorder(null);setOpaque(false);setContentAreaFilled(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e->{if(kind==3){mode=idx;status.setForeground(MUTED);status.setText(help[mode]);}else if(kind==1)side=idx;else selected=kind==0?idx*4:selected/4*4+idx; Draft.this.repaint();});
        }
        protected void paintComponent(Graphics raw){
            var g=(Graphics2D)raw;smooth(g);
            int w=getWidth(),h=getHeight(),index=kind==2?selected/4*4+idx:idx;
            boolean active=kind==3?mode==idx:kind==1?side==idx:kind==0?selected/4==idx:selected==index;
            Color c=kind==1?(idx==0?new Color(0x85c0fa):new Color(0xf58d77)):ACCENT[kind==0?idx:selected/4];
            var top=active?new Color(c.getRed()/4+20,c.getGreen()/4+20,c.getBlue()/4+20):new Color(0x2e312a);
            box(g,w,h,active?GOLD:getModel().isRollover()||hasFocus()?c:LINE,top,INK);
            if(kind!=2){
                String t=kind==3?modeNames[idx]:kind==0?kits.get(idx*4).group():idx==0?"Saradomin":"Zamorak";
                centered(g,t,w/2,h/2+6,title(kind==3?14:16),active||kind==1?c:TEXT);
                if(active){diamond(g,17,h/2,4,GOLD);g.setColor(c);g.fillRect(1,h-3,w-2,2);}
                return;
            }
            Kit k=kits.get(index);
            g.setColor(new Color(0x101413));g.fillOval(17,17,67,67);
            g.setColor(active?c:LINE);g.drawOval(17,17,67,67);
            g.drawOval(21,21,59,59);
            g.drawImage(art.get(id(k.gear[0])),20,23,61,54,null);
            label(g,k.title,96,46,title(20),active?GOLD:TEXT);
            label(g,names.get(id(k.gear[0])),97,68,font(14),c);
            if(active){diamond(g,w-18,18,7,GOLD);diamond(g,w-18,18,3,DARK);}
            int y=110;
            String line="";
            for(String token:k.description.split(" ")){
                if(g.getFontMetrics(font(15)).stringWidth(line+token)>w-40){
                    label(g,line,19,y,font(15),TEXT);y+=20;line="";
                }
                line+=token+" ";
            }
            label(g,line,19,y,font(15),TEXT);
            g.setColor(LINE);g.drawLine(19,h-41,w-19,h-41);
            label(g,k.skills[0]+" 25     /     "+k.skills[1]+(k.title.equals("Range Tank")?" 20":" 15"),19,h-17,font(14).deriveFont(Font.BOLD),c);
        }
    }
    class Summary extends JPanel{
        Summary(){setToolTipText("");}
        public String getToolTipText(MouseEvent e){
            Kit k=kits.get(selected);
            int i=(e.getX()-18)/44;
            if(i<0||i>=7)return null;
            String[] items=e.getY()>=259&&e.getY()<305?k.gear:e.getY()>=333&&e.getY()<378?k.supplies:null;
            if(items==null||i>=items.length)return null;
            return names.get(id(items[i]))+(items[i].contains("x")?" × "+items[i].split("x")[1]:"");
        }
        void icons(Graphics2D g,String[] items,int y){
            for(int i=0;i<Math.min(items.length,7);i++){
                int x=18+i*44;
                g.setColor(DARK);g.fillRect(x,y,41,40);g.setColor(LINE);g.drawRect(x,y,41,40);
                int n=id(items[i]);var pic=art.get(n);
                if(pic!=null)g.drawImage(pic,x+3,y+5,null);
                else centered(g,"Net",x+20,y+25,font(13),TEXT);
                if(items[i].contains("x"))label(g,items[i].split("x")[1],x+2,y+12,font(12).deriveFont(Font.BOLD),Color.YELLOW);
            }
        }
        protected void paintComponent(Graphics raw){
            var g=(Graphics2D)raw;smooth(g);
            box(g,getWidth(),getHeight(),LINE,new Color(0x24251e),new Color(0x171c1a));
            Kit k=kits.get(selected);
            label(g,k.title,18,37,title(23),GOLD);
            label(g,"STARTING SKILLS",19,68,font(12).deriveFont(Font.BOLD),MUTED);
            for(int i=0;i<5;i++){
                int y=94+i*29;
                label(g,k.skills[i],19,y,font(15),TEXT);
                g.setColor(LINE);g.fillRect(154,y-7,132,5);
                g.setColor(ACCENT[selected/4]);g.fillRect(154,y-7,i==0?132:k.skills[i].equals("Defence")&&k.title.equals("Range Tank")?106:79,5);
                label(g,""+(i==0?25:k.skills[i].equals("Defence")&&k.title.equals("Range Tank")?20:15),302,y,font(14).deriveFont(Font.BOLD),GOLD);
            }
            label(g,"EQUIPPED",19,248,font(12).deriveFont(Font.BOLD),MUTED);icons(g,k.gear,259);
            label(g,"SUPPLIES",19,324,font(12).deriveFont(Font.BOLD),MUTED);icons(g,k.supplies,333);
            label(g,(side==0?"Blue":"Red")+" cape, boots and gloves included",19,402,font(14),side==0?new Color(0x99cfff):new Color(0xf69c87));
        }
    }
    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            try{
                // Exercise the same buttons in an isolated profile without touching the player's choices.
                Path root=Files.createTempDirectory(Path.of("stage"),"draft-check-");
                Files.copy(Path.of("kits.txt"),root.resolve("kits.txt"));
                Files.createDirectory(root.resolve("kit-art"));
                try(var images=Files.list(Path.of("kit-art"))){
                    for(Path image:images.toList())Files.copy(image,root.resolve("kit-art").resolve(image.getFileName()));
                }
                var d=new Draft(root);
                d.name.setText("Not a valid name");d.enter.doClick(0);
                if(d.result!=null)throw new AssertionError("Invalid display name accepted");
                d.name.setText("Arena Test");
                ((JButton)d.sides.getComponent(1)).doClick(0);
                ((JButton)d.tabs.getComponent(4)).doClick(0);
                ((JButton)d.cards.getComponent(3)).doClick(0);
                for(int mode=0;mode<4;mode++){
                    ((JButton)d.modes.getComponent(mode)).doClick(0);
                    if(d.mode!=mode||!d.status.getText().equals(d.help[mode]))throw new AssertionError("Mode "+mode);
                }
                d.enter.doClick(0);
                var restored=new Draft(root);
                if(!d.result.equals(new Pick("Arena Test",1,19,3))||restored.mode!=3||restored.side!=1||restored.selected!=19||!restored.name.getText().equals("Arena Test"))
                    throw new AssertionError("Draft restoration");
                d=new Draft(root);
                System.out.println("Saved name, team, class and validation passed.");
                d.setSize(d.getPreferredSize());d.doLayout();d.cards.doLayout();d.sides.doLayout();d.modes.doLayout();d.tabs.doLayout();
                for(int i=0;i<24;i++){
                    if(!d.art.containsKey(id(d.kits.get(i).gear[0])))throw new AssertionError("Missing class icon");
                    d.selected=i;
                    BufferedImage im=new BufferedImage(1096,686,BufferedImage.TYPE_INT_RGB);
                    d.printAll(im.createGraphics());
                    if(i%4==0)ImageIO.write(im,"png",new File("stage/draft"+i+".png"));
                }
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }
}
