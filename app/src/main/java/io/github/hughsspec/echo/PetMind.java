package io.github.hughsspec.echo;

import android.content.*;
import android.os.*;
import android.security.keystore.*;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.text.SimpleDateFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.*;

// Encrypted journal and independently verified access to the private relay.
final class PetMind {
    static final String VAULT="pet_vault3", VITALS="pet_vitals";
    private static final String ALIAS="bigfish.personal.qwen.3";
    private static PetMind single;
    static synchronized PetMind get(Context c){
        Context app=c.getApplicationContext();
        if(single==null||single.context!=app)single=new PetMind(app,new DeviceKey(),new Qwen.Http());
        return single;
    }
    interface Keys {SecretKey load(boolean create)throws Exception;}
    static final class DeviceKey implements Keys {
        public SecretKey load(boolean create)throws Exception{
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
            if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
            if(!create)throw new java.security.KeyStoreException();
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return gen.generateKey();
        }
    }
    final Play play=new Play();
    final CarePreferences.State care=new CarePreferences.State();
    int replySerial,replyRole=-1;
    final SpokenReply spoken=new SpokenReply();
    final Conversation conversation=new Conversation();
    final Homecoming home=new Homecoming();
    final Context context;
    final SharedPreferences prefs;
    private final Keys keys;
    private final Qwen.Transport transport;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ArrayList<Runnable> observers=new ArrayList<>();
    boolean busy;
    volatile int generation;
    volatile int libraryRevision;
    final Entrance entrance=new Entrance();
    final MemoryTalk facts=new MemoryTalk();
    void memoryChanged(){
        libraryRevision++;facts.reset();
        if(!care.id.isEmpty()){play.pending="";play.context="";play.remember=0;care.reset();}
        if(CarePreferences.avoid(this,play.follow))play.forgetPlan();
    }
    String status="",draft="",lastAnswer="";
    int mood=0,action=0;
    JSONArray pendingFacts;
    final ReadingThread reading=new ReadingThread();
    volatile int readingPhase;
    private JSONArray pendingDocuments;
    private ReadingThread.Request currentReading;
    private boolean offlineReading,allowFollow;
    private String readingSubject="";
    private void readingResult(Grounding matches){
        if(matches.documents.length()>0){
            pendingDocuments=matches.documents;
            readingSubject=matches.scope.subject;
            allowFollow=!matches.hasNote;
            readingPhase=currentReading==null?ReadingBeat.FOUND:ReadingBeat.ANSWER;
        }else readingPhase=matches.filesOnly?ReadingBeat.UNSURE:0;
    }
    void resetReading(){
        reading.reset();currentReading=null;pendingDocuments=null;
        readingPhase=0;offlineReading=allowFollow=false;
    }
    boolean externalTurn,fileTurn;
    String currentLane="";
    PetMind(Context c,Keys k,Qwen.Transport http){
        context=c;prefs=c.getSharedPreferences("local",0);keys=k;transport=http;currentLane=DialogueRules.lane(c);
        if(prefs.contains("limit34"))prefs.edit().remove("limit34").apply();
    }
    static final int DAILY=100;
    boolean testing;
    boolean ready(){return Community.enabled()&&Community.CHAT.equals(prefs.getString("relayHost",""))&&prefs.contains("relay34");}
    boolean productionRelay(){return transport!=null&&transport.getClass()==Qwen.Http.class;}
    String connection(){return testing?"验证中…":!ready()?"仅本机  ·  可记事和提醒":prefs.getBoolean("verified34",false)?"千问已验证  ·  今日 "+used()+" / "+DAILY+" 次":"千问待验证  ·  今日 "+used()+" / "+DAILY+" 次";}
    String key()throws Exception{return open(prefs.getString("relay34","")).getString("access");}
    interface Result{void done(boolean success,String message);}
    void activate(String token,Result result){
        if(!Community.enabled()){result.done(false,"尚未配置自托管服务");return;}
        if(testing||busy){result.done(false,"正在处理消息，请稍等");return;}
        if(used()>=DAILY){result.done(false,"今日 100 次千问请求已用完，明天再验证。");return;}
        final String access;
        try{access=token.trim().isEmpty()&&ready()?key():token.trim();}
        catch(Exception e){result.done(false,"无法读取激活信息");return;}
        if(!access.matches("[A-Za-z0-9_-]{32}")){result.done(false,"请输入 32 位私人激活码");return;}
        testing=true;
        final int seq=generation;
        prefs.edit().putString("qday",day()).putInt("qcount",used()+1).apply();
        io.execute(()->{
            try{
                transport.complete(Qwen.API,access,new JSONObject().put("messages",new JSONArray().put(Qwen.message("user","请只回答：我在。"))));
                main.post(()->{
                    testing=false;
                    if(generation!=seq){result.done(false,"配置已变化，请重试");return;}
                    try{
                        String sealed=seal(new JSONObject().put("access",access));
                        prefs.edit().putString("relayHost",Community.CHAT).putString("relay34",sealed).putBoolean("verified34",true).apply();
                        result.done(true,"千问连接成功");notifyViews();
                    }catch(Exception e){result.done(false,"手机加密保存失败");}
                });
            }catch(Exception e){main.post(()->{testing=false;result.done(false,Qwen.explain(e));});}
        });
    }
    String seal(JSONObject data)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,keys.load(true));
        return Base64.getEncoder().encodeToString(c.getIV())+"."+Base64.getEncoder().encodeToString(c.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)));
    }
    private JSONObject read()throws Exception{
        if(!prefs.contains(VAULT))return new JSONObject();
        JSONObject data=open(prefs.getString(VAULT,""));
        if(!data.has("journal34")){
            JSONArray journal=new JSONArray();
            JSONObject old=data.optJSONObject("lanes");
            if(old!=null)for(String k:new String[]{"desk","ripple","photo","companion"}){
                JSONArray rows=old.optJSONArray(k);
                if(rows!=null)for(int i=0;i<rows.length();i++)journal.put(rows.getJSONObject(i).put("local",true));
            }
            if(journal.length()==0&&data.has("history"))journal=data.getJSONArray("history");
            data.put("journal34",journal);data.remove("lanes");data.remove("history");
            prefs.edit().putString(VAULT,seal(data)).apply();
        }
        JSONArray rows=data.optJSONArray("journal34");boolean changed=false;
        if(rows!=null)for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(!row.has("id")){row.put("id",UUID.randomUUID().toString());changed=true;}
        }
        if(changed)prefs.edit().putString(VAULT,seal(data)).apply();
        return data;
    }
    JSONObject open(String blob)throws Exception{
        String[] parts=blob.split("\\.",-1);
        if(parts.length!=2)throw new java.security.KeyStoreException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,keys.load(false),new GCMParameterSpec(128,Base64.getDecoder().decode(parts[0])));
        return new JSONObject(new String(c.doFinal(Base64.getDecoder().decode(parts[1])),StandardCharsets.UTF_8));
    }
    void syncLane(){}
    JSONArray recent()throws Exception{
        JSONArray a=read().optJSONArray("journal34");return a==null?new JSONArray():a;
    }
    void record(String q,String a,int m,boolean local)throws Exception{record(q,a,m,local,false);}
    String record(String q,String a,int m,boolean local,boolean factTurn)throws Exception{
        return record(q,a,m,local,factTurn,null,null);
    }
    java.util.function.LongSupplier reunionClock=System::currentTimeMillis;
    JSONObject visit(int role)throws Exception{return read().optJSONObject(Reunion.key(role));}
    LocalActions.Answer returnGreeting(Roles.Role role,String caller,long now)throws Exception{
        return Homecoming.greet(this,role,read(),caller,now);
    }
    private String record(String q,String a,int m,boolean local,boolean factTurn,String source,Reunion.Change change)throws Exception{
        return record(q,a,m,local,factTurn,source,change,null);
    }
    private String record(String q,String a,int m,boolean local,boolean factTurn,String source,Reunion.Change change,Homecoming.Link link)throws Exception{
        if(link!=null){source=link.source;factTurn=true;}
        JSONObject data=read();JSONArray rows=data.optJSONArray("journal34");if(rows==null)rows=new JSONArray();
        String id=UUID.randomUUID().toString();
        boolean boundary=local&&factTurn&&!a.isEmpty()&&source==null&&Presence.declined(q)&&!Reunion.cancellation(q.replaceFirst("[。！!？?]+$",""));
        rows.put(new JSONObject().put("dialogueEnd",boundary?Boolean.TRUE:null).put("promptedBy",source).put("q",q).put("a",a).put("factRefs",local?null:pendingFacts).put("documentRefs",pendingDocuments).put("fileDerived",local?null:Boolean.valueOf(fileTurn)).put("external",!local&&externalTurn).put("m",m).put("local",local).put("private",factTurn).put("skin",Roles.current(context).id)
            .put("id",id).put("at",reunionClock.getAsLong()));
        if(change!=null)change.apply(data,id);
        JSONObject row=rows.getJSONObject(rows.length()-1);
        if(link!=null&&link.first)row.put("arrival70",true);
        if(link!=null)link.apply(data,row.getInt("skin"),id);
        Homecoming.record(data,row,this);
        persist(data.put("journal34",rows));
        home.saved(id,link);
        if(pendingDocuments!=null&&allowFollow)reading.remember(this,currentReading,pendingDocuments,id,offlineReading,readingSubject);
        pendingDocuments=null;
        return id;
    }
    void persist(JSONObject data)throws Exception{
        String blob=seal(data);
        if(blob.length()>4000000)throw new java.io.IOException("journal full");
        prefs.edit().putString(VAULT,blob).apply();
    }
    void received(String text)throws Exception{
        receivedLine(Roles.current(context).name+"提醒你",text);
    }
    void receivedLine(String who,String text)throws Exception{
        record(who,text,0,true,true);notifyViews();
    }
    void proactive(String who,String text,String source)throws Exception{
        String id=record(who,text,0,true,true,source,null);
        if(!source.isEmpty())conversation.asked(id);
        notifyViews();
    }
    JSONArray files()throws Exception{
        JSONArray files=read().optJSONArray("files36");return files==null?new JSONArray():files;
    }
    JSONObject file(String id)throws Exception{
        JSONArray data=files();
        for(int i=0;i<data.length();i++)if(id.equals(data.getJSONObject(i).getString("id")))return data.getJSONObject(i);
        throw new java.io.FileNotFoundException();
    }
    void addFile(JSONObject item)throws Exception{
        libraryRevision++;
        JSONObject data=read();JSONArray files=data.optJSONArray("files36"),rows=data.optJSONArray("journal34");
        if(files==null)files=new JSONArray();if(rows==null)rows=new JSONArray();
        files.put(item);
        String title=item.getString("name");
        rows.put(new JSONObject().put("id",UUID.randomUUID().toString()).put("file",item.getString("id")).put("mime",item.getString("mime"))
            .put("q",title).put("a",item.getString("mime").startsWith("image/")?"这张图，我收好了。":"嗯，放进文件里了。")
            .put("local",true).put("at",item.getLong("at")));
        persist(data.put("files36",files).put("journal34",rows));
        // A successful import changes what “the second one” can refer to.
        play.leavePastime();notifyViews();
    }
    void removeFile(String id)throws Exception{
        libraryRevision++;
        JSONObject data=read();JSONArray files=data.getJSONArray("files36"),rows=data.optJSONArray("journal34");
        for(int i=files.length()-1;i>=0;i--)if(id.equals(files.getJSONObject(i).getString("id")))files.remove(i);
        if(rows!=null)for(int i=rows.length()-1;i>=0;i--)if(id.equals(rows.getJSONObject(i).optString("file")))rows.remove(i);
        persist(data);notifyViews();
    }
    void note(String text)throws Exception{
        if(text.trim().isEmpty()||text.length()>4000)throw new IllegalArgumentException();
        record(text.trim(),"",0,true);notifyViews();
    }
    void change(String id,boolean delete)throws Exception{
        JSONObject data=read();JSONArray rows=data.getJSONArray("journal34");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(!row.getString("id").equals(id))continue;
            if(delete){
                libraryRevision++;rows.remove(i);
                for(int j=rows.length()-1;j>=0;j--){
                    JSONObject other=rows.getJSONObject(j);
                    if(id.equals(other.optString("promptedBy")))rows.remove(j);
                }
                Reunion.erased(data,id);Homecoming.erase(data,id);home.reset();
            }else row.put("star",!row.optBoolean("star"));
            persist(data);
            if(delete)Presence.erased(this,id);
            notifyViews();return;
        }
        throw new IllegalArgumentException();
    }
    void remove(){
        RoleSpeech.stop();resetReading();conversation.reset();home.reset();
        generation++;busy=false;status="";draft="";lastAnswer="";
        Presence.lastLine="";prefs.edit().remove(Presence.PLAN).remove("relayHost").remove("relay34").remove("verified34").apply();notifyViews();
    }
    void forget(){
        RoleSpeech.stop();resetReading();facts.reset();conversation.reset();home.reset();play.reset();care.reset();
        generation++;busy=false;status="";draft="";lastAnswer="";mood=action=0;
        Presence.lastLine="";prefs.edit().remove(Presence.PLAN).apply();
        try{JSONObject data=read();Reunion.erased(data,null);Homecoming.erase(data,null);persist(data.put("journal34",new JSONArray()));}
        catch(Exception ex){status="记录暂时无法清除，已保留原文件。";}notifyViews();
    }
    void watch(Runnable callback){if(!observers.contains(callback))observers.add(callback);}
    void unwatch(Runnable callback){observers.remove(callback);}
    private void notifyViews(){
        if(!busy)spoken.discard();
        for(Runnable r:new ArrayList<>(observers))r.run();
    }
    String day(){return new SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date());}
    int used(){return day().equals(prefs.getString("qday",""))?prefs.getInt("qcount",0):0;}
    int bond(){return Math.min(100,prefs.getInt("pet_bond",0));}
    int full(){
        long age=Math.max(0,System.currentTimeMillis()-prefs.getLong("pet_meal",0));
        return (int)Math.max(0,100-Math.min(100,age/360000L));
    }
    String feeling(){
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return (hour<6||hour>=23?"有点困":full()>60?"很满足":full()>20?"悠闲":"想吃饭")+" · 亲密 "+bond();
    }
    String touch(boolean meal){
        long now=System.currentTimeMillis();
        if(meal&&full()>90)return "肚子圆滚滚的，留一点等会儿再吃吧。";
        SharedPreferences.Editor e=prefs.edit();
        if(meal)e.putLong("pet_meal",now);
        if(now-prefs.getLong("pet_touch",0)>20000)e.putLong("pet_touch",now).putInt("pet_bond",Math.min(100,bond()+(meal?2:1)));
        e.apply();
        return meal?"啊呜！这一口好香，谢谢你。":bond()>8?"听见你的脚步啦，再摸一下嘛。":"嗯～这里刚刚好。";
    }
    boolean send(String input){return send(input,null);}
    boolean send(String input,Object microphone){
        if(busy||testing||input.trim().isEmpty())return false;
        spoken.begin(context,microphone,input.trim());
        facts.handled=false;play.pending="";care.deviceTurn=false;
        pendingFacts=null;externalTurn=false;fileTurn=false;
        pendingDocuments=null;currentReading=null;offlineReading=allowFollow=false;readingPhase=0;
        String q=Roles.current(context).stripCall(input.trim());
        if(LocalPrivacy.reserved(input)){
            reading.reset();conversation.clearCheckIn();
            play.beforeReply(this,"仅保存");facts.reset();care.reset();entrance.reset();
            String body=LocalPrivacy.noteBody(input);
            if(body.isEmpty()||body.length()>4000){status="请写入 1 到 4000 字。";notifyViews();return false;}
            try{record(body,"",0,true,true);status="";lastAnswer=Lang.pick(context,"嗯，只保存在这里。","うん、この端末にだけ保存したよ。");action=11;notifyViews();return true;}
            catch(Exception ex){status="本机存储不可用。";notifyViews();return false;}
        }
        if(q.length()>600){status="回复最多支持 600 字，长文字可在开头写「仅保存」。";notifyViews();return false;}
        final ReadingThread.Request follow=reading.take(this,q);
        currentReading=follow;
        Presence.observe(this,q);
        play.beforeReply(this,q);
        LocalActions.Answer local;
        try{
            LocalPrivacy.upgrade(this);
            if(follow!=null){
                conversation.clearCheckIn();local=null;
                if(!follow.problem.isEmpty()){
                    facts.handled=true;readingPhase=5;
                    finish(q,follow.problem,6,true,7);return true;
                }
            }else{
                local=conversation.checkIn(this,q);
                if(local==null)local=home.next(this,q);
                if(local==null)local=LocalActions.tryLocal(this,q);
            }
        }
        catch(Exception e){status="本机操作未完成。请检查通知权限或手机存储。";notifyViews();return false;}
        boolean ask=follow!=null||Grounding.asks(q);
        boolean disconnected=!ready();
        final boolean open=KnowledgeMode.isOpen(this);
        final boolean offlineRequested=KnowledgeMode.noWeb(q)||follow!=null&&follow.localOnly;
        offlineReading=offlineRequested||Grounding.direct(q);
        final boolean web=follow==null&&open&&KnowledgeMode.wantsWeb(q);
        final boolean outside=follow==null&&KnowledgeMode.outside(q);
        // The same decision grants the broader prompt and labels its result.
        // Social turns retain ordinary continuity even while the switch is on.
        final boolean expanded=open&&!offlineRequested&&(web||outside);
        if(local==null&&offlineRequested&&!ask){
            facts.handled=true;
            finish(q,"好，这次不联网。",0,true,11);
            return true;
        }
        if(local==null&&(web||KnowledgeMode.explicit(q)||outside)&&KnowledgeMode.privateQuery(q)){
            facts.handled=true;
            finish(q,"这句话可能含有私人内容，我没有拿去搜索。只告诉我想查的公开关键词吧。",6,true,7);
            return true;
        }
        if(local==null&&expanded&&disconnected){
            spoken.discard();
            finish(q,"千问还没连接。连上后，我才能帮你查这件事。",6,true,7);return true;
        }
        if(disconnected&&!ask&&(local==null||!facts.handled&&play.pending.isEmpty()&&"我在。".equals(local.text)
                &&q.matches("(你好|在吗)[。？！!?]*"))){
            try{
                Qwen.Reply r=conversation.offline(this,q);
                finish(q,r.answer,r.mood,true,Presence.motion(q,r),r);
                return true;
            }catch(java.io.IOException e){status="这句没有听清，再说一次吧。";notifyViews();return false;}
        }
        if(local!=null){
            busy=true;draft=q;status="";notifyViews();
            finish(q,local.text,local.mood,true,local.action,null,local.visit,local.home);return true;
        }
        final boolean localOnly=offlineRequested||Grounding.direct(q)||disconnected||(!open&&outside)||(used()>=DAILY&&ask&&!web);
        if(!localOnly&&used()>=DAILY){status="今天的 100 次联网请求已用完，仍可在本机记事和互动。";notifyViews();return false;}
        final int seq=++generation;
        final int revision=libraryRevision;
        final String state=Presence.context(this)+(Conversation.changeTopic(q)?"":Conversation.activity(play,SystemClock.elapsedRealtime()));
        final Roles.Role role=Roles.current(context);
        if(!web){
            if(follow!=null)readingPhase=ReadingBeat.AGAIN;
            else if(DocumentScope.hasName(q)||q.matches("(?s).*(?:文件|文档|资料|表格|截图|附件|笔记里).*"))readingPhase=ReadingBeat.START;
        }
        busy=true;draft=q;status=web?"正在联网搜索…":ask?"在翻记忆…":"正在想怎么回答你…";notifyViews();
        io.execute(()->{
            try{
                JSONArray library=web?new JSONArray():recent();
                JSONArray rows=KnowledgeMode.history(LocalPrivacy.forRequest(this,LocalPrivacy.sinceBoundary(library,role.id)));
                Grounding matches=new Grounding(q,!open&&outside&&KnowledgeMode.shopping(q),follow);
                if(follow!=null&&!follow.hasOrigin(library)){
                    matches.scope.problem=ReadingThread.MISSING;
                }else if(!web&&!Conversation.changeTopic(q))matches.scan(this,ask?KnowledgeMode.history(LocalPrivacy.forRequest(this,library)):rows);
                if(seq!=generation)return;
                if(revision!=libraryRevision)throw new java.io.IOException("memory changed");
                boolean combine=localOnly&&!open&&outside&&!offlineRequested&&!disconnected
                    &&!Grounding.direct(q)&&!KnowledgeMode.explicit(q)&&!KnowledgeMode.publicLookup(q)
                    &&!KnowledgeMode.shopping(q)&&!DialogueRules.unknown(q)&&used()<DAILY
                    &&matches.canCombineLocallySourcedAnswer();
                if((localOnly&&!combine)||matches.cannotAnswer()||ask&&matches.best.isEmpty()&&matches.filesOnly){
                    boolean missing=!open&&outside&&matches.best.isEmpty();
                    String answer=missing?KnowledgeMode.unknown(role):matches.local();
                    main.post(()->{
                        if(seq!=generation)return;
                        // A collection of earlier extracts (or a refusal) is
                        // not a new fact and must not become its own source.
                        facts.handled=true;
                        if(revision==libraryRevision)readingResult(matches);else readingPhase=5;
                        finish(q,revision==libraryRevision?answer:"记忆刚刚变了，请再问一次。",missing?6:0,true,missing?7:8);
                    });
                    return;
                }
                String access=key();
                // The question supplies the document scope. Never append a
                // second, unfiltered copy of recent turns to a named request.
                JSONObject request=web?KnowledgeMode.search(role,q):Qwen.payload(state,matches.scope.explicit()||combine?new JSONArray():rows,q,role,expanded);
                if(Lang.ja(context)){
                    if(web)request.put("language","ja");
                    else{
                        JSONObject first=request.getJSONArray("messages").getJSONObject(0);
                        first.put("content",first.getString("content")+"\n出力言語は日本語です。口調と設定を守り、本文は自然な日本語で。感情・動作の制御タグだけは指定どおり中国語で残すこと。");
                    }
                }
                if(combine||follow!=null){
                    JSONObject instruction=request.getJSONArray("messages").getJSONObject(0);
                    instruction.put("content",instruction.getString("content")+(follow==null?"":(follow.aspect.isEmpty()?"":"省略问题时，请接着核对"+follow.aspect+"。")+"这是接着问资料，已按用户提到的原顺序筛到本轮指定的文件。只给出一份时，就是对方所指的那一份，无需再按序号筛选。")+"这次只能综合所附本机摘录作答。没写到的内容请说明没有找到，不补充外部知识。");
                }
                if(!web)matches.attach(request);
                if(seq!=generation)return;
                if(revision!=libraryRevision||used()>=DAILY||open!=KnowledgeMode.isOpen(this))throw new java.io.IOException();
                prefs.edit().putString("qday",day()).putInt("qcount",used()+1).apply();
                Qwen.Reply reply=web?transport.complete(Qwen.SEARCH,access,request):companionReply(q,access,request,expanded);
                if(web&&Lang.ja(context)&&reply.answer.equals("这次没查到能核实的来源，我先不乱猜。"))
                    reply=new Qwen.Reply("[陌生][沉思]確かな出典を見つけられなかったよ。");
                final Qwen.Reply delivered=reply;
                String notice=matches.warning();
                String response=notice.isEmpty()?reply.answer:reply.answer+"\n"+notice;
                main.post(()->{
                    if(seq!=generation)return;
                    if(revision!=libraryRevision){
                        readingPhase=0;busy=false;draft="";status="记忆已变化，请重新提问。";notifyViews();return;
                    }
                    prefs.edit().putBoolean("verified34",true).apply();
                    if(!web){
                        readingResult(matches);
                        if(!matches.best.isEmpty())spoken.discard();
                    }
                    pendingFacts=web?null:matches.sources;
                    fileTurn=matches.sentFile||matches.scope.explicit()||!notice.isEmpty();
                    externalTurn=expanded;
                    finish(q,response,delivered.mood,false,Presence.motion(q,delivered),delivered);
                });
            }catch(Exception e){
                main.post(()->{if(seq==generation){
                    if(e instanceof Qwen.ResponseError)prefs.edit().putBoolean("verified34",false).apply();
                    readingPhase=0;busy=false;status=revision!=libraryRevision?"记忆已变化，请重新提问。":Qwen.explain(e);notifyViews();
                }});
            }
        });return true;
    }
    Qwen.Reply companionReply(String q,String access,JSONObject request,boolean open)throws Exception{
        Qwen.Reply r=transport.complete(Qwen.API,access,request);
        if(open)return r;
        Roles.Role role=Roles.current(context);
        return role.skin.spec.optBoolean("strictKnowledge",role.persona.equals(DialogueRules.ROLE))?DialogueRules.filter(q,r):r;
    }
    void finish(String q,String answer,int expression,boolean local,int act){
        finish(q,answer,expression,local,act,null);
    }
    private void finish(String q,String answer,int expression,boolean local,int act,Qwen.Reply body){
        finish(q,answer,expression,local,act,body,null,null);
    }
    private void finish(String q,String answer,int expression,boolean local,int act,Qwen.Reply body,Reunion.Change visit,Homecoming.Link link){
        if(local&&Lang.ja(context))answer=JapaneseAnswer.local(Roles.current(context),answer,body!=null);
        busy=false;draft=status="";lastAnswer=answer;mood=expression;action=act;
        boolean personal=facts.handled||visit!=null||fileTurn||currentReading!=null||readingPhase!=0
            ||pendingDocuments!=null||pendingFacts!=null&&pendingFacts.length()>0;
        prefs.edit().putLong("lastInteraction36",System.currentTimeMillis()).apply();
        if(!care.deviceTurn){
            Vitals.event(context,act,!facts.handled&&ActionBook.feeling(q).equals("comfort")?3:mood);
            play.after(this,q,mood);
        }
        if(body!=null)Conversation.enact(this,q,body,SystemClock.elapsedRealtime());
        try{
            String source=record(q,answer,mood,local,local&&(facts.handled||Grounding.localSummary(q,answer)),null,visit,link);
            if(!local&&body!=null&&!externalTurn&&!fileTurn&&!Conversation.changeTopic(q)&&!Conversation.listen(q))
                Presence.plan(this,q,body,System.currentTimeMillis(),source);
        }catch(Exception e){
            pendingDocuments=null;
            status="回复已收到，本轮对话未能保存。";
            if(visit!=null)lastAnswer="这次约定没能保存。等本机存储可用再试一次吧。";
        }
        replyRole=Roles.current(context).id;replySerial++;
        spoken.answer(this,q,lastAnswer,personal);
        notifyViews();
    }
}
