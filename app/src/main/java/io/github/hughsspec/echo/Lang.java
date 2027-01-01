package io.github.hughsspec.echo;
import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;

/** The preference follows this installation. Never translate a saved note or a user's input. */
final class Lang {
    private Lang(){}
    static boolean ja(Context c){return c!=null&&c.getSharedPreferences("local",0).getBoolean("ja68",false);}
    static void set(Context c,boolean ja){c.getSharedPreferences("local",0).edit().putBoolean("ja68",ja).apply();}
    static String pick(Context c,String zh,String jp){return ja(c)?jp:zh;}
    static void selector(Main a,LinearLayout page){
        LinearLayout row=new LinearLayout(a);
        page.addView(row,new LinearLayout.LayoutParams(-1,-2));
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.TextView title=a.words(row,pick(a,"语言","言語"),15,a.ink,true);
        title.setPadding(a.dp(7),a.dp(10),a.dp(5),0);
        for(int i=0;i<2;i++){
            final boolean jp=i==1;
            final boolean active=ja(a)==jp;
            String label=jp?"日本語":"简体中文";
            Button choice=a.action(row,label,active,v->{
                if(jp==ja(a))return;
                PetMind m=PetMind.get(a);
                if(m.busy||m.testing){
                    a.toast(pick(a,"请等这次回复结束后再切换。","返事を待ってから切り替えてください。"));return;
                }
                FloatPet.cancelPress();RoleSpeech.stop();a.home.cancelVoice();
                set(a,jp);
                a.recreate();
            });
            choice.setTag(jp?"language.ja":"language.zh");
            choice.setSelected(active);
            choice.setContentDescription(pick(a,"语言","言語")+" · "+label);
        }
    }
    static String t(Context c,String text){
        if(!ja(c)||text==null||text.isEmpty())return text;
        switch(text){
        case "称呼":return "呼び方";
        case "喜好":return "好み";
        case "记住的事":return "覚えたこと";
        case "验证失败，请核对私人激活码或服务授权。":return "認証できません。アクティベーションコードや権限を確認してください。";
        case "请在百炼控制台核对余额和服务状态。":return "Model Studio の残高とサービスの状態を確認してください。";
        case "请求未被接受，请核对服务配置。":return "接続設定を確認してください。";
        case "请求过多或额度不足，请稍后再试并核对用量。":return "利用上限をご確認のうえ、しばらくしてからお試しください。";
        case "千问服务暂时不可用，稍后再试。":return "現在 Qwen が応答しません。少し待ってからお試しください。";
        case "等待超时，未自动重发。":return "タイムアウトしました。自動再送はしていません。";
        case "安全连接失败，请核对网络和手机时间。":return "回線と端末の時刻を確認してください。";
        case "未连上百炼，请检查手机网络。":return "接続できません。通信環境をご確認ください。";
        case "没有读到有效回复，请稍后重试。":return "返事を取得できませんでした。もう一度お試しください。";
        case "连接或读取失败，未自动重发。":return "通信に失敗しました。自動再送はしていません。";
        case "请写入 1 到 4000 字。":return "1 〜 4000 文字で入力してください。";
        case "回复最多支持 600 字，长文字可在开头写「仅保存」。":return "600 文字以内で入力してください。長文は先頭に「保存のみ」と付けてください。";
        case "本机存储不可用。":return "端末のストレージが使用できません。";
        case "本机操作未完成。请检查通知权限或手机存储。":return "通知の権限とストレージをご確認ください。";
        case "今天的 100 次联网请求已用完，仍可在本机记事和互动。":return "今日のオンライン利用は 100 回に達しました。端末での記録や遊びは引き続き使えます。";
        case "记忆已变化，请重新提问。":return "記憶が更新されました。もう一度質問してください。";
        case "回复已收到，本轮对话未能保存。":return "返事は届きましたが、会話を保存できませんでした。";
        default:return text;
        }
    }
}
