package com.hader.app

/** Fixed offline replies. This is keyword matching, not an AI model. */
object Brain {
    fun normalize(s: String) = s.trim().lowercase().replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')

    fun reply(raw: String, en: Boolean): String {
        val q = normalize(raw)
        fun has(vararg words: String) = words.any { q.contains(it) }
        fun say(ar: String, english: String) = if (en) english else ar
        return when {
            has("مرحبا", "اهلا", "سلام", "hello") -> say("أهلين! أنا حاضر. قلّي «حلل ذهب» لنبلّش.", "Hi! I'm Hader. Say \"research gold\" to start.")
            has("كيفك", "شلونك", "how are you") -> say("تمام وجاهز للشغل. كيفك إنت؟", "Ready to work. How are you?")
            has("مين انت", "who are you") -> say("أنا حاضر، مساعدك المحلي. بفهم أوامر محددة، وللأسئلة المفتوحة ضيف مفتاحك بالإعدادات.", "I'm Hader, your local helper. For open questions add your key in Settings.")
            has("ربح", "win rate") -> say("نسبة الربح: كم صفقة ربحت من كل الصفقات. لحالها ما بتكفي للحكم.", "Win rate is the share of winning trades. Alone it is not enough.")
            has("عامل", "profit factor") -> say("عامل الربح: مجموع الأرباح على مجموع الخسائر. أقل من 1 يعني خسارة.", "Profit factor is gains divided by losses. Below 1 means a loss.")
            has("تراجع", "drawdown") -> say("أقصى تراجع: أكبر نزول من قمة رأس المال. كل ما كان أقل كان أحسن.", "Max drawdown is the largest fall from a capital peak. Lower is better.")
            has("اشتري", "ابيع", "توقع", "buy", "sell", "predict") -> say("ما بقدر أتوقع السوق ولا أضمن ربح. فيني أختبر الاستراتيجية على الماضي.", "I can't predict markets or promise profit. I can test strategies on past data.")
            has("شكرا", "thank") -> say("تكرم عينك!", "You're welcome!")
            else -> say("لأرد على أي سؤال ضيف مفتاح Gemini المجاني بالإعدادات، أو جرّب «مساعدة».", "Add a free Gemini key in Settings for open questions, or try \"help\".")
        }
    }
}
