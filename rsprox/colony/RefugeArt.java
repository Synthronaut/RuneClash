import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Original pixel landscape painted once at half resolution. */
final class RefugeArt {
    private static Color c(int rgb){return new Color(rgb);}
    static BufferedImage skyline(){
        var sky=new BufferedImage(580,72,BufferedImage.TYPE_INT_RGB);
        var g=sky.createGraphics();
        Random r=new Random(228);
        g.setPaint(new GradientPaint(0,0,c(0x281c27),0,69,c(0xff8540)));
        g.fillRect(0,0,580,72);
        g.setPaint(new RadialGradientPaint(424,48,120,new float[]{0,.4f,1},
            new Color[]{c(0xffdc78),c(0xf06022),new Color(0x00c44313,true)}));
        g.fillRect(0,0,580,72);
        g.setColor(c(0xffde87));g.fillOval(405,14,33,33);
        g.setColor(c(0xfff4b0));g.fillOval(408,17,27,27);
        for(int i=0;i<90;i++){
            int x=260+r.nextInt(320),y=r.nextInt(42),w=r.nextInt(55)+10;
            g.setColor(new Color(45,23,30,Math.max(8,130-3*y)));
            g.fillRect(x,y,w,1+r.nextInt(3));
            g.fillRect(x+9,y-1,w/2,1);
        }
        for(int n=0;n<3;n++){
            g.setColor(c(new int[]{0x974239,0x622c2a,0x381f23}[n]));
            int h=40+n*9;
            for(int x=220;x<580;x++){
                int target=(int)(36+n*10+7*Math.sin(x*.068+n)+6*Math.sin(x*.149+n));
                h+=Integer.signum(target-h)*r.nextInt(3);
                g.fillRect(x,h,1,72);
            }
        }
        for(int x=234;x<580;x+=3+r.nextInt(6)){
            int h=45+r.nextInt(13),w=4+r.nextInt(6);
            g.setColor(c(0x402123));g.fillRect(x,h,w,40);
            g.fillPolygon(new int[]{x-1,x+w/2,x+w+1},new int[]{h,h-r.nextInt(10),h},3);
            g.setColor(c(0xef6e2c));g.fillRect(x+2,h+2,1,2);
        }
        // A split keep, a bridge over the river and the remaining watchfires.
        g.setColor(c(0x1c151a));
        for(int x=443;x<548;x++){
            int h=40+(int)(6*Math.sin((x-443)*.06));
            g.fillRect(x,h,1,32);
            if(x%5<3)g.fillRect(x,h-2,1,3);
        }
        for(int[] t:new int[][]{{446,28,10},{461,15,13},{475,23,8},{487,7,12},{503,30,11},{531,20,12},{372,31,10},{357,41,9}}){
            int x=t[0],h=t[1],w=t[2];
            g.setColor(c(0x1b1519));g.fillRect(x,h+2,w,70);
            for(int k=0;k<w+2;k+=4)g.fillRect(x+k-1,h+r.nextInt(3),2,4);
            if(x==487||x==461||x==372){
                g.fillRect(x+4,h-11,1,15);
                g.setColor(c(0x761c14));g.fillPolygon(new int[]{x+5,x+19,x+11,x+17,x+5},new int[]{h-11,h-9,h-8,h-5,h-6},5);
            }
            g.setColor(c(0x783023));g.fillRect(x,h+4,1,19);
            for(int k=h+6;k<49;k+=8){
                g.setColor(c(r.nextBoolean()?0xcd5121:0x412127));g.fillRect(x+3,k,1,3);g.fillRect(x+w-3,k,1,3);
            }
        }
        for(int x:new int[]{398,388,437,454,482,514,529,550,359,341}){
            int y=48+r.nextInt(13);
            for(int i=0;i<16;i++){
                g.setColor(new Color(24,16,23,65));
                g.fillOval(x+i+r.nextInt(7),y-10-2*i,4+i/2,6);
            }
            for(int i=0;i<14;i++){
                g.setColor(c(i<7?0xb43113:0xff962c));
                g.fillRect(x+r.nextInt(10),y-r.nextInt(i<7?13:7),2,13);
            }
        }
        g.setColor(c(0x100e10));
        for(int x=240;x<580;x++){
            int y=(int)(62+4*Math.sin(x*.04)+2*Math.sin(x*.14))+r.nextInt(3);
            g.fillRect(x,y,1,20);
            if(x>537||x<339){
                int h=r.nextInt(26)+8;
                if(x%5==0)g.fillPolygon(new int[]{x-6,x,x+5},new int[]{y,y-h,y},3);
            }
        }
        for(int x:new int[]{397,388,409,359,431,380}){
            int y=9+r.nextInt(17);
            g.drawLine(x-2,y-1,x,y);g.drawLine(x,y,x+2,y-2);
        }
        for(int i=0;i<95;i++){
            int x=285+r.nextInt(295),y=34+r.nextInt(38);
            g.setColor(c(r.nextBoolean()?0xf7983b:0x9c3a18));g.fillRect(x,y,1,1);
        }
        g.setPaint(new GradientPaint(236,0,c(0x16100e),395,0,new Color(0x0016100e,true)));g.fillRect(0,0,580,72);
        g.setPaint(new GradientPaint(0,54,new Color(0x0016100e,true),0,72,c(0x16100e)));g.fillRect(0,54,580,18);
        g.dispose();return sky;
    }

    static BufferedImage grain(){
        var image=new BufferedImage(192,192,BufferedImage.TYPE_INT_ARGB);
        Random random=new Random(42);
        for(int y=0;y<192;y++)for(int x=0;x<192;x++){
            int alpha=random.nextInt(24);
            image.setRGB(x,y,alpha<<24 | (random.nextInt(3)==0?0xffcd91:0));
        }
        return image;
    }
}
