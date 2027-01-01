package io.github.hughsspec.echo;

/** Only newly composed local answers. Never reprocess quotations, transcripts or provider output. */
final class JapaneseAnswer {
    static String local(Roles.Role role,String answer,boolean offline){
        if(answer.equals(KnowledgeMode.unknown(role)))return "そこまではまだ知らないの。よかったら教えてくれる？";
        switch(answer){
        case "嗯，我记住了。":return "うん、覚えたよ。";
        case "好，保持原样。":return "うん、そのままにしておくね。";
        case "好，已经从长期记忆里删掉了。":return "長期記憶から消したよ。";
        case "这条已经变了，没删除。":return "内容が変わったから消さなかったよ。";
        case "长期记忆已清空，聊天记录和文件还在。":return "長期記憶を消したよ。会話履歴とファイルは残っているよ。";
        case "长期记忆已经是空的。":case "长期记忆里还没有内容。":case "我还没记下什么。可以说「记住，我喜欢海边」。":return "まだ何も覚えていないよ。「覚えて、海が好き」って話してみて。";
        case "你想让我记住什么？":return "何を覚えればいい？";
        case "长期记忆已经满了，可以先删掉不再需要的条目。":return "長期記憶がいっぱいだよ。不要な項目を先に削除してね。";
        case "长期记忆里没找到这条。可以说「查看长期记忆」。":return "その記憶は見つからなかったよ。「長期記憶を見せて」で確認できるよ。";
        case "这条已经是这样了。":return "もうその内容だよ。";
        case "好，这次不联网。":return "うん、今回はネットを使わないよ。";
        case "这句话可能含有私人内容，我没有拿去搜索。只告诉我想查的公开关键词吧。":return "個人情報が含まれているかもしれないので検索しなかったよ。公開情報のキーワードだけ教えてね。";
        case "千问还没连接。连上后，我才能帮你查这件事。":return "まだ Qwen に接続していないよ。接続できたら調べるね。";
        case "我在。":return "ここにいるよ。";
        default:
            if(offline&&!answer.matches("(?s).*[ぁ-ヿ].*")){
                switch(role.style){
                    case "ripple":return "うんうん、聞いてるよ。今はオフラインだよ。";
                    default:return "今はオフライン。…でも、ここにいるよ。";
                }
            }
            return answer;
        }
    }
}
