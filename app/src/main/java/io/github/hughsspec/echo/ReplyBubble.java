package io.github.hughsspec.echo;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.util.regex.Pattern;

/** A single, dismissible preview. The journal keeps the unmodified answer. */
final class ReplyBubble extends TextView {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit;
    private boolean narrow;
    private static final Pattern SOURCES=Pattern.compile(
        "(?im)(?:^|(?<=[。！？]))[ \\t]*(?:出典|情報源|参照元|引用元|参考情報|ソース|资料来源|参考来源|来源|sources?)\\s*[:：]");
    private static final Pattern URL=Pattern.compile(
        "(?i)https?://[^\\s，。；、！？（）【】]*|(?:[a-z0-9-]{1,63}\\.)+[a-z]{2,24}(?![a-z0-9-])(?:/[^\\s，。；、！？（）【】]*)?");

    ReplyBubble(FloatPet owner){
        super(owner);
        unit=getResources().getDisplayMetrics().density;
        setTextSize(15);setTextColor(0xff302d50);setLineSpacing(owner.dp(2),1);
        setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        setMinHeight(owner.dp(48));setMinWidth(owner.dp(60));
        if(android.os.Build.VERSION.SDK_INT>=29)setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
        setEllipsize(TextUtils.TruncateAt.END);
        setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xfaffffff,0xf1f0f5ff,0xf3ebe6ff});
        glass.setCornerRadius(unit*18);glass.setStroke(owner.dp(1),0xe6ffffff);
        setBackground(glass);
        setOnClickListener(v->owner.clear());
        setClickable(false);setVisibility(GONE);
    }
    void fit(FloatPet owner){
        narrow=owner.rail!=0&&Math.abs(owner.rail)<owner.dp(155);
        int padding=owner.dp(narrow?6:14);
        // In a narrow settings lane the close mark gets its own row, leaving
        // enough width for both recording instructions at normal font scale.
        setPadding(padding,owner.dp(narrow?24:10),narrow?padding:owner.dp(36),owner.dp(narrow?7:10));
        setMaxWidth(owner.rail!=0?Math.abs(owner.rail)-owner.dp(8):
            Math.min(owner.dp(246),Math.max(owner.dp(120),owner.width-owner.dp(18))));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float x=getWidth()-(narrow?15:19)*unit,y=(narrow?14:20)*unit,d=3.6f*unit;
        pen.setStyle(Paint.Style.FILL);pen.setColor(isPressed()?0x447263d6:0x1f7263d6);
        c.drawCircle(x,y,(narrow?9:10)*unit,pen);
        pen.setColor(0xff5f559b);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(1.65f*unit);
        c.drawLine(x-d,y-d,x+d,y+d,pen);c.drawLine(x-d,y+d,x+d,y-d,pen);
    }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);
        if(!isClickable())return;
        info.setDismissable(true);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS);
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,Lang.ja(getContext())?"吹き出しを閉じる":"关闭气泡"));
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args){
        if(action==AccessibilityNodeInfo.ACTION_DISMISS&&isClickable())return performClick();
        return super.performAccessibilityAction(action,args);
    }
    int timeout(){
        int base=Math.min(5000,Math.max(3000,2600+getText().length()*90));
        if(Build.VERSION.SDK_INT<29)return base;
        AccessibilityManager manager=getContext().getSystemService(AccessibilityManager.class);
        return manager.getRecommendedTimeoutMillis(base,AccessibilityManager.FLAG_CONTENT_TEXT|
            AccessibilityManager.FLAG_CONTENT_CONTROLS);
    }
    static String preview(String message){return preview(message,false);}
    static String preview(String message,boolean japanese){
        java.util.regex.Matcher sources=SOURCES.matcher(message);
        if(sources.find())message=message.substring(0,sources.start());
        String clean=URL.matcher(message).replaceAll("").trim();
        if(clean.isEmpty())return japanese?"詳細は会話履歴で確認できます。":"详情请看对话记录。";
        if(clean.codePointCount(0,clean.length())<=32)return clean;
        int end=clean.offsetByCodePoints(0,31),clause=-1;
        for(int i=0;i<end;i++){
            char ch=clean.charAt(i);
            if(i>=7&&"。！？!?\n".indexOf(ch)>=0)return clean.substring(0,ch=='。'?i:i+1).trim()+"…";
            if(i>=10&&"，、；,; ".indexOf(ch)>=0)clause=i;
        }
        return clean.substring(0,clause>0?clause:end).trim()+"…";
    }
}
