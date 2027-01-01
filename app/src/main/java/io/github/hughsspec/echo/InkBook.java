package io.github.hughsspec.echo;

import android.graphics.Canvas;
import android.graphics.Path;
import static io.github.hughsspec.echo.Skeleton.*;

/** Inked comic spread in the coordinate frame of the two front paws.
 * All paths and brushes are scratch objects owned by the quadruped. */
final class InkBook {
    static final float TURN=.485f;
    private static final int JACKET=0xffed739e,PAPER=0xfffff8ef,SHADOW=0xfff1c1cc,
            PAD=0xfff587ae,BLUSH=0xffffe2e9,LILAC=0xffb192d0;

    static void draw(Canvas c,Quadruped q,float t,float remaining){
        float alpha=ease((t-.138f)/.072f)*(1-ease((t-.78f)/.094f))*remaining;
        if(alpha<=.003f)return;
        float dx=q.x[HR]-q.x[HL],dy=q.y[HR]-q.y[HL];
        float span=(float)Math.hypot(dx,dy);
        if(dx<=0||span<11)return;
        int save=c.save();
        c.translate((q.x[HL]+q.x[HR])*.5f,(q.y[HL]+q.y[HR])*.5f);
        c.rotate((float)Math.atan2(dy,dx)/RAD);
        // Width comes from the paw sockets even while they approach the body.
        // A narrow spread tilts away from the camera, retaining its full height.
        float sx=pin(span/28f,.68f,1.21f);
        c.scale(sx,1);
        if(alpha<.998f)c.saveLayerAlpha(-21,-25,21,11,Math.round(255*alpha));
        float turn=ease((t-TURN)/.193f);
        Path a=q.path;
        cover(a);q.fill(c,JACKET);q.stroke(c,q.line,1.46f);
        for(int side=-1;side<=1;side+=2){
            int mark=c.save();c.scale(side,1);
            a.rewind();a.moveTo(0,4.6f);a.quadTo(7.5f,1.8f,15.54f,3.55f);
            a.lineTo(15.44f,-13);a.lineTo(0,-12);a.close();
            q.fill(c,SHADOW);q.stroke(c,q.line,.72f);
            leaf(c,q,15.12f,0);
            panel(c,q,side<0,side<0?turn>=1:turn>0);
            c.restoreToCount(mark);
        }
        if(turn>0&&turn<1){
            float x=15.12f*cos(turn*180),arc=Props.arc(turn);
            leaf(c,q,x,arc);
            if(Math.abs(x)>1.1f){
                int mark=c.save();c.clipPath(a);c.scale(x/15.12f,1);c.translate(0,-3.7f*arc);
                panel(c,q,x<0,x<0);
                c.restoreToCount(mark);
            }
        }
        // The legs are already painted. Only the part overlapping paper
        // needs inking again, so there is no outlined ball around a wrist.
        cover(a);c.clipPath(a);
        for(int side=-1;side<=1;side+=2){
            int mark=c.save();c.scale(side,1);
            c.translate(span*.5f/sx,0);
            c.scale(1/sx,1);
            float radius=q.r*(side<0?.88f:.96f);
            float lift=side>0?Props.arc(pin((t-.45f)/.157f,0,1)):0;
            a.rewind();a.moveTo(4.6f,-radius*.74f);
            a.cubicTo(-1,-radius*1.25f-lift,-radius,-radius-lift,-radius,-.6f-lift);
            a.cubicTo(-radius,radius*.93f,1.3f,radius*1.39f,5.9f,radius*.47f);
            q.fill(c,side<0?q.shade:q.coat);q.stroke(c,q.line,1.57f);
            c.restoreToCount(mark);
        }
        c.restoreToCount(save);
    }

    private static void cover(Path a){
        a.rewind();a.moveTo(0,-12);
        a.quadTo(-7.7f,-16.44f,-16.68f,-14.31f);a.lineTo(-17,3.54f);
        a.quadTo(-17.1f,5.3f,-15.73f,5.13f);
        a.quadTo(-6.81f,4.08f,0,6.43f);
        a.quadTo(6.42f,4.17f,15.6f,5.33f);a.quadTo(17.3f,5.51f,17,3.46f);
        a.lineTo(16.76f,-14.42f);a.quadTo(8.17f,-16.78f,0,-12);a.close();
    }

    private static void leaf(Canvas c,Quadruped q,float x,float lift){
        Path a=q.path;
        a.rewind();a.moveTo(0,-13.55f);
        a.cubicTo(x*.35f+3*lift,-16.31f-4.6f*lift,x*.75f+lift,-16.61f-5.7f*lift,x,-15.63f-4.44f*lift);
        a.quadTo(x-1.76f*lift,-6.64f,x,2-2.4f*lift);
        a.cubicTo(x*.61f+2*lift,.88f-2.3f*lift,x*.23f+2*lift,1.4f-1.6f*lift,0,3.15f);a.close();
        q.fill(c,PAPER);q.stroke(c,q.line,1.07f);
    }

    private static void panel(Canvas c,Quadruped q,boolean left,boolean next){
        int n=c.save();c.translate(7.72f,-8.25f);
        Path a=q.path;
        if(left!=next){
            // Pink paw print with halftone ink in the corners.
            q.dot(c,BLUSH,0,-.32f,5.42f);
            a.rewind();a.moveTo(-3.78f,2.13f);a.quadTo(-3.83f,.81f,-2.13f,-.29f);
            a.quadTo(.21f,-3.68f,2.39f,-.38f);a.quadTo(4.68f,.98f,3.38f,2.9f);
            a.quadTo(2.64f,3.71f,0,3.13f);a.quadTo(-3.3f,4.1f,-3.78f,2.13f);a.close();
            q.fill(c,PAD);q.stroke(c,q.line,.71f);
            for(int i=-1;i<=1;i++){
                float y=i==0?-4.07f:-2.67f;
                q.dot(c,q.line,i*3.42f,y,1.71f);q.dot(c,PAD,i*3.42f,y,1.12f);
            }
            for(int i=0;i<3;i++)q.dot(c,JACKET,5.64f-i*.97f,-5.26f+(i&1)*.9f,.36f);
        }else{
            a.rewind();a.moveTo(-5.82f,-4.43f);a.lineTo(5.81f,-5.54f);
            a.lineTo(5.58f,2.44f);a.lineTo(-5.64f,4.46f);a.close();
            q.fill(c,next?BLUSH:0xffeee4fc);q.stroke(c,q.line,.83f);
            a.rewind();a.moveTo(-.16f,2);
            a.cubicTo(-7.8f,-1.8f,-2.3f,-5.78f,0,-2.63f);
            a.cubicTo(3,-6.29f,7,-2.18f,-.16f,2);a.close();
            q.fill(c,next?LILAC:JACKET);q.stroke(c,q.line,.77f);
            a.rewind();a.moveTo(-4.41f,-2.44f);a.lineTo(-3.67f,-1.77f);
            a.moveTo(4.7f,-3.67f);a.lineTo(4.05f,-2.56f);q.stroke(c,q.line,.62f);
        }
        a.rewind();a.moveTo(-5.46f,5.94f);a.lineTo(.68f,5.27f);
        a.moveTo(-5.33f,7.5f);a.lineTo(-2.17f,7.04f);q.stroke(c,q.line,.77f);
        c.restoreToCount(n);
    }
}
