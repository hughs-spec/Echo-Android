/* Original Echo mascot. Rebuild with JDK 17+ from the repository root:
 * java -Djava.awt.headless=true art/Ripple.java
 * No image inputs, native libraries, or external fonts are used.
 */
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

public class Ripple {
    // Shapes are drawn in Echo's 156-unit stage coordinates. The atlas and
    // the binding share this table, including the wrist and ankle subparts.
    static final int S = 6;
    static final BufferedImage atlas = new BufferedImage(288*S, 148*S, BufferedImage.TYPE_INT_ARGB);
    record Cell(int x,int y,int w,int h,int ax,int ay) {
        void place(BufferedImage target, double x, double y, double angle, int side) {
            Graphics2D g = brush(target);
            g.translate(x,y);
            g.rotate(Math.toRadians(angle));
            g.scale(side,1);
            g.drawImage(atlas,-ax,-ay,w-ax,h-ay,this.x*S,this.y*S,(this.x+w)*S,(this.y+h)*S,null);
            g.dispose();
        }
        String spec(){
            return "["+(x*S)+","+(y*S)+","+((x+w)*S)+","+((y+h)*S)+","+((x+ax)*S)+","+((y+ay)*S)+",0.166666667]";
        }
    }
    static final Map<String,Cell> cells = new LinkedHashMap<>();
    static Graphics2D brush(BufferedImage image) {
        Graphics2D b=image.createGraphics();
        b.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        b.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
        b.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        b.scale(S,S);
        return b;
    }
    static Graphics2D g;
    static void cell(String name,int x,int y,int w,int h,int ax,int ay,Runnable draw) {
        cells.put(name,new Cell(x,y,w,h,ax,ay));
        if(draw==null)return;
        g=brush(atlas);
        g.translate(x,y);g.clipRect(0,0,w,h);g.translate(ax,ay);
        draw.run();g.dispose();
    }
    static final Color ink=c("292558"),violet=c("504599"),blue=c("6879e5"),
        cream=c("fff9ec"),aqua=c("89def0"),ice=c("ddfaff"),gold=c("ffcd62");
    static Color c(String hex){return new Color(Integer.parseInt(hex,16));}
    static Paint grad(double top,double base,Color a,Color b){
        return new GradientPaint(0,(float)top,a,0,(float)base,b);
    }
    static void draw(Shape s,Paint fill,Color line,double width){
        if(fill!=null){g.setPaint(fill);g.fill(s);}
        if(line!=null){
            g.setStroke(new BasicStroke((float)width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.setColor(line);g.draw(s);
        }
    }
    static void oval(double x,double y,double rx,double ry,Paint p,Color line,double width){
        draw(new Ellipse2D.Double(x-rx,y-ry,2*rx,2*ry),p,line,width);
    }
    static void dot(double x,double y,double rx,double ry,Paint p){oval(x,y,rx,ry,p,null,0);}
    static void dot(double x,double y,double r,Paint p){dot(x,y,r,r,p);}
    static void shape(Paint p,Color line,double w,double x,double y,double... v){
        Path2D q=new Path2D.Double();q.moveTo(x,y);
        for(int i=0;i<v.length;i+=6)q.curveTo(v[i],v[i+1],v[i+2],v[i+3],v[i+4],v[i+5]);
        if(p!=null)q.closePath();
        draw(q,p,line,w);
    }
    static void arc(Color line,double w,double x,double y,double... v){shape(null,line,w,x,y,v);}
    static void sparkle(double x,double y,double r,Color color){
        shape(color,null,0,x,y-r,x+.1*r,y-.3*r,x+.25*r,y-.1*r,x+.8*r,y,
            x+.25*r,y+.1*r,x+.1*r,y+.3*r,x,y+r,x-.1*r,y+.3*r,x-.25*r,y+.1*r,x-.8*r,y,
            x-.25*r,y-.1*r,x-.1*r,y-.3*r,x,y-r);
    }
    static void star(double x,double y,double outer,double inner,double angle,Color stroke,double width) {
        Path2D path=new Path2D.Double();
        for(int j=0;j<10;j++){
            double t=angle+j*Math.PI/5, r=j%2==0?outer:inner;
            if(j==0)path.moveTo(x+r*Math.cos(t),y+r*Math.sin(t));
            else path.lineTo(x+r*Math.cos(t),y+r*Math.sin(t));
        }
        path.closePath();
        draw(path,grad(y-outer,y+outer,c("fff590"),c("ffaf44")),stroke,width);
        sparkle(x-outer*.21,y-outer*.18,outer*.35,Color.WHITE);
    }
    static void mirror(Runnable draw) {
        for(int k=0;k<2;k++){draw.run();g.scale(-1,1);}
    }
    static void eye(double x,boolean closed){
        g.translate(x,-21);
        if(closed){
            arc(ink,2.05,-6,2,-4,-2.4,3.5,-3.3,6.1,1.7);
        }else{
            oval(0,0,7,8.5,cream,ink,1.05);
            oval(0,0,6.25,8,grad(-6,8,c("1c1a49"),c("5166d7")),ink,.75);
            dot(0,4.7,4.4,2.85,grad(3,7,c("669ff9"),aqua));
            dot(0,-1,3.6,5.6,ink);
            dot(-2.5,-4.2,2.25,Color.WHITE);dot(.8,-5.6,.8,ice);
            sparkle(2.6,3.6,2.35,Color.WHITE);dot(-2,5.1,.75,ice);
            arc(ink,1.7,-6.9,-2,-5.7,-10.3,4.5,-11,6.8,-2.3);
        }
        g.translate(-x,21);
    }
    static void face(boolean blink,boolean wink){
        mirror(()->{
            oval(-31,-53,12.6,12.6,grad(-64,-40,c("9c9cff"),c("5355bd")),ink,1.6);
            oval(-31,-53,8.1,8,grad(-60,-50,c("5082db"),aqua),violet,1.05);
            arc(ice,1.3,-38.7,-60,-36.8,-62,-34.4,-63.2,-31.7,-63.2);
        });
        shape(grad(-67,2,c("879aff"),c("50479f")),ink,1.7,0,-66,
            -25,-66,-34,-50,-37,-35, -46,-8,-22,4,0,4,
            22,4,46,-8,37,-35,34,-50,25,-66,0,-66);
        shape(grad(-56,0,c("a7cdff"),c("7875ec")),null,0,0,-61,
            -25,-61,-32,-44,-35,-27, -39,-6,-15,0,0,0,
            15,0,39,-6,35,-27,32,-44,25,-61,0,-61);
        // Soft cream mask, a small bridge of blue at the brows.
        shape(grad(-41,0,c("fffdf6"),c("ffeacb")),null,0,0,-33,
            -5,-33,-7,-43,-19,-41, -32,-39,-34,-25,-32,-17,
            -30,-4,-16,1,0,1,16,1,30,-4,32,-17,
            34,-25,32,-39,19,-41,7,-43,5,-33,0,-33);
        mirror(()->{
            arc(violet,1.6,-19.8,-34,-18.4,-35.6,-15.7,-35.6,-14,-34.8);
            arc(ice,1.2,-29,-44,-26,-51,-19,-56,-14,-57);
            dot(-25.3,-12.9,5.3,3.4,c("ffb8b6"));
            for(int i=0;i<3;i++)arc(c("fa8798"),.65,-28+i*2,-12.3,-27+i*2,-13.1,-27+i*2,-13,-26.8+i*2,-13.9);
            arc(ink,1.05,-33,-16.8,-34,-17.5,-38.7,-18.8,-41,-18.1);
            arc(ink,1.05,-32,-13.6,-36,-13.4,-37,-13.1,-39,-12.2);
            dot(-24,-41,1.5,ice);dot(-27,-38,.8,ice);
        });
        eye(-15.5,blink);eye(15.5,blink||wink);
        dot(0,-9,11,7.1,cream);
        shape(grad(-9,-2,c("b3446d"),c("ff9992")),ink,1.1,-4.1,-7.3,
            -1.2,-8.8,1.2,-8.8,4.1,-7.3,3.4,.2,-3.4,.2,-4.1,-7.3);
        arc(ink,1.2,-5.8,-8.6,-5,-5.6,-1,-6.4,0,-8.4,1,-6.4,5,-5.6,5.8,-8.6);
        shape(ink,null,0,0,-9.4,-3,-10,-5,-13.9,0,-13.5,5,-13.9,3,-10,0,-9.4);
        dot(-.7,-12.45,.85,.44,ice);
        // A droplet crest and one little navigation star.
        shape(grad(-78,-54,ice,aqua),ink,1.42,-5,-63,
             -7,-70,3,-71,2,-78,12,-71,10,-61,2,-58,-.5,-57,-4,-59,-5,-63);
        arc(Color.WHITE,1.6,-2,-64,-2.5,-66,.3,-68,1.5,-69);
        sparkle(0,-45,5.5,ice);sparkle(-5,-48,1.9,ice);
        star(28,-42,6,3.15,-1.9,ink,1);
    }
    static void tail(){
        shape(grad(-22,13,c("969eff"),c("4e4eb0")),ink,1.55,-5,2,
            -2,-4,11,7,20,-2,24,-8,23,-21,35,-21,
            48,-21,47,-3,36,6,27,13,2,16,-5,2);
        shape(grad(-21,-4,ice,aqua),null,0,24,-7,
            26,-14,27,-20,35,-20,43,-20,45,-10,42,-6,
            38,-8,35,-11,34,-5,31,-3,28,-8,24,-7);
        arc(ice,1.2,30,-15,32,-17,34,-18,36,-17);
        sparkle(32,1,2.5,ice);
    }
    static void torso(){
        // Star-clasp cape over an otter's cream belly.
        shape(grad(-28,9,c("737aee"),c("453a9c")),ink,1.45,0,-34,
            -22,-34,-14,-13,-26,2,-20,9,-12,8,0,9,
            12,8,20,9,26,2,14,-13,22,-34,0,-34);
        mirror(()->{
            arc(aqua,1.3,-24.4,1,-22,3,-16,5,-8,3);
            sparkle(-21,-1,2,ice);
        });
        shape(grad(-25,12,c("a8c8ff"),blue),ink,1.45,0,-35,
            -12,-35,-17,-9,-17,0,-17,16,17,16,17,0,
            17,-9,12,-35,0,-35);
        oval(0,-4,12.7,13.5,grad(-10,9,cream,c("ffdfae")),violet,.84);
        dot(0,4,1.2,.7,c("e8ae86"));
        mirror(()->{
            shape(grad(-30,-5,c("a69bff"),c("576dd9")),ink,1.2,0,-19,
                -9,-16,-10,-4,-17,-3,-19,-10,-23,-27,-14,-32,-8,-36,-3,-31,0,-19);
            arc(ice,1.15,-1,-21,-7,-18,-11,-9,-15.8,-7.6);
        });
        shape(grad(-32,-17,ice,aqua),ink,1.16,-15,-30,
            -12,-37,9,-40,15,-30,19,-25,11,-19,0,-18,-12,-19,-19,-24,-15,-30);
        arc(c("60b5e5"),1,-11,-25,-4,-21,4,-21,10,-25);
        star(0,-19,6.75,3.7,-Math.PI/2,ink,1.18);
    }
    static void upperArm(){
        oval(0,3.3,6.7,8.6,grad(-3,12,c("858cf8"),violet),ink,1.3);
        arc(ice,1,-4,-.6,-4.6,0,-5,1,-5.1,2);
    }
    static void cuff(){
        oval(0,3.2,5.9,6.5,grad(-2,7,c("989fff"),c("647bdf")),ink,1.2);
        arc(aqua,2.1,-4.6,4.2,-2.2,6.5,2,6.5,4.8,4.2);
    }
    static void paw(boolean spread) {
        if(spread){
            shape(cream,ink,1.25,-5,3,-6,-3,4,-4,5,2,12,2,9,7,6,7,
                8,11,4,14,2.5,12,1,15,-3,14,-3.5,12,-7,12,-8,8,-5,3);
            dot(-.5,5.8,3.25,2.66,c("ffafab"));
            dot(-4.2,9,1.15,c("ffafab"));dot(-.9,10.8,1.15,c("ffafab"));dot(2.9,10,1.15,c("ffafab"));
        }else{
            oval(0,4.5,5.6,6.1,grad(2,11,cream,c("ffdaba")),ink,1.12);
            arc(c("c68585"),.64,-3.7,8.9,-3,8.5,-2.8,8.4,-2.8,7.8);
            arc(c("c68585"),.64,-1,10.1,-.3,9.6,-.4,9.2,-.35,8.4);
            dot(-2,2.3,1.5,Color.WHITE);
        }
    }
    static void leg(){oval(0,4.1,5.8,8.5,grad(0,12,c("7378d3"),blue),ink,1.1);}
    static void calf(){oval(0,1.4,5.1,5.4,grad(-3,6,c("6278db"),aqua),ink,1.16);}
    static void shoe(){
        shape(grad(0,10,c("97c5ff"),c("534aa9")),ink,1.2,-6,3,
            -5,-1,5,-2,6,4,8,10,5,13,-2,13,
            -10,13,-12,7,-6,3);
        arc(aqua,1.4,-6,7,-4,6,-2,8,1,8);
        sparkle(-5,5,1.5,ice);
    }
    static void paint(){
        for(int i=0;i<3;i++){
            int n=i;
            cell(new String[]{"head","blink","wink"}[i],i*96,0,96,88,48,81,()->face(n==1,n==2));
        }
        cell("torso",0,88,60,60,30,39,Ripple::torso);
        cell("tail",60,88,64,60,10,28,Ripple::tail);
        cell("sleeve",124,88,22,24,11,8,Ripple::upperArm);
        cell("cuff",146,88,20,18,10,6,Ripple::cuff);
        cell("grip",166,88,20,18,10,4,()->paw(false));
        cell("spread",186,88,24,22,10,5,()->paw(true));
        cell("leg",210,88,20,24,10,7,Ripple::leg);
        cell("calf",230,88,20,17,10,7,Ripple::calf);
        cell("shoe",250,88,24,20,13,4,Ripple::shoe);
        // Unsplit fallback limbs for clients without wrist/ankle articulation.
        for(int i=0;i<2;i++){
            boolean spread=i!=0;
            cell(spread?"open":"hand",124+25*i,112,25,32,11,7,()->{
                cuff();g.translate(0,6.66);paw(spread);
            });
        }
        cell("boot",174,112,24,28,13,7,()->{calf();g.translate(0,4.4);shoe();});
    }
    static BufferedImage portrait(){
        BufferedImage image=new BufferedImage(128*S,156*S,BufferedImage.TYPE_INT_ARGB);
        double cx=60;
        cells.get("tail").place(image,cx+9,123.5,-7,1);
        for(int side:new int[]{-1,1}) {
            double x=cx+8.8*side;
            cells.get("calf").place(image,x,132,0,-side);
            cells.get("shoe").place(image,x,136.4,0,-side);
            cells.get("leg").place(image,x,124,0,-side);
            cells.get("sleeve").place(image,cx+13*side,99,-26*side,-side);
        }
        cells.get("torso").place(image,cx,124,0,1);
        cells.get("head").place(image,cx,91,0,1);
        for(int side:new int[]{-1,1}){
            double angle=side*10;
            double x=cx+17*side;
            cells.get("cuff").place(image,x,107.5,angle,-side);
            cells.get("grip").place(image,x-1.15*side,114,angle,-side);
        }
        BufferedImage small=new BufferedImage(384,468,BufferedImage.TYPE_INT_ARGB);
        Graphics2D down=small.createGraphics();
        down.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        down.drawImage(image,0,0,384,468,null);down.dispose();
        return small;
    }
    static String binding(){
        StringJoiner parts=new StringJoiner(",\n");
        cells.forEach((name,pos)->parts.add("    \""+name+"\": "+pos.spec()));
        return """
            {
              "version": 1,
              "file": "ripple-parts.png",
              "reading": {
                "motif": "tide", "cover": "#5064C1", "paper": "#FFF9EC",
                "ink": "#292558", "trim": "#89DEF0",
                "width": 27, "height": 16, "palmInset": 2.6, "line": 0.62,
                "turnAt": 0.49, "curl": 6.8
              },
              "sole": 146, "stance": 8.8, "weight": 0.92, "gain": 0.95,
              "flex": 0.6, "armGain": 1, "hipSwing": 0.94, "spring": 0.82,
              "parts": {
            %s
              },
              "sockets": {
                "root": [0,124], "chest": [0,0], "head": [0,-33], "tail": [9,-0.5],
                "upperL": [-13,-25,23], "lowerL": [0,9.4,-14], "palmL": [0,11.21],
                "upperR": [13,-25,-23], "lowerR": [0,9.4,14], "palmR": [0,11.21],
                "thighL": [-8.2,0], "shinL": [0,8.1], "footL": [0,14],
                "thighR": [8.2,0], "shinR": [0,8.1], "footR": [0,14]
              },
              "layers": [
                ["tail","tail"], ["shinR","boot",true], ["shinL","boot"],
                ["thighR","leg",true], ["thighL","leg"],
                ["upperR","sleeve",true], ["upperL","sleeve"],
                ["chest","torso"], ["head","head"],
                ["lowerR","hand",true], ["lowerL","hand"]
              ],
              "articulation": {
                "wallPose": {
                  "style": "beg", "bodyInset": 40.5, "headInset": 45.55,
                  "wristInset": 8.6, "palmAngle": 116, "height": -1.15,
                  "look": 16, "peekMs": 12200, "peek": 2.6, "sweepTail": true,
                  "mitten": true
                },
                "wrist": 6.66, "palm": 4.55, "ankle": 4.4,
                "energy": 1.01, "turn": 0.92, "shoulder": 1, "reach": 0.98,
                "legSwing": 1.05, "headLift": 0.48,
                "pupil": [[195,360,37,48],[381,360,37,48]],
                "forearmClearance": 19, "standingBias": 0, "gesture": 1,
                "elbowCover": 2.2, "holdHeight": 0.465, "forearmDepth": 0.7
              }
            }
            """.formatted(parts);
    }
    static void validate(){
        for(var item:cells.entrySet()){
            Cell cell=item.getValue();
            int count=0;
            for(int y=0;y<cell.h*S;y++)for(int x=0;x<cell.w*S;x++){
                if((atlas.getRGB(x+cell.x*S,y+cell.y*S)>>>24)==0)continue;
                if(x==0||y==0||x==cell.w*S-1||y==cell.h*S-1)
                    throw new IllegalStateException("Clipped cell: "+item.getKey());
                count++;
            }
            if(count==0)throw new IllegalStateException("Empty cell: "+item.getKey());
        }
    }
    public static void main(String[] args)throws IOException {
        paint();validate();
        Path out=Path.of("app","src","main","assets");
        Files.createDirectories(out);
        ImageIO.write(atlas,"png",out.resolve("ripple-parts.png").toFile());
        ImageIO.write(portrait(),"png",out.resolve("ripple-idle.png").toFile());
        Files.writeString(out.resolve("binding-ripple.json"),binding());
        System.out.println("Ripple: "+cells.size()+" parts generated in "+out);
    }
}
