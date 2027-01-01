package io.github.hughsspec.echo;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.*;
import org.json.*;

final class CompanionSettings {
    final Main a;
    final PetMind mind;
    private final boolean japanese;
    final TextView label;
    final Button configure;
    final Button[] choices;
    final CastProfile profile;
    final Switch openMode;
    CompanionSettings(Main host){
        a=host;mind=PetMind.get(a);
        LinearLayout skins=a.card();
        japanese=Lang.ja(a);
        a.words(skins,a.ui("桌宠角色","キャラクター"),18,a.ink,true);
        profile=new CastProfile(a);
        CastPicker picker=new CastPicker(a,role->{
            if(mind.busy||mind.testing){a.toast(a.ui("等这次回复结束再换吧","返信が終わるまで待ってね。"));return;}
            Roles.choose(a,role);refresh();profile.reveal();
        });
        choices=picker.choices;
        skins.addView(picker,new LinearLayout.LayoutParams(-1,-2));
        skins.addView(profile,new LinearLayout.LayoutParams(-1,-2));
        openMode=new Switch(a);
        openMode.setText(a.ui("开放模式","オープンモード"));openMode.setTextColor(a.ink);openMode.setTextSize(16);
        openMode.setSwitchPadding(a.dp(12));openMode.setMinHeight(a.dp(48));
        openMode.setChecked(KnowledgeMode.isOpen(mind));
        skins.addView(openMode,new LinearLayout.LayoutParams(-1,-2));
        TextView scope=a.words(skins,modeDescription(openMode.isChecked(),japanese),13,a.muted,false);
        openMode.setOnCheckedChangeListener((v,yes)->{
            if(KnowledgeMode.isOpen(mind)==yes)return;
            if(mind.busy||mind.testing){openMode.setChecked(!yes);a.toast(a.ui("等本次回复结束再切换","返信が終わるまで待ってね。"));return;}
            mind.prefs.edit().putBoolean(KnowledgeMode.OPEN,yes).apply();
            scope.setText(modeDescription(yes,japanese));
        });
        LinearLayout card=a.card();
        a.words(card,a.ui("联网回复","オンライン返信"),19,a.ink,true);
        label=a.words(card,"",15,a.blue,true);
        a.words(card,a.ui("称呼、喜好和明确说「记住」的事会在本机处理。连接后，其他对话可由千问回复。","呼び方や好み、「覚えて」と頼んだことは端末内で処理します。Qwenに接続すると、ほかの会話にも対応できます。"),14,a.muted,false);
        LinearLayout row=a.stack(card,LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);row.setBaselineAligned(false);
        configure=a.action(row,a.ui("连接千问","Qwenに接続"),false,v->setup());
        if(!Community.enabled()){
            card.setVisibility(View.GONE);
            openMode.setVisibility(View.GONE);
            scope.setVisibility(View.GONE);
            a.action(skins,a.ui("清空交互历史","会話履歴を消去"),false,v->confirmClear(null,false));
        }
        refresh();
    }
    private static String modeDescription(boolean yes,boolean ja){
        if(!ja)return KnowledgeMode.description(yes);
        return yes?"性格はそのままに、必要に応じて今の質問でウェブを検索します。検索は別料金で、利用上限は1日100回のままです。"
            :"キャラクターの設定と端末内の情報だけで答えます。ウェブ検索はしません。オンにすると、より幅広い質問に答えられます。";
    }
    private String connectionLabel(){
        if(!japanese)return mind.connection();
        if(mind.testing)return "認証中…";
        if(!mind.ready())return "端末内のみ  ·  メモとリマインダーが使えます";
        String status=mind.prefs.getBoolean("verified34",false)?"認証済み":"未認証";
        return "Qwen "+status+"  ·  本日 "+mind.used()+" / "+PetMind.DAILY+" 回";
    }

    // Translate only known activation statuses, never account data or chat text.
    private String activationError(String message){
        switch(message){
            case "正在处理消息，请稍等":return "メッセージを処理中です。少々お待ちください。";
            case "今日 100 次千问请求已用完，明天再验证。":return "本日の上限（100回）に達しました。明日もう一度認証してください。";
            case "无法读取激活信息":return "認証情報を読み取れません。";
            case "请输入 32 位私人激活码":return "32文字の専用認証コードを入力してください。";
            case "配置已变化，请重试":return "設定が変更されました。もう一度お試しください。";
            case "手机加密保存失败":return "端末に暗号化して保存できませんでした。";
            default:
                if(message.startsWith("请求未通过（")&&message.endsWith("），请检查百炼配置。"))
                    return "要求が拒否されました"+message.substring(message.indexOf('（'),message.indexOf('）')+1)+"。Model Studioの設定をご確認ください。";
                String localized=Lang.t(a,message);
                return localized.equals(message)?"認証できませんでした。もう一度お試しください。":localized;
        }
    }
    void refresh(){
        Roles.Role selected=Roles.current(a);
        for(Button choice:choices)choice.setSelected(choice.getTag()==selected);
        profile.bind(selected,Lang.ja(a));
        label.setText(connectionLabel());
        configure.setText(mind.ready()?a.ui("千问设置","Qwenの設定"):a.ui("连接千问","Qwenに接続"));
    }
    EditText field(LinearLayout root,String title,String hint,int type,int size){
        a.words(root,title,14,a.ink,true);
        EditText e=new EditText(a);e.setHint(hint);e.setTextSize(15);e.setHintTextColor(a.muted);e.setTextColor(a.ink);
        e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setInputType(type);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(size)});
        root.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;
    }
    void setup(){
        if(mind.testing){a.toast(a.ui("正在验证，请稍等","認証中です。少々お待ちください。"));return;}
        ScrollView scroll=new ScrollView(a);LinearLayout entries=new LinearLayout(a);
        entries.setOrientation(LinearLayout.VERTICAL);entries.setPadding(a.dp(22),a.dp(8),a.dp(22),a.dp(12));scroll.addView(entries);
        a.words(entries,Qwen.MODEL+"  ·  "+connectionLabel(),14,a.ink,true);
        a.words(entries,a.ui("私人接口使用你的百炼额度。验证会发出一条短测试。聊天时发送当前消息、状态、最近 6 轮联网对话及本机检索到的相关摘录。仅保存的条目、录音、附件原件不发送。","専用APIはModel Studioの利用枠を使います。認証時に短いテストを1件送信します。会話時に送信するのは今回のメッセージ、状態、直近6往復のオンライン会話、端末で検索した関連箇所の抜粋です。「保存のみ」の項目や録音、添付ファイルの原本は送信しません。"),14,a.muted,false);
        a.words(entries,Community.CHAT,13,a.muted,false);
        EditText password=field(entries,a.ui("私人激活码","専用認証コード"),mind.ready()?a.ui("留空可沿用已验证的激活码","空欄なら認証済みのコードを使用"):a.ui("粘贴 32 位激活码","32文字の認証コードを貼り付け"),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,80);
        password.setSaveEnabled(false);
        a.words(entries,a.ui("每台设备每天固定 100 次，验证也计入。按本机日期重置。","認証を含め、端末ごとに1日100回までです。端末の日付が変わるとリセットされます。"),14,a.muted,false);
        TextView err=a.words(entries,"",14,0xffaa411d,true);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(a.ui("Echo  ·  连接千问","Echo  ·  Qwenに接続")).setView(scroll).setPositiveButton(a.ui("验证并保存","認証して保存"),null).setNegativeButton(a.ui("返回","戻る"),null).create();
        a.action(entries,a.ui("清空交互历史","会話履歴を消去"),false,v->confirmClear(d,false));
        if(mind.ready())a.action(entries,a.ui("断开千问","Qwenとの接続を解除"),false,v->confirmClear(d,true));
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnDismissListener(v->{password.getText().clear();});d.show();
        Button save=d.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setOnClickListener(v->{
            save.setEnabled(false);err.setText(a.ui("正在验证…","認証中…"));
            mind.activate(password.getText().toString(),(ok,message)->{
                if(a.isDestroyed()||a.isFinishing())return;
                save.setEnabled(true);refresh();
                if(ok){d.dismiss();a.toast(japanese?"Qwenに接続しました。":message);}else {err.setText(japanese?activationError(message):message);scroll.post(()->scroll.smoothScrollTo(0,err.getTop()));}
            });
        });
    }
    void confirmClear(AlertDialog parent,boolean remove){
        new AlertDialog.Builder(a).setMessage(remove?a.ui("断开千问？本机记忆、资料与对话仍会保留。","Qwenとの接続を解除しますか？ 端末内の記憶、資料、会話は残ります。"):a.ui("永久清除交互历史？文件、单独记住的事和已有提醒会保留。","会話履歴を完全に消去しますか？ ファイル、個別に覚えたこと、設定済みのリマインダーは残ります。"))
            .setNegativeButton(a.ui("取消","キャンセル"),null).setPositiveButton(a.ui("确认","確定"),(d,i)->{
                if(remove)mind.remove();else mind.forget();if(parent!=null)parent.dismiss();refresh();
            }).show();
    }
}
