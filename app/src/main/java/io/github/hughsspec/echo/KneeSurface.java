package io.github.hughsspec.echo;

import android.graphics.*;
import org.json.*;
import static io.github.hughsspec.echo.Skeleton.*;

// Both pieces follow the same blended bone transform near the joint.
// Calibration is per atlas, in rest-pose coordinates, not per animation.
final class KneeSurface {
    final Strip upper,lower;

    static KneeSurface create(Bind b,Bitmap atlas){
        Fit f=b.fit;
        if(!f.ankles() || f.leg==null || f.kneeSpec==null) return null;
        try{return new KneeSurface(b,atlas);}
        catch(JSONException|IllegalArgumentException badProfile){return null;}
    }
    private KneeSurface(Bind b,Bitmap atlas)throws JSONException{
        Fit f=b.fit;
        JSONObject k=f.kneeSpec;
        float fade=(float)k.getDouble("fade"),bend=(float)k.getDouble("blend");
        if(!(fade>0 && bend>=fade && bend<Math.min(b.dy[SL],f.ankle)))throw new IllegalArgumentException();
        upper=new Strip(atlas,f.leg,k.getInt("thighPivot"),-b.dy[SL],fade,bend,k.getJSONArray("thighWidth"));
        lower=new Strip(atlas,f.calf,k.getInt("calfPivot"),f.ankle,fade,bend,k.getJSONArray("calfWidth"));
    }

    static final class Strip {
        final Bitmap tile;
        final int rows;
        final float[] local,vertices;

        Strip(Bitmap atlas,Part part,int pivot,float far,float fade,float bend,JSONArray widths)throws JSONException{
            Rect r=part.src;
            float k=part.dst.width()/r.width();
            float y0=r.top-part.dst.top/k;
            // Keep the hip and ankle sockets fixed when the knee highlight moves.
            float behind=far<0?y0:y0+far/k;
            float step=far/(behind-pivot);
            if(!(step>0 && pivot>r.top && pivot<r.bottom && widths.length()>=2))throw new IllegalArgumentException();
            int top=far<0?r.top:(int)Math.floor(pivot-fade/step-2);
            int end=far<0?(int)Math.ceil(pivot+fade/step+2):r.bottom;
            if(top<r.top||end>r.bottom)throw new IllegalArgumentException();
            tile=Bitmap.createBitmap(r.width(),end-top,Bitmap.Config.ARGB_8888);
            Canvas surface=new Canvas(tile);
            surface.drawBitmap(atlas,new Rect(r.left,top,r.right,end),new Rect(0,0,r.width(),end-top),null);
            {
                // Feather each edge independently, leaving the other layer opaque.
                // A hard cut on the back layer peeks out when the knee flexes.
                Paint mask=new Paint();
                float center=pivot-top;
                mask.setShader(far<0
                        ?new LinearGradient(0,center,0,center+fade/step,Color.WHITE,Color.TRANSPARENT,Shader.TileMode.CLAMP)
                        :new LinearGradient(0,center-fade/step,0,center,Color.TRANSPARENT,Color.WHITE,Shader.TileMode.CLAMP));
                mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
                surface.drawRect(0,0,tile.getWidth(),tile.getHeight(),mask);
            }
            tile.setHasMipMap(true);
            rows=Math.max(12,(int)Math.ceil((end-top)*step*1.6f));
            local=new float[4*(rows+1)];
            vertices=new float[local.length];
            for(int row=0;row<=rows;row++){
                float h=(top-pivot+(end-top)*row/(float)rows)*step;
                float width=widthAt(widths,h);
                int at=4*row;
                local[at]=part.dst.left*width;
                local[at+1]=part.dst.right*width;
                local[at+2]=h;
                local[at+3]=ease((h+bend)/(2*bend));
            }
        }
        private static float widthAt(JSONArray widths,float h)throws JSONException{
            JSONArray a=widths.getJSONArray(0);
            float start=(float)a.getDouble(0),value=(float)a.getDouble(1);
            if(h<=start)return value;
            for(int i=1;i<widths.length();i++){
                a=widths.getJSONArray(i);
                float end=(float)a.getDouble(0),next=(float)a.getDouble(1);
                if(!(end>start&&value>0&&next>0))throw new IllegalArgumentException();
                if(h<=end)return mix(value,next,(h-start)/(end-start));
                start=end;value=next;
            }
            return value;
        }
    }

    void draw(Canvas c,Skeleton s,Layer item,boolean shin){
        int joint=shin?item.id:item.id+1;
        int hip=joint-1;
        float ca=cos(s.angle[hip]),sa=sin(s.angle[hip]);
        float cb=cos(s.angle[joint]),sb=sin(s.angle[joint]);
        float ea=s.extent[hip],eb=s.extent[joint];
        Strip strip=shin?lower:upper;
        float[] p=strip.local,v=strip.vertices;
        for(int i=0;i<p.length;i+=4){
            float y=p[i+2],w=p[i+3],u=item.flip?-1:1;
            float cx=s.x[joint]-y*mix(sa*ea,sb*eb,w);
            float cy=s.y[joint]+y*mix(ca*ea,cb*eb,w);
            float dx=mix(ca,cb,w)*u,dy=mix(sa,sb,w)*u;
            v[i]=cx+p[i]*dx;v[i+1]=cy+p[i]*dy;
            v[i+2]=cx+p[i+1]*dx;v[i+3]=cy+p[i+1]*dy;
        }
        c.drawBitmapMesh(strip.tile,1,strip.rows,v,0,null,0,s.s.paint);
    }
}
