package io.github.hughsspec.echo;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import java.io.*;
import java.util.HashSet;
import org.json.JSONObject;

/** The settings viewport can change while the floating pet moves between sides. */
final class CastPicker extends ViewGroup {
    interface Choose {void select(Roles.Role role);}
    final Button[] choices;
    final Main host;
    final int gap;
    int columns,cell,rowHeight;
    private final HashSet<String> missing=new HashSet<>();
    private final LruCache<String,Bitmap> images=new LruCache<String,Bitmap>(1024*1024){
        protected int sizeOf(String file,Bitmap image){return image.getAllocationByteCount();}
    };

    CastPicker(Main a,Choose change){
        super(a);host=a;gap=a.dp(8);
        Roles.Role[] roles=Roles.all(a);choices=new Button[roles.length];
        for(int i=0;i<roles.length;i++){
            Roles.Role role=roles[i];
            Button b=choices[i]=new Tile(a,role);
            b.setTag(role);b.setOnClickListener(v->change.select(role));
            addView(b,new LayoutParams(-1,-2));
        }
    }
    float sp(int size){return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,size,getResources().getDisplayMetrics());}
    static int divideUp(int count,int per){return (count+per-1)/per;}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec),n=choices.length;
        int minCell=Math.max(host.dp(80),Math.round(6*sp(12))+host.dp(8));
        int fit=Math.max(1,(width+gap)/(minCell+gap));
        int rows=Math.max(1,divideUp(n,fit));
        columns=Math.max(1,divideUp(n,rows));
        cell=Math.min(host.dp(160),Math.max(1,(width-(columns-1)*gap)/columns));
        int exact=MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY);
        rowHeight=host.dp(82);
        for(Button b:choices){
            float natural=b.getPaint().measureText(b.getText().toString());
            float scale=(cell-b.getPaddingLeft()-b.getPaddingRight()-1)/Math.max(1f,natural);
            float size=Math.max(sp(12),Math.min(sp(14),(float)Math.floor(b.getTextSize()*scale)));
            if(Math.abs(size-b.getTextSize())>.25f)b.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
            b.measure(exact,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            rowHeight=Math.max(rowHeight,b.getMeasuredHeight());
        }
        for(Button b:choices)b.measure(exact,MeasureSpec.makeMeasureSpec(rowHeight,MeasureSpec.EXACTLY));
        setMeasuredDimension(width,resolveSize(n==0?0:rows*(rowHeight+gap)+gap,heightSpec));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        for(int i=0;i<choices.length;i++){
            int row=i/columns,count=Math.min(columns,choices.length-row*columns);
            int col=getLayoutDirection()==LAYOUT_DIRECTION_RTL?count-1-i%columns:i%columns;
            int x=(getWidth()-count*cell-(count-1)*gap)/2+col*(cell+gap);
            int y=gap+row*(rowHeight+gap);
            choices[i].layout(x,y,x+cell,y+rowHeight);
        }
    }
    static int tint(int color,float amount){
        float white=255*(1-amount);
        return Color.rgb(Math.round(white+Color.red(color)*amount),Math.round(white+Color.green(color)*amount),
            Math.round(white+Color.blue(color)*amount));
    }
    static JSONObject profile(Roles.Role role,boolean ja){
        JSONObject profiles=role.art.optJSONObject("profile");
        return profiles==null?null:profiles.optJSONObject(ja?"ja":"zh");
    }
    static String displayName(Roles.Role role,boolean ja){
        JSONObject info=profile(role,ja);
        String name=info==null?"":info.optString("name").trim();
        return name.isEmpty()?role.name:name;
    }
    static int shade(Roles.Role role,String key,int fallback){
        String hex=role.art.optString(key);
        if(hex.length()==7&&hex.charAt(0)=='#')try{return Color.parseColor(hex);}catch(IllegalArgumentException ignored){}
        return fallback;
    }
    // Only bundled, bounded thumbnails are eligible. The settings screen never
    // instantiates a Sprite, requests a network image or decodes a pose atlas.
    private Bitmap image(String file){
        Bitmap hit=images.get(file);if(hit!=null)return hit;
        if(missing.contains(file))return null;
        if(file.length()<=144&&!file.contains("..")&&file.matches("[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*[.](?:webp|png)")){
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inScaled=false;opts.inJustDecodeBounds=true;
            try{
                try(InputStream in=host.getAssets().open(file)){BitmapFactory.decodeStream(in,null,opts);}
                int side=Math.max(opts.outWidth,opts.outHeight);
                if(opts.outWidth>0&&opts.outHeight>0&&side<=512){
                    opts.inJustDecodeBounds=false;opts.inSampleSize=1;
                    while(side/opts.inSampleSize>192||side/(2*opts.inSampleSize)>=host.dp(72))opts.inSampleSize*=2;
                    try(InputStream in=host.getAssets().open(file)){hit=BitmapFactory.decodeStream(in,null,opts);}
                    if(hit!=null){images.put(file,hit);return hit;}
                }
            }catch(IOException ignored){}
        }
        missing.add(file);return null;
    }
    @Override protected void onDetachedFromWindow(){images.evictAll();super.onDetachedFromWindow();}
    final class Face extends Drawable {
        final String file,initial;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final int accent,ink;
        final RectF dest=new RectF();
        final Path silhouette=new Path();
        Face(Roles.Role role){
            file=role.art.optString("thumbnail","cast/"+role.style+"-idle.webp");
            String name=displayName(role,Lang.ja(host)).trim();
            initial=name.isEmpty()?"?":name.substring(0,name.offsetByCodePoints(0,1));
            accent=shade(role,"primary",host.blue);ink=shade(role,"ink",host.ink);
            int side=host.dp(52);
            setBounds(0,0,side,side);
            float top=side*.18f,base=side*.46f;
            silhouette.addRoundRect(0,0,side,side,new float[]{top,top,top,top,base,base,base,base},Path.Direction.CW);
        }
        @Override public void draw(Canvas c){
            Rect box=getBounds();float x=box.exactCenterX(),y=box.exactCenterY();
            paint.setColor(tint(accent,.18f));c.drawCircle(x,y,box.width()*.48f,paint);
            Bitmap pic=image(file);
            if(pic!=null){
                float scale=box.width()/(float)Math.max(pic.getWidth(),pic.getHeight());
                float dx=pic.getWidth()*scale/2,dy=pic.getHeight()*scale/2;
                dest.set(x-dx,y-dy,x+dx,y+dy);paint.setColor(Color.WHITE);
                c.save();c.translate(box.left,box.top);c.clipPath(silhouette);c.translate(-box.left,-box.top);
                c.drawBitmap(pic,null,dest,paint);c.restore();
            }else{
                paint.setColor(ink);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(box.height()*.44f);
                paint.setTextAlign(Paint.Align.CENTER);c.drawText(initial,x,y-(paint.ascent()+paint.descent())/2,paint);
            }
        }
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void setAlpha(int a){paint.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
    }
    final class Tile extends Button {
        final Paint mark=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path tick=new Path();
        Tile(Main a,Roles.Role role){
            super(a);
            setAllCaps(false);setText(displayName(role,Lang.ja(a)));setTextSize(14);setTypeface(Typeface.DEFAULT_BOLD);
            setMinWidth(0);setMinimumWidth(0);setMinHeight(0);setMinimumHeight(0);
            setSingleLine(false);setMaxLines(2);setEllipsize(TextUtils.TruncateAt.END);
            setIncludeFontPadding(false);setGravity(Gravity.CENTER);
            setStateListAnimator(null);setBackgroundTintList(null);
            int primary=shade(role,"primary",a.blue),paper=shade(role,"paper",0xfff1efff);
            StateListDrawable bg=new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed},surface(tint(primary,.2f),0xff8171dd,true));
            bg.addState(new int[]{android.R.attr.state_selected},surface(tint(primary,.16f),0xff7664df,true));
            bg.addState(new int[]{android.R.attr.state_focused},surface(paper,a.blue,true));
            bg.addState(new int[0],surface(tint(paper,.76f),0xd9ffffff,false));
            setBackground(bg);
            setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_selected},{}},new int[]{a.blue,a.ink}));
            setPadding(a.dp(3),a.dp(8),a.dp(3),a.dp(8));
            setCompoundDrawables(null,new Face(role),null,null);setCompoundDrawablePadding(a.dp(3));
            mark.setStrokeCap(Paint.Cap.ROUND);mark.setStrokeJoin(Paint.Join.ROUND);
            tick.moveTo(-a.dp(3),0);tick.lineTo(-a.dp(1),a.dp(2));tick.lineTo(a.dp(3),-a.dp(2));
        }
        private GradientDrawable surface(int top,int rim,boolean active){
            GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top,active?0xfff9f8ff:0xbfffffff});
            d.setCornerRadius(host.dp(18));d.setStroke(host.dp(active?2:1),rim);return d;
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            if(!isSelected())return;
            c.save();c.translate(getLayoutDirection()==LAYOUT_DIRECTION_RTL?host.dp(12):getWidth()-host.dp(12),host.dp(12));
            mark.setColor(0xff6956d6);mark.setStyle(Paint.Style.FILL);
            c.drawCircle(0,0,host.dp(7),mark);
            mark.setColor(Color.WHITE);mark.setStrokeWidth(host.dp(2));mark.setStyle(Paint.Style.STROKE);
            c.drawPath(tick,mark);c.restore();
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
            super.onInitializeAccessibilityNodeInfo(info);info.setCheckable(true);info.setChecked(isSelected());
        }
    }
}
