package io.github.hughsspec.echo;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

final class Journal extends LinearLayout {
    final Main a;
    final PetMind mind;
    final EditText input,query;
    final TextView status,all,files,longTerm;
    TextView empty;
    final ImageButton send;
    final PressVoice voice;
    private final Object microphoneTurn=new Object();
    void cancelVoice(){
        mind.spoken.cancel(microphoneTurn);
        if(voice!=null&&voice.working()){voice.abort(null);refresh();}
    }
    private void inputHint(){
        String hint=RoleSpeech.live()?Lang.pick(a,"轻点停止，按住追问…","タップで停止、長押しで質問…"):memories?Lang.pick(a,"说「记住……」","「覚えて、…」"):Lang.pick(a,"打字或按住右侧说话…","メッセージを入力…");
        if(!hint.contentEquals(input.getHint()))input.setHint(hint);
    }
    void updateButton(){
        inputHint();
        boolean empty=input.length()==0,stop=empty&&RoleSpeech.live();
        send.setImageResource(stop?R.drawable.stop_speech:empty?R.drawable.mic:R.drawable.send_note);
        send.setContentDescription(stop?Lang.pick(a,"点一下停止朗读，按住说下一句","タップで読み上げを停止、長押しで話す"):empty?Lang.pick(a,"长按说话，松开发送，上滑取消","長押しで話す、離して送信、上にスライドでキャンセル"):Lang.pick(a,"发送并接收回复","送信"));
    }
    ListView list;
    final JournalPager pager;
    final Sheet[] sheets=new Sheet[3];
    int current;
    boolean restoring,filterOnly;
    final LinearLayout bar,filters,tools;
    final TextView manage,tally,checkAll,deleteSelected;
    final BitSet selectedSlots=new BitSet();
    String selectionVersion;
    ArrayList<JSONObject> shown;
    final Runnable watcher=this::refresh;
    boolean directory,memories;
    String feedback="";
    String pending="";
    int dp(int n){return a.dp(n);}
    LayoutParams lp(int w,int h){return new LayoutParams(w,h);}
    TextView label(String text,int size,int color,boolean bold){
        TextView v=new TextView(a);v.setTextSize(size);v.setTextColor(color);v.setText(text);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setLineSpacing(dp(3),1);return v;
    }
    ImageButton icon(int img,String desc,int padding){
        ImageButton b=new ImageButton(a);b.setImageResource(img);b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setContentDescription(desc);b.setBackgroundResource(android.R.color.transparent);b.setColorFilter(a.ink);
        b.setPadding(dp(padding),dp(padding),dp(padding),dp(padding));return b;
    }
    TextView link(LinearLayout p,String text,OnClickListener click){
        TextView t=label(text,15,a.muted,false);t.setGravity(Gravity.CENTER);
        t.setOnClickListener(click);t.setPadding(dp(9),0,dp(9),0);p.addView(t,lp(-2,dp(46)));return t;
    }
    EditText field(String hint){
        EditText e=new EditText(a);e.setHint(hint);e.setTextSize(16);e.setTextColor(a.ink);e.setHintTextColor(0xff686887);
        e.setSaveEnabled(false);e.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setBackground(null);e.setPadding(dp(10),dp(10),dp(6),dp(10));return e;
    }
    Journal(Main host){
        super(host);a=host;mind=PetMind.get(a);setOrientation(VERTICAL);
        setPadding(dp(12),dp(6),dp(12),dp(8));
        bar=a.stack(this,HORIZONTAL);
        TextView title=label(Lang.pick(a,"记忆","記憶"),28,a.ink,true);title.setPadding(dp(8),0,0,0);title.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(title,new LayoutParams(0,dp(54),1));
        ImageButton search=icon(R.drawable.lookup,Lang.pick(a,"搜索记忆和回复","記憶と返事を検索"),12),settings=icon(R.drawable.tune,Lang.pick(a,"设置","設定"),12);
        Glass.put(search,23,1);Glass.put(settings,23,1);
        bar.addView(search,lp(dp(46),dp(46)));LayoutParams settingsLP=lp(dp(46),dp(46));settingsLP.leftMargin=dp(8);bar.addView(settings,settingsLP);
        settings.setOnClickListener(v->a.showSettings(true));
        query=field(Lang.pick(a,"搜索记忆和回复","記憶と返事を検索"));query.setSingleLine();Glass.put(query,20,2);
        addView(query,lp(-1,dp(48)));query.setVisibility(GONE);
        search.setOnClickListener(v->{
            if(query.getVisibility()==VISIBLE){back();return;}
            query.setVisibility(VISIBLE);query.requestFocus();
            query.post(()->a.getSystemService(InputMethodManager.class).showSoftInput(query,0));
        });
        filters=a.stack(this,HORIZONTAL);Glass.put(filters,26,1);filters.setPadding(dp(4),dp(4),dp(4),dp(4));
        ((LayoutParams)filters.getLayoutParams()).topMargin=dp(11);
        all=link(filters,Lang.pick(a,"交互历史","会話履歴"),v->folder(false));
        files=link(filters,Lang.pick(a,"文件","ファイル"),v->folder(true));
        longTerm=link(filters,Lang.pick(a,"长期记忆","長期記憶"),v->tab(2));
        for(TextView t:new TextView[]{all,files,longTerm}){
            t.setLayoutParams(new LayoutParams(0,dp(39),1));t.setMaxLines(1);t.setHorizontallyScrolling(false);
            t.setPadding(dp(2),0,dp(2),0);t.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        }

        tools=new LinearLayout(a);tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(dp(9),dp(4),0,0);
        tally=label("",14,a.muted,false);tally.setSingleLine();tally.setGravity(Gravity.CENTER_VERTICAL);
        tally.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        tally.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        tools.addView(tally,new LayoutParams(0,dp(44),1));
        checkAll=link(tools,Lang.pick(a,"全选","すべて選択"),v->toggleAll());checkAll.setTextColor(a.blue);
        manage=link(tools,"管理",v->manageFacts());manage.setTextColor(a.blue);
        manage.setMinWidth(dp(72));Glass.put(manage,22,2);
        pager=new JournalPager(this);addView(pager,new LayoutParams(-1,0,1));
        for(int i=0;i<sheets.length;i++){
            sheets[i]=new Sheet(i);
            pager.addView(sheets[i].page,new FrameLayout.LayoutParams(-1,-1));
        }
        select(0);pager.reset();
        status=label("",14,a.blue,false);status.setPadding(dp(9),dp(8),dp(9),dp(8));addView(status,lp(-1,-2));
        deleteSelected=label(Lang.pick(a,"删除所选","選択を削除"),16,0xffaa2349,true);deleteSelected.setGravity(Gravity.CENTER);
        Glass.put(deleteSelected,26,2);deleteSelected.setOnClickListener(v->confirmSelected());
        addView(deleteSelected,lp(-1,dp(54)));
        LinearLayout compose=new LinearLayout(a);compose.setGravity(Gravity.BOTTOM);
        compose.setPadding(dp(5),dp(5),dp(5),dp(5));
        Glass.put(compose,30,2);
        LayoutParams foot=lp(-1,-2);foot.topMargin=dp(8);addView(compose,foot);
        ImageButton add=icon(R.drawable.clip,Lang.pick(a,"添加文件和图片","ファイルや画像を追加"),12);add.setOnClickListener(v->Attachments.pick(a));
        compose.addView(add,lp(dp(46),dp(46)));
        input=field(Lang.pick(a,"打字或按住右侧说话…","メッセージを入力…"));input.setMinHeight(dp(46));input.setMaxLines(5);
        input.setOnDragListener((v,e)->Attachments.drag(a,e));
        query.setOnDragListener((v,e)->Attachments.drag(a,e));
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        compose.addView(input,new LayoutParams(0,-2,1));
        send=icon(R.drawable.send_note,Lang.pick(a,"发送并接收回复","送信"),11);Glass.put(send,23,3);send.setColorFilter(Color.WHITE);
        compose.addView(send,lp(dp(46),dp(46)));send.setOnClickListener(v->{if(input.length()==0&&RoleSpeech.live())RoleSpeech.stop();else postNote();});
        voice=new PressVoice(new PressVoice.Host(){
            public boolean available(){return a.allowed()&&!a.showingSettings&&isShown()&&input.length()==0&&!mind.busy&&!mind.testing;}
            public void light(boolean active){
                send.setScaleX(active?1.11f:1);send.setScaleY(active?1.11f:1);
                if(active)send.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
            public void hint(String s){status.setText(s);status.setVisibility(VISIBLE);}
            public void submit(String s){input.setText(s);postNote(true);}
        },new LocalVoice(a),getResources().getDisplayMetrics().density);
        send.setOnTouchListener(new View.OnTouchListener(){
          boolean stopOnly;
          public boolean onTouch(View v,MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                stopOnly=input.length()==0&&RoleSpeech.live()&&!a.allowed();
                if(stopOnly)RoleSpeech.stop();
            }
            if(stopOnly)return true;
            if(input.length()>0&&!voice.working())return false;
            if(FloatPet.recording()){
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN)a.toast(Lang.pick(a,"请先松开桌宠的麦克风。","先にペットのマイクを離してください。"));
                return true;
            }
            if(!a.allowed()){
                if(event.getActionMasked()==MotionEvent.ACTION_UP)a.micSettings();
                return true;
            }
            return voice.onTouch(v,event);
          }
        });
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(s.length()>0)cancelVoice();updateButton();}
            public void afterTextChanged(Editable s){}
        });
        updateButton();
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int af){}
            public void onTextChanged(CharSequence s,int st,int be,int c){
                if(restoring)return;
                if(managing())selectedSlots.clear();
                feedback="";sheets[current].filter=s.toString();filterOnly=true;
                try{refresh();listTop();}finally{filterOnly=false;}
            }
            public void afterTextChanged(Editable e){}
        });
        refresh();
    }
    protected void onMeasure(int w,int h){
        int height=MeasureSpec.getSize(h);
        boolean compact=height>0&&height<dp(260);
        bar.setVisibility(compact?GONE:VISIBLE);
        filters.setVisibility(compact?GONE:VISIBLE);
        int lines=compact?2:height<dp(380)?3:5;
        if(input.getMaxLines()!=lines)input.setMaxLines(lines);
        if(managing()||viewSearch(compact))dismissCompose();
        else ((View)input.getParent()).setVisibility(VISIBLE);
        if(status.getMaxLines()!=(compact?1:3))status.setMaxLines(compact?1:3);
        if(status.getEllipsize()==null)status.setEllipsize(TextUtils.TruncateAt.END);
        super.onMeasure(w,h);
    }
    boolean viewSearch(boolean compact){return compact&&query.getVisibility()==VISIBLE;}
    protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        FloatPet.layoutChanged(a);
    }
    void folder(boolean value){tab(value?1:0);}
    void tab(int page){
        if(page<0||page>=sheets.length)return;
        pager.reset();
        switchPage(page,false);
        pager.reset();
    }
    void select(int page){
        current=page;directory=page==1;memories=page==2;
        Sheet sheet=sheets[page];list=sheet.list;shown=sheet.rows;empty=sheet.empty;
    }
    void switchPage(int page,boolean prepared){
        if(page==current){refresh();return;}
        sheets[current].releaseItems();leaveManagement();select(page);feedback="";
        query.setHint(memories?Lang.pick(a,"搜索长期记忆","長期記憶を検索"):directory?Lang.pick(a,"搜索文件名","ファイル名を検索"):Lang.pick(a,"搜索记忆和回复","記憶と返事を検索"));
        inputHint();
        String filter=sheets[page].filter;
        if(!filter.contentEquals(query.getText())){
            restoring=true;
            try{query.setText(filter);query.setSelection(query.length());}finally{restoring=false;}
        }
        refresh(prepared);
    }
    void listTop(){list.setSelection(0);}
    void dismissKeyboard(){
        a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
        input.clearFocus();query.clearFocus();
    }
    boolean back(){
        if(managing()){leaveManagement();return true;}
        if(query.getVisibility()!=VISIBLE){if(directory||memories){folder(false);return true;}return false;}
        dismissKeyboard();
        for(Sheet sheet:sheets)sheet.filter="";
        query.setText("");query.setVisibility(GONE);return true;
    }
    void saveState(Bundle b){
        b.putString("draft35",input.getText().toString());b.putBoolean("dir36",directory);b.putBoolean("facts39",memories);
        b.putString("pending35",pending);if(query.getVisibility()==VISIBLE)b.putString("query35",query.getText().toString());
        for(Sheet sheet:sheets)sheet.save(b);
    }
    void restoreState(Bundle b){
        tab(b.getBoolean("facts39")?2:b.getBoolean("dir36")?1:0);input.setText(b.getString("draft35",""));input.setSelection(input.length());
        pending=b.getString("pending35","");
        if(b.containsKey("query35")){query.setVisibility(VISIBLE);query.setText(b.getString("query35"));}
        refresh();
        for(Sheet sheet:sheets)sheet.restore(b);
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();mind.watch(watcher);refresh();}
    protected void onDetachedFromWindow(){
        cancelVoice();mind.unwatch(watcher);
        for(Sheet sheet:sheets)sheet.releaseItems();
        super.onDetachedFromWindow();
    }
    void postNote(){postNote(false);}
    private void postNote(boolean voiced){
        String raw=input.getText().toString(),text=raw.trim();
        if(text.isEmpty()){input.requestFocus();return;}
        if(mind.busy||mind.testing){a.toast(Lang.pick(a,"请稍等，上一条还在处理中","前のメッセージを処理しています"));return;}
        if(text.contains("提醒")&&!LocalPrivacy.reserved(text)&&LocalActions.parse(text,System.currentTimeMillis())!=null
           &&android.os.Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!a.prefs.getBoolean("notePrompt36",false)){
            a.prefs.edit().putBoolean("notePrompt36",true).apply();
            a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},74);return;
        }
        pending=raw;
        FloatPet.fromJournal(mind);
        // Keyboard speech is opt-in only for an explicit conversation send.
        // Keep one owner for cancellation, timing and the same privacy checks.
        boolean narrate=voiced||(!memories&&!directory&&!a.showingSettings&&a.resumed&&
            isShown()&&RoleSpeech.enabled(a)&&RoleSpeech.typed(a));
        if(!mind.send(text,narrate?microphoneTurn:null)){pending="";refresh();return;}
        if(memories&&mind.facts.handled){
            if(query.getVisibility()==VISIBLE)back();
            feedback=mind.lastAnswer;refresh();listTop();return;
        }
        back();folder(false);listTop();
    }
    void refresh(){refresh(false);}
    private void refresh(boolean prepared){
        if(!mind.busy&&!pending.isEmpty()){
            if(mind.status.isEmpty()&&pending.contentEquals(input.getText()))input.setText("");
            pending="";
        }
        send.setEnabled(!mind.busy&&!mind.testing);send.setAlpha(send.isEnabled()?1f:.5f);
        TextView selected=memories?longTerm:directory?files:all;
        for(TextView t:new TextView[]{all,files,longTerm}){
            boolean active=t==selected;t.setSelected(active);t.setBackground(active?new Glass(t,22,4):null);
            t.setTextColor(active?a.blue:a.muted);t.setTypeface(active?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        }
        if(!prepared){
            sheets[current].populate();
            if(pager.neighbor>=0)pager.invalidatePreview();
        }
        if(managing()&&(!selectionVersion.equals(sheets[2].version)||sheets[2].error)){
            leaveManagement();feedback=Lang.pick(a,"记忆有变化，请重新选择。","記憶が変わりました。もう一度選んでください。");
        }
        renderSelection();
        String warning=memories&&mind.status.isEmpty()?feedback:mind.status;
        if(sheets[current].error)warning=Lang.pick(a,"记忆暂时无法读取，原记录已保留。","記憶を読み込めませんでした。データは残っています。");
        status.setText(Lang.t(a,warning));status.setVisibility(warning.isEmpty()?GONE:VISIBLE);
    }
    final class Sheet extends BaseAdapter{
        final int index;
        final FrameLayout page=new FrameLayout(a);
        final ListView list=new ListView(a);
        final TextView empty=label("",16,a.muted,false);
        final ArrayList<JSONObject> rows=new ArrayList<>();
        String filter="",version="";
        boolean error;
        int position=-1,offset;
        Sheet(int index){
            this.index=index;
            list.setDivider(new ColorDrawable(Color.TRANSPARENT));list.setDividerHeight(dp(9));list.setPadding(0,dp(12),0,dp(12));
            list.setVerticalScrollBarEnabled(false);list.setAdapter(this);list.setItemsCanFocus(true);
            FrameLayout content=page;
            if(index==2){
                LinearLayout column=new LinearLayout(a);column.setOrientation(VERTICAL);
                page.addView(column,new FrameLayout.LayoutParams(-1,-1));
                column.addView(tools,lp(-1,-2));content=new FrameLayout(a);
                column.addView(content,new LayoutParams(-1,0,1));
                list.setPadding(0,dp(4),0,dp(12));
            }
            content.addView(list,new FrameLayout.LayoutParams(-1,-1));
            empty.setGravity(Gravity.CENTER);empty.setLineSpacing(dp(10),1f);
            content.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);
        }
        void save(Bundle b){
            if(query.getVisibility()==VISIBLE)b.putString("filter43."+index,filter);
            if(list.getChildCount()>0){
                b.putInt("position43."+index,list.getFirstVisiblePosition());
                b.putInt("offset43."+index,list.getChildAt(0).getTop()-list.getPaddingTop());
            }
        }
        void restore(Bundle b){
            filter=b.getString("filter43."+index,filter);
            position=b.getInt("position43."+index,-1);offset=b.getInt("offset43."+index,0);
            if(index==current)restorePosition();
        }
        void restorePosition(){
            if(position>=0&&!rows.isEmpty())list.setSelectionFromTop(Math.min(position,rows.size()-1),offset);
            position=-1;
        }
        // Reuse only this view's current snapshot while typing. The encrypted
        // preference itself is its revision. A new write, tab change, detach or
        // failed load drops the snapshot. Normal refresh still checks storage.
        private JSONArray snapshot;
        private String sealed;
        void releaseItems(){snapshot=null;sealed=null;}
        JSONArray items(boolean memories,boolean directory)throws Exception{
            if(directory)return mind.files();
            String value=memories?memoryVersion():mind.prefs.getString(PetMind.VAULT,"");
            if(memories)version=value;
            if(filterOnly&&snapshot!=null&&value.equals(sealed))return snapshot;
            releaseItems();
            JSONArray current=memories?LocalActions.memory(mind):mind.recent();
            if(index==Journal.this.current){
                snapshot=current;
                sealed=value;
            }
            return current;
        }
        void populate(){
        String find=filter.trim().toLowerCase(Locale.ROOT);
        boolean memories=index==2,directory=index==1;
        ArrayList<JSONObject> shown=rows;
        shown.clear();
        error=false;
        try{
            JSONArray items=items(memories,directory);
            if(directory){
                JSONObject old=Notebook.all(mind);
                for(Iterator<String> it=old.keys();it.hasNext();){
                    String name=it.next();
                    if(name.toLowerCase(Locale.ROOT).contains(find))shown.add(new JSONObject().put("legacy",name).put("name",name).put("mime","text/plain"));
                }
            }
            for(int i=items.length()-1;i>=0;i--){
                if(memories){
                    String fact=items.getString(i);
                    if(fact.toLowerCase(Locale.ROOT).contains(find))
                        shown.add(new JSONObject().put("fact",true).put("slot",i).put("q",fact).put("number",items.length()-i));
                    continue;
                }
                JSONObject row=items.getJSONObject(i);
                if(directory){
                    if(row.optString("name").toLowerCase(Locale.ROOT).contains(find))shown.add(row);
                    continue;
                }
                if(!find.isEmpty()){
                    String q=row.optString("q"),answer=row.optString("a");
                    if(find.indexOf('\n')>=0){
                        if(!(q+"\n"+answer).toLowerCase(Locale.ROOT).contains(find))continue;
                    }else if(!q.toLowerCase(Locale.ROOT).contains(find)&&!answer.toLowerCase(Locale.ROOT).contains(find))continue;
                }
                shown.add(row);
            }
            empty.setText(!find.isEmpty()?Lang.pick(a,"没找到相关记录","該当する記録がありません"):memories?Lang.pick(a,"告诉我「记住，我喜欢海边」\n以后想改或忘掉，直接说就好。","「覚えて、海が好き」と話してみてね。\n変更や削除も会話でできます。"):directory?Lang.pick(a,"把文件或图片拖到这里\n也可以点下方的回形针，或分享给 Echo。","ファイルや画像をここにドロップ\nクリップや Echo への共有からも追加できます。"):Lang.pick(a,"我在。想让我怎么叫你？","ここにいるよ。なんて呼んだらいい？"));
        }catch(Exception e){releaseItems();error=true;shown.clear();empty.setText("");}
        if(memories)renderSelection();
        notifyDataSetChanged();restorePosition();
        }
        public int getCount(){return rows.size();}
        public JSONObject getItem(int i){return rows.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            Entry e=recycled instanceof Entry?(Entry)recycled:new Entry();e.bind(getItem(i));return e;
        }
    }
    String stamp(JSONObject item){
        long t=item.optLong("at");
        if(t==0)return Lang.pick(a,"早前记录","以前の記録");
        Calendar then=Calendar.getInstance(),now=Calendar.getInstance();then.setTimeInMillis(t);
        boolean year=then.get(Calendar.YEAR)==now.get(Calendar.YEAR);
        String style=year&&then.get(Calendar.DAY_OF_YEAR)==now.get(Calendar.DAY_OF_YEAR)?Lang.pick(a,"今天  HH:mm","今日  HH:mm"):year?"M月d日  HH:mm":"yyyy年M月d日  HH:mm";
        return new SimpleDateFormat(style,Locale.CHINA).format(new Date(t));
    }
    void change(JSONObject item,boolean remove){
        try{mind.change(item.getString("id"),remove);refresh();}catch(Exception e){a.toast(Lang.pick(a,"记录未能更新","記録を更新できませんでした"));}
    }
    String memoryVersion(){return mind.prefs.getString(LocalActions.MEMORY,"");}
    boolean managing(){return selectionVersion!=null;}
    boolean filtered(){return !sheets[2].filter.trim().isEmpty();}
    void manageFacts(){
        if(managing()){leaveManagement();return;}
        if(!memories||shown.isEmpty()||sheets[2].error||voice.working())return;
        if(!sheets[2].version.equals(memoryVersion())){refresh();a.toast(Lang.pick(a,"记忆有变化，请重新选择。","記憶が変わりました。もう一度選んでください。"));return;}
        feedback="";dismissKeyboard();selectionVersion=sheets[2].version;
        status.setVisibility(GONE);
        selectionChanged();
    }
    void leaveManagement(){
        if(!managing())return;
        selectionVersion=null;selectedSlots.clear();
        selectionChanged();
    }
    void pick(JSONObject row){
        // Ignore a recycled view if the query or source changed before its click.
        if(!memories||!shown.contains(row))return;
        if(!managing())manageFacts();
        if(!managing())return;
        selectedSlots.flip(row.optInt("slot"));
        selectionChanged();
    }
    void toggleAll(){
        if(!managing()||!memories||shown.isEmpty())return;
        boolean all=selectedSlots.cardinality()==shown.size();
        selectedSlots.clear();
        if(!all)for(JSONObject row:shown)selectedSlots.set(row.optInt("slot"));
        selectionChanged();
    }
    void selectionChanged(){sheets[2].notifyDataSetChanged();renderSelection();}
    void renderSelection(){
        Sheet facts=sheets[2];
        int total=facts.rows.size(),count=selectedSlots.cardinality();
        boolean active=managing(),all=total>0&&total==count;
        tools.setVisibility(active||total>0?VISIBLE:GONE);
        tally.setText(active?Lang.pick(a,"已选 ","選択中 ")+count+Lang.pick(a," 条"," 件"):filtered()?Lang.pick(a,"找到 ","検索結果 ")+total+Lang.pick(a," 条"," 件"):Lang.pick(a,"共 ","全 ")+total+Lang.pick(a," 条"," 件"));
        checkAll.setVisibility(active?VISIBLE:GONE);
        checkAll.setEnabled(total>0);
        checkAll.setText(all?Lang.pick(a,"取消全选","選択解除"):filtered()?Lang.pick(a,"全选结果","結果を全選択"):Lang.pick(a,"全选","すべて選択"));
        manage.setText(active?Lang.pick(a,"取消","キャンセル"):"管理");
        manage.setContentDescription(active?Lang.pick(a,"退出多选","複数選択を終了"):Lang.pick(a,"管理长期记忆","長期記憶を管理"));
        if(active)dismissCompose();
        else ((View)input.getParent()).setVisibility(VISIBLE);
        deleteSelected.setVisibility(active?VISIBLE:GONE);
        deleteSelected.setEnabled(active&&count>0&&!mind.busy&&!mind.testing);
        deleteSelected.setAlpha(deleteSelected.isEnabled()?1f:.54f);
        deleteSelected.setText(all&&!filtered()?Lang.pick(a,"清空长期记忆（","長期記憶を全削除（")+count+"）":count==0?Lang.pick(a,"删除所选","選択を削除"):Lang.pick(a,"删除所选（","選択を削除（")+count+"）");
    }
    void dismissCompose(){((View)input.getParent()).setVisibility(GONE);}
    void confirmSelected(){
        if(!managing()||!memories||selectedSlots.isEmpty()||!deleteSelected.isEnabled())return;
        final String version=selectionVersion;
        final BitSet planned=(BitSet)selectedSlots.clone();
        final int count=planned.cardinality();
        boolean clear=!filtered()&&count==shown.size();
        String title=clear?Lang.pick(a,"清空全部 ","すべて削除しますか？ 全 ")+count+Lang.pick(a," 条长期记忆？"," 件"):Lang.pick(a,"删除选中的 ","選択した記憶を削除しますか？ ")+count+Lang.pick(a," 条长期记忆？"," 件");
        String note=(filtered()?Lang.pick(a,"只删除当前搜索结果中勾选的条目。\n\n","検索結果で選択した項目のみを削除します。\n\n"):"")+
            Lang.pick(a,"删除后无法恢复。交互历史、文件和提醒会保留。Echo 仍可能从历史和文件中找到相同内容。","元に戻せません。会話履歴・ファイル・リマインダーは残り、履歴やファイルから同じ内容が見つかる場合があります。");
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(title).setMessage(note)
            .setNegativeButton(Lang.pick(a,"取消","キャンセル"),null).setPositiveButton(clear?Lang.pick(a,"确认清空","すべて削除"):Lang.pick(a,"确认删除","削除する"),(d,i)->{
                if(!memories||!version.equals(selectionVersion)||!planned.equals(selectedSlots)){
                    a.toast(Lang.pick(a,"选择已变化，未删除。","選択内容が変わったため削除しませんでした。"));return;
                }
                if(mind.busy||mind.testing){a.toast(Lang.pick(a,"请等当前对话结束后再删除。","返事を待ってから削除してください。"));return;}
                try{
                    boolean ok=MemoryTalk.removeSelected(mind,version,planned);
                    leaveManagement();
                    feedback=ok?(clear?Lang.pick(a,"已清空长期记忆。","長期記憶をすべて削除しました。"):Lang.pick(a,"已删除 ","削除しました　")+count+Lang.pick(a," 条长期记忆。"," 件")):Lang.pick(a,"记忆有变化，未删除。请重新选择。","記憶が変わりました。削除せずに選び直します。");
                    refresh();
                }catch(Exception ex){leaveManagement();refresh();a.toast(Lang.pick(a,"保存失败，请核对长期记忆。","保存できませんでした。長期記憶をご確認ください。"));}
            }).create();
        if(a.protectChat.isChecked())dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xffac2850);
    }
    void memoryDialog(String fact){
        EditText box=field("");box.setText(fact);box.setSelection(fact.length());box.setMaxLines(8);
        box.setTextColor(Color.rgb(38,39,64));box.setBackgroundColor(0xfff0effb);box.setPadding(dp(18),dp(14),dp(18),dp(14));
        box.setFilters(new InputFilter[]{new InputFilter.LengthFilter(600)});
        FrameLayout wrap=new FrameLayout(a);wrap.setPadding(dp(20),dp(16),dp(20),dp(6));wrap.addView(box);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(Lang.pick(a,"长期记忆","長期記憶")).setView(wrap)
            .setPositiveButton("保存",null).setNegativeButton(Lang.pick(a,"取消","キャンセル"),null)
            .setNeutralButton(Lang.pick(a,"忘掉","忘れる"),(dialog,which)->{
                AlertDialog confirm=new AlertDialog.Builder(a).setTitle(Lang.pick(a,"忘掉这条记忆？","この記憶を忘れますか？")).setMessage("「"+fact+Lang.pick(a,"」\n\n原对话和文件会保留，仍可能被检索到。","」\n\n元の会話やファイルは残り、検索対象になります。"))
                    .setNegativeButton(Lang.pick(a,"保留","残す"),null).setPositiveButton(Lang.pick(a,"确认删除","削除する"),(x,y)->editFact(fact,null)).create();
                if(a.protectChat.isChecked())confirm.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                confirm.show();
            }).create();
        if(a.protectChat.isChecked())d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.show();
        d.getButton(-1).setOnClickListener(v->{if(editFact(fact,box.getText().toString().trim()))d.dismiss();});
    }
    boolean editFact(String before,String after){
        if(mind.busy||mind.testing){a.toast(Lang.pick(a,"等我回完这句再改吧。","返事を待ってから変更してね。"));return false;}
        if(after!=null&&after.isEmpty()){a.toast(Lang.pick(a,"请输入内容，或点「忘掉」。","内容を入力するか「忘れる」を選んでください。"));return false;}
        try{
            if(!MemoryTalk.change(mind,before,after)){a.toast(Lang.pick(a,"内容有重复，或这条记忆已经变了。","内容が重複しているか、記憶が変更されています。"));refresh();return false;}
            feedback=after==null?Lang.pick(a,"已从长期记忆删除。","長期記憶から削除しました。"):Lang.pick(a,"改好了。","変更しました。");refresh();return true;
        }catch(Exception e){a.toast(Lang.pick(a,"暂时无法保存。","保存できませんでした。"));return false;}
    }
    void detail(JSONObject item){
        dismissKeyboard();
        new ConversationDetail(this,item).show();
    }
    final class Entry extends LinearLayout{
        final TextView stamp,q,reply;
        final ImageButton mark;
        final CheckBox tick;
        JSONObject item;
        Entry(){
            super(Journal.this.getContext());setOrientation(VERTICAL);Glass.put(this,24,1);setPadding(dp(17),dp(13),dp(10),dp(16));
            LinearLayout top=a.stack(this,HORIZONTAL);
            stamp=label("",13,a.muted,false);top.addView(stamp,new LayoutParams(0,-2,1));
            tick=new CheckBox(a);tick.setClickable(false);tick.setFocusable(false);
            tick.setButtonTintList(android.content.res.ColorStateList.valueOf(a.blue));
            tick.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);top.addView(tick,lp(dp(34),dp(26)));
            mark=icon(R.drawable.doc,Lang.pick(a,"文件","ファイル"),11);top.addView(mark,lp(dp(40),dp(40)));mark.setColorFilter(a.blue);mark.setClickable(false);mark.setFocusable(false);

            q=label("",17,a.ink,false);q.setMaxLines(5);q.setEllipsize(TextUtils.TruncateAt.END);q.setPadding(0,dp(5),dp(6),0);addView(q,lp(-1,-2));
            reply=label("",15,0xff524782,false);reply.setMaxLines(4);reply.setEllipsize(TextUtils.TruncateAt.END);
            reply.setPadding(dp(12),dp(2),dp(8),dp(2));
            LinearLayout response=new LinearLayout(a);LayoutParams p=lp(-1,-2);p.topMargin=dp(9);addView(response,p);
            View line=new View(a);line.setBackground(a.bg(0xff9e90ea,2));response.addView(line,lp(dp(3),-1));response.addView(reply,lp(-1,-2));
            setOnLongClickListener(v->{
                if(!item.optBoolean("fact"))return false;
                pick(item);return true;
            });
            setOnClickListener(v->{if(item.optBoolean("fact")){
                if(managing())pick(item);else memoryDialog(item.optString("q"));
            }else if(item.has("file")||item.has("name"))Attachments.show(a,item);else detail(item);});
        }
        public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){
            super.onInitializeAccessibilityNodeInfo(info);
            if(tick!=null&&tick.getVisibility()==VISIBLE){info.setCheckable(true);info.setChecked(tick.isChecked());}
        }
        void bind(JSONObject data){
            boolean fact=data.optBoolean("fact"),picking=fact&&managing();
            boolean checked=picking&&selectedSlots.get(data.optInt("slot"));
            setLongClickable(fact);
            tick.setVisibility(picking?VISIBLE:GONE);tick.setChecked(checked);tick.jumpDrawablesToCurrentState();
            Glass.put(this,24,checked?4:1);
            stamp.setTextColor(checked?a.blue:a.muted);
            item=data;boolean file=data.has("name"),linked=data.has("file");
            stamp.setText(data.optBoolean("fact")?String.format(Locale.CHINA,"%02d   ·   %s",data.optInt("number"),Lang.t(a,MemoryTalk.label(data.optString("q")))):stamp(data)+(file&&!data.has("legacy")?"   ·   "+Attachments.size(data):""));
            q.setText(file?data.optString("name"):data.optString("q"));String s=data.optString("a");
            reply.setText(s);((View)reply.getParent()).setVisibility(s.isEmpty()?GONE:VISIBLE);
            mark.setVisibility(file||linked?VISIBLE:GONE);
            if(file||linked){mark.setImageResource(Attachments.picture(data)?R.drawable.picture:R.drawable.doc);mark.setContentDescription(Lang.pick(a,"打开附件","添付を開く"));}
        }
    }
}
