package io.github.hughsspec.echo;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

// Optional character data. Each branch uses a catalog action, never a skin
// bitmap or a call to a model. The chooser keeps no user text or file data.
final class Motive {
    private static JSONObject library;
    private static synchronized JSONObject library(Context c){
        if(library!=null)return library;
        try(InputStream in=c.getAssets().open("motives.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;
            while((n=in.read(b))!=-1)out.write(b,0,n);
            library=new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
        }catch(Exception e){library=new JSONObject();}
        return library;
    }
    static String greeting(Context c,Roles.Role role,String key,String fallback){
        JSONObject all=library(c).optJSONObject("_socialJa");
        JSONObject row=all==null?null:all.optJSONObject(role.style);
        return row==null?fallback:row.optString(key,fallback);
    }
    static final class Choice {
        final List<String> words;
        final String action,line;
        final Choice ending;
        Choice(ActionBook.Skin skin,JSONArray a,JSONArray end,boolean ja)throws JSONException{
            words=Arrays.asList(a.getString(0).split("\\|"));
            action=skin.resolve(a.getString(1));line=a.getString(ja?3:2);
            ending=end==null?null:new Choice(skin,end,null,ja);
        }
        boolean available(){
            return !action.equals("none")&&!line.isEmpty()&&Acting.offerCode(action)==0&&
                (ending==null||ending.available()&&!ending.action.equals(action));
        }
        // Only an explicit cue while the short revision window is open.
        boolean continues(String raw){
            if(ending==null)return false;
            String v=Episode.words(raw);
            return ending.words.contains(v)||v.matches("然后呢|接下来呢|后来呢|继续吧?|接着来|それで|それから|続けて|続きは|次は");
        }
    }
    static final class Episode {
        final String when,action,prompt,why,no,idle;
        final Choice left,right,preferred;
        final String opinion;
        final List<String> calls;
        final boolean shared;
        int interest;
        Episode(ActionBook.Skin skin,JSONObject data,boolean ja)throws JSONException{
            this(skin,data,ja,false);
        }
        Episode(ActionBook.Skin skin,JSONObject data,boolean ja,boolean shared)throws JSONException{
            this.shared=shared;
            when=data.optString("when","any");JSONArray open=data.getJSONArray("start");
            String start=open.getString(0);
            action=shared&&start.matches("sit|companion")?start:skin.resolve(start);
            prompt=open.getString(ja?3:1);why=open.getString(ja?4:2);
            no=data.getString(ja?"declineJa":"decline");idle=data.getString("idle");
            calls=data.has("call")?Arrays.asList(data.getString("call").split("\\|")):Collections.emptyList();
            left=new Choice(skin,data.getJSONArray("left"),data.optJSONArray("leftEnd"),ja);
            right=new Choice(skin,data.getJSONArray("right"),data.optJSONArray("rightEnd"),ja);
            JSONArray pick=data.optJSONArray("prefer");
            preferred=pick!=null&&"right".equals(pick.optString(0))?right:left;
            String reason=pick==null?"":pick.optString(ja?2:1).trim();
            opinion=reason.isEmpty()?"我想选"+preferred.words.get(0)+"。":reason;
        }
        boolean available(){
            return !action.equals("none")&&Acting.offerCode(action)==0&&left.available()&&right.available()&&
                !prompt.isEmpty()&&!why.isEmpty()&&!no.isEmpty()&&idle.matches("glance|breathe|tidy|rest");
        }
        // Whole utterances only. A question about a choice must never be
        // mistaken for an instruction, a reminder or a request to use a device.
        static String words(String line){
            return line.toLowerCase(Locale.ROOT).replaceAll("[，。！!？?、,~～　\\s]","");
        }
        boolean opinionAsked(String line){
            if(words(line).matches("どっちがいい|どっちにする|どっちが好き|どっちがおすすめ|あなたは|君は|どう思う|おすすめは|どうして|なぜ"))return true;
            return words(line).matches("(?:那|如果是|换成)?你(?:自己)?(?:呢|觉得|怎么看|(?:会|想)?怎么选|"+
                "(?:会|想|更想|更|最)?(?:选|喜欢|想要|偏向|觉得)(?:哪[个种边]|哪一个|哪个更好|哪个好|什么)|的选择是啥)(?:呢|呀|啊)?|为什么(?:是这两个|呀|呢)?");
        }
        boolean decline(String line){
            if(words(line).matches("また今度|またあとで|今はいい|今日はいい|やめて|やめよう|やめる|やめとく|もういい|やだ|いいえ|今はやめて|また今度ね|今は無理|不想了|先停一下|不继续了|先不继续|先停停|不来了"))return true;
            return words(line).matches("(?:两个|两种)?(?:都)?(?:不想选|不选|不玩了?|不要了?|不想要|算了|下次|先不了|先不玩|不了|不想玩了?|不玩这个|没空|等会儿?|忙着呢|不感兴趣|停下?|stop|no)(?:吧|啦)?");
        }
        Choice choose(String line){return choose(line,null);}
        Choice choose(String line,Choice previous){
            String v=words(line).replaceFirst("(?:吧|啦|呀|啊|呢|好了)$","");
            if(previous!=null){
                // A completed invitation only accepts a short, explicit revision.
                // Bare '好', '嗯', numbers and unrelated commands are not revisions.
                if(v.matches("(?:那|那就|还是)?(?:换成?|改成?|选|试试|看看)?(?:另一个|另外一个|另一种|另一个选项|另外那个)|换一个"))
                    return previous==left?right:left;
                if(v.matches("もう一つのほう|もう片方|もう一つ|反対のほう|別のほう|やっぱりもう一つ"))return previous==left?right:left;
                if(v.startsWith("やっぱり"))v=v.substring("やっぱり".length()).replaceFirst("(?:にする|にして)$","");
                else if(!v.matches("(?:不对|还是|改|换|重新选|我改|我换|我还是|那还是|那就|那我还是).*"))return null;
                v=v.replaceFirst("^不对","").replaceFirst("^(?:那)?(?:我)?(?:还是|重新选|改选|改成|换成|换到|换|改)","");
            }
            if(previous==null&&v.matches("(?:好|好呀|好啊|嗯+|行|行呀|可以|来吧|都行|yes|ok|うん|はい|いいよ|いいね|お任せ|おまかせ|任せる|任せた|好きなほうで|選んで)|(?:那|那就)?(?:听你的|按你说的|随你|你选|你来选|你决定|你来决定)"))return preferred;
            v=v.replaceFirst("^(?:那就|那|就)?(?:我想要|我想看|我想|我选|我要|我喜欢|我觉得|选|要|就)?","");
            if(left.words.contains(v)||v.matches("第一个|前者|第一种|1|前面那个|前一个|前边那个|第一个选项|一つ目|ひとつめ|一番目|１|前者で|最初の方|最初のほう"))return left;
            if(right.words.contains(v)||v.matches("第二个|后者|第二种|2|后面那个|后一个|后边那个|第二个选项|二つ目|ふたつめ|二番目|２|後者|後者で|後の方|後のほう"))return right;
            return null;
        }
        int weight(int hour,boolean fed,boolean allowFood,int mood){
            switch(when){
                case "day":if(hour>=18)return 0;break;
                case "evening":if(hour<18)return 0;break;
                case "fed":if(!fed)return 0;break;
                case "hungry":if(fed||!allowFood)return 0;break;
                case "any":break;
                default:return 0;
            }
            int w=when.equals("any")?2:4;
            if(mood==1&&action.matches("notes|bubble|photo|stars"))w+=3;
            if(mood==2&&action.matches("mail|book|look"))w+=3;
            return Math.max(1,w+interest);
        }
    }
    final Roles.Role role;
    final boolean japanese;
    final ArrayList<Episode> episodes=new ArrayList<>(),signature=new ArrayList<>();
    private final ArrayList<Episode> invitations=new ArrayList<>();
    Episode request(String input){
        if(input.length()>60)return null;
        String q=Episode.words(input);
        for(Episode e:signature)if(e.calls.contains(q))return e;
        return null;
    }
    static final class Pastime {
        final String action,tail,why,then,ending;
        final int pose,min,max;
        Pastime(Roles.Role role,JSONArray row)throws JSONException{
            String id=row.getString(0);
            pose=id.equals("sit")?10:id.equals("companion")?12:0;
            action=pose==0?role.skin.resolve(id):role.allowed[pose]?id:"none";
            min=Math.max(2600,Math.min(19000,row.getInt(1)));
            max=Math.max(min,Math.min(21000,row.getInt(2)));
            tail=row.getString(3);why=row.getString(4);
            then=row.optString(5,"");ending=row.optString(6,"");
        }
        boolean fits(int hour,int energy){
            if(hour<17&&action.equals("firefly"))return false;
            if((hour<8||hour>=22)&&!action.matches("book|sit|companion|rest|tea|map|firefly|look|flower"))return false;
            return energy>=34||!action.matches("heart|bubble|notes|photo|mail");
        }
    }
    final ArrayList<Pastime> solo=new ArrayList<>();
    // Optional continuations attach to a pastime actually displayed by this
    // skin. They never enter the generic pool of random questions.
    private final HashMap<String,Episode> shared=new HashMap<>();
    private static boolean ready(ActionBook.Skin skin,Choice branch){
        return branch.ending!=null&&skin.hasTrack(branch.action)&&skin.hasTrack(branch.ending.action);
    }
    Episode join(PetMind mind,Pastime pastime){
        if(pastime==null||!solo.contains(pastime))return null;
        Episode e=shared.get(pastime.action);
        if(e==null)return null;
        if(CarePreferences.avoid(mind,e.action)||CarePreferences.avoid(mind,e.left.action)
            ||CarePreferences.avoid(mind,e.right.action)||CarePreferences.avoid(mind,e.left.ending.action)
            ||CarePreferences.avoid(mind,e.right.ending.action))return null;
        return e;
    }
    int cursor;
    Episode last,prior;
    private void read(JSONArray list,boolean extra){
        // Signature rows share action IDs across languages. Each branch can
        // end with a second, user-cued action in the same catalog.
        boolean ja=extra&&japanese;
        for(int i=0;list!=null&&i<list.length();i++){
            try{
                Episode e=new Episode(role.skin,list.getJSONObject(i),ja);
                if(!e.available())continue;
                if(extra&&(e.calls.isEmpty()||e.left.ending==null||e.right.ending==null))continue;
                (extra?signature:episodes).add(e);
                if(!japanese||extra)invitations.add(e);
            }catch(JSONException ignored){/* One unfinished scene must not disable the rest. */}
        }
    }
    Motive(Context context,Roles.Role role){
        this.role=role;
        japanese=Lang.ja(context);
        read(library(context).optJSONArray(role.style),false);
        JSONObject extra=library(context).optJSONObject("_signature");
        if(extra!=null)read(extra.optJSONArray(role.style),true);
        JSONObject all=library(context).optJSONObject("_solo");
        JSONArray tasks=all==null?null:all.optJSONArray(role.style);
        for(int i=0;tasks!=null&&i<tasks.length();i++){
            try{
                Pastime item=new Pastime(role,tasks.getJSONArray(i));
                if(!item.action.equals("none")&&Acting.offerCode(item.action)==0&&
                    item.tail.matches("glance|wonder|tidy|breathe|pleased"))solo.add(item);
            }catch(JSONException ignored){/* Other actions and normal idle remain available. */}
        }
        JSONObject together=library(context).optJSONObject("_join");
        JSONArray links=together==null?null:together.optJSONArray(role.style);
        for(int i=0;links!=null&&i<links.length();i++){
            try{
                Episode e=new Episode(role.skin,links.getJSONObject(i),japanese,true);
                if(!e.available()||!ready(role.skin,e.left)||!ready(role.skin,e.right)
                    ||e.left.action.equals(e.right.action)||shared.containsKey(e.action))continue;
                for(Pastime item:solo)if(item.action.equals(e.action)){
                    shared.put(e.action,e);break;
                }
            }catch(JSONException ignored){/* An incomplete optional branch is not playable. */}
        }
    }
    Episode pick(Random dice,int hour,boolean fed,boolean allowFood,int mood,String lastAct){
        return pick(dice,hour,fed,allowFood,mood,lastAct,"");
    }
    Episode pick(Random dice,int hour,boolean fed,boolean allowFood,int mood,String lastAct,String avoid){
        Episode choice=null;int total=0;
        for(Episode e:invitations){
            if(e==last||lastAct.equals(e.action)||avoid.equals(e.action))continue;
            int w=e.weight(hour,fed,allowFood,mood);
            if(w==0)continue;
            if(e==prior)w=1;
            total+=w;if(dice.nextInt(total)<w)choice=e;
        }
        return choice;
    }
    void remember(Episode e){prior=last;last=e;}
    // A connected pair uses two places in the existing rotation, never a
    // second scheduler. Only actual supported solo actions may finish a pair.
    Pastime ending(Pastime first,int hour,int energy){
        if(first==null||first.then.isEmpty()||first.ending.isEmpty()||first.then.equals(first.action))return null;
        for(Pastime a:solo)if(a.action.equals(first.then)&&a.pose==0&&a.fits(hour,energy))return a;
        return null;
    }
    void consume(Pastime item){
        int pos=solo.indexOf(item);
        if(pos>=cursor)Collections.swap(solo,cursor++,pos);
    }
    private boolean opened;
    Pastime next(String lastAction,int hour,int energy,Random dice){
        // If we shuffle partway through the search, scan the new order once
        // in full. Otherwise the only eligible nighttime activity can move
        // behind the cursor, making a false empty turn and a long dead pause.
        if(!opened){
            opened=true;
            // Later in the day, a quieter start. On mornings use another
            // available two-part activity, without consuming the first one.
            if(hour<12||hour>=18){
                for(int i=solo.size()-1;i>0;i--){
                    Pastime a=solo.get(i);
                    if(a.fits(hour,energy)&&!a.action.equals(lastAction)&&
                        (hour<8||hour>=22||ending(a,hour,energy)!=null)){
                        Collections.swap(solo,0,i);break;
                    }
                }
            }
        }
        int remaining=cursor==0?solo.size():2*solo.size()-cursor;
        while(remaining-->0){
            if(cursor==solo.size()){
                cursor=0;
                // Preserve the opening sequence, then vary the next session
                // so returning to a favorite pastime doesn't form a metronome.
                Collections.shuffle(solo,dice);
            }
            Pastime item=solo.get(cursor++);
            if(item.action.equals(lastAction))continue;
            if(item.fits(hour,energy))return item;
        }
        return null;
    }
}
