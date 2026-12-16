package il.ozer.assistant.core

/**
 * מודל ההבנה (Gemma 3 270M שכוונן על הפעולות של העוזר; קובץ .litertlm שמייבאים בהגדרות): כשאף כלל לא הבין,
 * המודל כותב את הבקשה כקריאות ([LlmCalls]) - וכל קריאה רצה שוב דרך הכללים בניסוח שהם מכירים, כמו ב-[NluFallback].
 * תחבורה עוברת ישר ל-[TransitSkills] עם המשבצות של המודל. כמה קריאות ("מה השעה וכמה סוללה") רצות לפי הסדר,
 * ונעצרות בתשובה ששואלת (אישור, "למי?"). מה שמשנה משהו במכשיר (ask בקובץ הכלים, [ToolBook]) רק מוצע בכפתור. שליחה וחיוג עוברים
 * באישור של הכללים. `none()`, פלט לא תקין או שאין מודל -> null, וממשיכים כרגיל.
 * הפלט מגיע מ-[Env.llm] (באנדרואיד: LiteRT-LM, עם מגבלת זמן; בבדיקות: FakeEnv).
 */
class LlmFallback internal constructor(private val b: Brain) {
    private var depth = 0
    private var askedRaw: String? = null
    private var askedOut: String? = null

    /** בתוך הרצה חוזרת של בקשה שהמודל ניסח. */
    fun busy(): Boolean = depth > 0

    /** בקשה חדשה מהמשתמש: שוכחים את הפלט ששמרנו (באותה בקשה לא שואלים את המודל פעמיים על אותו משפט). */
    fun newTurn() {
        askedRaw = null
        askedOut = null
    }

    fun handle(raw: String, t: String): Reply? {
        if (depth > 0 || t.isBlank()) return null
        // במצב "ישר מודל" המודל נשאל לפני הכללים, ואם הם לא הבינו - שוב בסוף: אותו משפט, אותו פלט
        if (raw != askedRaw) {
            askedOut = b.env.llm(raw)
            askedRaw = raw
        }
        val out = askedOut ?: return null
        val calls = LlmCalls.parseAll(out)?.let { LlmCalls.normalize(it) }?.filter { it.name != "none" }
        if (calls.isNullOrEmpty()) {
            if (calls == null) b.env.log("מודל ההבנה: פלט לא תקין ל\"$t\"")
            return null
        }
        b.env.log("מודל ההבנה: \"$t\" -> " + calls.joinToString("; "))
        val book = ToolBook.current()
        if (calls.any { book.tools[it.name]?.ask == true }) return offer(t, calls)
        val replies = ArrayList<Reply>()
        depth++
        try {
            for (c in calls) {
                val r = run(c, raw) ?: break
                replies.add(r)
                if (r.ask || r.error) break
            }
        } finally {
            depth--
        }
        return when (replies.size) {
            0 -> null
            1 -> replies[0]
            else -> merge(replies)
        }
    }

    private fun run(c: LlmCalls.Call, raw: String): Reply? {
        val tool = ToolBook.current().tools[c.name] ?: return null
        tool.transit?.let { intent ->
            return b.transit.fromModel(intent, LlmCalls.slots(c), raw)
        }
        when (tool.web) {
            "weather" -> {
                val q = LlmCalls.canonical(c) ?: return null
                return Reply.fail("אין לעוזר מקור למזג האוויר בלי אינטרנט.").icon("sun").act(Action.WEB, "חיפוש בדפדפן", q, "search")
            }
            "search" -> {
                val q = c["query"] ?: return null
                return Reply("חיפוש באינטרנט", "search", q).act(Action.WEB, "חפש בדפדפן", q, "search")
            }
        }
        val canon = LlmCalls.canonical(c) ?: return null
        val r = b.handleInner(canon, Txt.normalize(canon)) ?: return null
        return if (r.error && r.title == "לא הבנתי") null else r
    }

    /**
     * פעולה שמשנה משהו במכשיר (קול, פנס, שעון, תזכורת...) - רק הצעה: "התכוונת ל...?" עם כפתור לכל קריאה, כמו ב"לא
     * הבנתי". משפט רעש לא אמור לשנות כלום בלי לחיצה; לחיצה על ההצעה נלמדת ([Brain.learnChoice]), והפעם הבאה אותו ניסוח
     * יבוצע ישר.
     */
    private fun offer(t: String, calls: List<LlmCalls.Call>): Reply? {
        val near = calls.mapNotNull { LlmCalls.canonical(it) }.distinct().take(3)
        if (near.isEmpty()) return null
        b.lastFailed = t
        b.lastFailedChoices = ArrayList(near)
        b.lastFailedAt = b.env.elapsed()
        val r = Reply("התכוונת ל…?", "help", "לא בטוח שהבנתי. אולי התכוונת ל:\n• " + near.joinToString("\n• "))
        r.speech = "לא בטוח שהבנתי. אולי התכוונת ל: " + near.joinToString(", או ")
        for (s in near) r.act(Action.SAY, s, s)
        return r
    }

    /** כמה תשובות בכרטיס אחד: הכותרת והסמל של הראשונה, הטקסטים זה אחר זה, כל הפעולות. */
    private fun merge(rs: List<Reply>): Reply {
        val m = Reply(rs[0].title, rs[0].icon, rs.joinToString("\n") { r ->
            listOfNotNull(r.title.takeIf { r !== rs[0] }, r.hero, r.text).filter { it.isNotBlank() }.joinToString(" - ")
        })
        m.speech = rs.joinToString(". ") { it.speakText() }
        for (r in rs) {
            m.actions.addAll(r.actions)
            m.choices.addAll(r.choices)
        }
        val last = rs.last()
        m.ask = last.ask
        m.error = last.error
        m.style = last.style
        return m
    }
}
