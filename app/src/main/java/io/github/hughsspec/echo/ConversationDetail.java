package io.github.hughsspec.echo;

import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.PersistableBundle;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** One window for reading, copying and confirming deletion. Only the text scrolls. */
final class ConversationDetail extends Dialog {
    final Journal journal;
    final Main a;
    final JSONObject item;
    final String question,answer;
    final LinearLayout card;
    ScrollView reading;
    int position;
    private LinearLayout documents;
    private int sourceRevision;
    private final Runnable changed;

    ConversationDetail(Journal journal,JSONObject item){
        super(journal.a,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        this.journal=journal;this.item=item;a=journal.a;
        changed=()->{
            if(documents!=null&&sourceRevision!=journal.mind.libraryRevision)loadDocuments();
        };
        question=item.optString("q");answer=item.optString("a");
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if(a.protectChat.isChecked())w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        w.setDimAmount(.26f);w.setGravity(Gravity.CENTER);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        setCanceledOnTouchOutside(true);
        card=new LinearLayout(a){
            @Override protected void onMeasure(int width,int height){
                int limit=availableHeight();
                if(MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED)
                    limit=Math.min(limit,MeasureSpec.getSize(height));
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
            }
        };
        card.setOrientation(LinearLayout.VERTICAL);card.setTag("detail.card");card.setClipToPadding(false);
        card.setPadding(dp(18),dp(10),dp(18),dp(17));Glass.put(card,30,2);
        setContentView(card);
        resize();
        render(false);
    }
    int dp(int n){return a.dp(n);}
    int availableHeight(){
        int h=a.root.getHeight();
        if(h<=0)h=a.getResources().getDisplayMetrics().heightPixels;
        return Math.max(1,h-Math.min(dp(100),Math.max(dp(24),h/7)));
    }
    void resize(){
        int width=a.root.getWidth();
        if(width<=0)width=a.getResources().getDisplayMetrics().widthPixels;
        getWindow().setLayout(Math.min(dp(520),Math.max(1,width-dp(width<dp(360)?24:36))),-2);
    }
    void remeasure(){resize();card.requestLayout();}
    final View.OnLayoutChangeListener resized=(v,l,t,r,b,ol,ot,or,ob)->{
        if(r-l!=or-ol||b-t!=ob-ot)remeasure();
    };
    @Override protected void onStart(){
        super.onStart();a.root.addOnLayoutChangeListener(resized);
        if(documents!=null){journal.mind.watch(changed);loadDocuments();}
    }
    @Override protected void onStop(){
        journal.mind.unwatch(changed);a.root.removeOnLayoutChangeListener(resized);super.onStop();
    }
    TextView text(LinearLayout parent,String id,String value,int size,int color,boolean bold,int gap){
        TextView v=new TextView(a){
            @Override public boolean onTextContextMenuItem(int action){
                if(action==android.R.id.copy&&a.protectChat.isChecked()){
                    int start=getSelectionStart(),end=getSelectionEnd();
                    if(start>=0&&end>=0&&start!=end){
                        copyText(getText().subSequence(Math.min(start,end),Math.max(start,end)).toString());
                        clearFocus();return true;
                    }
                }
                return super.onTextContextMenuItem(action);
            }
        };
        v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setLineSpacing(dp(3),1);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTag("detail."+id);v.setPadding(0,dp(gap),0,0);
        parent.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    void render(boolean confirm){
        documents=null;
        card.removeAllViews();
        setTitle(confirm?Lang.pick(a,"确认删除","削除する"):Lang.pick(a,"对话详情","会話の詳細"));
        LinearLayout top=a.stack(card,LinearLayout.HORIZONTAL);top.setPadding(dp(9),0,dp(9),0);
        LinearLayout.LayoutParams topLp=(LinearLayout.LayoutParams)top.getLayoutParams();topLp.leftMargin=-dp(9);topLp.rightMargin=-dp(9);
        ImageView symbol=new ImageView(a);
        symbol.setImageResource(R.drawable.echo_symbol);symbol.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logo=new LinearLayout.LayoutParams(dp(42),dp(42));logo.leftMargin=-dp(9);
        top.addView(symbol,logo);
        TextView time=journal.label(journal.stamp(item),14,a.muted,false);
        top.addView(time,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton close=new ImageButton(a);
        close.setImageDrawable(new Glyph(0,a.muted));close.setTag("detail.close");close.setContentDescription(Lang.pick(a,"关闭","閉じる"));
        close.setPadding(dp(14),dp(14),dp(14),dp(14));
        StateListDrawable tint=new StateListDrawable();
        tint.addState(new int[]{android.R.attr.state_pressed},a.bg(0xffe2defa,24));
        tint.addState(new int[]{},a.bg(0x00ffffff,24));close.setBackground(tint);
        close.setOnClickListener(v->dismiss());
        LinearLayout.LayoutParams target=new LinearLayout.LayoutParams(dp(48),dp(48));target.rightMargin=-dp(9);top.setClipToPadding(false);top.setClipChildren(false);
        top.addView(close,target);
        reading=new ScrollView(a);reading.setTag("detail.scroll");reading.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        card.addView(reading,new LinearLayout.LayoutParams(-1,-2,1));
        LinearLayout content=new LinearLayout(a);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(3),dp(4),dp(3),dp(8));
        reading.addView(content,new ScrollView.LayoutParams(-1,-2));
        if(confirm){
            text(content,"warning",Lang.pick(a,"删除这条记录？","この記録を削除しますか？"),20,a.ink,true,0);
            text(content,"explain",Lang.pick(a,"本次对话将从交互历史中删除，已单独保存的记忆和提醒会保留。","この会話を履歴から削除します。別に保存した記憶とリマインダーは残ります。"),16,a.muted,false,14);
        }else{
            TextView ask=text(content,"ask",question,19,a.ink,true,0);
            ask.setTextIsSelectable(true);if(android.os.Build.VERSION.SDK_INT>=29)ask.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
            if(!answer.isEmpty())answer(content);
        }
        LinearLayout actions=a.stack(card,LinearLayout.HORIZONTAL);
        actions.setBaselineAligned(false);actions.setGravity(Gravity.TOP);actions.setPadding(0,dp(14),0,0);
        if(confirm){
            action(actions,"keep",Lang.pick(a,"保留","残す"),false,v->render(false));
            TextView drop=action(actions,"confirm",Lang.pick(a,"确认删除","削除する"),false,v->{journal.change(item,true);dismiss();});
            drop.setTextColor(0xffa42749);
        }else{
            TextView delete=action(actions,"delete",Lang.pick(a,"删除","削除"),false,v->{position=reading.getScrollY();render(true);});
            delete.setTextColor(0xffa73350);decorate(delete,1,0xffa73350);
            TextView copy=action(actions,"copy",answer.isEmpty()?Lang.pick(a,"复制","コピー"):Lang.pick(a,"复制回复","返事をコピー"),true,v->copyText(answer.isEmpty()?question:answer));
            decorate(copy,2,Color.WHITE);
            if(position>0){
                ScrollView view=reading;
                view.post(()->view.scrollTo(0,position));
            }
        }
    }
    void answer(LinearLayout content){
        int marker=answer.lastIndexOf("\n来源：");
        String sources=marker<1?"":answer.substring(marker+4).trim();
        boolean hasSources=sources.matches("(?i)[a-z0-9.-]+\\.[a-z]{2,24}(?:、[a-z0-9.-]+\\.[a-z]{2,24}){0,2}");
        LinearLayout row=a.stack(content,LinearLayout.HORIZONTAL);
        row.setPadding(0,dp(17),0,0);
        View line=new View(a);
        GradientDrawable accent=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff9482ed,0xffc9bcff});
        accent.setCornerRadius(dp(2));line.setBackground(accent);
        row.addView(line,new LinearLayout.LayoutParams(dp(3),-1));
        TextView reply=text(row,"reply",hasSources?answer.substring(0,marker):answer,16,0xff363858,false,0);
        reply.setTextIsSelectable(true);reply.setLineSpacing(dp(5),1);reply.setPadding(dp(13),0,0,0);
        if(hasSources){
            TextView refs=text(content,"sources",Lang.pick(a,"来源   ","出典   ")+sources.replace("、","   ·   "),13,a.muted,false,16);
            refs.setTextIsSelectable(true);refs.setLineSpacing(dp(3),1);
        }
        JSONArray refs=item.optJSONArray("documentRefs");
        if(refs==null||refs.length()==0||refs.length()>8||item.optBoolean("external")
                ||LocalPrivacy.reserved(question))return;
        documents=a.stack(content,LinearLayout.VERTICAL);
        // Reserve a line per document while the encrypted directory is decoded.
        documents.setMinimumHeight(dp(36+26*refs.length()));
        if(isShowing())loadDocuments();
    }
    private void loadDocuments(){
        LinearLayout section=documents;
        section.removeAllViews();section.setVisibility(View.INVISIBLE);
        JSONArray refs=item.optJSONArray("documentRefs");
        String[] ids=new String[refs.length()];
        for(int i=0;i<ids.length;i++)ids[i]=refs.optString(i);
        PetMind mind=journal.mind;
        int revision=sourceRevision=mind.libraryRevision;
        // Read metadata once. Never open a file, use a model-supplied title, or
        // resolve a previously deleted ID by matching a new file with the same name.
        Attachments.io.execute(()->{
            String[] names=new String[ids.length];
            try{
                JSONArray files=mind.files();
                for(int i=0;i<files.length();i++){
                    JSONObject file=files.optJSONObject(i);
                    if(file==null)continue;
                    String id=file.optString("id"),name=file.optString("name").trim();
                    if(id.isEmpty()||name.isEmpty()||LocalPrivacy.reserved(name))continue;
                    for(int j=0;j<ids.length;j++)if(id.equals(ids[j]))names[j]=name;
                }
            }catch(Exception unavailable){java.util.Arrays.fill(names,null);}
            Attachments.ui.post(()->{
                if(!isShowing()||section!=documents||revision!=mind.libraryRevision)return;
                showDocuments(section,names);
            });
        });
    }
    private void showDocuments(LinearLayout section,String[] names){
        section.removeAllViews();section.setMinimumHeight(0);
        for(int i=0;i<names.length;i++){
            if(names[i]==null)continue;
            if(section.getChildCount()==0){
                section.setTag("detail.documents");
                text(section,"documentTitle",Lang.pick(a,"本次参考文件","参照したファイル"),13,a.blue,true,16);
            }
            LinearLayout row=a.stack(section,LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);row.setPadding(0,dp(6),0,0);
            // Keep original ordinals even after a preceding file is removed.
            // A single-file follow-up has no new ordering to communicate.
            int number=i+1;
            if(names.length>1){
                TextView n=journal.label(String.valueOf(number),12,a.blue,true);
                n.setTag("detail.ordinal."+number);n.setGravity(Gravity.CENTER);
                n.setMinWidth(dp(19));n.setMinHeight(dp(19));n.setBackground(a.bg(0x1e7363dd,10));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);
                p.rightMargin=dp(8);row.addView(n,p);
            }
            text(row,"document."+number,names[i],14,a.muted,false,0);
        }
        section.setVisibility(section.getChildCount()>0?View.VISIBLE:View.GONE);
    }
    TextView action(LinearLayout actions,String id,String title,boolean primary,View.OnClickListener cb){
        Button b=a.action(actions,title,primary,cb);b.setTag("detail."+id);
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)b.getLayoutParams();
        p.weight=primary?1.45f:1;p.height=-2;p.topMargin=0;
        b.setMinHeight(dp(48));b.setPadding(dp(4),dp(6),dp(4),dp(6));
        return b;
    }
    void decorate(TextView v,int kind,int color){
        if(a.getResources().getConfiguration().fontScale>1.25f)return;
        Glyph icon=new Glyph(kind,color);
        icon.setBounds(0,0,dp(18),dp(18));
        v.setCompoundDrawablePadding(dp(6));v.setCompoundDrawables(icon,null,null,null);
        // Center the icon and label as a unit, including after a resize.
        v.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            int group=(int)Math.ceil(v.getPaint().measureText(v.getText().toString()))+dp(24);
            int start=Math.max(dp(4),(r-l-group)/2);
            if(v.getPaddingLeft()!=start){
                v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                v.setPadding(start,dp(6),dp(4),dp(6));
            }
        });
    }
    void copyText(String selected){
        ClipData clip=ClipData.newPlainText(Lang.pick(a,"记忆","記憶"),selected);
        if(a.protectChat.isChecked()){
            PersistableBundle extras=new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
            clip.getDescription().setExtras(extras);
        }
        a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);
        if(android.os.Build.VERSION.SDK_INT<33)a.toast(Lang.pick(a,"已复制","コピーしました"));
    }
    static final class Glyph extends Drawable {
        final int kind;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(int kind,int color){
            this.kind=kind;p.setColor(color);p.setStrokeWidth(kind==0?2.1f:1.8f);
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        }
        public void draw(Canvas c){
            Rect b=getBounds();int state=c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
            if(kind==0){
                c.drawLine(5,5,19,19,p);c.drawLine(5,19,19,5,p);
            }else if(kind==1){
                c.drawLine(3,6,21,6,p);c.drawLine(9,3,15,3,p);
                Path bin=new Path();bin.moveTo(5,6);bin.lineTo(6,19);bin.quadTo(6,21,8,21);bin.lineTo(16,21);
                bin.quadTo(18,21,18,19);bin.lineTo(19,6);c.drawPath(bin,p);
                c.drawLine(10,10,10,17,p);c.drawLine(14,10,14,17,p);
            }else{
                c.drawRoundRect(8,8,21,21,3,3,p);
                Path edge=new Path();edge.moveTo(4,16);edge.quadTo(3,16,3,14);edge.lineTo(3,6);
                edge.quadTo(3,3,6,3);edge.lineTo(14,3);edge.quadTo(16,3,16,4);c.drawPath(edge,p);
            }
            c.restoreToCount(state);
        }
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        public void setAlpha(int n){p.setAlpha(n);}
        public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    }
}
