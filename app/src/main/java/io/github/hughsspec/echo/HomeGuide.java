package io.github.hughsspec.echo;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;
import java.util.regex.Pattern;

// Only Xiaomi Home events are subscribed. No gestures, snapshots, action calls,
// unfiltered window lists, node history, telemetry, or model access.
public final class HomeGuide extends AccessibilityService implements DeskWalk.Source {
    static final String HOME="com.miui.home";
    static final int NONE=0,FOOD=1,AI=2;
    private static HomeGuide bound;
    private boolean possible;
    private long readyAt;
    private int revision;
    static boolean connected(){return bound!=null;}
    static void disable(){
        HomeGuide g=bound;
        if(g!=null){g.detach();g.disableSelf();}
    }
    static HomeGuide current(){return bound;}
    static boolean launcher(CharSequence pkg){return HOME.contentEquals(pkg==null?"":pkg);}
    static int kind(CharSequence value){return ActionBook.labels.getOrDefault(label(value),NONE);}
    // A comma can also introduce a search result, a snippet or a second icon.
    // Only accept known, non-content launcher metadata after the actual label.
    private static final Pattern BADGE=Pattern.compile(
        "(?:双开|应用双开|分身|dual app|(?:有\\s*)?\\d{1,4}\\+?\\s*(?:(?:条|个)\\s*)?(?:未读|新)?(?:通知|消息)|"+
        "\\d{1,4}\\+?\\s+(?:(?:unread|new)\\s+)?(?:messages?|notifications?))");
    private static final Pattern BREAK=Pattern.compile("[，,、\\n。；;]");
    private static boolean absentOrBadge(CharSequence value){
        return value==null||value.length()==0||value.length()<=60&&
            BADGE.matcher(value.toString().trim().toLowerCase(Locale.ROOT)).matches();
    }
    static String label(CharSequence value){
        if(value==null||value.length()>60)return "";
        String normalized=value.toString().trim().toLowerCase(Locale.ROOT);
        if(ActionBook.labels.containsKey(normalized))return normalized;
        String[] parts=BREAK.split(normalized,-1);
        String name=parts[0].trim();
        if(!ActionBook.labels.containsKey(name))return "";
        for(int i=1;i<parts.length;i++)if(!BADGE.matcher(parts[i].trim()).matches())return "";
        return name;
    }
    // A match holds only an animation category and a transient screen rectangle.
    static final class Target {
        final int kind;
        int alias;
        final Rect rect;
        Target(int k,Rect r){kind=k;rect=new Rect(r);}
        boolean same(Target b){
            return b!=null&&kind==b.kind&&alias==b.alias&&Math.abs(rect.centerX()-b.rect.centerX())<=3
                &&Math.abs(rect.centerY()-b.rect.centerY())<=3&&Math.abs(rect.width()-b.rect.width())<=4
                &&Math.abs(rect.height()-b.rect.height())<=4;
        }
    }
    static final class Page {
        final int window;
        final ArrayList<Target> icons=new ArrayList<>();
        private final HashSet<Integer> conflicts=new HashSet<>();
        private final ArrayList<Rect> disputed=new ArrayList<>();
        final Rect screen;
        final float density;
        int left=260;
        Page(int id,Rect s,float scale){window=id;screen=s;density=scale;}
        boolean ambiguous(int alias){return conflicts.contains(alias);}
        private static boolean sameCell(Rect a,Rect b){
            return a.contains(b.centerX(),b.centerY())&&b.contains(a.centerX(),a.centerY());
        }
        private void admit(Target t){
            // Repeated accessibility nodes at one location are normal. A clone
            // elsewhere or two labels occupying one cell are not safe to pick.
            boolean collision=false;
            for(Rect r:disputed)if(sameCell(r,t.rect)){collision=true;conflicts.add(t.alias);break;}
            for(Target other:icons){
                if(other.same(t))return;
                if(other.alias==t.alias||sameCell(other.rect,t.rect)){
                    conflicts.add(other.alias);conflicts.add(t.alias);
                    disputed.add(other.rect);
                }
            }
            if(ambiguous(t.alias)){
                if(!collision)disputed.add(t.rect);
                icons.removeIf(v->ambiguous(v.alias));
            }else if(icons.size()<24)icons.add(t);
        }
        boolean has(Target t){
            if(t==null)return true;
            for(Target v:icons)if(t.same(v))return true;
            return false;
        }
        boolean icon(Rect r){
            float w=r.width()/density,h=r.height()/density;
            return w>=24&&w<=136&&h>=24&&h<=154&&h>=w*.55f&&h<=w*2.15f&&screen.contains(r);
        }
        void visit(AccessibilityNodeInfo n,Rect parent,int depth){
            // A stale child may return null after a launcher re-layout. Even a
            // failed lookup consumed a request, so it counts against the limit.
            if(left<=0)return;
            left--;
            if(n==null||depth>16||!launcher(n.getPackageName())||!n.isVisibleToUser()
                ||n.isPassword()||n.isEditable())return;
            CharSequence type=n.getClassName();
            if(type!=null){
                String cls=type.toString().toLowerCase(Locale.ROOT);
                if(cls.contains("appwidget")||cls.contains("webview")||cls.contains("edittext")
                    ||cls.contains("recents")||cls.contains("taskview")||cls.contains("folder")
                    ||cls.contains("searchview")||cls.contains("searchresult")||cls.contains("shortcutmenu"))return;
            }
            Rect r=new Rect();n.getBoundsInScreen(r);
            if(!Rect.intersects(r,screen)||parent!=null&&!parent.contains(r.centerX(),r.centerY()))return;
            boolean press=n.isClickable()||n.isLongClickable();
            Rect box=press?(icon(r)?r:null):parent;
            if(box!=null){
                CharSequence text=n.getText(),description=n.getContentDescription();
                String name=label(text),spoken=label(description);
                if(name.isEmpty()&&!absentOrBadge(text)||
                    spoken.isEmpty()&&!absentOrBadge(description)||
                    !name.isEmpty()&&!spoken.isEmpty()&&!name.equals(spoken))return;
                if(name.isEmpty())name=spoken;
                if(!name.isEmpty()){
                    Target t=new Target(ActionBook.labels.get(name),box);t.alias=name.hashCode();
                    admit(t);
                    return;
                }
            }
            if(depth>=16||left==0)return;
            int count=Math.min(96,n.getChildCount());
            for(int i=0;i<count&&left>0&&icons.size()<24;i++){
                AccessibilityNodeInfo child=n.getChild(i);
                try{visit(child,box,depth+1);}finally{release(child);}
            }
        }
    }
    static void release(AccessibilityNodeInfo n){if(n!=null&&Build.VERSION.SDK_INT<33)n.recycle();}
    protected void onServiceConnected(){super.onServiceConnected();bound=this;possible=true;readyAt=SystemClock.elapsedRealtime()+3200;revision++;}
    public void onAccessibilityEvent(AccessibilityEvent e){
        if(bound!=this||e==null||!launcher(e.getPackageName()))return;
        long now=SystemClock.elapsedRealtime();
        boolean page=e.getEventType()==AccessibilityEvent.TYPE_VIEW_SCROLLED||e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        boolean rearranged=e.getEventType()==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED&&
            (e.getContentChangeTypes()&AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)!=0;
        if(!possible||page){revision++;readyAt=now+3200;}
        else if(rearranged){
            // Reordering icons can leave the active window and page unchanged.
            // A simple clock or badge text change must not cancel every visit.
            revision++;readyAt=Math.max(readyAt,now+500);
        }
        possible=true;
    }
    void detach(){
        if(bound==this){bound=null;FloatPet.endVisit();}
        possible=false;revision++;
    }
    public void onInterrupt(){possible=false;revision++;FloatPet.endVisit();}
    public boolean onUnbind(Intent i){detach();return super.onUnbind(i);}
    public void onDestroy(){detach();super.onDestroy();}
    public int generation(){return revision;}
    public boolean ready(long now){return possible&&bound==this&&now>=readyAt;}
    public Page read(FloatPet s,boolean scan){
        if(!possible||bound!=this||!FloatPet.on||s.hidden||FloatPet.pageVisible()||!s.unlocked())return null;
        AccessibilityNodeInfo root=null;
        try{
            root=Build.VERSION.SDK_INT>=33?getRootInActiveWindow(0):getRootInActiveWindow();
            // Check only the owning package until we know this is the launcher.
            if(root==null||!launcher(root.getPackageName())){possible=false;return null;}
            if(!root.isVisibleToUser())return null;
            Rect bounds=new Rect();root.getBoundsInScreen(bounds);
            if(bounds.width()<s.width*.85f||bounds.height()<s.height*.85f)return null;
            Page page=new Page(root.getWindowId(),new Rect(s.offsetX,s.offsetY,s.width+s.offsetX,s.height+s.offsetY),
                s.getResources().getDisplayMetrics().density);
            if(scan)page.visit(root,null,0);
            return page;
        }catch(RuntimeException ignore){return null;}
        finally{release(root);}
    }
}
