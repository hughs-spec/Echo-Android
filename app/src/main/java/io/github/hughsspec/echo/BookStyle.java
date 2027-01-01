package io.github.hughsspec.echo;

import android.graphics.*;
import org.json.JSONObject;
import static io.github.hughsspec.echo.Skeleton.*;

/** One open spread, fitted to two palm sockets. Sizes in the binding use
 * stage units. The artwork below uses a 32 by 20 spread, spine at x=0. */
final class BookStyle {
    private final float width,height,inset,line,turnAt,curl,wristRoll,depth;
    private final int cover,paper,ink,trim;
    private final String motif;
    private final boolean cloth;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape=new Path();
    private final LinearGradient gutter;

    BookStyle(JSONObject profile){
        JSONObject r=profile.optJSONObject("reading");
        if(r==null)r=new JSONObject();
        width=pin((float)r.optDouble("width",22),12,36);
        height=pin((float)r.optDouble("height",14),9,22);
        inset=pin((float)r.optDouble("palmInset",2),1,width*.25f);
        line=pin((float)r.optDouble("line",.52),.3f,1);
        turnAt=pin((float)r.optDouble("turnAt",.5),.4f,.56f);
        curl=pin((float)r.optDouble("curl",6.5),4,8);
        wristRoll=pin((float)r.optDouble("wristRoll",109),85,120);
        depth=(float)r.optDouble("forearmDepth",0);
        motif=r.optString("motif","plain");
        cloth=r.optBoolean("cloth");
        cover=Color.parseColor(r.optString("cover","#465267"));
        paper=Color.parseColor(r.optString("paper","#FFFAED"));
        ink=Color.parseColor(r.optString("ink","#374258"));
        trim=Color.parseColor(r.optString("trim","#B45F54"));
        gutter=new LinearGradient(0,0,5.2f,0,alpha(ink,64),alpha(ink,0),Shader.TileMode.CLAMP);
        p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
    }

    // Page contact, not a fixed pose index, is the clock for the two eyes.
    // Find the right corner before the finger lifts it, then follow the curl.
    static float scan(float t,float edge){
        float across=ease((t-edge+.178f)/.138f);
        float follow=ease((t-edge-.009f)/.142f);
        float next=ease((t-edge-.193f)/.106f);
        return -.69f+1.48f*across-1.50f*follow+.63f*next;
    }
    static float attention(float t){
        return ease((t-.056f)/.133f)*(1-ease((t-.765f)/.136f));
    }
    static float offering(float t){
        return ease((t-.033f)/.178f)*(1-ease((t-.326f)/.192f));
    }
    // Apply before the rig's normal interruption blend. Head follows the eyes,
    // and rises slightly as the page lifts into view. Sewn eyes stay sewn.
    void attend(float[] p,float t,boolean reading,boolean cloth){
        if(!reading){
            float watch=offering(t),lift=offering(t-.057f),offer=attention(t);
            p[14]=mix(p[14],1.25f+10.8f*lift,offer);
            p[24]=mix(p[24],.97f*watch,offer);
            p[3]*=1-.57f*lift;
            return;
        }
        float weight=attention(t),lag=scan(t-.037f,turnAt);
        float raised=Props.arc(pin((t-turnAt+.016f)/.202f,0,1));
        p[23]=mix(p[23],scan(t,turnAt),weight);
        p[24]=mix(p[24],1-.34f*raised,weight);
        p[3]=mix(p[3],lag*(cloth?5.3f:3.8f),weight);
        p[14]+=weight*(2.2f-4.4f*raised);
    }

    // No shrinking icon between empty hands. The wrists meet the covers
    // before they are visible, lift the volume, then lower it to release it.
    void pose(Skeleton b,float t){
        Fit f=b.bind.fit;
        if(!f.wrists())return;
        float grasp=ease((t-.025f)/.122f)*(1-ease((t-.86f)/.106f));
        if(grasp<=0)return;
        float open=ease((t-.137f)/.178f)*(1-ease((t-.73f)/.15f));
        float lift=ease((t-.141f)/.214f)*(1-ease((t-.689f)/.168f));
        float peel=Props.arc(pin((t-turnAt+.063f)/.194f,0,1));
        float catchPage=Props.arc(pin((t-turnAt-.084f)/.161f,0,1));
        float half=width*.5f*(.82f+.18f*open)-inset;
        for(int side=-1;side<=1;side+=2){
            int u=side<0?UL:UR,e=u+1;
            float reach=b.bind.dy[e]+f.wrist+f.palm;
            float h=b.y[CHEST]+b.bind.dy[u]+reach*(f.holdHeight+.187f*(1-lift));
            float x=b.x[CHEST]+side*half;
            float y=h+side*half*sin(b.angle[CHEST])*.72f;
            if(side>0){x-=.88f*peel;y-=1.18f*peel;}
            else{x+=.44f*catchPage;y-=.59f*catchPage;}
            // The palm target is fixed. Roll the wrist and foreshorten the
            // forearm in depth so long sleeves can settle closer to the ribs.
            float a=side*(mix(100,wristRoll,lift)+(side>0?9*peel:5*catchPage));
            float palm=f.palm*b.size[e];
            float projection=depth>0?mix(f.forearmDepth,depth,lift):f.forearmDepth;
            b.aimWrist(u,side,grasp,x+sin(a)*palm,y-cos(a)*palm,a,projection);
        }
    }

    void paint(Canvas c,Skeleton b,float t,float remaining){
        if(!volume(c,b,t,remaining))return;
        // Paint the actual grip cut-outs over the lower corners. Reusing
        // the same wrist transforms also keeps contact during interruption.
        for(Layer l:b.bind.layers)if(l.id==LL||l.id==LR)b.tip(c,l,true);
    }

    boolean volume(Canvas c,Skeleton b,float t,float remaining){
        float opacity=ease((t-.145f)/.025f)*(1-ease((t-.83f)/.03f))*remaining;
        if(opacity<=.002f)return false;
        float dx=b.x[HR]-b.x[HL],dy=b.y[HR]-b.y[HL];
        float span=(float)Math.hypot(dx,dy);
        if(dx<=0||span<width*.27f||span>width*1.26f)return false;
        int mark=c.save();
        c.translate((b.x[HL]+b.x[HR])*.5f,(b.y[HL]+b.y[HR])*.5f);
        c.rotate((float)Math.atan2(dy,dx)/RAD);
        float reveal=ease((t-.145f)/.11f)*(1-ease((t-.746f)/.114f));
        c.scale((span+2*inset)/32f,height/20f*(.71f+.29f*reveal));
        c.translate(0,-4.65f);
        if(opacity<.998f)c.saveLayerAlpha(-19,-18,19,16,Math.round(opacity*255));
        float turn=ease((t-turnAt)/.18f);
        // Bookmark emerging from under the right page.
        shape.rewind();shape.moveTo(3,8);shape.lineTo(5.1f,8);
        shape.lineTo(5.4f,13.8f);shape.lineTo(4.15f,12.65f);shape.lineTo(3.1f,14);solid(c,trim);
        for(int side=-1;side<=1;side+=2){
            int save=c.save();c.scale(side,1);
            half(c,16,1.6f,cover);
            half(c,15.35f,.69f,cloth?paper:0xffe7d8c6);
            half(c,14.94f,0,paper);
            p.setShader(gutter);p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);
            c.drawPath(shape,p);p.setShader(null);
            if(cloth)seams(c);
            // Uncover the next right page as the old one lifts. The left
            // page changes under its landing edge, not ahead of the turn.
            boolean next=side>0?turn>0:turn>=1;
            illustration(c,side,next);
            c.restoreToCount(save);
        }
        if(turn>0&&turn<1)turnPage(c,turn);
        // Contact shadows remain on the paper under the two moving grips.
        fill(alpha(ink,42));
        float center=16*span/(span+2*inset);
        for(int side=-1;side<=1;side+=2){
            float x=side*(center-.8f);
            c.drawOval(x-2.55f,4.11f,x+2.55f,6.9f,p);
        }
        c.restoreToCount(mark);
        return true;
    }

    private static int alpha(int color,int a){return (color&0xffffff)|(a<<24);}
    private void fill(int color){p.setColor(color);p.setStyle(Paint.Style.FILL);}
    private void stroke(int color,float weight){
        p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(weight);
    }
    private void solid(Canvas c,int color){shape.close();fill(color);c.drawPath(shape,p);}
    private void edge(Canvas c,int color,float weight){stroke(color,weight);c.drawPath(shape,p);}
    private void half(Canvas c,float w,float y,int color){
        shape.rewind();shape.moveTo(0,-7.8f+y);
        shape.cubicTo(4,-10.2f+y,8.7f,-10.7f+y,w-1,-9.8f+y);
        shape.quadTo(w,-9.6f+y,w,-8.5f+y);
        shape.lineTo(w,6.55f+y);shape.quadTo(w,7.55f+y,w-1,7.4f+y);
        shape.cubicTo(8,6.65f+y,4.1f,7.18f+y,0,9+y);
        solid(c,color);edge(c,ink,line);
    }
    private void seams(Canvas c){
        stroke(trim,.64f);
        for(int i=0;i<4;i++){
            float x=2.7f+i*2.76f,y=(x-8)*(x-8)*.026f;
            c.drawLine(x,y-8.6f,x+1.25f,y-8.6f,p);
            c.drawLine(x,y+5.83f,x+1.25f,y+5.83f,p);
        }
        for(int i=0;i<6;i++)c.drawLine(13.65f,i*2.2f-7,13.65f,i*2.2f-5.9f,p);
        // Cross-grain visible between the running stitch and the appliqué.
        stroke(alpha(ink,43),.28f);
        for(int i=0;i<10;i++){
            c.drawLine(2+i*1.17f,-7.4f,2+i*1.17f,5.2f,p);
            c.drawLine(1.6f,i*1.29f-6.8f,13.3f,i*1.29f-6.8f,p);
        }
    }
    private void illustration(Canvas c,int side,boolean next){
        int tint=next?cover:trim;
        int save=c.save();c.translate(7.56f,-2.6f);
        boolean picture=(side<0)!=next;
        if("patch".equals(motif)){
            if(picture){
                shape.rewind();shape.moveTo(0,4.2f);
                shape.cubicTo(-9,-1,-3,-6.9f,0,-3);
                shape.cubicTo(3,-6.9f,9,-1,0,4.2f);
            }else{
                shape.rewind();
                for(int i=0;i<10;i++){
                    float a=i*36-90,r=(i&1)==0?4.68f:2.48f;
                    if(i==0)shape.moveTo(0,-r);else shape.lineTo(cos(a)*r,sin(a)*r);
                }
            }
            solid(c,picture?tint:0xffe9a533);edge(c,ink,.44f);
            stroke(alpha(paper,220),.57f);c.drawLine(-.53f,-.54f,.53f,.54f,p);
            c.drawLine(-.53f,.54f,.53f,-.54f,p);
        }else if("score".equals(motif)){
            stroke(alpha(ink,170),.33f);
            for(int j=0;j<5;j++)c.drawLine(-5,j*1.32f-2.12f,5.4f,j*1.32f-2.45f,p);
            for(int j=0;j<3;j++){
                float x=-3.45f+j*3.35f,y=((next?1-j:j)+side)*.75f;
                fill(ink);c.drawOval(x-1,y-.73f,x+1,y+.67f,p);
                stroke(ink,.51f);c.drawLine(x+.8f,y,x+.8f,y-3.95f,p);
            }
            stroke(tint,.71f);c.drawLine(-4.4f,5.7f,.78f,5.48f,p);
        }else if("tide".equals(motif)&&picture){
            shape.rewind();shape.moveTo(-5.7f,-2);
            shape.cubicTo(-1.7f,-.2f,-2,-5.8f,2,-4.25f);
            shape.cubicTo(6,-3.7f,6,2.52f,1,2.5f);
            shape.quadTo(-1.8f,2.68f,-3.2f,-.1f);
            shape.quadTo(-6.48f,.95f,-5.7f,-2);
            solid(c,tint);edge(c,ink,.47f);fill(ink);c.drawCircle(2.7f,-1.65f,.53f,p);
            shape.rewind();shape.moveTo(-4.5f,3.6f);
            shape.quadTo(-2.2f,5.16f,0,3.6f);shape.quadTo(2.5f,5.16f,4.7f,3.6f);
            edge(c,tint,.74f);
        }else if("petal".equals(motif)&&picture){
            shape.rewind();shape.moveTo(-4.8f,5.55f);shape.quadTo(-1.8f,-1.2f,2.9f,-2.6f);
            edge(c,ink,.43f);fill(tint);c.translate(1,-1.69f);
            for(int i=0;i<5;i++){c.drawOval(-1.4f,-4.1f,1.42f,-.28f,p);c.rotate(72);}
            fill(paper);c.drawCircle(0,0,.88f,p);
            fill(ink);c.rotate(-32);c.drawOval(-5.31f,-.3f,-3.96f,2.88f,p);
        }else{
            stroke(tint,1.02f);c.drawLine(-3.95f,-3.58f,next?1.95f:.2f,-3.92f,p);
            stroke(alpha(ink,189),line);
            for(int i=0;i<4;i++){
                float y=i*1.94f-1.2f;
                c.drawLine(-4.23f,y,i==(next?1:3)?.87f:4.74f,y-.57f,p);
            }
        }
        c.restoreToCount(save);
    }
    private void turnPage(Canvas c,float t){
        float lift=Props.arc(t),w=14.94f*cos(t*180),bow=lift*lift*curl;
        // The upper corner leads. As the sheet passes edge-on, its curled
        // underside remains visible on the other side of the spine.
        shape.rewind();shape.moveTo(0,-7.8f);
        shape.cubicTo(w*.3f,-10.36f-4*lift,w*.72f,-10.53f-4*lift,w,-9.8f-4.5f*lift);
        shape.quadTo(w,-1.8f,w,7.35f-2.2f*lift);
        shape.cubicTo(w*.61f,6.6f-2*lift,w*.27f,7.08f-2*lift,0,9);
        int mark=c.save();c.translate(1.07f*lift,1.08f*lift);solid(c,alpha(ink,53));c.restoreToCount(mark);
        solid(c,paper);edge(c,ink,line);
        if(Math.abs(w)>1.25f){
            mark=c.save();c.clipPath(shape);c.scale(w/14.94f,1);c.translate(0,-3.2f*lift);
            if(cloth)seams(c);
            illustration(c,w<0?-1:1,w<0);
            c.restoreToCount(mark);
        }
        if(bow<.18f)return;
        float top=-9.8f-4.5f*lift,bottom=7.35f-2.2f*lift;
        shape.rewind();shape.moveTo(w,top);
        shape.quadTo(w-bow*.54f,top-1.25f*lift,w-bow,top+1.45f*lift);
        shape.cubicTo(w-bow*.86f,-7,w-bow*.82f,1,w-bow*.68f,bottom-.63f*lift);
        shape.quadTo(w-bow*.22f,bottom-1.37f*lift,w,bottom);
        shape.quadTo(w+bow*.44f,-1.61f,w,top);
        mark=c.save();c.translate(-lift,1.35f*lift);solid(c,alpha(ink,57));c.restoreToCount(mark);
        solid(c,paper);edge(c,ink,line);
        if(bow>2){
            mark=c.save();c.clipPath(shape);
            c.translate(w-bow,-2*lift);c.scale(bow/5,1);
            p.setStyle(Paint.Style.FILL);p.setShader(gutter);p.setColor(Color.WHITE);
            c.drawRect(0,-14,7,11,p);p.setShader(null);
            stroke(alpha(trim,174),.65f);
            for(int j=0;j<3;j++)c.drawLine(.75f,-7+j*2.1f,3.84f,-7.55f+j*2.1f,p);
            c.restoreToCount(mark);
        }
    }
}
