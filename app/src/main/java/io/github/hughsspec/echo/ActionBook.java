package io.github.hughsspec.echo;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

// Shared catalog. Roles supply a skin, never their own copy of a behavior.
final class ActionBook {
    static final String[] kinds={"","food","ai","camera","music","weather","messages","reading","clock","maps","games","shopping","gallery","video","echo","calendar"};
    static final HashMap<String,Integer> labels=new HashMap<>();
    static final LinkedHashMap<Pattern,String> verbs=new LinkedHashMap<>();
    static JSONObject library,actions,icons,periods;
    static JSONArray slots;
    static final Map<String,Acting.Track> tracks=new HashMap<>();
    static synchronized void load(Context c)throws Exception{
        if(library!=null)return;
        Cels.init(c);
        try(InputStream in=c.getAssets().open("actions.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            JSONObject data=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            slots=data.getJSONArray("slots");actions=data.getJSONObject("actions");icons=data.getJSONObject("icons");
            periods=data.getJSONObject("periods");
            for(int i=1;i<kinds.length;i++){
                for(String label:data.getJSONObject("labels").getString(kinds[i]).split("\\|"))labels.put(label,i);
                check(icons.getJSONArray(kinds[i]));
            }
            JSONObject commands=data.getJSONObject("commands");
            for(Iterator<String> it=commands.keys();it.hasNext();){
                String id=it.next();actions.getJSONObject(id);
                verbs.put(Pattern.compile("(?:"+commands.getString(id).replace(" ","")+")"),id);
            }
            for(Iterator<String> it=periods.keys();it.hasNext();)check(periods.getJSONArray(it.next()));
            JSONObject scores=data.getJSONObject("tracks");
            for(Iterator<String> it=scores.keys();it.hasNext();){
                String id=it.next();actions.getJSONObject(id);
                tracks.put(id,new Acting.Track(scores.getJSONArray(id)));
            }
            library=data;
        }
    }
    static void check(JSONArray set)throws Exception{
        if(set.length()==0)throw new IOException("empty repertoire");
        for(int i=0;i<set.length();i++)Roles.index(slots,actions.getJSONObject(set.getString(i)).getString("pose"));
    }
    static final class Skin {
        final JSONObject spec,pose,voice,replace,touch,direct;
        final int pace;
        final boolean boneOffers,quietOnCare;
        final Acting.Rig rig;
        final Stillness.Sheet quiet;
        final Stillness.Sheet handling;
        final float hands,reach,mouth,head,scale,side;
        Skin(String key)throws Exception{this(key,true);}
        Skin(String key,boolean includeCels)throws Exception{this(key,includeCels,false);}
        Skin(String key,boolean includeCels,boolean hasBinding)throws Exception{
            spec=library.getJSONObject("skins").getJSONObject(key);
            boneOffers=hasBinding&&spec.optBoolean("boneOffers");
            quietOnCare=spec.optBoolean("quietOnCare");
            rig=includeCels?Acting.Rig.optional(spec.optJSONObject("rig")):null;
            quiet=includeCels?sheet(spec.optJSONObject("quiet")):null;
            handling=includeCels?sheet(spec.optJSONObject("handling")):null;
            pose=section("poses");voice=section("lines");
            replace=section("replace");touch=section("touch");direct=section("direct");
            JSONObject a=section("anchors");
            hands=a.optInt("hands",78);reach=a.optInt("reach",67);mouth=a.optInt("mouth",49);
            head=(float)a.optDouble("head",12);scale=(float)a.optDouble("scale",1);side=a.optInt("side",25);
            pace=Math.min(230,Math.max(100,spec.optInt("pace",160)));
        }
        private JSONObject section(String key){
            JSONObject o=spec.optJSONObject(key);
            return o==null?new JSONObject():o;
        }
        private static Stillness.Sheet sheet(JSONObject spec)throws Exception{
            if(spec==null)return null;
            JSONArray poses=spec.optJSONArray("poses");
            if(poses==null||poses.length()<16||!Cels.available(spec.optString("file"))||
                    spec.has("restFile")&&!Cels.available(spec.optString("restFile")))return null;
            return new Stillness.Sheet(spec);
        }
        int duration(String id){
            JSONObject times=spec.optJSONObject("timing");
            int value=times==null?3000:times.optInt(id,3000);
            return Math.max(1350,Math.min(6200,value));
        }
        // Resolve aliases once, including chains. Unknown and cyclic targets
        // are unavailable and must never leave an invitation pending.
        String resolve(String id){
            if(id==null||id.isEmpty())return "none";
            for(int i=0;i<=replace.length();i++){
                if(id.equals("none"))return "none";
                String next=replace.optString(id,id);
                if(next.equals(id))return actions.optJSONObject(id)==null?"none":id;
                id=next;
            }
            return "none";
        }
        boolean hasTrack(String id){return tracks.containsKey(resolve(id));}
        boolean offers(){return rig!=null||boneOffers;}
        String reply(String key,String fallback){
            JSONObject replies=spec.optJSONObject("replies");
            return replies==null?fallback:replies.optString(key,fallback);
        }
        String forIcon(int k,int visits){
            if(k<=0||k>=kinds.length)return "none";
            JSONArray seq=icons.optJSONArray(kinds[k]);
            if(seq==null||seq.length()==0)return "none";
            for(int i=0;i<seq.length();i++){
                String id=resolve(seq.optString((visits+i)%seq.length()));
                if(!id.equals("none"))return id;
            }
            return "none";
        }
        String line(String id){
            id=resolve(id);
            // Never direct a user to tap a prop the renderer cannot offer.
            if(!offers()||!hasTrack(id)){
                switch(id){
                    case "ball":return "我来抛个球。";
                    case "gift":return "送给你。";
                    case "game":return "石头、剪刀、布！";
                }
            }
            return id.equals("none")?"":voice.optString(id,actions.optJSONObject(id).optString("line"));
        }
        int pose(String id){
            id=resolve(id);
            return id.equals("none")?0:slot(pose.optString(id,actions.optJSONObject(id).optString("pose")));
        }
        int contact(int region){return slot(touch.optString(String.valueOf(region),"listen"));}
    }
    static int slot(String name){
        for(int i=0;i<slots.length();i++)if(name.equals(slots.optString(i)))return i;
        return 0;
    }
    static String simple(String line){
        return CastNames.stripAny(line).toLowerCase(Locale.ROOT).replaceAll("[\\s,，.。！!？?、’'～~]","")

            .replaceFirst("^(?:你能不能|能不能|你可以|可以|能|麻烦你|请你|请|我想要|我想|来|please|couldyou|canyou|wouldyou)?(?:帮我|给我|跟我|陪我|和我|我们|让我看看|给你|一起)?","")
            .replaceFirst("(?:一下吧|好吗|好不好|可以吗|行吗|吧|啦|呀|嘛|吗|please)$","");
    }
    static String requested(String q){
        // Spoken brand aliases are only meaningful in a direct, complete trip request.
        if(q.matches("(?:你|你去|去|快去|帮我去|跑过去|过去|快|帮我)?(?:打|打打|打一打|击打|揍|捶|锤|敲|敲敲|拍|拍拍|戳|戳戳|敲一敲|碰一碰|拍一拍|教训|找|tap|punch|bonk|hit|knockon)(?:一拳|一下|两下|下|一顿|一记)?(?:那个|桌面上?的)?(?:chat)?gpt(?:的?图标)?(?:一下|两下|一拳|一顿|那家伙|试试)?"))return "chatgpt";
        if(q.matches("(?:去|快去|跑到|走到|到|去找)(?:chat)?gpt(?:的?图标)?(?:那边|那里)?(?:敲敲|敲一下|打一拳|打一下|击打|揍它|打招呼|打个招呼)?"))return "chatgpt";
        if(q.matches("(?:去|快去|帮我去)?(?:打|击打|揍|捶|锤|教训|punch|bonk|hit)(?:一下|下|两下|一拳|一顿)?(?:那个|桌面上?的)?[a-z0-9一-龥]+(?:一下|两下)?")){
            String name=q.replaceFirst("^(?:去|快去|帮我去)?(?:打|击打|揍|捶|锤|教训|punch|bonk|hit)(?:一下|下|两下|一拳|一顿)?(?:那个|桌面上?的)?","").replaceFirst("(?:的?图标)?(?:一下|两下)?$","");
            for(String app:labels.keySet())if(labels.get(app)==HomeGuide.AI&&app.replace(" ","").equals(name))return app;
        }
        if(!q.matches("^(?:去|帮我去|快去|敲|拍一拍|碰一碰|戳|打一下|找|到|跑到|走到|goto|tap|visit|knockon).*"))return "";
        for(String app:labels.keySet()){
            String name=app.replace(" ","");
            if(q.matches("(?:去|快去|帮我去|跑到|走到|到)?(?:找找?|敲一敲|敲敲|敲一下|敲|戳一下|戳戳|戳|拍一拍|碰一碰|打一下|看看|找一下|goto|tap|visit|knockon)?"+Pattern.quote(name)+"(?:的图标|图标)?(?:那里|那边|玩|玩一下|拍照|拍张照|吃饭|找饭|掏饭|找吃的|敲一下|打个招呼|听歌|看看|一下)?")&&!q.equals(name))return app;
        }
        return "";
    }
    static String command(String line){
        String q=simple(line);
        if(q.matches(".*(?:别|不要|不想|不必|不许|不用|停止|取消|dont|donot|记住|提醒|仅保存).*")||q.startsWith("不"))return "";
        // Only reduce the edges of a direct request. Keep the complete verb
        // match below so quoted commands and ordinary descriptions stay inert.
        q=q.replaceFirst("^(?:咱们|咱俩|我们俩?|咱两|你和我|你跟我|咱)?(?:一起)?(?:再来|来)?(?:向我|朝我|对我|帮我|陪我|跟我|给我|替我)?","")
            .replaceFirst("(?:给我看看|给我看|让我看看|让我瞧瞧|给我瞧瞧|送给我|送我|给我|给我吧|给大家看看|给大家看|行不行|好嘛|行不)?[啊呀呗嘛呢吧啦哦～]*$","");
        if(q.isEmpty()||SALUTE.matcher(q).matches())return "";
        q=q.replaceFirst("^去找相机(?=拍)","");
        String hit=lookup(q);
        if(!hit.isEmpty())return hit;
        if(q.startsWith("玩")){
            String game=lookup(q.substring(1));
            if("ball".equals(game)||"game".equals(game))return game;
        }
        // Keep determiner normalization local to nouns. A bare "一个" can
        // distinguish a different gesture and must not be dropped globally.
        q=q.replaceFirst("(?:一|几|两|三|多|[1-9])(?:只|个|颗|朵|架|张|盏|支|把|杯)(?=萤火虫|泡泡|星星|礼物|纸飞机|花|照片|舞|伞|茶)","")
            .replaceFirst("^(挥|招|击)(?:一挥|一招|一击|一下|个)(?=手|掌)","$1")
            .replaceFirst("一下$","");
        return lookup(q);
    }
    static String lookup(String q){
        for(Map.Entry<Pattern,String> e:verbs.entrySet())if(e.getKey().matcher(q).matches()||
            e.getKey().matcher("来"+q).matches())return e.getValue();
        return "";
    }
    static final Pattern SALUTE=Pattern.compile("(?:早安|早上好|早啊|早呀|午安|中午好|下午好|晚上好|你好|好久不见|嗨|hello|goodmorning)[啊呀呢啦哦哇]*");
    static final Pattern RETURN=Pattern.compile("^(?:我(?:们)?|终于|已经|刚才|刚|又|今天|现在|可算|总算|平安|顺利|安全|真的){0,6}"+
        "(?:回来|回家|回到家|到家|回到家里|回到宿舍|回到公司|回来找你)(?:了|啦|咯|喽|啦啦)[啊呀哦哇呢]*$");
    static final Pattern CARE=Pattern.compile("(?:好|有点|特别|很|太|真|真是|觉得|感觉|我|又|真心|超级)(?:累|疲惫|疲倦|疲劳|疲乏|难受|委屈|孤单|孤独|失落|难过)|"+
        "累(?:了|死|坏|惨|瘫|趴|得|到|透|爆)|筋疲力尽|精疲力尽|身心俱疲|疲惫不堪|心力交瘁|提不起劲|没(?:有)?(?:一点)?(?:力气|精力|精神)|"+
        "(?:腿|脚|手|胳膊)(?:都|也|快)?(?:抬不起来|迈不动|动不了|抬不动)|(?:力气|精力|精神)(?:都|也)?(?:没了|耗尽|用完)|"+
        "(?:快|要|都|人|身体)散架|(?:扛|撑|顶|熬)不住|被掏空|累垮|压力(?:好|太|很|特别|有点)?大|不开心|难过|想哭|求安慰|需要安慰|安慰(?:我|一下)");
    static final Pattern JOY=Pattern.compile("(?:我|我们|终于|又|总算|成功|顺利)(?:赢|考过|通过|做到|成功|完成|升职|涨薪|得奖|获奖|毕业|上岸|拿到奖)(?:了|啦|喽|咯|学金|牌|杯)|"+
        "(?:好|太|真|特别|很|超级)(?:开心|高兴|激动)|(?:放假|夺冠|拿下冠军|获奖|中奖|上岸|被录取|录取|拿到offer|收到offer)[了啦咯喽]|"+
        "(?:录取通知书?|offer)(?:终于|刚刚?|已经|总算)?(?:来|到|收到|发下)[了啦]|(?:收到|拿到|等到)(?:了)?(?:录取通知|offer|奖学金)|"+
        "(?:工资|奖金|奖学金|薪水)(?:终于|已经|刚刚?|总算)?(?:到账|发了|发啦)|第一(?:名)?(?:居然|竟然|就)?是我|(?:拿了|拿到|得了|考了|排在)第一");
    static String feeling(String q){
        if(q.startsWith("仅保存")||q.matches("(?s).*(记住|提醒|别再|不需要安慰|不用安慰|别安慰|不要安慰|别理我|别打扰|别说话).*"))return "";
        String response="";
        // Negation belongs to its clause. A complaint about chores after
        // saying one is exhausted should not silence a caring response.
        for(String part:q.toLowerCase(Locale.ROOT).split("[,，。.!！?？;；\\n…]+")){
            String s=CastNames.stripAny(part).replaceAll("[\\s~～]","");
            if(s.isEmpty()||s.matches(".*(?:假如|如果|要是|希望|是不是|会不会|有没有|能不能|为什么|怎么才能|听说|比如|据说|据我所知|[吗么]$).*"))continue;
            if(s.matches(".*(?:没(?:有)?|并不|并非|不再|不是|别|不想|不必|不用|不许|不要|不太|不怎么|未能|还未|没能|从未|不)(?:那么|很|太|特别|再|觉得|感觉)?(?:累|疲惫|难过|孤单|开心起来|想哭|回家|回来|到家|睡|安慰|想你|喜欢你).*"))continue;
            if(CARE.matcher(s).find())return "comfort";
            if(SALUTE.matcher(s).matches()){if(response.isEmpty())response="hello";continue;}
            if(s.matches(".*(?:没|未|不|(?<!特)别|并非|无缘|差点|差一点|本来|以为|万一|将要|还要|想要|快要|可能|也许).*"))continue;
            if(JOY.matcher(s).find())response="stars";
            else if(s.matches(".*(?:我先睡|我要睡|准备睡|好困啊|我要休息|我想睡|晚安).*"))response="sleep";
            else if(response.isEmpty()&&RETURN.matcher(s).matches())response="hello";
            else if(response.isEmpty()&&s.matches(".*(?:谢谢你陪我|好喜欢你|我想你了|谢谢你啦|辛苦你啦).*"))response="heart";
        }
        return response;
    }
    static String period(int hour,int energy){
        return hour<7||hour>=22?"night":energy<32?"tired":hour<11?"morning":hour<18?"day":"evening";
    }
}
