package io.github.hughsspec.echo;
import android.graphics.*;

// One renderer, normalized coordinates, for the floating body and moving icon effects.
final class Props {
    private PropStyle art;
    void bind(Roles.Role role){art=new PropStyle(role.art);}
    private PropStyle style(){
        if(art==null)art=new PropStyle(null);
        return art;
    }
    void pose(Skeleton b,float t){style().pose(b,t);}
    boolean held(Canvas c,Skeleton b,String id,float t,float remaining){
        return style().held(c,b,id,t,remaining);
    }
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    static final int INK=0xff34305d,CREAM=0xfffffcf5,BLUE=0xff76cfff,PINK=0xffff7b9c,
        MINT=0xff68e5bd,GOLD=0xffffcc58,LILAC=0xffbba3ff;
    Props(){p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
    void fill(int c){p.setStyle(Paint.Style.FILL);p.setColor(c);}
    void pen(int c,float w){fill(c);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);}
    void dot(Canvas c,float x,float y,float r,int col){fill(col);c.drawCircle(x,y,r,p);}
    void disk(Canvas c,float x,float y,float r,int col){dot(c,x,y,r+1.1f,INK);dot(c,x,y,r,col);}
    void line(Canvas c,float x,float y,float u,float v,int col,float w){pen(col,w);c.drawLine(x,y,u,v,p);}
    void box(Canvas c,float l,float t,float r,float b,float rad,int col){
        fill(col);c.drawRoundRect(l,t,r,b,rad,rad,p);pen(INK,1.35f);c.drawRoundRect(l,t,r,b,rad,rad,p);
    }
    void path(Canvas c,int col){path.close();fill(col);c.drawPath(path,p);pen(INK,1.15f);c.drawPath(path,p);}
    void star(Canvas c,float x,float y,float r,int col){
        path.rewind();
        for(int j=0;j<10;j++){
            float k=(j%2==0?r:r*.49f);double a=j*Math.PI*.2-Math.PI*.5;
            float xx=x+(float)Math.cos(a)*k,yy=y+(float)Math.sin(a)*k;
            if(j==0)path.moveTo(xx,yy);else path.lineTo(xx,yy);
        }
        path(c,col);
    }
    void heart(Canvas c,float x,float y,float u,int col){
        c.save();c.translate(x,y);c.scale(u,u);style().heart(c);c.restore();
    }
    static float wave(float v){return (float)Math.sin(Math.PI*2*v);}
    static float arc(float v){return (float)Math.sin(Math.PI*v);}
    // Rest and sleep retain the original full sit/yawn sequences.
    void onPet(Canvas c,Sprite s,float t){
        ActionBook.Skin skin=s.role.skin;
        float unit=s.getHeight()/156f;
        draw(c,s.performance,s.getWidth()*.5f,unit*(skin.head+6),unit*skin.scale*.78f,t);
    }
    void draw(Canvas c,String id,float x,float y,float scale,float t){
        if(t<=0||t>=1)return;
        float k=Math.min(1,Math.min(t*7,(1-t)*6)),b=wave(t*2);
        c.save();c.translate(x,y);c.scale(scale*k,scale*k);
        switch(id){
        case "photo":case "tea":case "heart":style().item(c,id,t);break;
        case "flower":c.translate(0,9);style().flower(c,t);break;
        case "notes":case "dance":
            for(int i=0;i<3;i++){
                float a=(t*1.45f+i*.32f)%1,xx=-19+i*17+wave(a)*3,yy=10-14*a;
                line(c,xx+2,yy,xx+2,yy-11,INK,2);line(c,xx+2,yy-11,xx+7,yy-9,INK,3);
                disk(c,xx,yy,3.4f,i==0?PINK:i==1?BLUE:GOLD);
            }break;
        case "rain":
            line(c,0,-3,0,9,INK,2);pen(INK,2);c.drawArc(-6,6,0,12,0,180,false,p);
            path.rewind();path.moveTo(-15,1);path.cubicTo(-14,-16,14,-16,15,1);
            for(int i=15;i>-15;i-=10)path.quadTo(i-5,-5,i-10,1);path(c,PINK);
            line(c,-3,-10,-7,-4,CREAM,2);
            for(int i=0;i<5;i++){float xx=i<2?-22+6*i:12+(i-2)*6,yy=-13+23*((t*3+i*.2f)%1);line(c,xx,yy,xx-1,yy+3,BLUE,2);}break;
        case "mail":
            path.rewind();path.moveTo(-15,-2);path.lineTo(16,-9);path.lineTo(3,12);path.lineTo(-3,4);path(c,CREAM);
            path.rewind();path.moveTo(-3,4);path.lineTo(16,-9);path.lineTo(-7,10);path(c,BLUE);
            line(c,-12,5,-18,8,INK,1.4f);break;
        case "book":
            box(c,-15,-8,15,10,3,LILAC);
            for(int i:new int[]{-1,1}){
                c.save();c.scale(i,1);path.rewind();path.moveTo(0,9);path.lineTo(0,-8);path.quadTo(6,-12,13,-10);
                path.lineTo(13,7);path.quadTo(6,6,0,9);path(c,CREAM);
                line(c,3,-5,9,-6,INK,1);line(c,3,-1,10,-2,INK,1);c.restore();
            }
            path.rewind();path.moveTo(0,8);path.lineTo(11*b,4);path.lineTo(11*b,-12);path.lineTo(0,-8);path(c,0xffffdfbb);break;
        case "clock":
            disk(c,-8,-9,4,GOLD);disk(c,8,-9,4,GOLD);disk(c,0,1,11.5f,CREAM);
            line(c,0,1,-4,-3,INK,2);line(c,0,1,8*wave(t),1-8*wave(t+.25f),PINK,2.2f);dot(c,0,1,1.4f,INK);break;
        case "map":
            box(c,-15,-6,15,11,3,MINT);
            line(c,-5,-6,-5,10,INK,1);line(c,5,-6,5,10,INK,1);
            for(int i=0;i<7;i++)dot(c,-12+3*i,5+wave(i*.19f)*2,1,INK);
            c.translate(6,-6+2*b);path.rewind();path.moveTo(0,10);path.cubicTo(-21,-12,21,-12,0,10);path(c,PINK);dot(c,0,-1,2.4f,CREAM);break;
        case "gift":
            disk(c,-4,-9,4,GOLD);disk(c,4,-9,4,GOLD);
            box(c,-11,-4,11,11,2,PINK);box(c,-13,-7,13,-2,2,CREAM);
            line(c,0,-7,0,10,GOLD,4);break;
        case "sleep":case "rest":
            for(int i=0;i<3;i++){
                float xx=i*12-17,yy=4-i*5-2*wave(t+i*.18f),w=5+i*2;
                line(c,xx,yy,xx+w,yy,INK,2);line(c,xx+w,yy,xx,yy+w,INK,2);line(c,xx,yy+w,xx+w,yy+w,INK,2);
            }break;
        case "curious":case "look":
            line(c,5,4,14,12,INK,5);disk(c,-1,-2,9,BLUE);dot(c,-4,-5,2,CREAM);break;
        case "lose":
            disk(c,0,-1,9,LILAC);dot(c,-3,-3,1,INK);dot(c,3,-3,1,INK);line(c,-2,3,2,3,INK,1.5f);disk(c,5,4+5*t,2.6f,BLUE);break;
        default:
            star(c,0,0,10+2*b,GOLD);star(c,18,3*wave(t),5,BLUE);star(c,-17,-3*wave(t),5,PINK);
        }
        c.restore();
    }
}
