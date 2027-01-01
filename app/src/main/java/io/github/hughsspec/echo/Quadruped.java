package io.github.hughsspec.echo;

import android.graphics.*;
import android.os.SystemClock;
import org.json.*;
import static io.github.hughsspec.echo.Skeleton.*;

// A second body plan on the common joint graph. The four chains end at
// world-space paw targets. Shoes and humanoid elbow textures are never sampled.
final class Quadruped {
    final Skeleton b;
    final Sprite s;
    final Bind rig;
    final float[] x,y,p;
    final int coat,line,shade,face,iris;
    final float r,bodyW,bodyH,tailSize;
    final float[][] eyes=new float[2][4];
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    final Part head;
    float rail,down,walk,nuzzle,stretch,wag,eyelids,bob,turn,tailAngle;
    float offerX,offerY,arm,chin;
    int offer;
    long lastMotion;
    static final int[] joints={UL,UR,TL,TR};
    Quadruped(Skeleton bones,JSONObject spec)throws Exception{
        b=bones;s=b.s;rig=b.bind;x=b.x;y=b.y;p=b.p;
        r=(float)spec.getDouble("legWidth")*.5f;
        bodyW=(float)spec.getDouble("bodyWidth")*.5f;
        bodyH=(float)spec.getDouble("bodyHeight")*.5f;
        tailSize=(float)spec.optDouble("tailLength",0);
        coat=Color.parseColor(spec.getString("coat"));line=Color.parseColor(spec.getString("outline"));
        shade=Color.parseColor(spec.getString("shade"));face=Color.parseColor(spec.getString("face"));iris=Color.parseColor(spec.getString("iris"));
        head=rig.layers[0].art;
        for(int i=0;i<2;i++){
            JSONArray a=spec.getJSONArray(i==0?"eyeL":"eyeR");
            float scale=head.dst.width()/head.src.width();
            eyes[i][0]=head.dst.left+f(a,0)*scale;eyes[i][1]=head.dst.top+f(a,1)*scale;
            eyes[i][2]=f(a,2)*scale;eyes[i][3]=f(a,3)*scale;
        }
        brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeJoin(Paint.Join.ROUND);
    }
    float smooth(float v,float target,int ms,float period){
        return ms<0?target:mix(v,target,(float)(1-Math.exp(-ms/period)));
    }
    boolean settled(long now){
        return now-lastMotion>650&&now-b.changed>430&&!s.dizzy&&!s.striding&&!s.handling.active()
            &&!s.performing(now)&&!s.still.active()&&(s.mode==13||s.mode==10||s.mode==0);
    }
    void pose(String key,float t,long now,int dt,float breath,float sway,float carry,float trail){
        boolean active=s.performing(now),moving=s.striding||key.equals("step");
        boolean onRail=s.wall!=0&&s.mode==13&&!s.leaving&&!active&&!moving&&carry==0;
        boolean rest=s.still.resting()||s.mode==10||"sleep".equals(s.performance)||"rest".equals(s.performance);
        boolean sleepy=s.still.asleep()||"sleep".equals(s.performance)||s.mode==15;
        float time=(now-b.epoch)*.001f;
        float a=Props.wave(time*.51f);
        float wallGoal=onRail?1:0,relax=rest&&!s.leaving&&!moving?1:0;
        rail=smooth(rail,wallGoal,dt,92);down=smooth(down,relax,dt,114);
        if(Math.abs(rail-wallGoal)>.018f||Math.abs(down-relax)>.018f)lastMotion=now;
        walk=smooth(walk,moving&&carry<.1f?1:0,dt,70);
        if(onRail||rail>.1f&&s.wall!=0)b.mirrored=s.wall>0;
        else if(moving)b.mirrored=s.mode==1;
        else if(!active)b.mirrored=false;
        float stride=(now-b.modeSince)/532f;
        float step=Props.wave(stride),heel=Props.wave(stride+.25f);
        float act=active?ease(t/.23f)*(1-ease((t-.72f)/.28f)):0;
        boolean offered=s.acting.offer!=0&&active;
        float pop=key.equals("dance")||key.equals("notes")?act*Props.wave(t*3):0;
        float spread=pin((Math.abs(p[5])+Math.abs(p[7])-62)/155f,0,1);
        float hug=key.equals("comfort")||key.equals("heart")?spread:0;
        nuzzle=smooth(nuzzle,hug,dt,62);
        stretch=smooth(stretch,Math.max(rail,Math.max(spread*.67f,offered?act*.67f:0)),dt,67);
        arm=smooth(arm,pin((p[5]-25)/76f,0,1),dt,41);
        float headUp=arm*3.6f+stretch*8+rail*6+pop*2;
        bob=breath*.65f-Math.abs(step)*walk*2.75f+down*10+carry*(-9);
        x[ROOT]+=walk*heel*.9f-rail*5+stretch*3.5f+pop*3;
        y[ROOT]+=bob+1.65f*pop;
        x[CHEST]=x[ROOT]-rail*5;
        y[CHEST]=y[ROOT]-headUp*.55f;
        b.angle[CHEST]=b.angle[CHEST]*.62f+(rail+stretch)*8+pop*4;
        turn=pin(b.bodyTurn*.085f,-1,1);
        x[HEAD]=x[CHEST]+rig.dx[HEAD]+turn*2.15f+3.5f*stretch-rail*5.3f-2*nuzzle-carry*trail*.5f;
        y[HEAD]=y[ROOT]+rig.dy[HEAD]+breath*.92f-headUp+pin(b.nod*.21f,-1.5f,3)+3*nuzzle+6*down+walk*heel*1.1f;
        b.angle[HEAD]=pin(b.angle[HEAD]+turn*.8f+rail*7.2f-4*nuzzle-walk*step*2.2f+pop*6-b.lag*.105f,-17,17);
        x[TAIL]=x[ROOT]+rig.dx[TAIL]-4*stretch;
        y[TAIL]=y[ROOT]+rig.dy[TAIL]+stretch*3;
        tailAngle=b.lag*1.55f+8*a+step*walk*15+pop*13;
        eyelids=smooth(eyelids,b.closed||sleepy?1:0,dt,27);
        if(eyelids>.08f&&eyelids<.92f)lastMotion=now;
        for(int i=0;i<4;i++){
            int u=joints[i],m=u+1,e=u+2;
            boolean front=i<2,far=(i&1)==0;
            float alternating=i==0||i==3?1:-1;
            float lateral=walk*alternating*heel*7+carry*(trail*.69f+alternating*2.9f*a);
            float lift=walk*Math.max(0,step*alternating)*7.5f;
            float ax=x[ROOT]+rig.dx[u]+(front?-rail*6:0);
            float ay=y[ROOT]+rig.dy[u]-(front?headUp*.65f:0);
            float fx=rig.dx[ROOT]+rig.dx[u]+(far?-1:2)+lateral;
            float fy=rig.sole-r-(far?5.7f:1.1f)-lift;
            fx+=down*(front?-7:7);
            if(front){
                ax=mix(ax,far?-39:-33,rail);ay=mix(ay,far?106:117,rail);
                float reach=far?arm:pin((p[7]-35)/80f,0,1);
                float raised=Math.max(reach,stretch);
                fx+=raised*(far?-15:-5)+spread*(far?9:-5)+pop*5;
                fy-=raised*(far?22:16)+reach*(far?9:6)+Math.abs(pop)*5;
                fx=mix(fx,-58.1f,rail);
                fy=mix(fy,far?90+2*a:108+1.5f*a,rail);
                if(offered){
                    fx=mix(fx,far?-39:-14,act);fy=mix(fy,far?119:122,act);
                }
                if(far)fx+=pin(p[17]*.16f,-4,4)*reach;
            }else{
                fx+=pop*3-rail*4;
                fy-=Math.max(0,p[i==2?10:11])*rig.flex+Math.max(0,pop*alternating)*2;
            }
            fx=mix(fx,ax+trail*.69f+alternating*3.2f*a,carry);
            fy=mix(fy,ay+rig.dy[m]+rig.dy[e]-1.7f+alternating*2*a,carry);
            solveLeg(u,ax,ay,pin(fx,-58.3f,58.3f),pin(fy,71,rig.sole-r-1),front?1:-1);
        }
        offer=0;
    }
    // Closed-form two-segment IK. Limit the projected knee bend for a
    // foreshortened paw, preserving the far/near leg silhouettes.
    void solveLeg(int u,float ax,float ay,float fx,float fy,int bend){
        int m=u+1,e=u+2;
        float dx=fx-ax,dy=fy-ay,d=Math.max(.001f,(float)Math.hypot(dx,dy));
        float l=rig.dy[m],h=rig.dy[e],along=pin((l*l+d*d-h*h)/(2*d),.25f*d,.75f*d);
        float off=Math.min(3.9f,(float)Math.sqrt(Math.max(0,l*l-along*along))*.65f)*bend;
        x[u]=ax;y[u]=ay;x[e]=fx;y[e]=fy;
        x[m]=ax+(dx*along+dy*off)/d;y[m]=ay+(dy*along-dx*off)/d;
        b.angle[u]=(float)Math.atan2(ax-x[m],y[m]-ay)/RAD;
        b.angle[m]=b.angle[e]=(float)Math.atan2(x[m]-fx,fy-y[m])/RAD;
    }
    void stroke(Canvas c,int color,float width){
        brush.setStyle(Paint.Style.STROKE);brush.setColor(color);brush.setStrokeWidth(width);
        c.drawPath(path,brush);
    }
    void fill(Canvas c,int color){
        brush.setColor(color);brush.setStyle(Paint.Style.FILL);c.drawPath(path,brush);
    }
    void dot(Canvas c,int color,float cx,float cy,float radius){
        brush.setColor(color);brush.setStyle(Paint.Style.FILL);c.drawCircle(cx,cy,radius,brush);
    }
    void leg(Canvas c,int j,boolean far){
        float w=far?r*.91f:r;
        float sx=x[j],sy=y[j],px=x[j+2],py=y[j+2];
        float cx=x[j+1]*2-(sx+px)*.5f,cy=y[j+1]*2-(sy+py)*.5f;
        if(!far){
            // A reaching shoulder can move outside the chest oval. Start the
            // visible curve inside the coat so its join never erases the rim.
            // Keep the IK joints, paw contact and curve tangent at the paw.
            double angle=(b.angle[CHEST]-8)*RAD;
            float co=(float)Math.cos(angle),sn=(float)Math.sin(angle);
            float dx=sx-x[CHEST],dy=sy-y[CHEST],inset=w+5.5f;
            float u=(dx*co+dy*sn)/Math.max(1,bodyW-inset);
            float v=(dy*co-dx*sn)/Math.max(1,bodyH-inset);
            float d=u*u+v*v;
            if(d>1){
                float k=1/(float)Math.sqrt(d);
                sx=x[CHEST]+dx*k;sy=y[CHEST]+dy*k;
            }
        }
        path.rewind();path.moveTo(sx,sy);
        path.quadTo(cx,cy,px,py);
        stroke(c,line,2*w+3.7f);stroke(c,far?shade:coat,w*2);
        if(!far)dot(c,coat,sx,sy,w+2.22f);
    }
    void draw(Canvas c){
        int n;
        if(tailSize>0){
            n=c.save();c.translate(x[TAIL],y[TAIL]);c.rotate(tailAngle);
            path.rewind();path.moveTo(1,5);path.quadTo(tailSize+3,1,tailSize-1,-9);
            stroke(c,line,10);stroke(c,coat,6.4f);c.restoreToCount(n);
        }
        leg(c,TL,true);leg(c,UL,true);
        n=c.save();c.translate(x[CHEST],y[CHEST]);c.rotate(b.angle[CHEST]-8);
        path.rewind();path.addOval(-bodyW,-bodyH,bodyW,bodyH,Path.Direction.CW);
        fill(c,coat);stroke(c,line,2.45f);c.restoreToCount(n);
        leg(c,TR,false);leg(c,UR,false);
        n=c.save();c.translate(x[HEAD],y[HEAD]);c.rotate(b.angle[HEAD]);
        b.piece(c,head);
        for(int i=0;i<2;i++)eye(c,eyes[i]);
        c.restoreToCount(n);
        if(rail>.06f||arm>.14f){
            // Keep the leading paw on the near side of the hair.
            float paw=r*.91f;
            dot(c,line,x[HL],y[HL],paw+1.7f);dot(c,coat,x[HL],y[HL],paw);
        }
    }
    void eye(Canvas c,float[] eye){
        float shut=ease(eyelids);
        float dx=pin(p[23],-1,1),dy=pin(p[24],-1,1);
        if(shut<.02f&&Math.abs(dx)+Math.abs(dy)<.06f)return;
        int save=c.save();c.translate(eye[0],eye[1]);c.rotate(8);
        float w=eye[2],h=eye[3];
        brush.setColor(face);brush.setStyle(Paint.Style.FILL);
        c.drawOval(-w-1,-h-.8f,w+1,h+1,brush);
        // The iris keeps its diameter. Both lids meet along the same arc,
        // with the top travelling farther so a blink covers the eye from above.
        float edge=.62f*shut,curve=mix(1.02f,.32f,shut)*w;
        float bend=1.84f*shut+1.30f*h*shut*(1-shut);
        float spread=h*(1-shut)*1.33f;
        path.rewind();path.moveTo(-w,edge);
        path.cubicTo(-curve,bend-spread,curve,bend-spread,w,edge);
        if(spread>.44f){
            path.cubicTo(curve,bend+spread,-curve,bend+spread,-w,edge);path.close();
            int mask=c.save();c.clipPath(path);
            brush.setColor(line);c.drawPath(path,brush);
            brush.setColor(iris);
            c.drawOval(-w+1+dx*.72f,-h*.82f+dy*.68f,w-1+dx*.72f,h*.84f+dy*.68f,brush);
            c.restoreToCount(mask);
        }
        stroke(c,line,1.04f+.51f*shut);
        c.restoreToCount(save);
    }
    boolean prop(Canvas c,String id,float t,float remaining){
        Props fx=s.props;
        float k=remaining*s.role.skin.scale,phase=ease((t-.09f)/.14f)*(1-ease((t-.86f)/.14f));
        float handX=(x[HL]+x[HR])*.5f,handY=(y[HL]+y[HR])*.5f-4;
        switch(id){
        case "gift":case "ball":case "game":
            offerX=handX;offerY=handY-3;
            if(id.equals("ball"))offerY-=15*Math.max(0,Props.wave(t*1.2f));
            if(t>.20f&&t<.959f&&s.acting.offer!=0&&remaining==1)offer=s.acting.offer;
            if(t>.06f&&t<.99f){
                if(id.equals("ball"))fx.disk(c,offerX,offerY,8*k*phase,Props.GOLD);
                else if(id.equals("game")){
                    fx.disk(c,offerX,offerY,k*10*phase,Props.LILAC);
                    fx.star(c,offerX,offerY,k*6*phase,Props.CREAM);
                }else fx.draw(c,id,offerX,offerY,k,t);
            }
            return true;
        case "book":InkBook.draw(c,this,t,remaining);return true;
        case "map":case "tea":case "photo":case "clock":case "flower":
            if(phase>.005f){
                fx.draw(c,id,handX,handY,k*.87f*phase,t);
                dot(c,line,x[HR],y[HR],r+.6f);dot(c,coat,x[HR],y[HR],r-.9f);
            }return true;
        case "bubble":
            for(int i=0;i<3;i++){
                float a=t*(1+i*.23f);if(a>=1)continue;
                fx.pen(0xff9bd5ef,1.55f);
                c.drawCircle(-41+i*16,70-47*a,6*Props.arc(a),fx.p);
            }
            return true;
        case "rest":case "sleep":case "rain":case "notes":case "dance":
            fx.draw(c,id,x[HEAD],Math.max(21,y[HEAD]-49),k*.76f,t);return true;
        default:return false;
        }
    }
    int offerHit(float px,float py){
        if(offer==0||s.acting.offer!=offer||!s.performing(SystemClock.elapsedRealtime()))return 0;
        float unit=s.getHeight()/156f;
        if(unit<=0)return 0;
        float xx=(px-s.getWidth()*.5f)/unit*(b.mirrored?-1:1),yy=py/unit;
        return Math.hypot(xx-offerX,yy-offerY)<=15?offer:0;
    }
    int hit(float xx,float yy){
        double angle=b.angle[HEAD]*RAD,dx=xx-x[HEAD],dy=yy-y[HEAD];
        float hx=(float)(dx*Math.cos(angle)+dy*Math.sin(angle));
        float hy=(float)(dy*Math.cos(angle)-dx*Math.sin(angle));
        if(head.dst.contains(hx,hy)&&b.art!=null){
            int px=(int)(head.src.left+(hx-head.dst.left)*head.src.width()/head.dst.width());
            int py=(int)(head.src.top+(hy-head.dst.top)*head.src.height()/head.dst.height());
            if(head.src.contains(px,py)&&(b.art.getPixel(px,py)>>>24)>50)return 11;
        }
        for(int j:joints)if(Math.hypot(xx-x[j+2],yy-y[j+2])<r+3.5f)return j>=TL?4:3;
        double nx=(xx-x[CHEST])/bodyW,ny=(yy-y[CHEST])/bodyH;
        if(nx*nx+ny*ny<1.25||tailSize>0&&Math.hypot(xx-x[TAIL],yy-y[TAIL])<12)return 12;
        return -2;
    }
}
