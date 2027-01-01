package io.github.hughsspec.echo;

import android.content.SharedPreferences;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import org.json.*;

// Long-term facts and conversation history have different lifetimes. A fact's
// opaque ID lives only as long as that exact fact. Editing it retires the ID;
// re-adding the same text later must not resurrect earlier conversations.
final class LocalPrivacy {
    private static final String IDS="factIds52", BLOCKED="retiredRows52";
    // Older clients only protected instructions at character zero. Never
    // include such turns in conversation, search, or grounding after upgrade.
    static final Pattern ONLY=Pattern.compile("仅[\\s\\p{Z}\\p{Cf}]*保[\\s\\p{Z}\\p{Cf}]*存|保[\\s\\p{Z}\\p{Cf}]*存[\\s\\p{Z}\\p{Cf}]*(?:の[\\s\\p{Z}\\p{Cf}]*み|だ[\\s\\p{Z}\\p{Cf}]*け)");
    static boolean reserved(String text){return (text.indexOf('仅')>=0||text.indexOf('保')>=0)&&ONLY.matcher(text).find();}
    static String noteBody(String input){
        String topic=CastNames.stripAny(input.trim());
        Matcher marker=ONLY.matcher(topic);
        if(marker.lookingAt())return topic.substring(marker.end()).replaceFirst("^[、，,：:\\s　]*","").trim();
        // Keep an ambiguous prefix intact rather than discarding a user's text.
        return input.trim();
    }
    final JSONArray facts,ids;
    private final Set<String> active=new HashSet<>(),blocked=new HashSet<>();
    private boolean resolved;

    // On older installs both sides of a correction may still be visible
    // in the editor. Filter them for retrieval and dependent turns only.
    private void resolveCorrections()throws Exception{
        if(resolved)return;
        Set<String> keys=new HashSet<>();
        for(int i=facts.length()-1;i>=0;i--){
            String fact=facts.getString(i);
            Matcher p=Recall.PREF.matcher(fact);
            boolean current=true;
            if(p.matches()){
                current=keys.add("pref:"+Recall.preference(p));
                if("最喜欢".equals(p.group(1))&&p.group(2)!=null)
                    current&=keys.add("favorite:"+p.group(2));
            }else if(Recall.NAME.matcher(fact).matches()){
                current=keys.add("name");
            }else{
                Matcher field=MemoryTalk.FIELD.matcher(fact);
                if(field.matches())current=keys.add("field:"+Recall.personalField(field));
            }
            if(!current)active.remove(ids.getString(i));
        }
        resolved=true;
    }
    boolean current(int index)throws Exception{
        resolveCorrections();
        return active.contains(ids.getString(index));
    }

    private LocalPrivacy(JSONObject data)throws Exception{
        facts=data.getJSONArray("list");
        ids=data.getJSONArray(IDS);
        if(ids.length()!=facts.length())throw new IOException("invalid memory index");
        for(int i=0;i<ids.length();i++){
            String id=ids.getString(i);
            if(id.isEmpty()||!active.add(id))throw new IOException("invalid fact id");
        }
        JSONArray withheld=data.getJSONArray(BLOCKED);
        for(int i=0;i<withheld.length();i++)blocked.add(withheld.getString(i));
    }

    // Before file provenance was recorded, a live chat could silently have
    // received file text on a topic-only question. Those rows have factRefs
    // even when that array is empty. Retain the user's words for topic recall,
    // never the untraceable generated answer. Do not rewrite the journal.
    static boolean legacyReply(JSONObject row){
        // 3.7–5.1 predate both the external flag and the fact reference array.
        return !row.optBoolean("local",true)&&!row.has("fileDerived")
            &&(!row.has("external")||row.has("factRefs"));
    }
    static boolean fileTurn(JSONObject row){
        if(row.has("fileDerived"))return row.optBoolean("fileDerived",true);
        if(row.optBoolean("local",true))return false;
        String q=row.optString("q"),a=row.optString("a");
        return DocumentScope.hasName(q)||DocumentScope.hasName(a)||Grounding.direct(q)
            ||q.contains("文件")||q.contains("附件")||q.contains("资料")||q.contains("文档")
            ||a.contains("没读到正文")||a.contains("只读到了部分内容");
    }
    boolean excluded(JSONObject row)throws Exception{
        if(fileTurn(row))return true;
        if(row.optBoolean("local")&&!row.optString("a").isEmpty()){
            // Older proactive rows listed the speaker as the question.
            String speaker=row.optString("q").replaceFirst("提醒你$","");
            Roles.Role role=CastNames.catalog.names.get(speaker.toLowerCase(Locale.ROOT));
            if(role!=null&&role.name.equals(speaker))return true;
        }
        if(reserved(row.optString("q"))||reserved(row.optString("a"))||row.optBoolean("private")||row.optBoolean("external")||(row.has("tombstone")&&row.optBoolean("tombstone",true))
            ||row.optBoolean("deleted")||blocked.contains(row.optString("id")))return true;
        if(!row.has("factRefs"))return false;
        resolveCorrections();
        JSONArray refs=row.getJSONArray("factRefs");
        for(int i=0;i<refs.length();i++)if(!active.contains(refs.getString(i)))return true;
        return false;
    }
    // Build a separate view. Never rewrite, scrub, or flag the journal itself.
    static JSONArray forRequest(PetMind m,JSONArray rows)throws Exception{
        LocalPrivacy policy=read(m);
        JSONArray visible=new JSONArray();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(!policy.excluded(row))visible.put(row);
        }
        return visible;
    }
    // A refusal is private. Apply its boundary before filtering private rows.
    // Direct history requests still have their own, separately filtered lookup.
    static JSONArray sinceBoundary(JSONArray rows,int role)throws Exception{
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject r=rows.getJSONObject(i);
            if(!r.optBoolean("dialogueEnd")||r.optInt("skin",-1)!=role)continue;
            JSONArray after=new JSONArray();
            for(int j=i+1;j<rows.length();j++)after.put(rows.get(j));
            return after;
        }
        return rows;
    }
    private static JSONObject load(PetMind m)throws Exception{
        return m.prefs.contains(LocalActions.MEMORY)?m.open(m.prefs.getString(LocalActions.MEMORY,""))
            :new JSONObject().put("list",new JSONArray());
    }
    static synchronized LocalPrivacy read(PetMind m)throws Exception{
        JSONObject data=load(m);
        if(!data.has(IDS)){
            if(!m.prefs.contains(LocalActions.MEMORY)&&!m.prefs.contains(PetMind.VAULT))
                return new LocalPrivacy(data.put(IDS,new JSONArray()).put(BLOCKED,new JSONArray()));
            data=write(m,data,data.getJSONArray("list"));
        }
        return new LocalPrivacy(data);
    }
    static void upgrade(PetMind m)throws Exception{read(m);}
    static synchronized void save(PetMind m,JSONArray next)throws Exception{
        write(m,load(m),next);
        m.memoryChanged();
    }
    private static JSONObject write(PetMind m,JSONObject data,JSONArray next)throws Exception{
        boolean legacy=!data.has(IDS);
        JSONArray old=data.getJSONArray("list");
        LocalPrivacy previous=legacy?null:new LocalPrivacy(data);
        Map<String,String> existing=new HashMap<>();
        for(int i=0;i<old.length();i++)existing.put(old.getString(i),legacy?"":previous.ids.getString(i));
        JSONArray ids=new JSONArray();
        for(int i=0;i<next.length();i++){
            String id=existing.remove(next.getString(i));
            ids.put(id==null||id.isEmpty()?UUID.randomUUID().toString():id);
        }
        Set<String> withheld=legacy?new LinkedHashSet<>():previous.blocked;
        SharedPreferences.Editor edit=m.prefs.edit();
        if(legacy||!existing.isEmpty()){
            JSONArray history=m.recent();
            Retired retired=new Retired();
            for(String removed:existing.keySet())retired.add(removed);
            if(legacy)retired.importHistory(history,next);
            Set<String> retained=new HashSet<>();
            for(int i=0;i<history.length();i++){
                JSONObject row=history.getJSONObject(i);
                String id=row.getString("id");
                if(withheld.contains(id)||retired.contains(row.optString("q"))||retired.contains(row.optString("a")))
                    retained.add(id);
            }
            withheld=retained;
            // A retired fact cannot lend its source to a later question.
            if(!existing.isEmpty()||!retired.terms.isEmpty()){
                Presence.lastLine="";
                if(m.prefs.contains(Presence.PLAN))try{
                    JSONObject plan=m.open(m.prefs.getString(Presence.PLAN,""));
                    if(plan.optInt("schema")!=61||withheld.contains(plan.optString("source")))edit.remove(Presence.PLAN);
                }catch(Exception ex){edit.remove(Presence.PLAN);}
            }
        }
        // One encrypted commit; no duplicate deleted text, no change to user-visible records.
        data.put("list",next).put(IDS,ids).put(BLOCKED,new JSONArray(withheld));
        if(!edit.putString(LocalActions.MEMORY,m.seal(data)).commit())throw new IOException("memory write");
        return data;
    }

    // Earlier releases did not track sources. Recover explicit statements and
    // quoted values from local management turns, then match both sides of old
    // conversations. Matching runs on mutation / first upgrade only.
    private static final class Retired {
        final Set<String> terms=new HashSet<>();
        static final Pattern RELATION=Pattern.compile("(?:叫做|名为|叫|是|在|为|[:：=])\\s*(.+)$");
        static final Pattern QUOTE=Pattern.compile("「([^」]+)」");
        static final Pattern LIST_ITEM=Pattern.compile("(?m)^\\d+\\s*·\\s*(.+)$");
        static final Pattern SKIP=Pattern.compile("[\\p{Z}\\p{P}\\s]+");
        static String normalized(String s){
            // Keep symbols such as emoji, fold full-width digits and Latin case.
            return SKIP.matcher(java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)).replaceAll("");
        }
        void term(String s){
            String value=normalized(s);
            if(!value.isEmpty())terms.add(value);
        }
        void add(String fact){
            term(fact);
            Matcher name=Recall.NAME.matcher(fact),pref=Recall.PREF.matcher(fact);
            Matcher field=MemoryTalk.FIELD.matcher(fact),relation=RELATION.matcher(fact);
            if(name.matches())term(name.group(1));
            else if(pref.matches())term(Recall.preference(pref));
            else if(field.matches())term(field.group(2));
            else if(relation.find())term(relation.group(1));
        }
        boolean contains(String s){
            if(terms.isEmpty()||s.isEmpty())return false;
            String value=normalized(s);
            for(String term:terms)if(value.contains(term))return true;
            return false;
        }
        void importHistory(JSONArray rows,JSONArray next)throws Exception{
            Set<String> current=new HashSet<>();
            for(int i=0;i<next.length();i++)current.add(normalized(next.getString(i)));
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                if(!row.optBoolean("local",true)||row.has("file"))continue;
                String answer=row.optString("a");
                if(answer.isEmpty())continue;
                String q=CastNames.stripAny(MemoryTalk.tidy(row.optString("q")))
                    .replaceFirst("^(?:请|麻烦)?(?:你(?!可以叫我))?(?:帮我|替我|给我)?","")
                    .replaceFirst("^(?:不对|改一下|说错了)[，, ]+","");
                Matcher add=MemoryTalk.ADD.matcher(q),name=Recall.NAME.matcher(q),edit=MemoryTalk.CHANGE.matcher(q);
                String value="";
                if(add.matches()&&!q.startsWith("记住了什么"))value=MemoryTalk.tidy(add.group(1));
                else if(name.matches()&&Recall.safe(name.group(1)))value="以后叫我"+name.group(1);
                else if(Recall.PREF.matcher(q).matches()&&Recall.safe(q))value=q;
                if(!value.isEmpty()&&!current.contains(normalized(value)))add(value);
                if(answer.startsWith("改好了")&&edit.matches()){
                    String target=normalized(edit.group(1));
                    if(!target.isEmpty()&&current.stream().noneMatch(v->v.contains(target)))add(edit.group(1));
                }
                if(answer.startsWith("改好了")||answer.startsWith("要忘掉")||answer.contains("要改成什么")){
                    Matcher quoted=QUOTE.matcher(answer);
                    if(quoted.find()&&!current.contains(normalized(quoted.group(1))))add(quoted.group(1));
                }
                if(answer.startsWith("我记着 ")||answer.startsWith("我最近记下了这些")){
                    Matcher item=LIST_ITEM.matcher(answer);
                    while(item.find())if(!current.contains(normalized(item.group(1))))add(item.group(1));
                }
            }
        }
    }
}
