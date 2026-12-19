package colony;

import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.DrawManager;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseManager;

// Opt-in local integration checks. No OS events, focus requests or desktop capture.
// Exercise the registered handlers against the running client and real Alter world.
final class PartyCheck {
    private final PartyControls p;
    private final Client c;
    private final DrawManager draw;
    private int stage; private final KeyManager keys; private final MouseManager mouse;
    private long next,started;
    private double initialX;
    private int firstLegs;
    private String rowanRanged;
    private long savedClockTicks;
    PartyCheck(PartyControls p, DrawManager d,KeyManager keys,MouseManager mouse){this.keys=keys;this.mouse=mouse;this.p=p;c=p.c;draw=d;}
    void press(int code){
        var canvas=c.getCanvas();
        var e=new KeyEvent(canvas,KeyEvent.KEY_PRESSED,System.currentTimeMillis(),0,code,(char)code);
        keys.processKeyPressed(e);
        keys.processKeyReleased(new KeyEvent(canvas,KeyEvent.KEY_RELEASED,System.currentTimeMillis(),0,code,(char)code));
        check(e.isConsumed(),"key "+code);
    }
    MouseEvent event(int kind,int x,int y){
        if(c.isStretchedEnabled()){
            x=(int)Math.ceil(x*c.getStretchedDimensions().getWidth()/c.getRealDimensions().width);
            y=(int)Math.ceil(y*c.getStretchedDimensions().getHeight()/c.getRealDimensions().height);
        }
        return new MouseEvent(c.getCanvas(),kind,System.currentTimeMillis(),0,x,y,1,false,kind==MouseEvent.MOUSE_MOVED?0:1);
    }
    boolean click(int x,int y){
        var e=mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED,x,y));
        mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED,x,y));
        return e.isConsumed();
    }
    // Dispatch only within this test client's canvas. No host cursor or focus changes.
    void tab(boolean stats,boolean hover){
        var options=stats?new WidgetInfo[]{WidgetInfo.RESIZABLE_VIEWPORT_STATS_TAB,WidgetInfo.RESIZABLE_VIEWPORT_BOTTOM_LINE_STATS_ICON,WidgetInfo.FIXED_VIEWPORT_STATS_TAB}:
            new WidgetInfo[]{WidgetInfo.RESIZABLE_VIEWPORT_INVENTORY_TAB,WidgetInfo.RESIZABLE_VIEWPORT_BOTTOM_LINE_INVENTORY_TAB,WidgetInfo.FIXED_VIEWPORT_INVENTORY_TAB};
        for(var opt:options){
            var widget=c.getWidget(opt);
            if(widget==null||widget.isHidden()||widget.getBounds().isEmpty())continue;
            var r=widget.getBounds();
            int x=(int)r.getCenterX(),y=(int)r.getCenterY();
            System.out.println("PartyQA tab "+opt+" "+r);
            check(!p.inViewport(x,y)||p.overHud(x,y),"tab interception");
            interact(widget,hover);
            return;
        }
        throw new IllegalStateException("no tab widget");
    }
    void interact(net.runelite.api.widgets.Widget widget,boolean hover){
        String diag = widget==null ? "null" : ("id="+(widget.getId()>>>16)+":"+(widget.getId()&0xffff)+" hidden="+widget.isHidden()+" bounds="+widget.getBounds());
        check(widget!=null&&!widget.isHidden()&&!widget.getBounds().isEmpty(),"missing native widget "+diag);
        var r=widget.getBounds();
        int x=(int)r.getCenterX(),y=(int)r.getCenterY();
        int[] ids=hover?new int[]{MouseEvent.MOUSE_MOVED}:new int[]{MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED,MouseEvent.MOUSE_CLICKED};
        if(!hover)for(var m:c.getMenuEntries())System.out.println("PartyQA option "+m.getOption()+" "+m.getIdentifier()+" "+m.getParam0()+" "+m.getParam1());
        for(int id:ids){
            MouseEvent e=event(id,x,y);
            java.awt.EventQueue.invokeLater(()->e.getComponent().dispatchEvent(e));
        }
    }
    void equipment(boolean hover){
        for(var id:new WidgetInfo[]{WidgetInfo.RESIZABLE_VIEWPORT_EQUIPMENT_TAB,WidgetInfo.RESIZABLE_VIEWPORT_BOTTOM_LINE_EQUIPMENT_ICON,WidgetInfo.FIXED_VIEWPORT_EQUIPMENT_TAB}){
            var w=c.getWidget(id);
            if(w!=null&&!w.isHidden()&&!w.getBounds().isEmpty()){interact(w,hover);return;}
        }
        throw new IllegalStateException("equipment tab");
    }
    int item(InventoryID container,int slot){
        var items=c.getItemContainer(container);
        check(items!=null,"missing "+container);
        var it=items.getItem(slot);
        return it==null?-1:it.getId();
    }
    void panels(int who,int food,int weapon,int hp){
        Skill specialty=new Skill[]{Skill.WOODCUTTING,Skill.RANGED,Skill.MAGIC}[who];
        int level=new int[]{25,23,28}[who];
        int max=new int[]{20,16,14}[who];
        int actual=c.getBoostedSkillLevel(Skill.HITPOINTS),base=c.getRealSkillLevel(Skill.HITPOINTS);
        int pack=item(InventoryID.INVENTORY,0),worn=item(InventoryID.EQUIPMENT,3);
        System.out.println("PartyQA panels "+p.members[p.selected].name()+" food="+pack+" weapon="+worn+" HP="+actual+"/"+base+" "+specialty+"="+c.getRealSkillLevel(specialty)+" xp="+c.getSkillExperience(specialty));
        check(who==p.selected&&food==pack&&weapon==worn&&hp==actual&&max==base,"wrong native panels");
        var model=c.getLocalPlayer().getPlayerComposition();
        check(model.getEquipmentId(net.runelite.api.kit.KitType.WEAPON)==weapon&&
              model.getEquipmentId(net.runelite.api.kit.KitType.TORSO)==item(InventoryID.EQUIPMENT,4),"equipment preview");
        check(c.getRealSkillLevel(specialty)==level&&c.getBoostedSkillLevel(specialty)==level&&c.getSkillExperience(specialty)>0,"skill");
    }
    void ground(int x,int y){
        var point=LocalPoint.fromWorld(c,x,y);
        Polygon poly=Perspective.getCanvasTilePoly(c,point);
        check(poly!=null,"projection");
        Rectangle r=poly.getBounds();
        int cx=(int)r.getCenterX(), cy=(int)r.getCenterY();
        System.out.println("PartyQA native tile "+x+","+y+" at "+r);
        if(!click(cx,cy)){
            MouseEvent mv=event(MouseEvent.MOUSE_MOVED,cx,cy);
            java.awt.EventQueue.invokeLater(()->mv.getComponent().dispatchEvent(mv));
            javax.swing.Timer t=new javax.swing.Timer(90,ae->{
                for(int id:new int[]{MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED,MouseEvent.MOUSE_CLICKED}){
                    MouseEvent e=event(id,cx,cy);
                    e.getComponent().dispatchEvent(e);
                }
            });
            t.setRepeats(false);
            t.start();
        }
    }
    void check(boolean ok,String description){
        if(!ok)throw new IllegalStateException(description);
    }
    void photo(String label){
        draw.requestNextFrameListener(image->{
            try{
                BufferedImage b=new BufferedImage(image.getWidth(null),image.getHeight(null),BufferedImage.TYPE_INT_RGB);
                var g=b.createGraphics();g.drawImage(image,0,0,null);g.dispose();
                java.io.File out=p.folder.resolve("qa-"+label+".png").toFile();
                java.util.concurrent.CompletableFuture.runAsync(()->{
                    try{
                        ImageIO.write(b,"png",out);
                        System.out.println("PartyQA saved "+label);
                    }catch(Exception e){e.printStackTrace();}
                });
            }catch(Exception e){e.printStackTrace();}
        });
    }
    boolean has(String name){for(Player a:c.getPlayers())if(name.equals(a.getName()))return true;return false;}
    void mapClick(int x,int y){
        var v=p.work.view;
        check(v!=null&&click(v.px()+x,v.py()+y),"map control "+x+","+y+" v="+v+" active="+p.active+" menu="+p.menu+" hotkeys="+p.hotkeys.open);
    }
    void corner(int x,int y){
        var v=p.work.view;
        check(v!=null&&!v.panel(v.x(x),v.y(y))&&click(v.x(x),v.y(y)),"map corner");
    }
    boolean hauled,cut,oakAnimation,oakPack;
    private void woodTest(long now){
        var plan=p.work.plans[0];
        var v=p.work.view;
        next=now+850;
        switch(stage++){
            case 0:
                panels(0,333,1351,20);
                for(var m:p.members)check(m.hp()==m.maxHp(),"initial HP");
                photo("full-hp");
                var orb=c.getWidget(WidgetInfo.MINIMAP_WORLDMAP_ORB);
                System.out.println("PartyQA orb "+(orb==null?"missing":orb.getId()+" "+orb.getBounds()));
                interact(orb,true);break;
            case 1:
                interact(c.getWidget(WidgetInfo.MINIMAP_WORLDMAP_ORB),false);next=now+3200;break;
            case 2:
                photo("world-map");
                System.out.println("PartyQA map view "+v);
                check(v!=null,"world map did not open");
                if(!c.getWorldMap().getWorldMapRenderer().isLoaded()&&now-started<20000){stage--;break;}
                mapClick(90,133);break;
            case 3:corner(3196,3187);break;
            case 4:corner(3256,3246);next=now+1400;break;
            case 5:
                check(plan.trees()>0&&plan.x1()==3196&&plan.y2()==3246,"tree area "+plan);
                check(plan.target()==0&&plan.stock()==0,"unexpected start");
                mapClick(194,98);next=now+1350;break;
            case 6:
                check(plan.target()==1,"target");
                check(p.members[0].task().equals("Idle"),"selected character reassigned");
                photo("gathering-area");break;
            case 7:
                if(plan.carried()==1&&!hauled){hauled=true;photo("hauling");}
                if(p.members[1].task().equals("Chopping")&&!cut){cut=true;photo("chopping-map");}
                if(plan.stock()==0&&now-started<105000){stage--;next=now+270;break;}
                check(plan.stock()==1&&plan.carried()==0&&cut&&hauled,"delivery "+plan);
                photo("target-met");next=now+3000;break;
            case 8:
                check(plan.stock()==1&&p.members[1].task().equals("Idle"),"target overshoot");
                press(50);next=now+1800;break;
            case 9:
                panels(1,329,841,16);
                int xp=c.getSkillExperience(Skill.WOODCUTTING);
                System.out.println("PartyQA delivered XP="+xp+" "+plan);
                check(xp==100&&item(InventoryID.INVENTORY,3)==-1,"cut XP or backpack");
                mapClick(151,194);next=now+1500;break;
            case 10:
                check(item(InventoryID.INVENTORY,3)==1511&&plan.stock()==0,"withdraw");
                check(!p.members[0].task().equals("Idle"),"no restock");
                mapClick(50,195);next=now+1500;break;
            case 11:
                check(plan.target()==0&&p.members[0].task().equals("Idle"),"stop order");
                mapClick(164,42);break;
            case 12:mapClick(80,133);break;
            case 13:corner(3180,3176);break;
            case 14:corner(3264,3260);next=now+1350;break;
            case 15:
                check(p.work.plans[1].trees()>0,"no oaks");
                press(49);next=now+1600;break;
            case 16:mapClick(194,98);mapClick(194,98);next=now+3800;break;
            case 17:
                check(p.work.plans[1].reason().contains("15"),"oak level gate");
                photo("oak-level");press(50);next=now+4500;break;
            case 18:
                check(p.work.plans[1].reason().contains("Rowan"),"oak assignment");
                check(p.work.plans[1].sites().length>0,"oak markers");
                photo("oak-area");
                press(49);
                interact(c.getWidget(WidgetInfo.MINIMAP_WORLDMAP_ORB),true);next=now+450;break;
            case 19:
                interact(c.getWidget(WidgetInfo.MINIMAP_WORLDMAP_ORB),false);next=now+1400;break;
            case 20:
                check(v==null,"map did not close");
                var oak=p.work.plans[1];
                if(!oakAnimation)for(Player actor:c.getPlayers()){
                    if("Rowan".equals(actor.getName())&&actor.getAnimation()==879){
                        oakAnimation=true;photo("oak-chopping");break;
                    }
                }
                if(!oakPack&&item(InventoryID.INVENTORY,4)==1521&&item(InventoryID.INVENTORY,5)==1521){
                    oakPack=true;photo("oak-carry");
                }
                if(oak.stock()<2&&now-started<145000){stage--;next=now+160;break;}
                check(oak.target()==2&&oak.stock()==2&&oakAnimation&&oakPack,"oak haul "+oak+" animation="+oakAnimation+" pack="+oakPack);
                next=now+2200;break;
            case 21:
                panels(0,333,1351,20);
                int woodXp=c.getSkillExperience(Skill.WOODCUTTING);
                System.out.println("PartyQA oak XP="+woodXp+" delivered="+p.work.plans[1].stock());
                check(woodXp==7842+300&&p.members[0].task().equals("Idle"),"oak XP or work");
                check(item(InventoryID.INVENTORY,2)==1511&&item(InventoryID.INVENTORY,4)==-1&&item(InventoryID.INVENTORY,5)==-1,"oak items");
                photo("oak-delivered");
                result("PartyQA PASS woodcutting");stage=-1;break;
        }
    }
    int initialCells,farthest,crossRegion;
    boolean scouting,remoteCut,remoteHaul;
    void journey(long now){
        var map=p.work;
        var plan=map.plans[0];
        var rowan=p.members[0];
        check(now-started<265000,"journey timeout "+rowan+" "+plan);
        next=now+850;
        // Give Briar the same explore order as the map and then follow Rowan.
        // The later manual order separately exercises the visible map controls.
        if(crossRegion<3){
            switch(crossRegion++){
                case 0:press(51);next=now+3200;break;
                case 1:
                    panels(2,379,1381,14);
                    check(has("Briar")&&p.members[2].y()==3425,"Varrock start");
                    p.send("explore",3222,3218);next=now+1800;break;
                case 2:
                    check(p.members[2].task().equals("Moving"),"Varrock path "+p.message);
                    press(49);next=now+3400;break;
            }
            return;
        }
        if(stage!=4&&stage!=11&&stage!=17)System.out.println("PartyQA trip "+stage+" cells="+map.cells.size()+" sites="+plan.sites().length+" "+plan.reason());
        switch(stage++){
            case 0:
                panels(0,333,1351,20);
                interact(c.getWidget(WidgetInfo.MINIMAP_WORLDMAP_ORB),true);break;
            case 1:interact(c.getWidget(WidgetInfo.MINIMAP_WORLDMAP_ORB),false);next=now+3500;break;
            case 2:
                if(map.view==null&&now-started<18000){stage--;break;}
                check(map.view!=null&&map.known(3222,3218)&&map.known(3211,3425),"starting knowledge");
                check(!map.known(3159,3218)&&!map.known(3222,3310),"unexplored land exposed");
                for(int site:plan.sites())check(map.known(site/16384,site%16384),"tree leak");
                initialCells=map.cells.size();
                photo("discovery-start");
                mapClick(153,254);break;
            case 3:mapClick(196,99);next=now+1400;break;
            case 4:
                check(plan.priority()&&plan.x1()==0&&plan.target()==1,"automatic plan");
                if(plan.stock()==0&&now-started<70000){stage--;next=now+380;break;}
                check(plan.stock()==1&&rowan.task().equals("Idle"),"no automatic delivery");
                press(50);next=now+1700;break;
            case 5:
                panels(1,329,841,16);
                check(c.getSkillExperience(Skill.WOODCUTTING)==100,"helper XP");
                mapClick(90,133);break;
            case 6:corner(3150,3192);break;
            case 7:corner(3168,3244);next=now+1300;break;
            case 8:
                check(plan.trees()==0&&plan.x1()==3150,"unknown area leak");
                mapClick(196,99);next=now+1500;break;
            case 9:
                check(rowan.task().equals("Scouting")&&!map.known(3159,3218),"no scout or premature reveal");
                scouting=true;photo("scout-order");
                press(32);next=now+1700;break;
            case 10:
                check(p.paused,"pause");
                press(32);break;
            case 11:
                farthest=Math.max(farthest,Math.abs(rowan.x()-3222));
                if(!remoteCut&&rowan.task().equals("Chopping")){
                    check(farthest>48&&plan.trees()>0&&map.known(rowan.goalX(),rowan.goalY()),"far discovery");
                    remoteCut=true;photo("discovery-cut");
                }
                if(!remoteHaul&&plan.carried()>0){
                    remoteHaul=true;photo("discovery-return");
                }
                if(plan.stock()<2){stage--;next=now+260;break;}
                check(scouting&&remoteCut&&remoteHaul&&map.cells.size()>initialCells,"incomplete travel");
                check(rowan.x()==3222&&rowan.y()==3218&&plan.carried()==0,"remote delivery");
                photo("discovery-home");press(49);next=now+2100;break;
            case 12:
                panels(0,333,1351,20);
                check(c.getSkillExperience(Skill.WOODCUTTING)==7942&&plan.stock()==2,"far XP or overshoot");
                check(item(InventoryID.INVENTORY,2)==1511&&item(InventoryID.INVENTORY,4)==-1,"personal pack");
                mapClick(36,253);next=now+1300;break;
            case 13:
                check(plan.x1()==0&&map.cells.size()>initialCells,"lost knowledge");
                mapClick(90,285);break;
            case 14:corner(3222,3278);next=now+2000;break;
            case 15:
                check(rowan.manual()&&rowan.task().equals("Moving"),"explore action "+rowan);
                press(88);next=now+1500;break;
            case 16:
                check(rowan.task().equals("Idle")&&rowan.manual(),"manual stop");
                break;
            case 17:
                var briar=p.members[2];
                if(briar.task().equals("Moving")){stage--;next=now+1200;break;}
                check(briar.task().equals("Arrived")&&Math.abs(briar.x()-3222)<=2&&Math.abs(briar.y()-3218)<=2,"cross-region "+briar);
                check(has("Briar")&&map.known(3211,3425),"offscreen travel / retained discovery");
                System.out.println("PartyQA Varrock to Lumbridge "+briar);
                photo("cross-region");
                result("PartyQA PASS discovery distance="+farthest+" cells="+initialCells+" to "+map.cells.size()+" landmarks="+map.landmarks.size()+" stored="+plan.stock());
                stage=-1;break;
        }
    }
    void uiTest(long now){
        next=now+1100;
        switch(stage++){
            case 0:
                press(KeyEvent.VK_M);next=now+2600;break;
            case 1:
                if(p.work.view==null&&now-started<18000){stage--;break;}
                check(p.work.view!=null,"M did not open world map");
                mapClick(110,345);break;
            case 2:
                check(p.work.tab==GatheringMap.Tab.SETTLEMENT,"settlement tab");
                photo("settlement");
                mapClick(184,345);break;
            case 3:
                check(p.work.tab==GatheringMap.Tab.SURVIVORS,"survivors tab");
                photo("survivors");
                press(KeyEvent.VK_M);next=now+1400;break;
            case 4:
                check(p.work.view==null,"M did not close world map");
                var win=javax.swing.SwingUtilities.getWindowAncestor(c.getCanvas());
                var screen=win.getGraphicsConfiguration().getBounds();
                check(win instanceof javax.swing.JFrame jf && jf.isUndecorated()
                    && Math.abs(win.getWidth()-screen.width)<=2 && Math.abs(win.getHeight()-screen.height)<=2,
                    "fullscreen bounds "+win.getBounds()+" vs "+screen);
                var wikiParent=c.getWidget(160,49);
                var wikiIcon=c.getWidget(160,50);
                check((wikiParent==null||wikiParent.isHidden())&&(wikiIcon==null||wikiIcon.isHidden()),"wiki button hidden");
                press(KeyEvent.VK_F1);break;
            case 5:
                var combat=c.getWidget(593,9);
                if((combat==null||combat.isHidden()||combat.getBounds().isEmpty())&&now-started<25000){stage--;break;}
                check(combat!=null&&!combat.isHidden(),"F1 combat tab");
                interact(combat,true);break;
            case 6:
                var combatClick=c.getWidget(593,9);
                if((combatClick==null||combatClick.isHidden()||combatClick.getBounds().isEmpty())&&now-started<25000){
                    press(KeyEvent.VK_F1);stage--;break;
                }
                interact(combatClick,false);break;
            case 7:
                check(c.getVarpValue(43)==1,"combat style varp="+c.getVarpValue(43));
                press(KeyEvent.VK_F5);break;
            case 8:
                var prayer=c.getWidget(541,0);
                var thick=c.getWidget(541,9);
                if(prayer==null||prayer.isHidden()||thick==null||thick.isHidden()||thick.getBounds().isEmpty()){
                    if(now-started<25000){stage--;break;}
                }
                check(prayer!=null&&!prayer.isHidden()&&thick!=null&&!thick.isHidden(),"F5 prayer tab");
                interact(thick,true);break;
            case 9:
                var t9=c.getWidget(541,9);
                if((t9==null||t9.isHidden()||t9.getBounds().isEmpty())&&now-started<25000){stage--;break;}
                interact(t9,false);break;
            case 10:
                check(c.getVarbitValue(4104)==1,"Rowan Thick Skin active");
                press(50);next=now+1600;break;
            case 11:
                check(c.getVarbitValue(4104)==0,"Elin Thick Skin independent");
                press(49);next=now+1600;break;
            case 12:
                check(c.getVarbitValue(4104)==1,"Rowan Thick Skin persisted");
                press(KeyEvent.VK_F6);break;
            case 13:
                var magic=c.getWidget(218,0);
                check(magic!=null&&!magic.isHidden(),"F6 magic tab");
                // Verify restored top-row stones & native Build and Survivors tabs
                var topCombat=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_COMBAT_TAB);
                var topInv=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_INVENTORY_TAB);
                var chatTab=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_FRIENDS_CHAT_TAB);
                var chatIcon=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_FRIENDS_CHAT_ICON);
                var acctTab=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_IGNORES_TAB);
                var acctIcon=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_IGNORES_ICON);
                check(topCombat!=null&&!topCombat.isHidden()&&topInv!=null&&!topInv.isHidden(),"top-row stones missing");
                check(topInv.getBounds().y < c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_INVENTORY_CONTAINER).getBounds().y,"stones should be at the top above inventory");
                check(chatTab!=null&&!chatTab.isHidden() && chatIcon!=null && chatIcon.getSpriteId()==221 && "Build".equals(chatTab.getActions()[0]),"Build stone missing");
                check((acctTab==null||acctTab.isHidden())&&(acctIcon==null||acctIcon.isHidden()),"account management tab should be hidden");
                var loTab=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_LOGOUT_TAB);
                var wsRoot=c.getWidget(69,0);
                var wsBtn=c.getWidget(WidgetInfo.WORLD_SWITCHER_BUTTON);
                check(loTab!=null&&!loTab.isHidden(),"logout stone tab should remain visible");
                check((wsRoot==null||wsRoot.isHidden())&&(wsBtn==null||wsBtn.isHidden()),"world switcher should be hidden");
                press(KeyEvent.VK_F8);next=now+1100;break;
            case 14:
                check(p.survivorsTabRect!=null,"F8 survivors (repurposed friends) tab did not open");
                java.awt.Rectangle sr=p.survivorsTabRect;
                int row2x=sr.x+sr.width/2, row2y=sr.y+38+26+12;
                var mv=event(MouseEvent.MOUSE_MOVED,row2x,row2y);
                java.awt.EventQueue.invokeLater(()->mv.getComponent().dispatchEvent(mv));
                next=now+400;break;
            case 15:
                java.awt.Rectangle sr2=p.survivorsTabRect;
                photo("survivors-tab");
                click(sr2.x+sr2.width/2,sr2.y+38+26+12);
                next=now+1600;break;
            case 16:
                check(p.selected==1,"clicking survivor 2 inside Survivors tab failed selected="+p.selected);
                press(49);next=now+1500;break;
            case 17:
                press(KeyEvent.VK_F7);next=now+1000;break; // Settings tab -> Bond Pouch repurposed to Hotkeys
            case 18:
                check(p.hotkeysSettingsRect!=null,"settings hotkeys button missing");
                check(p.baseTetherSettingsRect!=null,"settings base tether toggle missing");
                int btX=(int)p.baseTetherSettingsRect.getCenterX(), btY=(int)p.baseTetherSettingsRect.getCenterY();
                c.getCanvas().dispatchEvent(event(MouseEvent.MOUSE_MOVED,btX,btY));
                for(int eid:new int[]{MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED,MouseEvent.MOUSE_CLICKED}){
                    MouseEvent me=event(eid,btX,btY);
                    java.awt.EventQueue.invokeLater(()->me.getComponent().dispatchEvent(me));
                }
                next=now+1200;break;
            case 19:
                check(p.baseTether && c.getVarbitValue(13131)==1,"base tether toggle ON failed baseTether="+p.baseTether+" varbit="+c.getVarbitValue(13131));
                photo("settings-tether");
                click((int)p.hotkeysSettingsRect.getCenterX(),(int)p.hotkeysSettingsRect.getCenterY());
                break;
            case 20:
                check(p.hotkeys.open,"Settings Hotkeys button did not open menu");
                photo("hotkeys");break;
            case 21:
                press(KeyEvent.VK_ESCAPE);break;
            case 22:
                check(!p.hotkeys.open,"Esc hotkey menu close");
                int btX2=(int)p.baseTetherSettingsRect.getCenterX(), btY2=(int)p.baseTetherSettingsRect.getCenterY();
                for(int eid:new int[]{MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED,MouseEvent.MOUSE_CLICKED}){
                    MouseEvent me=event(eid,btX2,btY2);
                    java.awt.EventQueue.invokeLater(()->me.getComponent().dispatchEvent(me));
                }
                next=now+1200;break;
            case 23:
                check(!p.baseTether && c.getVarbitValue(13131)==0,"base tether toggle OFF failed");
                interact(c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_LOGOUT_TAB),false);
                next=now+1100;break;
            case 24:
                var loPanelBtn=c.getWidget(182,8);
                var wsInner=c.getWidget(WidgetInfo.WORLD_SWITCHER_BUTTON);
                check(loPanelBtn!=null&&!loPanelBtn.isHidden(),"logout panel button missing");
                check(wsInner==null||wsInner.isHidden(),"world switcher button inside logout panel must be hidden");
                photo("logout");
                next=now+700;break;
            case 25:
                result("PartyQA PASS ui");stage=-1;break;
        }
    }
    void save1Test(long now){
        var plan=p.work.plans[0];
        next=now+1100;
        switch(stage++){
            case 0:
                check(p.members[0].x()==3222&&p.members[0].y()==3218,"save1 start pos");
                ground(3225,3218);next=now+3600;break;
            case 1:
                check(p.members[0].x()==3225&&p.members[0].y()==3218,"save1 moved "+p.members[0]);
                press(KeyEvent.VK_M);next=now+2600;break;
            case 2:
                if(p.work.view==null&&now-started<18000){stage--;break;}
                check(p.work.view!=null,"save1 map open");
                mapClick(196,99);next=now+1400;break;
            case 3:
                check(plan.target()==1,"save1 target");
                if(plan.stock()<1&&now-started<90000){stage--;next=now+400;break;}
                check(plan.stock()==1,"save1 stock "+plan);
                p.send("time",0,1320);
                sendChat("/setweather fog");
                sendChat("/givescroll rigour");
                mapClick(110,345);next=now+2000;break;
            case 4:
                check(p.work.tab==GatheringMap.Tab.SETTLEMENT,"save1 settlement tab");
                check(p.clock!=null&&"Night".equals(p.clock.phase()),"save1 night clock "+p.clock);
                check(p.weather!=null&&"Fog".equals(p.weather.current()),"save1 fog weather "+p.weather);
                mapClick(109,300);next=now+1400;break;
            case 5:
                check("World saved".equals(p.message),"save1 message="+p.message);
                result("PartyQA PASS save1 cells="+p.work.cells.size()+" stock="+plan.stock());
                stage=-1;break;
        }
    }
    void save2Test(long now){
        var plan=p.work.plans[0];
        next=now+1100;
        switch(stage++){
            case 0:
                check(p.members[0].x()==3225&&p.members[0].y()==3218,"save2 restored pos "+p.members[0]);
                check(plan.stock()==1&&plan.target()==1,"save2 restored stock "+plan);
                check(p.work.cells.size()>=50,"save2 restored cells "+p.work.cells.size());
                check(p.clock!=null&&"Night".equals(p.clock.phase())&&p.clock.minuteOfDay()>=1320&&p.clock.minuteOfDay()<=1360,"save2 restored night clock "+p.clock);
                check(p.weather!=null&&"Fog".equals(p.weather.current()),"save2 restored weather "+p.weather);
                boolean hasScroll=false;
                for(int sl=0;sl<28;sl++)if(item(InventoryID.INVENTORY,sl)==21034)hasScroll=true;
                check(hasScroll,"save2 restored prayer scroll in Rowan pack");
                press(50);next=now+1800;break;
            case 1:
                int xp=c.getSkillExperience(Skill.WOODCUTTING);
                check(xp==100,"save2 restored Elin WC xp="+xp);
                result("PartyQA PASS save2 pos="+p.members[0].x()+","+p.members[0].y()+" stock="+plan.stock()+" elinXp="+xp+" cells="+p.work.cells.size());
                stage=-1;break;
        }
    }
    void timeTest(long now){
        next=now+1400;
        switch(stage++){
            case 0:
                check(p.clock!=null,"clock snapshot missing");
                check(p.clock.totalDay()==1&&"Spring".equals(p.clock.season())&&p.clock.dayOfSeason()==1&&p.clock.year()==1&&p.clock.minuteOfDay()>=390,"start date "+p.clock);
                for(int ch:new int[]{4,7,11,15,19,23,27,31}){
                    var w=c.getWidget(162,ch);
                    check(w!=null&&!w.isHidden(),"chat button "+ch+" hidden");
                }
                check(c.getWidget(162,17).getText().contains("Day 1"),"repurposed day label="+c.getWidget(162,17).getText());
                check("Save World".equals(c.getWidget(162,33).getText()),"repurposed save label="+c.getWidget(162,33).getText());
                check(p.timePill!=null&&p.dayPill!=null&&p.pausePill!=null&&p.savePill!=null,"repurposed chatbar bounds missing");
                savedClockTicks=p.clock.ticks();
                next=now+2200;break;
            case 1:
                check(p.clock.ticks()>savedClockTicks,"clock did not advance "+savedClockTicks+" -> "+p.clock.ticks());
                press(KeyEvent.VK_SPACE);
                next=now+1400;break;
            case 2:
                check(p.paused,"space did not pause");
                savedClockTicks=p.clock.ticks();
                next=now+2200;break;
            case 3:
                check(p.clock.ticks()==savedClockTicks,"clock advanced while paused "+savedClockTicks+" -> "+p.clock.ticks());
                press(KeyEvent.VK_SPACE);
                p.send("time",0,720);
                next=now+2000;break;
            case 4:
                check(!p.paused&&"Day".equals(p.clock.phase())&&Math.abs(p.clock.minuteOfDay()-720)<=5,"day jump "+p.clock);
                photo("time-day");
                p.send("time",0,1020);
                next=now+2000;break;
            case 5:
                check("Dusk".equals(p.clock.phase()),"dusk jump "+p.clock);
                photo("time-dusk");
                p.send("time",0,1320);
                next=now+2000;break;
            case 6:
                check("Night".equals(p.clock.phase())&&p.clock.minuteOfDay()>=1320,"night jump "+p.clock);
                photo("time-night");
                Rectangle dp=p.dayPill;
                check(dp!=null&&click(dp.x+dp.width/2,dp.y+dp.height/2),"day pill click");
                next=now+900;break;
            case 7:
                check(p.calendarOpen&&p.calendarRect!=null,"calendar did not open open="+p.calendarOpen+" rect="+p.calendarRect+" dp="+p.dayPill);
                photo("time-calendar");
                next=now+900;break;
            case 8:
                press(KeyEvent.VK_ESCAPE);
                next=now+800;break;
            case 9:
                check(!p.calendarOpen,"Esc did not close calendar");
                savedClockTicks=p.clock.totalDay();
                p.send("time",1,1);
                next=now+2000;break;
            case 10:
                check(p.clock.totalDay()==savedClockTicks+1,"day increment "+savedClockTicks+" -> "+p.clock.totalDay());
                result("PartyQA PASS time day="+p.clock.totalDay()+" phase="+p.clock.phase()+" time="+p.clock.minuteOfDay());
                stage=-1;break;
        }
    }
    private boolean hasChat(String needle){
        for(String s:p.recentChat){
            if(s.contains(needle)||s.replaceAll("<[^>]+>","").contains(needle))return true;
        }
        return false;
    }
    private void sendChat(String line){
        c.runScript(5517,line,0,0,0,-1);
    }
    void chatTest(long now){
        next=now+1300;
        switch(stage++){
            case 0:
                check(hasChat("[Chronicle]")&&hasChat("/help"),"startup chronicle missing: "+p.recentChat);
                sendChat("/time");
                break;
            case 1:
                check(hasChat("[Time]")&&hasChat("until"),"slash /time failed: "+p.recentChat);
                sendChat("/roster");
                break;
            case 2:
                check(hasChat("== Survivor Roster ==")&&hasChat("Rowan"),"slash /roster failed: "+p.recentChat);
                c.menuAction(1,WidgetInfo.INVENTORY.getId(),MenuAction.CC_OP_LOW_PRIORITY,10,1277,"Examine","Bronze sword");
                break;
            case 3:
                check(hasChat("== Bronze sword")&&hasChat("Atk:"),"item examine card failed: "+p.recentChat);
                sendChat("/examine npc 239");
                break;
            case 4:
                check(hasChat("King Black Dragon")&&hasChat("HP:")&&hasChat("Weak vs:")&&hasChat("Always Drops:")&&hasChat("Dragon bones")&&hasChat("Notable Drops:")&&hasChat("Cycle Rule:"),"npc examine card failed: "+p.recentChat);
                sendChat("/examine obj 1276");
                break;
            case 5:
                check(hasChat("== Tree")&&hasChat("Actions:"),"object examine card failed: "+p.recentChat);
                sendChat("/weather");
                break;
            case 6:
                check(hasChat("[Weather]"),"slash /weather failed: "+p.recentChat);
                sendChat("/deathnote Elin Slain_by_Goblin");
                break;
            case 7:
                check(hasChat("[Fallen]")&&hasChat("Slain by Goblin"),"deathnote failed: "+p.recentChat);
                photo("chat-examine");
                next=now+900;break;
            case 8:
                result("PartyQA PASS chat msgs="+p.recentChat.size());
                stage=-1;break;
        }
    }
    void weatherTest(long now){
        next=now+1600;
        switch(stage++){
            case 0:
                check(p.weather!=null,"weather snapshot missing");
                sendChat("/setweather rain");
                break;
            case 1:
                check(p.weather!=null&&"Rain".equals(p.weather.current())&&hasChat("[Weather]"),"rain failed "+p.weather);
                photo("weather-rain");
                sendChat("/setweather storm");
                sendChat("/settime night");
                next=now+1800;break;
            case 2:
                check(p.weather!=null&&"Storm".equals(p.weather.current())&&"Night".equals(p.clock.phase()),"storm+night failed "+p.weather+" "+p.clock);
                photo("weather-storm");
                sendChat("/examine npc 239");
                break;
            case 3:
                check(hasChat("Night Empowered")&&hasChat("Storm Surge"),"night+storm buff examine failed: "+p.recentChat);
                sendChat("/setweather snow");
                break;
            case 4:
                check(p.weather!=null&&"Snow".equals(p.weather.current()),"snow failed "+p.weather);
                photo("weather-snow");
                next=now+900;break;
            case 5:
                result("PartyQA PASS weather current="+p.weather.current()+" next="+p.weather.next());
                stage=-1;break;
        }
    }
    private int scrollSlot=-1;
    void lootTest(long now){
        next=now+1350;
        switch(stage++){
            case 0:
                sendChat("/examine npc 3028"); // Goblin from monsters-complete.json
                break;
            case 1:
                check(hasChat("Goblin")&&hasChat("Always Drops:")&&hasChat("Bones")&&hasChat("Weak vs:"),"goblin bestiary failed: "+p.recentChat);
                sendChat("/examine npc 2098"); // Hill Giant with Preserve scroll tertiary
                break;
            case 2:
                check(hasChat("Hill Giant")&&hasChat("Big bones")&&hasChat("Torn prayer scroll"),"hill giant bestiary failed: "+p.recentChat);
                sendChat("/testdrop 2098");
                sendChat("/givescroll rigour");
                break;
            case 3:
                check(hasChat("Rolled ")&&hasChat("ground drop(s)"),"testdrop failed: "+p.recentChat);
                sendChat("/examine item 21034");
                scrollSlot=-1;
                for(int sl=0;sl<28;sl++)if(item(InventoryID.INVENTORY,sl)==21034){scrollSlot=sl;break;}
                check(scrollSlot>=0,"rigour scroll missing in pack");
                break;
            case 4:
                check(hasChat("Unlock:")&&hasChat("Rigour"),"scroll examine failed: "+p.recentChat);
                check(c.getVarbitValue(5451)==0,"rigour should start locked");
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(scrollSlot),true);
                next=now+400;break;
            case 5:
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(scrollSlot),false);
                next=now+1500;break;
            case 6:
                check(c.getVarbitValue(5451)==1&&hasChat("unlocked Rigour"),"rowan rigour unlock failed varbit="+c.getVarbitValue(5451)+" chat="+p.recentChat);
                press(50);next=now+1600;break;
            case 7:
                check(c.getVarbitValue(5451)==0,"elin rigour should remain locked "+c.getVarbitValue(5451));
                press(49);next=now+1600;break;
            case 8:
                check(c.getVarbitValue(5451)==1,"rowan rigour unlock did not persist on switch");
                photo("prayer-unlock");
                next=now+900;break;
            case 9:
                result("PartyQA PASS loot rigour=unlocked");
                stage=-1;break;
        }
    }
    private int potSlot=-1,herbSlot=-1,hoverStep=0,lastHx=0,lastHy=0;
    void hoverGroundOffset(int x,int y,int dx,int dy){
        var point=LocalPoint.fromWorld(c,x,y);
        if(dx==0&&dy==0&&point!=null){
            int lx=x-c.getBaseX(), ly=y-c.getBaseY();
            var tiles=c.getScene().getTiles();
            if(lx>=0&&ly>=0&&lx<tiles[0].length&&ly<tiles[0][lx].length){
                var tile=tiles[c.getPlane()][lx][ly];
                var il=tile!=null?tile.getItemLayer():null;
                var cb=il!=null?il.getClickbox():null;
                if(cb!=null){
                    var b=cb.getBounds();
                    lastHx=(int)b.getCenterX();
                    lastHy=(int)b.getCenterY();
                    MouseEvent mv=event(MouseEvent.MOUSE_MOVED,lastHx,lastHy);
                    mouse.processMouseMoved(mv);
                    java.awt.EventQueue.invokeLater(()->mv.getComponent().dispatchEvent(mv));
                    return;
                }
            }
        }
        Polygon poly=Perspective.getCanvasTilePoly(c,point);
        check(poly!=null,"projection");
        Rectangle r=poly.getBounds();
        lastHx=(int)r.getCenterX()+dx;
        lastHy=(int)r.getCenterY()+dy;
        MouseEvent mv=event(MouseEvent.MOUSE_MOVED,lastHx,lastHy);
        mouse.processMouseMoved(mv);
        java.awt.EventQueue.invokeLater(()->mv.getComponent().dispatchEvent(mv));
    }
    void clickAtLastHover(){
        check(!click(lastHx,lastHy),"interact ground click must pass through");
        for(int id:new int[]{MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED,MouseEvent.MOUSE_CLICKED}){
            MouseEvent e=event(id,lastHx,lastHy);
            java.awt.EventQueue.invokeLater(()->e.getComponent().dispatchEvent(e));
        }
    }
    void hoverGround(int x,int y){hoverGroundOffset(x,y,0,0);}
    int findSlot(int id){
        for(int sl=0;sl<28;sl++)if(item(InventoryID.INVENTORY,sl)==id)return sl;
        return -1;
    }
    void engineTest(long now){
        next=now+1200;
        switch(stage++){
            case 0:
                check(!c.getNpcs().isEmpty(),"world npcs missing");
                ground(3224,3218); // Move onto open courtyard tile clear of altar
                press(KeyEvent.VK_F3);
                next=now+2000;break;
            case 1:
                check(p.members[0].x()==3224&&p.members[0].y()==3218,"courtyard pos "+p.members[0]);
                sendChat("/give 2436 1"); // Super attack (4)
                sendChat("/give 199 1");  // Grimy guam leaf
                sendChat(isolated?"/give 532 1":"/testdrop 2098");
                next=now+1200;break;
            case 2:
                potSlot=findSlot(2436);
                herbSlot=findSlot(199);
                check(potSlot>=0&&herbSlot>=0,"potion or herb missing in pack");
                if(isolated){
                    int slot=findSlot(532);
                    check(slot>=0,"bones missing from test backpack");
                    c.menuAction(slot,WidgetInfo.INVENTORY.getId(),MenuAction.CC_OP_LOW_PRIORITY,7,532,"Drop","Big bones");
                }
                var invPot=c.getWidget(WidgetInfo.INVENTORY)!=null?c.getWidget(WidgetInfo.INVENTORY).getChild(potSlot):null;
                check(invPot!=null&&!invPot.isHidden()&&!invPot.getBounds().isEmpty(),"invPot="+invPot+" tab="+c.getVarcIntValue(171));
                interact(invPot,true);
                next=now+400;break;
            case 3:
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(potSlot),false);
                next=now+1400;break;
            case 4:
                check(item(InventoryID.INVENTORY,potSlot)==145,"potion dose 4->3 failed: "+item(InventoryID.INVENTORY,potSlot));
                check(c.getBoostedSkillLevel(Skill.ATTACK)>c.getRealSkillLevel(Skill.ATTACK),"attack boost failed");
                var herbW = c.getWidget(WidgetInfo.INVENTORY)!=null?c.getWidget(WidgetInfo.INVENTORY).getChild(herbSlot):null;
                if((herbW==null||herbW.isHidden()||herbW.getBounds().isEmpty())&&now-started<25000){stage--;next=now+350;break;}
                interact(herbW,true);
                next=now+400;break;
            case 5:
                var herbClick = c.getWidget(WidgetInfo.INVENTORY)!=null?c.getWidget(WidgetInfo.INVENTORY).getChild(herbSlot):null;
                if((herbClick==null||herbClick.isHidden()||herbClick.getBounds().isEmpty())&&now-started<25000){stage--;next=now+350;break;}
                interact(herbClick,false);
                next=now+1400;break;
            case 6:
                check(item(InventoryID.INVENTORY,herbSlot)==249&&c.getSkillExperience(Skill.HERBLORE)>0,"herb clean failed");
                check(findSlot(532)<0 && hasTileGroundItem(3224,3218,532),"bones not staged on the courtyard tile");
                ground(3225,3218); // Step aside 1 tile
                next=now+2000;break;
            case 7:
                check(p.members[0].x()==3225&&p.members[0].y()==3218,"step aside failed "+p.members[0]);
                hoverStep=0;
                hoverGroundOffset(3224,3218,0,0);
                next=now+450;break;
            case 8:
                MenuEntry[] hovered = c.getMenuEntries();
                // A menu entry's array position is not proof of what the client will actually click.
                boolean hasTake = java.util.Arrays.stream(hovered).anyMatch(me ->
                    "Take".equals(me.getOption()) && me.getIdentifier()==532 &&
                    me.getType()==MenuAction.GROUND_ITEM_THIRD_OPTION);
                if(!hasTake&&hoverStep<12){
                    int[][] offs={{0,0},{0,4},{0,-4},{-4,0},{4,0},{-4,4},{4,4},{0,8},{-8,4},{8,4},{-12,2},{12,2}};
                    int[] o=offs[hoverStep++];
                    hoverGroundOffset(3224,3218,o[0],o[1]);
                    stage--;next=now+250;break;
                }
                StringBuilder ms = new StringBuilder();
                for(MenuEntry me : hovered) ms.append(me.getOption()).append(":").append(me.getType()).append(", ");
                System.out.println("PartyQA hovered@bones camMode="+c.getCameraMode()+" oculus="+c.getOculusOrbState()+" hasTake="+hasTake+" entries=["+ms+"]");
                check(c.getCameraMode()==0 && c.getOculusOrbState()==0, "cameraMode/oculus non-zero");
                check(hasTake, "native Take option missing on hover! entries=["+ms+"]");
                check(findSlot(532)<0 && hasTileGroundItem(3224,3218,532),"pickup precondition");
                photo("native-take-hover");
                clickAtLastHover(); // Pure native left-click Take (no fallback!)
                next=now+2500;break;
            case 9:
                check(findSlot(532)>=0 && !hasTileGroundItem(3224,3218,532),
                    "native left click did not transfer Big bones from ground to backpack");
                System.out.println("PartyQA verified native Big bones transfer");
                press(KeyEvent.VK_F6); // Switch to Magic tab
                next=now+800;break;
            case 10:
                net.runelite.api.widgets.Widget homeTp=null;
                net.runelite.api.widgets.Widget book=c.getWidget(218,0);
                if(book!=null){
                    for(int cid=1;cid<30;cid++){
                        var child=c.getWidget(218,cid);
                        if(child!=null&&!child.isHidden()&&child.getName()!=null&&child.getName().contains("Home Teleport")){
                            homeTp=child;break;
                        }
                    }
                }
                check(homeTp!=null,"home teleport widget missing");
                interact(homeTp,true);
                next=now+400;break;
            case 11:
                net.runelite.api.widgets.Widget ht=null;
                for(int cid=1;cid<30;cid++){
                    var child=c.getWidget(218,cid);
                    if(child!=null&&!child.isHidden()&&child.getName()!=null&&child.getName().contains("Home Teleport")){
                        ht=child;break;
                    }
                }
                interact(ht,false);
                next=now+2400;break;
            case 12:
                check(hasChat("Plant a settlement standard first."),"magic 218 button routing failed: "+p.recentChat);
                photo("engine-fixes");
                next=now+900;break;
            case 13:
                result("PartyQA PASS engine pot=boosted herb=cleaned loot=taken magic=ok");
                stage=-1;break;
        }
    }
    private void milestone(String mode,long now){
        next=now+1350;
        if(mode.equals("four")||mode.equals("ten")){
            int count=mode.equals("four")?4:10;
            check(p.members.length==count,"fixture size");
            switch(stage++){
                case 0:press(count==4?KeyEvent.VK_4:KeyEvent.VK_9);break;
                case 1:
                    check(p.selected==Math.min(8,count-1),"hotkey "+p.selected);
                    photo(mode+"-hud");
                    press(KeyEvent.VK_M);next=now+2500;break;
                case 2:
                    if(p.work.view==null&&now-started<18000){stage--;break;}
                    mapClick(184,345);break;
                case 3:mapClick(128,18);break;
                case 4:mapClick(30,186);break;
                case 5:
                    check(p.selected==count-1 && p.members[p.selected].id()==count,"map focus "+p.selected);
                    check(c.getRealSkillLevel(Skill.HITPOINTS)==count+9,"native HP");
                    photo(mode+"-map");mapClick(133,187);break;
                case 6:
                    check(p.members[count-1].manual()&&!p.members[0].manual(),"targeted stop");
                    result("PartyQA PASS "+mode+" id="+p.members[p.selected].id());stage=-1;break;
            }
            return;
        }
        if(mode.equals("founder2")){
            check(p.members.length==2&&p.selected==1&&p.members[1].id()==2,"restored focus");
            check(p.encounter[0].equals("RECRUITED")&&item(InventoryID.INVENTORY,0)==303,"restored recruit");
            check(p.work.plans[0].stock()==1,"restored stock");
            result("PartyQA PASS founder2 "+p.members[1]);stage=-1;return;
        }
        switch(stage++){
            case 0:
                check(p.members.length==1&&p.members[0].name().equals("Aster"),"custom founder");
                check(c.getRealSkillLevel(Skill.HITPOINTS)==10&&c.getRealSkillLevel(Skill.WOODCUTTING)==21
                    &&c.getRealSkillLevel(Skill.MINING)==25,"founder stats");
                check(item(InventoryID.INVENTORY,2)==1511&&item(InventoryID.EQUIPMENT,3)==1351,"founder kit");
                check(p.encounter[0].equals("UNDISCOVERED"),"premature discovery");
                press(KeyEvent.VK_9);p.send("invite",0,0);break;
            case 1:
                check(p.members.length==1&&p.selected==0,"premature invite or missing hotkey");
                photo("solo");press(KeyEvent.VK_M);next=now+2500;break;
            case 2:
                if(p.work.view==null&&now-started<18000){stage--;break;}
                mapClick(196,99);break;
            case 3:
                if(p.work.plans[0].stock()!=1&&now-started<50000){stage--;break;}
                check(p.work.plans[0].stock()==1&&c.getSkillExperience(Skill.WOODCUTTING)>5018,"solo auto "+p.work.plans[0]);
                mapClick(184,345);break;
            case 4:mapClick(50,280);break;
            case 5:
                if(!p.encounter[0].equals("READY")&&now-started<180000){stage--;break;}
                check(p.encounter[0].equals("READY"),"docks "+p.members[0]+" "+p.message);
                mapClick(159,280);break;
            case 6:
                check(p.encounter[0].equals("OFFERED")&&p.members.length==1,"review");
                photo("draynor-offer");mapClick(159,280);break;
            case 7:
                check(p.members.length==2&&p.encounter[0].equals("RECRUITED"),"invite");
                check(item(InventoryID.INVENTORY,2)==-1,"log consumed");
                photo("recruited");p.send("invite",0,0);press(KeyEvent.VK_M);break;
            case 8:
                check(p.members.length==2,"duplicate invite");
                press(KeyEvent.VK_2);break;
            case 9:
                check(p.selected==1&&item(InventoryID.INVENTORY,0)==303&&c.getRealSkillLevel(Skill.FISHING)==22
                    &&c.getRealSkillLevel(Skill.HITPOINTS)==12&&item(InventoryID.EQUIPMENT,3)==-1,"native fisher panels");
                photo("fisher");p.send("save",0,0);break;
            case 10:
                check(p.message.equals("World saved"),"recruit save "+p.message);
                result("PartyQA PASS founder "+p.members[0]+" "+p.members[1]);stage=-1;break;
        }
    }
    private void buildButton(){
        Rectangle r=p.build.button;
        check(!r.isEmpty() && click((int)r.getCenterX(),(int)r.getCenterY()),"Build tab "+r);
    }
    private void buildClick(int x,int y){
        Rectangle r=p.build.panel;
        check(click(r.x+x,r.y+y),"Build UI "+r);
    }
    private net.runelite.api.Tile sceneTile(int x,int y){
        return c.getScene().getTiles()[0][x-c.getBaseX()][y-c.getBaseY()];
    }
    private boolean hasStandard(){
        var a=p.build.origin;
        if(a==null)return false;
        for(var o:sceneTile(a.x,a.y).getGameObjects())if(o!=null&&o.getId()==7138)return true;
        return false;
    }
    private void building(long now,String mode){
        var b=p.build;
        next=now+1100;
        System.out.println("PartyQA site "+stage+" rev="+b.revision+" "+b.origin+" "+p.message+" "+b.button+" "+p.members[p.selected].task());
        if(mode.equals("build2")){
            check(hasStandard() && b.revision>=2,"missing restored standard");
            check(sceneTile(3225,3219).getWallObject()!=null,"missing restored wall");
            photo("build-reload");result("PartyQA PASS build2");stage=-1;return;
        }
        switch(stage++){
            case 0:
                check(b.origin==null,"not fresh");photo("build-button");buildButton();break;
            case 1:
                check(b.open&&p.free&&p.paused&&b.planning,"planning pause");
                check(c.getVarcIntValue(171)==7 && !c.getWidget(161,83).isHidden() && c.getWidget(149,0).isHidden() &&
                    b.panel.equals(c.getWidget(161,83).getBounds()) && c.getWidget(161,83).getDynamicChildren().length>20,"native build panel "+b.panel);
                savedClockTicks=p.clock.ticks();press(KeyEvent.VK_D);ground(3224,3218);break;
            case 2:
                photo("build-preview");
                check(p.clock.ticks()==savedClockTicks && b.target!=null,"preview / pause");
                buildClick(143,241);next=now+7600;break;
            case 3:
                check(hasStandard()&&!p.paused&&!p.free,"standard not placed: "+p.message);
                photo("build-standard");buildButton();break;
            case 4:
                check(b.tool==2,"wall not selected");ground(3225,3219);break;
            case 5:
                photo("build-wall-plan");buildClick(143,241);next=now+7800;break;
            case 6:
                check(b.revision==2 && sceneTile(3225,3219).getWallObject()!=null,"wall missing "+p.message);
                check(item(InventoryID.INVENTORY,2)!=1511,"material not consumed");
                photo("build-wall");p.send("walk",3222,3218);next=now+3100;break;
            case 7:check(p.members[0].x()==3222,"didn't leave pad");press(KeyEvent.VK_F6);break;
            case 8:interact(c.getWidget(218,7),true);break;
            case 9:interact(c.getWidget(218,7),false);next=now+1700;break;
            case 10:check(p.members[0].task().equals("Returning"),"home not channeling "+p.recentChat);press(KeyEvent.VK_2);next=now+6500;break;
            case 11:
                check(p.selected==1 && p.members[0].x()==b.pad.x && p.members[0].y()==b.pad.y,"wrong return");
                p.send("save",0,0);p.work.tab=GatheringMap.Tab.SETTLEMENT;p.send("map",1,0);next=now+2400;break;
            case 12:
                check(p.work.view!=null,"map");photo("build-map");mapClick(60,45);next=now+1900;break;
            case 13:check(b.open&&b.planning&&p.work.view==null,"map shortcut");press(KeyEvent.VK_ESCAPE);break;
            case 14:check(!b.open&&!p.paused,"exit planning");result("PartyQA PASS build");stage=-1;break;
        }
    }
    void deathTest(long now){
        next=now+1400;
        switch(stage++){
            case 0:
                check(p.members.length==3 && p.members[0].name().equals("Rowan"),"expected initial trio");
                ground(3224,3218);
                next=now+2000;break;
            case 1:
                check(p.members[0].x()==3224&&p.members[0].y()==3218,"rowan pos "+p.members[0]);
                sendChat("/testhit 25 General_Graardor");
                next=now+2200;break;
            case 2:
                check(p.members.length==2 && p.members[0].name().equals("Elin"),"rowan did not die len="+p.members.length+" m0="+p.members[0]+" chat="+p.recentChat);
                check(p.fallen.length==1,"fallen marker missing");
                var fm=p.fallen[0];
                check(fm.name().equals("Rowan") && fm.cause().equals("Slain by General Graardor")
                    && fm.x()==3224 && fm.y()==3218 && !fm.visited() && !fm.bonesRecovered() && fm.memorialXp()>=780,
                    "bad fallen record "+fm);
                check(hasChat("[Fallen]")&&hasChat("Slain by General Graardor")&&hasChat("[Memorial]")&&hasChat("+784 Woodcutting XP"),
                    "missing death/memorial chat: "+p.recentChat);
                var tile=sceneTile(3224,3218);
                var gItems=tile!=null?tile.getGroundItems():null;
                check(gItems!=null && gItems.stream().anyMatch(ti->ti.getId()==526) && gItems.stream().anyMatch(ti->ti.getId()==1351),
                    "expected fallen bones + bronze axe on ground: "+gItems);
                ground(3225,3218);
                next=now+2000;break;
            case 3:
                if(!p.fallen[0].visited() && now-started<14000){stage--;next=now+500;break;}
                if(!p.fallen[0].visited())photo("death-approach");
                check(Math.abs(p.members[0].x()-3224)<=2 && Math.abs(p.members[0].y()-3218)<=2,
                    "survivor did not reach body after switch: "+p.members[0]);
                check(p.fallen.length==1 && p.fallen[0].visited(),"body visit not recorded "+p.fallen[0]);
                check(hasChat("visited Rowan's body at (3224, 3218)"),"visit memorial chat missing: "+p.recentChat);
                c.menuAction(3224-c.getBaseX(),3218-c.getBaseY(),MenuAction.GROUND_ITEM_THIRD_OPTION,526,0,"Take","Bones");
                next=now+2200;break;
            case 4:
                check(p.fallen[0].bonesRecovered(),"bonesRecovered flag false");
                check(findSlot(526)>=0,"Elin did not pick up Rowan's bones");
                check(hasChat("recovered Rowan's bones"),"bone recovery chat missing: "+p.recentChat);
                var remainTile=sceneTile(3224,3218);
                check(remainTile!=null && remainTile.getGroundItems()!=null && remainTile.getGroundItems().stream().anyMatch(ti->ti.getId()==1351),
                    "unclaimed bronze axe should stay on ground");
                press(KeyEvent.VK_M);
                next=now+2600;break;
            case 5:
                if(p.work.view==null&&now-started<20000){stage--;break;}
                check(p.work.view!=null,"map did not open for fallen icon check");
                int hx=p.work.view.x(3224), hy=p.work.view.y(3218);
                var mv=event(MouseEvent.MOUSE_MOVED,hx,hy);
                mouse.processMouseMoved(mv);
                java.awt.EventQueue.invokeLater(()->mv.getComponent().dispatchEvent(mv));
                next=now+500;break;
            case 6:
                photo("death-map");
                p.send("save",0,0);
                next=now+1500;break;
            case 7:
                check("World saved".equals(p.message),"death save "+p.message);
                result("PartyQA PASS death fallen="+p.fallen[0]);
                stage=-1;break;
        }
    }
    void death2Test(long now){
        next=now+1400;
        switch(stage++){
            case 0:
                check(p.members.length==2 && p.fallen.length==1,"death2 reload mismatch members="+p.members.length+" fallen="+p.fallen.length);
                var fm=p.fallen[0];
                check(fm.name().equals("Rowan") && fm.cause().equals("Slain by General Graardor")
                    && fm.visited() && fm.bonesRecovered() && fm.memorialXp()>=780,"death2 fallen state "+fm);
                var tile=sceneTile(3224,3218);
                var gItems=tile!=null?tile.getGroundItems():null;
                check(gItems!=null && gItems.stream().anyMatch(ti->ti.getId()==1351),
                    "persistent ground loot lost across save/reload: "+gItems);
                sendChat("/testpoison 20");
                next=now+2400;break;
            case 1:
                check(p.members.length==1 && p.fallen.length==2,"poison death failed members="+p.members.length+" fallen="+p.fallen.length);
                check(p.fallen[1].name().equals("Elin") && p.fallen[1].cause().equals("Died to poison"),
                    "poison cause mismatch "+p.fallen[1]);
                check(hasChat("Died to poison"),"poison death chat missing: "+p.recentChat);
                result("PartyQA PASS death2 cause="+p.fallen[1].cause());
                stage=-1;break;
        }
    }
    private int pWildX, pWildY, pWildId, pBaseX, pBaseY, pBaseId, pClaimX, pClaimY;
    private boolean hasTileGroundItem(int x, int y, int itemId){
        var t=sceneTile(x,y);
        var items=t!=null?t.getGroundItems():null;
        return items!=null && items.stream().anyMatch(gi->gi.getId()==itemId);
    }
    private boolean hasTileObject(int x, int y, int objId){
        var t=sceneTile(x,y);
        if(t==null)return false;
        for(var o:t.getGameObjects())if(o!=null&&o.getId()==objId)return true;
        return false;
    }
    private boolean tileEmpty(int x, int y){
        var t=sceneTile(x,y);
        if(t==null||t.getWallObject()!=null)return false;
        for(var o:t.getGameObjects())if(o!=null)return false;
        return true;
    }
    private void findPersistenceTrees(){
        var tiles=c.getScene().getTiles()[0];
        int bestWildDist=Integer.MAX_VALUE, bestBaseDist=Integer.MAX_VALUE;
        for(int lx=4;lx<tiles.length-4;lx++){
            for(int lz=4;lz<tiles[lx].length-4;lz++){
                var tile=tiles[lx][lz];
                if(tile==null)continue;
                int wx=c.getBaseX()+lx, wy=c.getBaseY()+lz;
                for(var o:tile.getGameObjects()){
                    if(o==null)continue;
                    int id=o.getId();
                    if(id!=1276 && id!=1278)continue;
                    int dist=Math.abs(wx-3224)+Math.abs(wy-3218);
                    if((Math.abs(wx-3224)>18 || Math.abs(wy-3218)>18) && dist<bestWildDist && dist<35){
                        bestWildDist=dist; pWildX=wx; pWildY=wy; pWildId=id;
                    }
                    int cx=0, cy=0;
                    int[][] offs={{-2,0},{2,0},{0,-2},{0,2},{-2,-2},{2,-2}};
                    for(int[] off:offs){
                        if(tileEmpty(wx+off[0],wy+off[1])){cx=wx+off[0];cy=wy+off[1];break;}
                    }
                    if(cx>0 && dist<bestBaseDist && dist<28){
                        bestBaseDist=dist; pBaseX=wx; pBaseY=wy; pBaseId=id; pClaimX=cx; pClaimY=cy;
                    }
                }
            }
        }
        check(pWildX>0 && pBaseX>0 && (pWildX!=pBaseX || pWildY!=pBaseY),
            "could not find wild+base trees wild="+pWildX+","+pWildY+" base="+pBaseX+","+pBaseY);
    }
    void persistenceTest(long now){
        check(now-started<210000,"persistence timeout at stage="+stage);
        next=now+1200;
        switch(stage++){
            case 0:
                check(hasTileGroundItem(3224,3202,946),"expected Lumbridge static knife at 3224,3202");
                findPersistenceTrees();
                sendChat("/give 1931 1"); // Pot for player drop persistence check
                p.send("walk",3233,3218); // Exit Castle east gate cleanly toward 3224,3202
                next=now+2500;break;
            case 1:
                if((p.members[0].x()<3230) && now-started<20000){stage--;next=now+400;break;}
                c.menuAction(3224-c.getBaseX(),3202-c.getBaseY(),MenuAction.GROUND_ITEM_THIRD_OPTION,946,0,"Take","Knife");
                next=now+4500;break;
            case 2:
                if((findSlot(946)<0 || hasTileGroundItem(3224,3202,946)) && now-started<55000){stage--;next=now+500;break;}
                check(findSlot(946)>=0 && !hasTileGroundItem(3224,3202,946),
                    "knife pickup failed slot="+findSlot(946)+" onTile="+hasTileGroundItem(3224,3202,946)+" pos="+p.members[0]);
                check(findSlot(1931)>=0,"pot missing in pack");
                p.send("walk",3233,3218);
                next=now+3500;break;
            case 3:
                if((p.members[0].x()<3230 && p.members[0].y()<3214) && now-started<70000){stage--;next=now+400;break;}
                p.send("walk",3224,3218);
                next=now+2500;break;
            case 4:
                if((p.members[0].x()!=3224 || p.members[0].y()!=3218) && now-started<85000){stage--;next=now+500;break;}
                check(p.members[0].x()==3224 && p.members[0].y()==3218,"did not reach courtyard tile "+p.members[0]);
                c.menuAction(3222-c.getBaseX(),3215-c.getBaseY(),MenuAction.GAME_OBJECT_FIRST_OPTION,409,0,"Pray-at","Altar");
                next=now+2200;break;
            case 5:
                check(hasChat("Prayer points"),"altar pray-at failed: "+p.recentChat);
                p.send("walk",3224,3218);
                next=now+1400;break;
            case 6:
                if((p.members[0].x()!=3224 || p.members[0].y()!=3218) && now-started<95000){stage--;next=now+400;break;}
                sendChat("/testdrop 2098"); // Season-tier drop (Big bones 532)
                int potSlot=findSlot(1931);
                check(potSlot>=0,"pot missing before drop");
                c.menuAction(potSlot,WidgetInfo.INVENTORY.getId(),MenuAction.CC_OP_LOW_PRIORITY,7,1931,"Drop","Pot");
                next=now+1500;break;
            case 7:
                check(hasTileGroundItem(3224,3218,532) && hasTileGroundItem(3224,3218,1931),
                    "expected season bones 532 + player pot 1931 at 3224,3218");
                c.menuAction(pWildX-c.getBaseX(),pWildY-c.getBaseY(),MenuAction.GAME_OBJECT_FIRST_OPTION,pWildId,0,"Chop down","Tree");
                next=now+2500;break;
            case 8:
                if(!hasTileObject(pWildX,pWildY,1342) && now-started<140000){stage--;next=now+600;break;}
                check(hasTileObject(pWildX,pWildY,1342),"wild tree did not turn into stump at "+pWildX+","+pWildY);
                p.send("walk",pClaimX,pClaimY);
                next=now+3500;break;
            case 9:
                if((p.members[0].x()!=pClaimX || p.members[0].y()!=pClaimY) && now-started<160000){stage--;next=now+500;break;}
                buildButton();
                next=now+1100;break;
            case 10:
                check(p.build.open && p.build.planning,"build planning failed to open");
                ground(pClaimX,pClaimY);
                next=now+1100;break;
            case 11:
                check(p.build.target!=null,"claim target not set at "+pClaimX+","+pClaimY);
                buildClick(143,241);
                next=now+7600;break;
            case 12:
                if(p.build.origin==null && now-started<195000){stage--;next=now+700;break;}
                check(p.build.origin!=null,"standard not placed "+p.message);
                c.menuAction(pBaseX-c.getBaseX(),pBaseY-c.getBaseY(),MenuAction.GAME_OBJECT_FIRST_OPTION,pBaseId,0,"Chop down","Tree");
                next=now+2500;break;
            case 13:
                if(hasTileObject(pBaseX,pBaseY,pBaseId) && now-started<225000){stage--;next=now+600;break;}
                check(!hasTileObject(pBaseX,pBaseY,pBaseId) && !hasTileObject(pBaseX,pBaseY,1342),
                    "base tree should clear without stump at "+pBaseX+","+pBaseY);
                try{
                    Files.writeString(p.folder.resolve("qa-persistence.txt"),
                        pWildX+","+pWildY+","+pWildId+","+pBaseX+","+pBaseY+","+pBaseId);
                }catch(Exception ex){throw new IllegalStateException(ex);}
                p.send("save",0,0);
                next=now+1600;break;
            case 14:
                check("World saved".equals(p.message),"persistence save "+p.message);
                result("PartyQA PASS persistence wild="+pWildX+","+pWildY+" base="+pBaseX+","+pBaseY);
                stage=-1;break;
        }
    }
    void persistence2Test(long now){
        check(now-started<90000,"persistence2 timeout at stage="+stage);
        next=now+1500;
        switch(stage++){
            case 0:
                try{
                    String[] parts=Files.readString(p.folder.resolve("qa-persistence.txt")).trim().split(",");
                    pWildX=Integer.parseInt(parts[0]); pWildY=Integer.parseInt(parts[1]); pWildId=Integer.parseInt(parts[2]);
                    pBaseX=Integer.parseInt(parts[3]); pBaseY=Integer.parseInt(parts[4]); pBaseId=Integer.parseInt(parts[5]);
                }catch(Exception ex){throw new IllegalStateException("missing qa-persistence.txt",ex);}
                check(!hasTileGroundItem(3224,3202,946),"picked static knife respawned early across reload");
                check(hasTileGroundItem(3224,3218,532) && hasTileGroundItem(3224,3218,1931),
                    "saved ground items lost on reload");
                check(hasTileObject(pWildX,pWildY,1342),"wild stump lost across reload");
                check(!hasTileObject(pBaseX,pBaseY,pBaseId) && !hasTileObject(pBaseX,pBaseY,1342),
                    "cleared base tree regrew or spawned stump across reload");
                sendChat("/addday 16");
                next=now+1800;break;
            case 1:
                check(!hasTileGroundItem(3224,3218,532),"season monster drop 532 did not expire after 16 days");
                check(hasTileGroundItem(3224,3218,1931),"year player drop 1931 expired too early at 16 days");
                check(!hasTileGroundItem(3224,3202,946),"static knife respawned too early at 16 days");
                check(hasTileObject(pWildX,pWildY,1342),"wild tree regrew too early at 16 days");
                sendChat("/addday 46");
                next=now+1800;break;
            case 2:
                check(!hasTileGroundItem(3224,3218,1931),"year player drop 1931 did not expire after 62 days");
                check(hasTileGroundItem(3224,3202,946),"static knife at 3224,3202 did not respawn after 1 year");
                check(hasTileObject(pWildX,pWildY,pWildId) && !hasTileObject(pWildX,pWildY,1342),
                    "wild tree did not regrow after 1 year");
                check(!hasTileObject(pBaseX,pBaseY,pBaseId) && !hasTileObject(pBaseX,pBaseY,1342),
                    "claimed-base tree must NEVER regrow after 1 year");
                try{Files.deleteIfExists(p.folder.resolve("qa-persistence.txt"));}catch(Exception ignored){}
                result("PartyQA PASS persistence2");
                stage=-1;break;
        }
    }
    private void tablet(long now){
        next=now+1200;
        switch(stage++){
            case 0: check(hasStandard(),"standard");press(KeyEvent.VK_1);next=now+2100;break;
            case 1: press(KeyEvent.VK_F6);break;
            case 2: interact(c.getWidget(218,7),true);break;
            case 3:
                photo("return-tooltip");
                interact(c.getWidget(218,7),false);break;
            case 4:
                check(hasChat("Home is recharging"),"cooldown lost "+p.recentChat);
                press(KeyEvent.VK_F3);p.send("walk",3222,3218);next=now+3000;break;
            case 5:
                check(p.members[0].x()==3222 && p.members[0].y()==3218,"walk from standard");
                sendChat("/give 8013 1");next=now+2000;break;
            case 6:
                check(findSlot(8013)>=0,"tablet not granted");
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(findSlot(8013)),true);break;
            case 7:
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(findSlot(8013)),false);next=now+3400;break;
            case 8:
                check(findSlot(8013)<0 && p.members[0].x()==p.build.pad.x && p.members[0].y()==p.build.pad.y,"tablet failed "+p.recentChat);
                result("PartyQA PASS tablet");stage=-1;break;
        }
    }
    private void wallOrder(String op){
        p.send("build",1,0);
        p.send("site:"+op+":0:"+p.build.revision+":Haven",3225,3219);
        p.send("build",0,0);
    }
    private boolean liveWall(){
        var obj=sceneTile(3225,3219).getWallObject();
        return obj!=null && obj.getId()==5053;
    }
    private void breach(long now,boolean reload){
        next=now+4600;
        if(reload){
            switch(stage++){
                case 0:
                    check(hasStandard() && !liveWall() && p.build.revision==4,"breach reload");
                    sendChat("/give 1511 1");next=now+1600;break;
                case 1:wallOrder("repair");break;
                case 2:check(liveWall() && p.build.revision==5,"repair "+p.message);wallOrder("remove");break;
                case 3:
                    check(!liveWall() && p.build.revision==6 && findSlot(52)>=0,"salvage "+p.message);
                    wallOrder("remove");next=now+1700;break;
                case 4:
                    check(p.build.revision==6 && c.getItemContainer(InventoryID.INVENTORY).count(52)==15,"duplicate salvage");
                    result("PartyQA PASS repair");stage=-1;break;
            }
            return;
        }
        switch(stage++){
            case 0:check(liveWall(),"wall reload");press(KeyEvent.VK_3);break;
            case 1:check(p.selected==2 && c.getBaseY()>3300,"distant focus");press(KeyEvent.VK_1);break;
            case 2:
                check(p.selected==0 && hasStandard() && liveWall(),"missing on return");
                p.send("pause",0,0);next=now+1200;break;
            case 3:check(p.paused,"pre-pause");buildButton();next=now+1200;break;
            case 4:press(KeyEvent.VK_ESCAPE);next=now+1200;break;
            case 5:check(p.paused&&!p.build.open,"prior pause lost");p.send("pause",0,0);wallOrder("strike");break;
            case 6:check(p.build.revision==3 && liveWall(),"partial damage "+p.message);wallOrder("strike");break;
            case 7:check(p.build.revision==4 && !liveWall(),"breach "+p.message);photo("breach");
                result("PartyQA PASS breach");stage=-1;break;
        }
    }
    // Only the isolated runner requests a result file and automatic client exit.
    private final boolean isolated="1".equals(System.getenv("RC_PHASE0"));
    private boolean recorded;
    private void result(String message){
        System.out.println(message);
        if(!isolated || recorded)return;
        recorded=true;
        try{
            var location=PartyCheck.class.getProtectionDomain().getCodeSource().getLocation();
            var runtime=ProcessHandle.current();
            var data=java.util.List.of(message,
                Path.of(location.toURI()).toAbsolutePath().toString(),
                System.getProperty("user.home"),Long.toString(runtime.pid()),
                runtime.info().startInstant().orElseThrow().toString());
            Files.write(p.folder.resolve("result.tmp"),data);
            Files.move(p.folder.resolve("result.tmp"),p.folder.resolve("result.txt"),StandardCopyOption.ATOMIC_MOVE);
        }catch(Exception e){e.printStackTrace();}
        javax.swing.Timer done=new javax.swing.Timer(2000,e->System.exit(0));
        done.setRepeats(false);
        done.start();
    }
    private long controlOrder;
    private Path replay;
    private boolean observedWorker;
    private void controlTest(long now) throws java.io.IOException {
        var plan=p.work.plans[0];
        next=now+250;
        switch(stage++){
            case 0:
                check(p.members.length==3 && p.selected==0 && plan.target()==0 && plan.stock()==0,"control fixture");
                controlOrder=p.send("target",0,1);
                check(controlOrder>0,"order submission");
                break;
            case 1:
                if(p.ack<controlOrder && now-started<10000){stage--;break;}
                check(p.ack>=controlOrder && plan.target()==1,"target not accepted");
                System.out.println("ControlTrace accepted target=1 issuer="+p.members[0].id()+" sequence="+controlOrder);
                press(KeyEvent.VK_3);next=now+1500;break;
            case 2:
                check(p.selected==2 && p.ack>controlOrder,"switch to third survivor");
                String base=p.session+"-"+String.format(java.util.Locale.ROOT,"%012d",controlOrder);
                replay=p.folder.resolve(base+".order");
                var tmp=p.folder.resolve(base+".tmp");
                Files.writeString(tmp,controlOrder+" target "+p.members[0].id()+" 0 1",StandardOpenOption.CREATE_NEW);
                Files.move(tmp,replay,StandardCopyOption.ATOMIC_MOVE);
                next=now+1300;break;
            case 3:
                check(!Files.exists(replay) && plan.target()==1,"duplicate order missing or executed");
                System.out.println("ControlTrace stale sequence="+controlOrder+" consumed, ack="+p.ack+" target="+plan.target());
                break;
            case 4:
                check(p.selected==2 && plan.target()==1,"focus or target changed");
                if(!observedWorker && p.members[1].task().equals("Chopping")){
                    observedWorker=true;
                    System.out.println("ControlTrace chopping worker="+p.members[1].id()+" focus="+p.members[2].id());
                }
                if(plan.stock()==0 && now-started<90000){stage--;break;}
                check(observedWorker && plan.stock()==1 && plan.carried()==0,"unselected worker delivery "+plan);
                photo("control-delivery");
                press(KeyEvent.VK_2);next=now+1700;break;
            case 5:
                check(p.selected==1 && c.getSkillExperience(Skill.WOODCUTTING)==100,"worker XP ownership");
                check(plan.stock()==1 && plan.target()==1,"duplicate delivery");
                result("PartyQA PASS control worker="+p.members[1].id()+" xp=100 stock=1");stage=-1;break;
        }
    }
    private void fixture(String mode,long now){
        if("solo".equals(mode)){
            check(p.members.length==1&&p.selected==0&&p.members[0].id()==1,"solo roster");
            check(p.members[0].x()==3222&&p.members[0].y()==3218,"solo location");
            check(c.getRealSkillLevel(Skill.HITPOINTS)==10&&c.getBoostedSkillLevel(Skill.HITPOINTS)==10,"solo HP");
            check(item(InventoryID.INVENTORY,0)==333&&item(InventoryID.EQUIPMENT,3)==1351,"solo kit");
            photo("solo");stage=-1;result("PartyQA PASS solo");return;
        }
        int i=(stage==1 || stage==4)?1:0;
        check(p.members.length==2 && p.selected==i && p.members[i].id()==i+1,"equal roster");
        check(p.members[i].x()==3222&&p.members[i].y()==(i==0?3218:3221),"equal location");
        check(c.getRealSkillLevel(Skill.HITPOINTS)==20&&c.getBoostedSkillLevel(Skill.HITPOINTS)==20,"equal HP");
        check(item(InventoryID.INVENTORY,0)==(i==0?333:329)&&item(InventoryID.EQUIPMENT,3)==(i==0?1351:841),"equal kit "+stage);
        check(c.getVarpValue(3999)==i+1,"wrong survivor sync token");
        if(stage==2){press(KeyEvent.VK_D);stage++;next=now+1300;return;}
        if(stage==3){
            check(p.free,"camera did not detach");
            var slot=c.getWidget(WidgetInfo.INVENTORY).getChild(0);
            check(!slot.isHidden() && !slot.getBounds().isEmpty(),"backpack not visible");
            var rect=slot.getBounds();
            p.focus(1);
            check(!p.free && !p.ready && p.waitFor>p.ack,"switch must wait for acknowledgement");
            check(click((int)rect.getCenterX(),(int)rect.getCenterY()),"slot click escaped during switch");
            check(click(c.getCanvasWidth()/2,c.getCanvasHeight()/2),"world click escaped during switch");
            System.out.println("ControlTrace blocked slot and scene presses before ack="+p.ack+" requested="+p.waitFor);
            stage++;next=now+1700;return;
        }
        if(stage==4){
            check(p.selected==1 && !p.free,"camera failed to reattach");
            press(KeyEvent.VK_1);stage++;next=now+1700;return;
        }
        if(stage==5){stage=-1;result("PartyQA PASS equal");return;}
        if(stage==1)photo("equal");
        press(stage==0?KeyEvent.VK_2:KeyEvent.VK_1);
        stage++;next=now+1800;
    }
    private void tabTest(long now){
        next=now+1500;
        var b=p.build;
        var chat=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_FRIENDS_CHAT_TAB);
        var friends=c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_FRIENDS_TAB);
        switch(stage++){
            case 0:interact(chat,true);break;
            case 1:interact(chat,false);break;
            case 2:
                check(b.open && b.planning && !c.getWidget(161,83).isHidden(),"native tab not active");
                photo("build-tab");interact(friends,true);break;
            case 3:interact(friends,false);break;
            case 4:
                check(!b.open && !p.paused && !p.free && p.survivorsTabRect!=null,"did not switch to Survivors");
                photo("build-switched");buildButton();break;
            case 5:check(b.open && p.paused,"reopen");press(KeyEvent.VK_F3);break;
            case 6:
                check(!b.open && !p.paused && !p.free && !c.getWidget(149,0).isHidden(),"inventory hotkey");
                System.out.println("PartyQA PASS buildtabs");stage=-1;break;
        }
    }
    void tick(){
        if(stage>=0&&"invalid".equals(System.getenv("COLONY_CHECK"))&&p.members.length==0&&p.message.startsWith("Load failed")){
            result("PartyQA PASS invalid "+p.message);stage=-1;return;
        }
        if(stage<0||!p.active)return;
        long now=System.currentTimeMillis();
        if(started==0){started=now;next=now+2600;}
        if(now<next)return;
        if(!p.ready&&now-next<10000)return;
        try{
            check(p.ready,"not ready, slot="+p.selected+" ack="+p.ack+"/"+p.waitFor+" HP="+c.getBoostedSkillLevel(Skill.HITPOINTS)+"/"+c.getRealSkillLevel(Skill.HITPOINTS));
            String mode=System.getenv("COLONY_CHECK");
            if(isolated && "control".equals(mode)){controlTest(now);return;}
            if("buildtabs".equals(mode)){tabTest(now);return;}
            if("solo".equals(mode)||"equal".equals(mode)){fixture(mode,now);return;}
            if("breach".equals(mode)||"repair".equals(mode)){breach(now,"repair".equals(mode));return;}
            if("tablet".equals(mode)){tablet(now);return;}
            if("migration".equals(mode)){
                check(p.members.length==3 && p.members[0].id()==1 && p.members[0].x()==3225 && p.members[0].y()==3218,"roster migration");
                check(p.work.plans[0].stock()==1 && p.build.origin==null && p.build.revision==0,"migration home or stock");
                check(item(InventoryID.INVENTORY,2)==1511 && c.getRealSkillLevel(Skill.WOODCUTTING)==25,"migration backpack or XP");
                result("PartyQA PASS migration");stage=-1;return;
            }
            if("masonry".equals(mode)){
                if(stage++==0){p.send("masonry",0,0);next=now+2600;return;}
                check("Masonry passed".equals(p.message),p.message);
                result("PartyQA PASS masonry");stage=-1;return;
            }
            if("build".equals(mode)||"build2".equals(mode)){building(now,mode);return;}
            if("four".equals(mode)||"ten".equals(mode)||"founder".equals(mode)||"founder2".equals(mode)){
                milestone(mode,now);return;
            }
            if("wood".equals(System.getenv("COLONY_CHECK"))){
                if(stage!=7&&stage!=20)System.out.println("PartyQA wood "+stage+" "+p.members[p.selected]);
                woodTest(now);return;
            }
            if("ui".equals(System.getenv("COLONY_CHECK"))){
                uiTest(now);return;
            }
            if("save1".equals(System.getenv("COLONY_CHECK"))){
                save1Test(now);return;
            }
            if("save2".equals(System.getenv("COLONY_CHECK"))){
                save2Test(now);return;
            }
            if("time".equals(System.getenv("COLONY_CHECK"))){
                timeTest(now);return;
            }
            if("chat".equals(System.getenv("COLONY_CHECK"))){
                chatTest(now);return;
            }
            if("weather".equals(System.getenv("COLONY_CHECK"))){
                weatherTest(now);return;
            }
            if("loot".equals(System.getenv("COLONY_CHECK"))){
                lootTest(now);return;
            }
            if("engine".equals(System.getenv("COLONY_CHECK"))){
                engineTest(now);return;
            }
            if("death".equals(mode)){
                deathTest(now);return;
            }
            if("death2".equals(mode)){
                death2Test(now);return;
            }
            if("persistence".equals(mode)){
                persistenceTest(now);return;
            }
            if("persistence2".equals(mode)){
                persistence2Test(now);return;
            }
            if(!"panels".equals(System.getenv("COLONY_CHECK"))){journey(now);return;}
            System.out.println("PartyQA stage "+stage+" base="+c.getBaseX()+","+c.getBaseY()+" lens="+c.getCameraFocalPointX()+","+c.getCameraFocalPointY()+","+c.getCameraFocalPointZ()+" "+p.lastData);
            next=now+1550;
            switch(stage++){
            case 0:
                panels(0,333,1351,20);
                photo("start");
                check(has("Rowan")&&has("Elin"),"Lumbridge actors");
                check(!click(p.right-95,p.bottom-60),"native HUD blocked");
                initialX=c.getCameraFocalPointX();
                for(int j=0;j<5;j++)press(68);
                break;
            case 1:
                photo("pan");
                check(p.free&&Math.abs(c.getCameraFocalPointX()-initialX)>120&&p.members[0].x()==3222,"free camera");
                press(KeyEvent.VK_F);break;
            case 2:check(!p.free&&p.selected==0,"follow");press(80);break;
            case 3:ground(3222,3214);break;
            case 4:
                check(p.members[0].task().equals("Patrol"),"patrol");
                press(50);break;
            case 5:panels(1,329,841,16);ground(3225,3221);next=now+3900;break;
            case 6:
                photo("orders");
                check(p.members[1].x()==3225&&p.members[1].y()==3221,"Elin destination");
                firstLegs=p.members[0].legs();
                press(51);next=now+4300;break;
            case 7:
                if((!p.ready||p.selected!=2)&&now-started<25000){stage--;next=now+400;break;}
                panels(2,379,1381,14);
                photo("distant");
                check(has("Briar")&&c.getBaseY()>3300,"Varrock actor");
                check(p.members[0].legs()>firstLegs,"offscreen patrol");
                ground(3211,3422);next=now+4000;break;
            case 8:
                check(p.members[2].y()==3422,"Briar destination");
                press(49);next=now+4000;break;
            case 9:
                check(has("Rowan")&&c.getBaseY()<3300,"return");
                press(88);next=now+1600;break;
            case 10:
                photo("return");
                check(p.members[0].task().equals("Idle"),"stop");
                tab(true,true);break;
            case 11:tab(true,false);break;
            case 12:
                photo("skills");
                check(c.getWidget(WidgetInfo.SKILLS_CONTAINER)!=null&&!c.getWidget(WidgetInfo.SKILLS_CONTAINER).isHidden(),"skills not open");
                tab(false,true);break;
            case 13:tab(false,false);break;
            case 14:
                check(c.getWidget(WidgetInfo.INVENTORY)!=null&&!c.getWidget(WidgetInfo.INVENTORY).isHidden(),"inventory not open");
                panels(0,333,1351,20);
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(0),true);break;
            case 15:interact(c.getWidget(WidgetInfo.INVENTORY).getChild(0),false);break;
            case 16:
                panels(0,-1,1351,20);
                interact(c.getWidget(WidgetInfo.INVENTORY).getChild(1),true);break;
            case 17:interact(c.getWidget(WidgetInfo.INVENTORY).getChild(1),false);break;
            case 18:
                panels(0,-1,1277,20);
                equipment(true);break;
            case 19:equipment(false);break;
            case 20:
                photo("rowan-equipped");
                interact(c.getWidget(387,18),true);break;
            case 21:interact(c.getWidget(387,18),false);break;
            case 22:
                panels(0,1277,-1,20);
                press(50);break;
            case 23:
                panels(1,329,841,16);
                photo("elin-equipped");press(51);next=now+3600;break;
            case 24:
                panels(2,379,1381,14);
                tab(false,true);break;
            case 25:tab(false,false);break;
            case 26:
                photo("briar-inventory");
                press(49);next=now+3600;break;
            case 27:
                panels(0,1277,-1,20);
                check(item(InventoryID.INVENTORY,1)==1351,"returned axe");
                photo("rowan-inventory");
                equipment(true);break;
            case 28:equipment(false);break;
            case 29:interact(c.getWidget(387,1),true);break;
            case 30:interact(c.getWidget(387,1),false);break;
            case 31:
                photo("rowan-details");
                check(p.equipmentDetails,"equipment stats closed");
                rowanRanged=c.getWidget(84,28).getText();
                press(50);next=now+1600;break;
            case 32:
                panels(1,329,841,16);
                photo("elin-details");
                check(p.equipmentDetails,"equipment stats lost");
                String elinRanged=c.getWidget(84,28).getText();
                System.out.println("PartyQA gear stats Rowan "+rowanRanged+" Elin "+elinRanged);
                check(!rowanRanged.equals(elinRanged),"stale bonus text");
                interact(c.getWidget(84,13),true);break;
            case 33:interact(c.getWidget(84,13),false);break;
            case 34:
                panels(1,329,-1,16);
                check(item(InventoryID.INVENTORY,3)==841,"Elin's bow");
                press(49);break;
            case 35:
                panels(0,1277,-1,20);
                check(item(InventoryID.INVENTORY,1)==1351,"Rowan's axe");
                result("PartyQA PASS");stage=-1;break;
            }
        }catch(Throwable ex){result("PartyQA FAIL stage="+stage+" "+ex);stage=-1;}
    }
}

