package io.github.hughsspec.echo;

import org.json.JSONObject;
import static io.github.hughsspec.echo.Skeleton.*;

/** Wall contact in 156-unit stage space, independent of window magnification.
 * Insets run from the near boundary to the chest, head pivot and wrist.
 * Only the pose swaps sides. Hair accessories keep their painted orientation. */
final class WallPose {
    final boolean beg,peek,mitten,sweep;
    final float bodyInset,headInset,wristInset,palmAngle,height,look,travel;
    final long period;
    final float settle,fold;
    float turnTail=1,glance,breath;

    WallPose(JSONObject fit){
        JSONObject a=fit==null?null:fit.optJSONObject("wallPose");
        if(a==null)a=new JSONObject();
        String style=a.optString("style","rest");
        beg=style.equals("beg");peek=style.equals("peek");
        mitten=a.optBoolean("mitten");sweep=a.optBoolean("sweepTail");
        bodyInset=(float)a.optDouble("bodyInset",32);
        headInset=(float)a.optDouble("headInset",22);
        wristInset=(float)a.optDouble("wristInset",7);
        palmAngle=(float)a.optDouble("palmAngle",125);
        height=(float)a.optDouble("height",0);
        look=(float)a.optDouble("look",12);
        travel=(float)a.optDouble("peek",1.4f);
        settle=pin((float)a.optDouble("settleMs",0),0,490);
        fold=pin((float)a.optDouble("fold",0),0,1);
        period=Math.max(6000,a.optLong("peekMs",16000));
    }

    void prepare(Skeleton b,float rail,int side,boolean against){
        // Tuck a tail behind the skirt, then fan it out towards the room.
        // Project around its own root rather than flipping the whole costume.
        turnTail=sweep&&side>0?cos(180*ease(rail)):1;
        if(rail<=0)return;
        long time=Math.max(0,b.last-b.modeSince);
        float at=(time%period)/(float)period;
        glance=ease((at-.346f)/.052f)*(1-ease((at-.438f)/.084f));
        breath=Props.wave((time%4170)/4170f);
        float f=ease(rail);
        b.p[13]=mix(b.p[13],-side*(look+glance*4+breath*1.2f),f);
        b.p[23]=mix(b.p[23],-side*(.48f+glance*.47f),f*(beg?.55f:1));
        // Keep the stitched mitten closed throughout entry, including the
        // instant when the base clip would have unfolded its downward thumb.
        if(mitten&&against)b.p[side<0?19:20]=0;
    }

    void pose(Skeleton b,int side,float rail,boolean hungry){
        float f=ease(rail);
        float half=b.s.getWidth()*78f/Math.max(1,b.s.getHeight());
        float dock=side*Math.max(0,half-bodyInset);
        float drift=(dock-b.x[CHEST])*f;
        for(int i=0;i<b.x.length;i++){
            b.x[i]+=drift;
            b.endX[i]+=drift;
        }
        if(sweep){
            b.x[TAIL]=b.x[ROOT]+(b.x[TAIL]-b.x[ROOT])*turnTail;
            b.angle[TAIL]*=turnTail;
        }

        // Counterbalance the supporting shoulder. Keep the widest locks
        // inside the frame, including the separate back-hair swing.
        float safe=Math.max(0,half-headInset);
        float head=side*b.x[HEAD],room=side*b.x[CHEST];
        float close=Math.min(safe,room+(beg||peek?0:2.3f));
        float lean=close-travel*glance-.49f*(breath+1);
        b.x[HEAD]=side*Math.min(safe,mix(head,lean,f));
        float nod=peek?4.8f:beg?2.3f:1.65f;
        float tilt=-side*(nod+1.5f*breath+2.7f*glance);
        b.angle[HEAD]=mix(b.angle[HEAD],tilt,f*(peek?.92f:.75f));
        b.y[HEAD]-=f*(peek?1.55f:beg?.93f:.38f)*glance;

        int arm=side<0?UL:UR;
        // Fix the wrist in world space. The palm width belongs to the
        // costume, so fingers just touch the edge without crossing it.
        float targetX=side*(half-wristInset);
        float targetY=b.y[arm]+height+breath*(beg?.72f:.32f)-glance*.66f;
        if(settle>0){
            // Travel on an arc out from the skirt. Preserve both bone lengths
            // by solving at the moving wrist before contact.
            float u=ease((rail-.035f)/.86f);
            float arc=4*u*(1-u);
            float margin=wristInset+arc*2.5f;
            targetX=side*Math.min(half-margin,side*mix(b.endX[arm+1],targetX,u)-arc*3.0f);
            targetY=mix(b.endY[arm+1],targetY,u)-arc*1.8f;
        }
        float span=b.bind.dy[arm+1]+b.bind.fit.wrist;
        float dx=targetX-b.x[arm],dy=targetY-b.y[arm];
        float dist=(float)Math.hypot(dx,dy);
        // Shift the shoulder under its sleeve before straightening the arm.
        if(dist>span*.94f){
            float extra=Math.min(2.6f,dist-span*.94f);
            b.x[arm]+=side*extra*f;
        }
        float contact=settle>0?ease(rail*2.15f):f;
        float roll=settle>0?mix(b.angle[arm+2],-side*palmAngle,ease((rail-.17f)/.81f)):-side*palmAngle;
        reach(b,arm,-side,contact,targetX,targetY,roll,.96f);

        int free=side<0?UR:UL;
        float cx=b.x[CHEST],y=b.y[free];
        if(beg&&hungry){
            // Ask with one hand curled under the chin, the other on the edge.
            reach(b,free,-side,f,cx-side*8.3f,y+6+breath*.81f-glance*1.25f,
                    -side*(135+3*breath),.89f);
        }else if(peek){
            // The soft fist nestles against the opposite cheek while peeking.
            reach(b,free,-side,f,cx-side*(11.5f+glance),y+5.5f-glance,
                    -side*(156+5*glance),.91f);
        }else if(!beg){
            // Keep the free hand lightly folded over the skirt seam.
            float tuck=fold*glance;
            float w=fold>0?ease((rail-.15f)/.85f):f;
            reach(b,free,-side,w,cx-side*(4.4f+breath*.58f+2.4f*tuck),y+24.5f+.34f*breath-12*tuck,
                    -side*(31+78*tuck),.74f);
        }
    }

    private static void reach(Skeleton b,int arm,int bend,float weight,float x,float y,float angle,float depth){
        float span=b.bind.dy[arm+1]+b.bind.fit.wrist;
        float dx=x-b.x[arm],dy=y-b.y[arm];
        float ratio=Math.min(1,span*.995f/Math.max(.01f,(float)Math.hypot(dx,dy)));
        b.aimWrist(arm,bend,weight,b.x[arm]+dx*ratio,b.y[arm]+dy*ratio,angle,depth);
    }
}
