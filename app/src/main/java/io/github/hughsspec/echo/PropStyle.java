package io.github.hughsspec.echo;

import android.graphics.*;
import org.json.JSONObject;
import static io.github.hughsspec.echo.Skeleton.*;

/** Palette, surface and hand placement for small objects. No role IDs or image lookups. */
final class PropStyle {
    final int ink,paper,primary,secondary,accent,light;
    final boolean plush,enamel,comic,wash;
    final float nib;
    final LinearGradient glaze;
    final RadialGradient velvet;
    final DashPathEffect seam;
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    static int color(JSONObject data,String key,int fallback){
        String value=data==null?"":data.optString(key);
        if(value.length()==7&&value.startsWith("#")){
            try{return Color.parseColor(value);}catch(IllegalArgumentException bad){/* default below */}
        }
        return fallback;
    }
    PropStyle(JSONObject data){
        ink=color(data,"ink",0xff37345b);paper=color(data,"paper",0xfffffaf1);
        primary=color(data,"primary",0xff7061ac);secondary=color(data,"secondary",0xffa5d3ea);
        accent=color(data,"accent",0xffe19b67);light=color(data,"highlight",0xffffeae8);
        String finish=data==null?"":data.optString("finish");
        plush=finish.equals("plush");enamel=finish.equals("enamel");comic=finish.equals("ink");
        wash=!(plush||enamel||comic);
        nib=comic?1.38f:enamel?.96f:plush?.84f:.67f;
        brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeJoin(Paint.Join.ROUND);
        glaze=new LinearGradient(-8,-8,8,9,light,secondary,Shader.TileMode.CLAMP);
        velvet=new RadialGradient(-3,-4,14,light,primary,Shader.TileMode.CLAMP);
        seam=plush?new DashPathEffect(new float[]{1.15f,1.18f},0):null;
    }
    void fill(int color){brush.setStyle(Paint.Style.FILL);brush.setColor(color);}
    void stroke(int color,float width){fill(color);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(width);}
    void oval(Canvas c,float x,float y,float w,float h,int color){
        fill(color);c.drawOval(x-w,y-h,x+w,y+h,brush);
    }
    void dot(Canvas c,float x,float y,float r,int color){fill(color);c.drawCircle(x,y,r,brush);}
    void line(Canvas c,float x,float y,float xx,float yy,int color,float width){
        stroke(color,width);c.drawLine(x,y,xx,yy,brush);
    }
    void box(Canvas c,float l,float t,float r,float b,float radius,int color){
        fill(color);c.drawRoundRect(l,t,r,b,radius,radius,brush);
        stroke(ink,nib);c.drawRoundRect(l,t,r,b,radius,radius,brush);
    }
    void shape(Canvas c,int color,float outline,Shader shader){
        path.close();fill(color);brush.setShader(shader);c.drawPath(path,brush);brush.setShader(null);
        if(outline>0){stroke(ink,outline);c.drawPath(path,brush);}
    }
    void stitch(Canvas c,int color){
        stroke(color,.54f);brush.setPathEffect(seam);c.drawPath(path,brush);brush.setPathEffect(null);
    }
    void glint(Canvas c,float x,float y,float r,int color){
        path.rewind();path.moveTo(x,y-r);path.quadTo(x+.1f*r,y-.1f*r,x+.78f*r,y);
        path.quadTo(x+.1f*r,y+.1f*r,x,y+r);path.quadTo(x-.1f*r,y+.1f*r,x-.78f*r,y);
        path.quadTo(x-.1f*r,y-.1f*r,x,y-r);shape(c,color,0,null);
    }
    static boolean supports(String id){
        return "tea".equals(id)||"photo".equals(id)||"heart".equals(id)||"flower".equals(id);
    }
    // Clip-driven shoulders and head keep their authored motion. Only the final
    // reach is constrained so the wrists do not cross under a rigid object.
    void pose(Skeleton b,float t){
        String id=b.s.performance;
        if(!supports(id)||!b.bind.fit.wrists())return;
        boolean flower=id.equals("flower"),camera=id.equals("photo"),heart=id.equals("heart");
        float weight=ease((t-.045f)/.164f)*(1-ease((t-(heart?.50f:.755f))/(heart?.165f:.172f)));
        if(weight<=0)return;
        float lift=ease((t-.165f)/.185f)*(1-ease((t-.635f)/.20f));
        float half=b.s.role.skin.scale*(flower?11.6f:heart?8.6f:camera?11.7f:10.35f);
        for(int side=-1;side<=1;side+=2){
            if(flower&&side>0)break;
            int u=side<0?UL:UR,e=u+1;
            float dy=b.bind.dy[e]+b.bind.fit.wrist+b.bind.fit.palm;
            float x=b.x[CHEST]+side*half;
            float y=b.y[CHEST]+b.bind.dy[u]+dy*(b.bind.fit.holdHeight+.14f*(1-lift));
            y+=half*sin(b.angle[CHEST])*.68f*side;
            if(camera)y-=lift*2.5f;
            if(flower)y+=.8f*Props.wave(t*1.65f);
            if(heart)y-=lift*.8f;
            float a=side*(flower?119:camera?96:112),palm=b.bind.fit.palm*b.size[e];
            b.aimWrist(u,side,weight,x+sin(a)*palm,y-cos(a)*palm,a);
        }
    }
    boolean held(Canvas c,Skeleton b,String id,float t,float remaining){
        if(!supports(id))return false;
        boolean flower=id.equals("flower"),heart=id.equals("heart"),animal=b.quad!=null;
        float rise=heart?ease((t-.312f)/.102f):ease((t-.130f)/.101f);
        float release=heart?ease((t-.49f)/.337f):0;
        float k=b.s.role.skin.scale*remaining*rise*(1-ease((t-(heart?.707f:.778f))/.119f));
        if(k<=.002f)return true;
        float x=(b.x[HL]+b.x[HR])*.5f,y=(b.y[HL]+b.y[HR])*.5f;
        float tilt=pin((b.y[HR]-b.y[HL])*1.4f,-7,7);
        if(flower){
            x=b.x[HL];y=b.y[HL];tilt=-9+4*Props.wave(t*1.6f);
            if(animal)y-=2;
            k*=animal?1.02f:.87f;
        }else if(heart){
            k*=(animal?1.07f:.84f)+.06f*Props.wave(t*5);
            x+=release*(animal?-21:27);y-=k*(animal?8.7f:5)+release*(animal?15:24);
            tilt+=release*12;
        }else{
            k*=animal?1.04f:.93f;
            y-=(id.equals("tea")?3.7f:2.5f)*k;
        }
        int mark=c.save();c.translate(x,y);c.rotate(tilt);c.scale(k,k);
        item(c,id,t);c.restoreToCount(mark);
        // Reuse the normal hand and paw cutouts, only over the active grip.
        if(!heart||release<.4f){
            if(animal){
                Quadruped q=b.quad;
                for(int i=0;i<(flower?1:2);i++){
                    int j=i==0?HL:HR;
                    q.dot(c,q.line,b.x[j],b.y[j],q.r+.65f);
                    q.dot(c,i==0?q.shade:q.coat,b.x[j],b.y[j],q.r-.92f);
                }
            }else if(b.bind.fit.wrists()){
                for(Layer l:b.bind.layers)if(l.id==LL||l.id==LR&&!flower)b.tip(c,l,true);
            }
        }
        return true;
    }
    void item(Canvas c,String id,float t){
        switch(id){
            case "tea":tea(c,t);break;
            case "photo":camera(c,t);break;
            case "flower":flower(c,t);break;
            case "heart":heart(c);break;
        }
    }
    void tea(Canvas c,float t){
        // Porcelain foot, curved handle, the inner ellipse of the drink.
        float lip=wash?-3.6f:-5.4f;
        path.rewind();path.moveTo(8,lip+2);path.cubicTo(17,lip-1,17,6,8,5.2f);
        stroke(ink,nib+2.35f);c.drawPath(path,brush);stroke(accent,1.83f);c.drawPath(path,brush);
        if(wash){
            oval(c,0,8.4f,13.7f,2.25f,ink);oval(c,0,8.1f,13.1f,1.93f,paper);
            oval(c,0,8.1f,8.8f,.89f,accent);
        }
        box(c,-5.2f,5.8f,5.2f,8.2f,1.2f,primary);
        path.rewind();path.moveTo(-10.4f,lip);
        if(wash)path.cubicTo(-10,11,10,11,10.4f,lip);
        else{path.lineTo(-9.3f,5);path.quadTo(-9,8,0,7.6f);path.quadTo(9,8,9.3f,5);path.lineTo(10.4f,lip);}
        shape(c,comic?paper:secondary,nib,comic?null:glaze);
        if(plush){
            box(c,-10,-2.4f,10,6.8f,2.6f,primary);
            path.rewind();path.moveTo(-8,-.78f);path.lineTo(8,-.78f);path.moveTo(-8,5);path.lineTo(8,5);stitch(c,light);
            dot(c,0,2,2.5f,accent);dot(c,-.85f,2,.53f,ink);dot(c,.85f,2,.53f,ink);
        }else if(comic){
            oval(c,0,2.5f,2.9f,1.94f,primary);
            for(int i=-1;i<=1;i++)dot(c,i*2.56f,-1.1f+Math.abs(i)*.98f,1.12f,primary);
        }else if(enamel){
            path.rewind();path.moveTo(-9,2);path.quadTo(-4,-1,0,1.9f);path.quadTo(4,4,9,1);
            path.lineTo(8.6f,5.2f);path.quadTo(0,9,-8.6f,5.2f);shape(c,primary,0,null);
            glint(c,-1,2,2.6f,paper);dot(c,3,4,.65f,paper);
            line(c,-8,-3,-7.5f,.4f,paper,.92f);
        }else{
            int mark=c.save();c.translate(0,2.35f);
            for(int i=0;i<5;i++){oval(c,0,-1.67f,.86f,1.39f,primary);c.rotate(72);}
            dot(c,0,0,.91f,accent);c.restoreToCount(mark);
            line(c,-3.3f,3,-5.5f,1.5f,primary,.62f);line(c,3.3f,3,5.5f,1.5f,primary,.62f);
        }
        oval(c,0,lip,10.4f+nib*.5f,2.62f+nib*.5f,ink);
        oval(c,0,lip,10.15f,2.32f,paper);
        oval(c,0,lip+.3f,8.94f,1.61f,0xff9b573f);
        oval(c,1.5f,lip+.18f,6.05f,.73f,0xffd99562);
        oval(c,-4,lip+.33f,2,.36f,light);
        for(int i=-1;i<=1;i++){
            float xx=i*4.3f,r=2.9f*Props.wave(t*2+i*.19f);
            path.rewind();path.moveTo(xx,lip-3.5f);path.cubicTo(xx-r,lip-6,xx+r,lip-8,xx+.5f*r,lip-11+Math.abs(i)*1.9f);
            stroke((ink&0xffffff)|0x54000000,1.95f);c.drawPath(path,brush);
            stroke((paper&0xffffff)|0xe5000000,.98f);c.drawPath(path,brush);
        }
    }
    void flower(Canvas c,float t){
        // Origin is the fingers on the stem. Buds fan out after the lift.
        float open=ease((t-.19f)/.26f);
        line(c,.7f,6,-1,-13,ink,2.4f);line(c,.7f,6,-1,-13,0xff71947a,1.14f);
        for(int side=-1;side<=1;side+=2){
            int mark=c.save();c.scale(side,1);c.rotate(side*5);
            path.rewind();path.moveTo(.3f,-3);path.quadTo(2,-10,9.6f,-10.3f);
            path.quadTo(8,-3.5f,.3f,-3);shape(c,side<0?0xff548572:0xff8eb39a,nib*.76f,null);
            line(c,1,-3.8f,6,-7.2f,light,.49f);
            path.rewind();path.moveTo(0,-4);path.quadTo(8,-9,6,-4);
            path.quadTo(6,-2,0,-4);shape(c,accent,nib*.63f,null);c.restoreToCount(mark);
        }
        int mark=c.save();c.translate(-.9f,-14.2f);
        float bloom=.54f+.46f*open;c.scale(bloom,bloom);
        int petals=wash?8:enamel?6:5;
        c.rotate(10*Props.wave(t*.7f));
        for(int i=0;i<petals;i++){
            c.rotate(360f/petals);
            path.rewind();path.moveTo(0,-.4f);
            if(wash){
                path.cubicTo(-6,-7,-3.3f,-12,.22f,-8);path.cubicTo(3,-12,5.4f,-7,0,-.4f);
            }else{
                path.cubicTo(-8,-10,0,-12,2.6f,-8.7f);path.quadTo(6,-5,0,-.4f);
            }
            shape(c,(i%2==0||comic)?primary:secondary,nib*.78f,null);
            if(plush){path.rewind();path.moveTo(-1,-3);path.cubicTo(-6,-10,5,-11,1,-3);stitch(c,paper);}
            else line(c,-1.45f,-6.5f,-.48f,-4.3f,light,comic?.95f:.67f);
        }
        dot(c,0,0,3.65f+nib*.5f,ink);dot(c,0,0,3.41f,accent);
        if(plush){dot(c,-1,0,.62f,ink);dot(c,1,0,.62f,ink);}
        else{dot(c,-1.05f,-1,1,paper);dot(c,1,.6f,.48f,primary);}
        c.restoreToCount(mark);
    }
    void heart(Canvas c){
        path.rewind();path.moveTo(0,10);
        path.cubicTo(-22,-3,-7,-16,0,-6.1f);path.cubicTo(7,-16,22,-3,0,10);
        shape(c,primary,nib,wash||plush?velvet:null);
        if(plush){
            int mark=c.save();c.scale(.84f,.82f);stitch(c,paper);c.restoreToCount(mark);
            dot(c,3.7f,-2,2.7f,accent);dot(c,2.8f,-2,.5f,ink);dot(c,4.6f,-2,.5f,ink);
        }else if(comic){
            oval(c,0,1,2.8f,1.86f,paper);
            for(int i=-1;i<=1;i++)dot(c,2.69f*i,-2.63f+Math.abs(i)*.87f,1.06f,paper);
        }else if(enamel){
            path.rewind();path.moveTo(-9,-3);path.quadTo(-3,.5f,1,-1);
            path.quadTo(5,-3.4f,9,-1);path.quadTo(6,5,0,8.3f);shape(c,secondary,0,null);
            glint(c,2.5f,1,3.14f,paper);
        }else{
            path.rewind();path.moveTo(-8,-3);path.lineTo(-1,-5);path.lineTo(5,-1);
            path.lineTo(0,6);shape(c,secondary,0,null);glint(c,3,0,4.2f,light);
            line(c,0,6,0,7.7f,accent,.87f);
        }
        if(!plush){oval(c,-5.6f,-5.4f,1.78f,1.12f,paper);dot(c,-8,-3,.64f,paper);}
    }
    void camera(Canvas c,float t){
        if(comic){
            for(int i=-1;i<=1;i+=2){
                path.rewind();path.moveTo(i*5,-7);path.lineTo(i*11,-13);path.lineTo(i*12,-5);shape(c,secondary,nib,null);
            }
        }else box(c,-11,-10,-6,-5,1.23f,accent);
        box(c,-4,-11,4,-6,1.3f,primary);box(c,-14,-7.7f,14,9,3.3f,paper);
        box(c,-13.75f,-2.1f,13.75f,8.3f,2.59f,primary);
        if(plush){path.rewind();path.moveTo(-12,6.8f);path.lineTo(12,6.8f);stitch(c,light);}
        else line(c,-12,6.5f,12,6.5f,secondary,.74f);
        dot(c,0,1,7.35f,ink);dot(c,0,1,6.34f,accent);dot(c,0,1,5.38f,ink);
        dot(c,0,.82f,4.1f,secondary);dot(c,.6f,1.6f,3.3f,ink);
        dot(c,-1.74f,-1.1f,1.5f,paper);dot(c,2.6f,2,.65f,light);
        box(c,7.7f,-6,11.8f,-3,1,accent);
        float burst=1-ease(Math.abs(t-.403f)/.086f);
        if(burst>0){
            glint(c,10,-5,10*burst,accent);glint(c,10,-5,7.2f*burst,paper);
            glint(c,17,-10,2.7f*burst,light);
        }
    }
}
