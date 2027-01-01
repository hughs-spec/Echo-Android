package io.github.hughsspec.echo;
import android.graphics.Canvas;
import android.graphics.Path;
import android.os.SystemClock;
import static io.github.hughsspec.echo.Skeleton.*;

/** Attachments and contact constraints for two-handed rigs with no pose atlas. */
final class RigExtras {
    final Skeleton b;
    final Sprite s;
    final boolean pleads;
    final float round,wallWeight,follow;
    final WallPose edge;
    final WindowPeek window;
    final MealPose meal;
    final float[] pout;
    float lean;
    final Path sleeve=new Path();
    boolean winking;
    float hush;
    float rail,offerX,offerY;
    int offer,side;
    final float mx,my,ax,ay;
    final Part halt,palm;
    final String file;
    android.graphics.Bitmap extra;
    float stop;
    RigExtras(Skeleton b,Roles.Role role)throws Exception{
        this.b=b;s=b.s;
        org.json.JSONObject fit=b.bind.profile.optJSONObject("articulation");
        round=fit==null?0:(float)fit.optDouble("cuffRound",0);
        wallWeight=fit==null?0:(float)fit.optDouble("wallWeight",0);
        follow=fit==null?0:pin((float)fit.optDouble("followMs",0),0,390);
        edge=new WallPose(fit);window=new WindowPeek(edge,fit);
        meal=new MealPose(b);
        org.json.JSONArray mouthShape=fit==null?null:fit.optJSONArray("pout");
        pout=mouthShape==null?null:new float[]{f(mouthShape,0),f(mouthShape,1),f(mouthShape,2),f(mouthShape,3)};
        pleads="plead".equals(role.skin.spec.optString("wallStyle"));
        org.json.JSONObject anchors=b.bind.profile.optJSONObject("gestureAnchors");
        org.json.JSONArray mouth=anchors==null?null:anchors.getJSONArray("mouth");
        org.json.JSONArray offset=anchors==null?null:anchors.getJSONArray("indexToWrist");
        mx=mouth==null?0:f(mouth,0);my=mouth==null?0:f(mouth,1);
        ax=offset==null?0:f(offset,0);ay=offset==null?0:f(offset,1);
        org.json.JSONObject e=b.bind.profile.optJSONObject("expressions");
        file=e==null?"":e.getString("file");
        halt=e==null?null:new Part(e.getJSONArray("halt"));
        palm=e==null?null:new Part(e.getJSONArray("palm"));
    }
    void weight(String key,int dt){
        boolean against=("rail".equals(key)||"lean".equals(key))&&s.mode==13&&s.facing!=0;
        if(against)side=s.facing;
        float goal=against&&!s.leaving?1:0;
        if(dt<0)rail=goal;
        else if(edge.settle>0)rail=pin(rail+(goal>0?dt:-1.21f*dt)/edge.settle,0,1);
        else rail=mix(rail,goal,1-(float)Math.exp(-dt/(goal>0?115.0:84.0)));
        if(rail<.002f&&goal==0)rail=0;
        lean=mix(lean,side*wallWeight*(edge.settle>0?ease(rail):rail),dt<0?1:1-(float)Math.exp(-dt/81.0));
        edge.prepare(b,rail,side,against);
    }
    void pose(String key,float t,int dt){
        offer=0;
        winking=b.bind.wink!=null&&key.equals("hello")&&s.performance.equals("hello")&&t>=.414f&&t<.529f;
        boolean secret=b.bind.shush!=null&&s.performance.equals("look");
        hush=secret?ease((t-.06f)/.23f)*(1-ease((t-.72f)/.19f)):0;
        if(hush>0){
            float tx=b.x[HEAD]+mx*cos(b.angle[HEAD])-my*sin(b.angle[HEAD]);
            float ty=b.y[HEAD]+mx*sin(b.angle[HEAD])+my*cos(b.angle[HEAD]);
            b.aimWrist(UL,-1,hush,tx+ax,ty+ay,157);
            b.x[HL]=b.endX[LL]-ax*hush;
            b.y[HL]=b.endY[LL]-ay*hush;
        }
        stop=halt!=null&&key.equals("highfive")?ease((t-.1f)/.2f)*(1-ease((t-.66f)/.24f)):0;
        if(stop>0){
            if(extra==null)extra=Acting.page(s.getContext(),file);
            b.aimWrist(UL,-1,stop,b.x[UL]+6,b.y[UL]+6,175);
        }
        if(rail>0)edge.pose(b,side,rail,"rail".equals(key));
    }
    boolean hand(Canvas c,int id){
        if(id==LL&&stop>.32f&&extra!=null){
            int mark=c.save();c.translate(b.endX[LL],b.endY[LL]);
            c.rotate(-12*(1-stop));c.scale(.6f+stop*.4f,.6f+stop*.4f);
            c.drawBitmap(extra,palm.src,palm.dst,s.paint);c.restoreToCount(mark);return true;
        }
        if(id!=LL||hush<=.45f)return false;
        int mark=c.save();
        c.translate(b.endX[LL],b.endY[LL]);
        c.rotate(-27*(1-hush));c.scale(.62f+.38f*hush,.62f+.38f*hush);
        c.translate(-ax,-ay);
        b.piece(c,b.bind.shush);c.restoreToCount(mark);return true;
    }
    void roundSleeves(Canvas c,int id,Part part){
        if(id==TAIL&&edge.turnTail!=1)c.scale(edge.turnTail,1);
        if(round<=0||id!=UL&&id!=UR&&id!=LL&&id!=LR)return;
        float z=round;
        sleeve.rewind();
        sleeve.addRoundRect(part.dst.left,part.dst.top,part.dst.right,part.dst.bottom,z,z,Path.Direction.CW);
        c.clipPath(sleeve);
    }
    void focus(Canvas c,Knock k){
        float energy=ease(k.guard*1.32f);
        if(energy<=.01f)return;
        Props f=s.props;
        int alpha=Math.round(255*energy)<<24;
        float w=pout[2],h=pout[3],x=pout[0],y=pout[1];
        f.fill(alpha|0xffe6df);
        c.drawOval(x-w*1.23f,y-h*1.21f,x+w*1.23f,y+h*1.21f,f.p);
        float chin=y+.4f+.32f*k.load;
        f.path.rewind();f.path.moveTo(x-.62f*w,chin);
        f.path.quadTo(x,chin-1.3f-.66f*k.beat,x+.62f*w,chin);
        f.pen(alpha|0x763842,.86f);c.drawPath(f.path,f.p);
        if(b.closed)return;
        for(Eye e:b.bind.fit.eyes){
            float cx=e.dst.centerX(),cy=e.dst.top;
            float inner=cx<x?1:-1;
            float rise=e.ry*(.38f+.28f*k.load+.24f*k.beat);
            int save=c.save();
            c.translate(cx,cy);c.scale(inner,1);
            f.path.rewind();f.path.moveTo(-1.19f*e.rx,-e.ry*.37f);
            f.path.quadTo(-.2f*e.rx,-.12f*e.ry,1.01f*e.rx,rise);
            f.pen(alpha|0x372535,1.17f);c.drawPath(f.path,f.p);
            c.restoreToCount(save);
        }
    }
    void expression(Canvas c){
        if(pout!=null&&b.knock.live&&!b.knock.isTap){focus(c,b.knock);return;}
        if(!pleads||rail<.04f||!b.lastKey.equals("rail"))return;
        if(pout!=null){
            float w=pout[2],h=pout[3],x=pout[0],y=pout[1];
            int a=Math.round(255*ease((rail-.12f)/.68f));
            Props f=s.props;
            f.fill((a<<24)|0xffe6df);
            c.drawOval(x-w*1.23f,y-h*1.21f,x+w*1.23f,y+h*1.21f,f.p);
            float quiver=sin(b.lag*11)*.24f;
            f.path.rewind();f.path.moveTo(x-w*.62f,y+.57f);
            f.path.quadTo(x-w*.31f,y-.6f+quiver,x,y-.43f);
            f.path.quadTo(x+w*.32f,y-.54f-quiver,x+w*.62f,y+.57f);
            f.pen((a<<24)|0x7c3e48,.65f);c.drawPath(f.path,f.p);
        }
        if(b.closed)return;
        for(Eye e:b.bind.fit.eyes){
            float y=e.dst.bottom-.6f;
            s.props.dot(c,e.dst.centerX(),y,e.rx*.49f*rail,0xb797dfff);
            s.props.dot(c,e.dst.centerX()-.53f,y-.48f,e.rx*.23f*rail,0xf9ffffff);
        }
    }
    void after(Canvas c,String key,float t){
        if(!key.equals("feed"))return;
        int save=c.save();float u=s.getHeight()/156f;
        c.translate(s.getWidth()*.5f,0);c.scale(u,u);
        if(meal.taking){meal.bowl(c);c.restoreToCount(save);return;}
        float bite=ease((t-.19f)/.12f)*(1-ease((t-.36f)/.11f))+
                   ease((t-.57f)/.12f)*(1-ease((t-.74f)/.09f));
        rice(c,b.x[CHEST],(b.y[HL]+b.y[HR])*.5f-3.6f-2*bite,ease(b.p[25]),bite,1);
        c.restoreToCount(save);
    }
    void rice(Canvas c,float cx,float cy,float scale,float bite,float sticks){
        if(scale<=.01f)return;
        Props f=s.props;
        int save=c.save();c.translate(cx,cy);c.scale(scale,scale);
        if(meal.taking&&meal.drawIn<.9f){
            float steam=1-ease(meal.drawIn/.9f);
            int color=(Math.round(228*steam)<<24)|0xfffbef;
            for(int j=-1;j<=1;j++){
                float dx=j*5,dy=(float)Math.sin(meal.at*.012f+j)*1.2f;
                f.path.rewind();f.path.moveTo(dx,-9.8f);
                f.path.cubicTo(dx+3,-12,dx-3,-14+dy,dx,-16+dy);
                f.pen(color,1.13f);c.drawPath(f.path,f.p);
            }
        }
        f.path.rewind();f.path.moveTo(-11,0);f.path.quadTo(-11,-5,-8,-5);
        f.path.quadTo(-7,-8,-4,-6.8f);f.path.quadTo(-2,-10,1,-7.9f);
        f.path.quadTo(5,-9,6,-6);f.path.quadTo(11,-6,11,0);f.path(c,Props.CREAM);
        for(int i=-1;i<=1;i++){
            float yy=i==0?-4.7f:-2.9f;
            f.line(c,4.6f*i-1,yy,4.6f*i+.4f,yy-.8f,0xffc6cde2,.94f);
        }
        f.box(c,-5,7,5,10,1,Props.CREAM);
        f.path.rewind();f.path.moveTo(-12,0);f.path.cubicTo(-10,13,10,13,12,0);f.path(c,0xffa1cff8);
        f.line(c,-10,2,10,2,0xfff7fcff,1.4f);f.dot(c,0,5,1.6f,Props.CREAM);
        f.dot(c,-3.7f,5,.66f,Props.CREAM);f.dot(c,3.7f,5,.66f,Props.CREAM);
        float x=(b.x[HR]-cx),y=b.y[HR]-cy;
        float tipX=mix(4,0,bite),tipY=mix(-5,b.y[HEAD]-cy-3,bite);
        if(sticks>0){
            f.line(c,x+4,y+2,mix(x,tipX,sticks),mix(y,tipY,sticks),Props.INK,1.2f);
            f.line(c,x+5,y-1,mix(x,tipX+.4f,sticks),mix(y,tipY-1.2f,sticks),Props.INK,1.1f);
        }
        if(bite>.12f&&bite<.98f)f.disk(c,tipX,tipY,1.4f,Props.CREAM);
        c.restoreToCount(save);
        for(Layer item:b.bind.layers)if(item.id==LL||item.id==LR)b.tip(c,item,true);
    }
    boolean prop(Canvas c,String id,float t,float remaining){
        Props f=s.props;
        float k=s.role.skin.scale*remaining;
        float hx=(b.x[HL]+b.x[HR])*.5f,hy=(b.y[HL]+b.y[HR])*.5f;
        float phase=ease((t-.14f)/.12f)*(1-ease((t-.89f)/.1f));
        boolean hot=false;
        switch(id){
        case "gift":
            float z=Acting.packageScale(true,t,8,k);
            offerX=hx;offerY=hy-6*z;
            if(z>.01f)f.draw(c,id,offerX,offerY,z,t);
            hot=t>=.46f&&t<=.89f;break;
        case "ball":
            float toss=pin((t-Acting.RELEASE)/(Acting.CATCH-Acting.RELEASE),0,1);
            offerX=hx+18*k*Props.arc(toss);offerY=hy-k*(7+27*Props.arc(toss));
            if(phase>.01f)f.disk(c,offerX,offerY,8.3f*k*phase,Props.GOLD);
            hot=t>=Acting.CATCH&&t<=.94f;break;
        case "draw":case "win":case "lose":case "game":
            if(!"game".equals(id)&&phase>.01f)f.star(c,b.x[HR],b.y[HR]-10*k,9*k*phase,id.equals("win")?Props.GOLD:Props.LILAC);
            offerX=b.x[HL];offerY=b.y[HL]-10*k;
            if(phase>.01f){
                int n=c.save();c.translate(offerX,offerY);c.scale(k*phase,k*phase);
                f.disk(c,0,0,11,Props.CREAM);
                if(s.acting.choice==0)f.disk(c,0,0,5,Props.LILAC);
                if(s.acting.choice==1){
                    f.line(c,-4,-6,4,6,Props.INK,2);f.line(c,4,-6,-4,6,Props.INK,2);
                    f.disk(c,-3,4,2.4f,Props.PINK);f.disk(c,3,4,2.4f,Props.PINK);
                }
                if(s.acting.choice==2)f.box(c,-4,-6,4,6,1,0xffacd2ff);
                c.restoreToCount(n);
            }
            hot=t>=.42f&&t<=.84f;break;
        case "bubble":
            for(int i=0;i<3;i++){
                float q=pin((t-i*.12f)/.72f,0,1);
                if(q>0&&q<1)f.disk(c,b.x[HL]+8*Props.wave(q+i*.3f),b.y[HL]-30*q,(4+i)*k*Props.arc(q),0xffc3ecff);
            }return true;
        default:return false;
        }
        if(hot&&remaining==1)offer=s.acting.offer;
        return true;
    }
    int offerHit(float px,float py){
        if(offer==0||s.acting.offer!=offer||!s.performing(SystemClock.elapsedRealtime())||
           px<0||py<0||px>=s.getWidth()||py>=s.getHeight())return 0;
        float u=s.getHeight()/156f;
        return Math.hypot((px-s.getWidth()*.5f)/u*(b.mirrored?-1:1)-offerX,py/u-offerY)<=15?offer:0;
    }
}
