package io.github.hughsspec.echo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

// Frost is sampled only from our static wallpaper. No screen capture,
// continuous blur pass or animation loop is required.
final class Glass extends Drawable {
    static Bitmap paper,frost;
    final View v;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final int[] pos=new int[2],parent=new int[2];
    final float radius,unit;
    final int kind;
    Glass(View owner,int round,int style){
        v=owner;unit=owner.getResources().getDisplayMetrics().density;radius=unit*round;kind=style;
        if(paper==null){
            paper=Bitmap.createBitmap(720,1560,Bitmap.Config.ARGB_8888);
            Canvas bg=new Canvas(paper);
            Paint tint=new Paint(Paint.ANTI_ALIAS_FLAG);
            tint.setShader(new LinearGradient(0,0,720,1560,new int[]{
                0xffdbeaff,0xfff2f3ff,0xffe7ddff,0xffd6f2fc
            },null,Shader.TileMode.CLAMP));
            bg.drawPaint(tint);
            tint.setShader(new RadialGradient(600,420,580,0x99fff1e3,0x00fff1e3,Shader.TileMode.CLAMP));
            bg.drawPaint(tint);
            tint.setStyle(Paint.Style.STROKE);
            for(int j=0;j<4;j++){
                float h=26f*j;
                tint.setStrokeWidth(j==0?3:11);
                tint.setShader(new LinearGradient(0,470+h,680,1130+h,0x80ffffff,0x126453d2,Shader.TileMode.CLAMP));
                Path arc=new Path();
                arc.moveTo(-80,480+h);
                arc.cubicTo(460,150+h,950,900+h,110,1150+h);
                bg.drawPath(arc,tint);
            }
            Bitmap mid=Bitmap.createScaledBitmap(paper,426,923,true);
            Bitmap thumb=Bitmap.createScaledBitmap(mid,213,462,true);
            frost=blur(thumb);mid.recycle();thumb.recycle();
        }
    }
    static Bitmap blur(Bitmap source){
        int w=source.getWidth(),h=source.getHeight();int[] a=new int[w*h],b=new int[w*h];
        source.getPixels(a,0,w,0,0,w,h);
        for(int pass=0;pass<4;pass++){
            boolean vert=(pass%2)!=0;int inner=vert?h:w,outer=vert?w:h,step=vert?w:1;
            for(int line=0;line<outer;line++){
                int start=vert?line:line*w,red=0,green=0,blue=0;
                for(int i=-7;i<inner;i++){
                    int next=a[start+step*Math.min(inner-1,i+7)];
                    red+=(next>>16)&255;green+=(next>>8)&255;blue+=next&255;
                    if(i==-7){red*=8;green*=8;blue*=8;}
                    if(i<0)continue;
                    b[start+step*i]=0xff000000|((red/15)<<16)|((green/15)<<8)|(blue/15);
                    int prev=a[start+step*Math.max(0,i-7)];
                    red-=(prev>>16)&255;green-=(prev>>8)&255;blue-=prev&255;
                }
            }
            int[] tmp=a;a=b;b=tmp;
        }
        return Bitmap.createBitmap(a,w,h,Bitmap.Config.ARGB_8888);
    }
    static void put(View view,int radius,int kind){
        view.setBackground(new Glass(view,radius,kind));
    }
    void sample(Canvas c,Bitmap b,RectF clip,float round){
        Main a=(Main)v.getContext();View root=a.root;
        int w=Math.max(root.getWidth(),1),h=Math.max(root.getHeight(),1);
        v.getLocationInWindow(pos);root.getLocationInWindow(parent);
        float dx=parent[0]-pos[0],dy=parent[1]-pos[1];
        BitmapShader texture=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        Matrix matrix=new Matrix();
        if(w>h){
            matrix.setRotate(90);matrix.postTranslate(b.getHeight(),0);
            matrix.postScale(w/(float)b.getHeight(),h/(float)b.getWidth());
        }else matrix.setScale(w/(float)b.getWidth(),h/(float)b.getHeight());
        matrix.postTranslate(dx,dy);
        if(kind!=0)matrix.postScale(1.045f,1.055f,clip.centerX(),clip.centerY());
        texture.setLocalMatrix(matrix);paint.setShader(texture);c.drawRoundRect(clip,round,round,paint);paint.setShader(null);
    }
    public void draw(Canvas c){
        RectF box=new RectF(getBounds());if(box.isEmpty())return;
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);
        if(kind==0){sample(c,paper,box,0);return;}
        float r=Math.min(radius,Math.min(box.width(),box.height())/2);
        box.inset(unit*.95f,unit*.95f);
        if(kind==1||kind==2)sample(c,frost,box,r);
        int[] fill=kind==3?new int[]{0xffa499fb,0xff816be9,0xff7261d6}:
                   kind==4?new int[]{0xefffffff,0xc6fcfbff,0xe6faf6ff}:
                   kind==2?new int[]{0xdeffffff,0x92ffffff,0xc2f9f7ff}:
                   new int[]{0x9bffffff,0x5cfefeff,0x87fcfbff};
        paint.setShader(new LinearGradient(0,0,box.width()*.20f,box.height(),fill,null,Shader.TileMode.CLAMP));
        c.drawRoundRect(box,r,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(unit*1.35f);
        paint.setShader(new LinearGradient(0,0,box.width()*.5f,box.height(),
            new int[]{0xffffffff,0x53ffffff,0xfaffffff,0x49ab9ddc,0xd5ffffff},new float[]{0,.34f,.55f,.86f,1},Shader.TileMode.CLAMP));
        c.drawRoundRect(box,r,r,paint);paint.setShader(null);paint.setStrokeWidth(.8f*unit);
        box.inset(unit*1.4f,unit*1.4f);paint.setColor(0x66ffffff);c.drawRoundRect(box,r-unit,r-unit,paint);
        paint.setColor(Color.WHITE);
    }
    public void setAlpha(int n){}
    public void setColorFilter(ColorFilter f){}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    public void getOutline(Outline o){o.setRoundRect(getBounds(),radius);o.setAlpha(.18f);}
}
