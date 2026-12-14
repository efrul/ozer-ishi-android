# Users' needs, Hebrew support in existing assistants, and real user feedback (stage 1 of "מה יהפוך את העוזר למושלם")

State as of 14.12.2026. Forum threads on mitmachim.top were read in full through the forum's public JSON endpoint (`https://mitmachim.top/api/topic/<id>?page=N`, the same content as the public pages). Each quote links to its post permalink (`https://mitmachim.top/post/<pid>`). The forum client inserts invisible zero-width characters into some posts; those were removed from quotes, and nothing else was changed. Post and view counts were read on 14.12.2026. The old app's README, `docs/icon.png`, `res/**` and UI source files were not opened. Of its GitHub repository, only the Issues page was opened.

## 1. What do people use voice assistants for, what frustrates them, and what makes them abandon? (global and Israel, 2023-2026)

### Takeaway
Worldwide, people mostly use voice assistants for a short list of simple tasks: weather, music, quick answers, timers and alarms, hands-free calls, calendar and lists. The top frustration is still "it doesn't understand me", reported by 27-32% of users. Trust drops most after failures where the assistant acts on speech the user didn't mean for it, and users then stop using it for that task. I found no Israeli survey of voice-assistant use. In Israeli forum evidence, the main jobs are calling, WhatsApp, having messages read aloud, use while driving and Jewish-calendar functions, and Hebrew failures in Gemini and Siri are a recurring complaint.

### Cited Findings
**Global usage (surveys 2025)**
- US, YouGov Profiles (published 18.8.2025): assistant users mostly check the weather (59%), play music (51%), look up quick answers online (47%) and set timers or alarms (40%). Smart-home control is 19%, shopping 14% and third-party actions 9%. — [YouGov US 2025](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers)
- US, same survey, by age: Baby Boomers look up information more than Gen Z (55% vs 38%) and get news more (22% vs 12%). For timers and alarms, Millennials are at 43% and Gen Z at 30%. — [YouGov US 2025](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers)
- UK, YouGov (7.1.2025): 30% of British adults use a digital assistant at least daily. Among daily users the tasks are music 67%, weather 62%, timers/alarms 49%, web search 44%, smart home 28%, **hands-free calls 27%**, calendar 25%, traffic updates 22%, news 22%, to-do lists 22%, and shopping or recipes 13%. Devices: speakers 68%, smartphones 55%, car navigation 9%. — [YouGov UK 2025](https://yougov.com/en-gb/articles/51221-30-of-brits-use-digital-assistants-daily-heres-what-theyre-doing)

**Frustrations and wishes**
- US users' frustrations: the assistant "doesn't understand their request" 27%, accuracy 12%, "not as smart as I expected" 10%. — [YouGov US 2025](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers)
- UK daily users: "doesn't understand requests" 32%, not as smart as expected 13%, inaccurate responses 11%, can't do all desired tasks 9%. 18% report no specific challenge. — [YouGov UK 2025](https://yougov.com/en-gb/articles/51221-30-of-brits-use-digital-assistants-daily-heres-what-theyre-doing)
- Most-wanted improvements in the US: better understanding of accents and speech 30%, more complex questions 30%, environmental alerts 27%, **faster results 26%**, better personalization 22%. — [YouGov US 2025](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers)
- US non-users: "don't see a need" 42%, privacy 19%, don't know enough 9%, "creepy" 9%. — [YouGov US 2025](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers)

**Abandonment and trust (research)**
- CHI '23 (Baughan et al., Google): 199 crowdsourced voice-assistant failures across 12 failure sources. "Certain failures, such as those due to overcapturing users' input, derail user trust more than others." After a failure, users stop using the assistant for that task for a short time and then resume. Low-stakes tasks such as music help rebuild trust. — [arXiv 2303.00164](https://arxiv.org/abs/2303.00164)
- Long & Chilton (2023): a review of 35 papers (127 VUI guidelines) plus interviews with 15 smart-speaker users. They report "a lingering sense that the technology is still underused" and distill four design challenges behind non-use. Their opportunity spaces include information support while multitasking ("cooking, driving, childcare") and matching users' mental models. — [arXiv 2306.05741](https://arxiv.org/abs/2306.05741)
- Older adults (Mahmood, Wang, Huang 2024): a month-long in-home study in 15 older adults' homes, with a ChatGPT-powered assistant deployed mid-study. The authors recommend using LLM context to prevent and manage errors and aligning assistant capabilities with older adults' expectations. — [arXiv 2403.02421](https://arxiv.org/abs/2403.02421)

**Israel**
- No Israeli survey of voice-assistant use was found (see Gaps). The closest data is the Bezeq Internet Report 2025 (with KANTAR, 4,750 Israelis aged 13+, published 3.12.2025): 92% used at least one AI tool, ChatGPT 75%, Gemini 42% (up from 22% in 2024), and AI use among ages 60+ was 85%. **64% address the chatbot in the masculine and 16% in the feminine.** The report has no voice-specific numbers. — [mako on the Bezeq report](https://www.mako.co.il/nexter-news/Article-e91ddff3ae3ea91027.htm)
- Older Israelis (CBS Social Survey, average 2022-2024): 73.7% of people aged 65+ use the internet (79.9% at 65-74, 64.7% at 75+), against 89.0% of all adults 20+. Among 65+ internet users the uses are **WhatsApp 93.1%**, general information search 87.2%, email 72.3%, video or phone calls 67.3%, health information 67.2%, and music or film 59.4%. — [Brookdale-JDC, 65+ in Israel 2025, ch. 3, table 3.45](https://brookdale.jdc.org.il/wp-content/uploads/2025/12/Chapter3_2025.pdf)
- Historical context (2018): "רק סירי של אפל תומכת בעברית", and Siri is "היחידה מכל העוזרות הקוליות שמבינה ומדברת עברית". — [mako, 12.3.2018](https://www.mako.co.il/nexter-gadgets/Article-c9634df2e851261006.htm)
- Israeli forum anecdote (thin): "חוץ מבנהיגה אני לא מכיר אנשים שמשתמשים בעוזרות" — [cfopuser, 22.7.2025](https://mitmachim.top/post/989527)
- AI chatbots gave wrong answers about Hebrew support. A user who asked for a phone for his low-vision grandmother wrote: "הג'ימיני והGPT אמרו לי שאסיסטנט תומכך בעברית מלאה , והחבר'ה פה אמרו לי שזה אפילו לא מתקרב למציאות" — [odaya, 20.7.2025](https://mitmachim.top/post/988616)

### Inferences
**Cross-cutting quality requirements** (these apply to every job below, not as separate jobs):
1. **Understand the first time.** Not being understood is the top frustration (27% US, 32% UK). In Israel it is also the first question users ask about a new Hebrew assistant ("הוא גם 'מבין'?", section 4).
2. **Never act on speech that wasn't a request.** Overcapture hurts trust most (CHI '23), and a forum user reported dictation picking up everyone in the car (section 4).
3. **Speed** (26% of US users want faster results). Forum users singled out response speed (section 4).
4. **Hebrew in, Hebrew out, including names.** Gemini answering in English and failing to send is a known Hebrew failure (section 2).

**Ranked jobs-to-be-done for an offline Hebrew assistant** (synthesis of all sections). Rank = global frequency × importance for the likely audience (kosher or filtered phones, keypad devices, older adults, drivers, low vision). "Covered" follows the capability list in the brief; "not in the brief's list" means it should be checked against the code before it is called a gap.

| # | Job | Frequency evidence | Importance for this audience | Ozer status | Offline? |
|---|---|---|---|---|---|
| 1 | Call a person by name or nickname, hands-free (incl. digits and IVR extensions) | UK hands-free calls 27% ([YouGov UK](https://yougov.com/en-gb/articles/51221-30-of-brits-use-digital-assistants-daily-heres-what-theyre-doing)) | Grandmother who can't see whom she calls ([post](https://mitmachim.top/post/987204)); Hebrew voice dialing wanted for the car ([Samsung community](https://community.samsung.com/il/conversations/%D7%90%D7%A4%D7%9C%D7%99%D7%A7%D7%A6%D7%99%D7%95%D7%AA-%D7%95%D7%A9%D7%99%D7%A8%D7%95%D7%AA%D7%99%D7%9D/%D7%97%D7%99%D7%95%D7%92-%D7%A7%D7%95%D7%9C%D7%99-%D7%91%D7%A2%D7%91%D7%A8%D7%99%D7%AA/r2_17394078)); the law forbids holding the phone ([mako](https://www.mako.co.il/news-law_guide/2022_q2/Article-dacb0dabc375081026.htm)) | Covered; accuracy on names matters | Yes |
| 2 | Send and hear WhatsApp/SMS messages | 65+ Israelis: WhatsApp is the top internet use, 93.1% ([Brookdale](https://brookdale.jdc.org.il/wp-content/uploads/2025/12/Chapter3_2025.pdf)) | Grandmother can't type or read WhatsApp ([post](https://mitmachim.top/post/987204)); Gemini fails WhatsApp in Hebrew ([post](https://mitmachim.top/post/989520)); drivers may not read or send SMS while moving ([mako](https://www.mako.co.il/news-law_guide/2022_q2/Article-dacb0dabc375081026.htm)) | Covered (incl. reading notifications) | Yes |
| 3 | Alarms, timers, reminders that are reliable and Shabbat-aware | US 40%, UK 49% | Unreliable stock alarm "מצלצל לי בשבת" ([post](https://mitmachim.top/post/1308413)); reliability question ([post](https://mitmachim.top/post/1308011)) | Covered | Yes |
| 4 | Play music by artist, song or folder | US 51%, UK 67% | "היה חסר לי המוזיקה" ([post](https://mitmachim.top/post/1312220)); song search took 2-3 minutes ([post](https://mitmachim.top/post/1309009)) | Music control covered; check search by name | Yes |
| 5 | Weather | US 59%, UK 62% (top task) | Kosher info-line request: "תחזית מזג אוויר.דרוש" ([post](https://mitmachim.top/post/1091250)) | Not in the brief's list | No (needs network) |
| 6 | Quick answers and general knowledge | US 47%, UK 44% | Requests for a model "שאפשר לתקשר איתו והוא מבין" ([post](https://mitmachim.top/post/1305852)); questions over ZIM content ([post](https://mitmachim.top/post/1305695)) | Partly (ZIM encyclopedia) | Partly |
| 7 | Hebrew date, zmanim, parasha, holidays, learning schedules | Not measured globally | Core in both Hebrew offline assistants (section 3); requests for more learning tracks ([post](https://mitmachim.top/post/1312352)) | Covered (daf yomi, Rambam, Tehillim); more tracks not in the list | Yes |
| 8 | Dictation into any app, and transcription | Not measured globally | Offline dictation thread: 197 posts, 14,377 views ([thread](https://mitmachim.top/topic/102860)); floating dictation window request ([post](https://mitmachim.top/post/1305838)) | Dictation covered; check "any text field", digits and punctuation | Yes |
| 9 | Calendar and to-do or shopping lists | UK 25% and 22% | — | Covered | Yes |
| 10 | Navigation and public-transport times | UK traffic 22% | Bus info lines requested ([post](https://mitmachim.top/post/1091250)); "תחליפים למכשירי וויז" (same post) | Navigation via installed map apps covered; bus times not in the list | Partly (open GTFS data, not checked here) |
| 11 | Emergency alerts (Home Front Command / "צבע אדום") | US "environmental alerts" wanted by 27% | Kosher phones often miss or truncate alerts ([post](https://mitmachim.top/post/973897)); alert line requested ([post](https://mitmachim.top/post/1091250)) | Not in the list (emergency calls/SMS are covered) | No |
| 12 | Hands-free activation (wake word, hardware key) | — | Wake-word request ([post](https://mitmachim.top/post/1305965)); Hebrew "Hey Google" unsupported ([Google](https://support.google.com/gemini/answer/14579026?hl=en)) | Not in the list | Yes, at a battery cost |
| 13 | Device toggles (Bluetooth, hotspot, Wi-Fi) | — | "הוא יכול לפתוח את הבלוטות'?" ([post](https://mitmachim.top/post/1306014)); hotspot request ([post](https://mitmachim.top/post/1040024)) | Wi-Fi settings covered; Bluetooth and hotspot not in the list | Yes (OS limits) |
| 14 | Torah-text lookup (Otzaria/Zayit), nearby minyanim and prayer times | — | Developer poll ([post](https://mitmachim.top/post/1305840)); synagogue times ([post](https://mitmachim.top/post/1309992)) | Not in the list | Yes, with a local database |
| 15 | Custom actions, e.g. "מצב תפילה" | — | Request ([post](https://mitmachim.top/post/1306416)) | Covered (user commands, MacroDroid) | Yes |
| 16 | News | US Boomers 22%, UK 22% | For strict kosher users it is unwanted or sensitive ("ממש לא חדשות", [post](https://mitmachim.top/post/1091284)) | Not in the list | No |
| 17 | Free conversation with a small offline model | — | Repeated requests ([post](https://mitmachim.top/post/1305921), [post](https://mitmachim.top/post/1305907)); kosher concerns (section 3) | Not in the list; contested | Heavy |
| 18 | Smart home, shopping | US 19% and 14%, UK 28% and 13% | No demand seen in this audience | — | — |

### Gaps
- No Israeli survey of voice-assistant use (share of users, tasks, frustrations), and no such data for Haredi users, was found. The Bezeq 2025 report is about AI tools in general, not voice.
- No 2024-2026 global survey was found that measures **messaging and calling** in the same way as weather and music. YouGov UK includes hands-free calls (27%), but YouGov US does not report messaging.
- I could not open the full text of Long & Chilton (2023) or Mahmood et al. (2024), so their specific error taxonomies are not reported.

## 2. Which assistant features work in Hebrew as of December 2026 (Gemini replacing Google Assistant, Siri, Bixby/Galaxy AI), and what do users complain about?

### Takeaway
By late September 2026, Gemini had fully replaced Google Assistant on Android phones (9to5Google checked US and European devices; Israel was not checked separately). Google lists Hebrew for the Gemini app with a footnote: no "Hey Google" voice commands and some action features unsupported. Siri works in Hebrew, including on-device processing and offline requests, but none of Apple Intelligence and none of the new "Siri AI" features support Hebrew. Samsung's Bixby Voice does not work in Hebrew. Galaxy AI supports Hebrew only for writing and photo features, not for its voice, call or translation features. Voice-control accessibility (Apple Voice Control, Google Voice Access) has no Hebrew. User complaints focus on the wake word not working, replies in English, failed WhatsApp sending and messages not read aloud.

### Cited Findings
**Google: Gemini replacing Assistant on Android**
- Google, 14.3.2025: mobile users move to Gemini, and "later this year" the classic Assistant would stop being accessible on most mobile devices. Phones below Gemini's minimum requirements keep Assistant. Google lists "playing music, setting timers, and taking actions from the lock screen" as newly added to Gemini. — [Google blog](https://blog.google/products/gemini/google-assistant-gemini-mobile/)
- 19.12.2025: Google moved the timeline into 2026 "to deliver a seamless transition". — [9to5Google](https://9to5google.com/2025/12/19/google-assistant-gemini-2026/)
- 4.8.2026: Google emailed users: "Google Assistant is going away on mobile devices". Removal started 4 September 2026 and covers phones, tablets, Wear OS, headphones and phone-projected Android Auto. Cars with Google built-in keep Assistant. — [9to5Google](https://9to5google.com/2026-08-04/google-assistant-september-2026-shutdown/)
- 28.9.2026: "Gemini fully replaces Google Assistant on Android". The "Switch to Google Assistant" option is gone (Google app 17.60). The top reader comment says Gemini failed "Navigate to John Smith's house" in Android Auto where Assistant had worked; 9to5Google did not verify this. — [9to5Google](https://9to5google.com/2026/09/28/google-assistant-gemini-android)
- Gemini app languages: Hebrew is listed as "Hebrew\*", with the footnote "Language does not support “Hey Google” voice commands and some Gemini action features." — [Google support: Gemini mobile app availability](https://support.google.com/gemini/answer/14579026?hl=en)
- Gemini Live in Hebrew became official on 20.1.2025, along with Hebrew for the Gmail, Google Maps and YouTube extensions. Keep, Tasks, Calendar and Utilities (calls and messages) were promised "in the coming weeks". This is secondary reporting of Google's announcement. — [Gadgety, 21.1.2025](https://www.gadgety.co.il/336968/gemini-live-hebrew/)
- Google Voice Access (voice control for motor impairments) is available only in "English, Spanish, German, Italian, French, Portuguese, or Japanese". — [Google Accessibility Help](https://support.google.com/accessibility/android/answer/6151848?hl=en)

**Apple: Siri** (the Apple feature-availability page, checked 14.12.2026)
- Hebrew is listed for **Siri** ("Israel (Hebrew)"), **Siri: On-Device Speech Processing and Offline Requests** ("Hebrew (Israel)"), **Dictation** and **On-Device and Modeless Dictation**, **VoiceOver, Live Speech, Read & Speak**, and **Name Recognition**. — [Apple iOS feature availability](https://www.apple.com/ios/feature-availability/)
- Hebrew is **not** listed for Apple Intelligence (all of it, including Siri "Richer Language Understanding", "Product Knowledge" and "Type to Siri"), the "Siri AI" features (Expressive Voices, Write with Siri, Visual Intelligence, Siri Mode in Camera), Siri Neural Text-to-Speech Voice, Siri Translations, "Activate with Siri", Dictation Auto-Punctuation and Voice-Based Editing, Live Voicemail, Call Screening, Hold Assist, Live Captions, Live Translation, Personal Voice and Voice Control. — [Apple iOS feature availability](https://www.apple.com/ios/feature-availability/)
- Israel is listed for Apple Maps turn-by-turn, traffic, **transit**, lane guidance and speed cameras, and for CarPlay. — [Apple iOS feature availability](https://www.apple.com/ios/feature-availability/)

**Samsung: Bixby and Galaxy AI**
- "הערה: שירות Bixby Voice אינו זמין בשפה העברית." — [Samsung Israel support](https://www.samsung.com/il/support/apps-services/how-to-change-the-bixby-voice-language/)
- Galaxy AI (Samsung Israel page): "החל מחודש יולי 2026, התכונות Photo Assist, Creative Studio ו-Writing Assist של Galaxy AI נתמכות ב-41 שפות", and Hebrew is in those lists. Hebrew is **not** listed for Interpreter, Transcript Assist, Call Assist (incl. Live Translate), Note Assist, Now Brief, Now Nudge or call screening. A footnote says Bixby recognizes only some accents of English, French, German, Italian, Japanese, Korean, Mandarin, Spanish and Portuguese (Brazil). — [Samsung Israel Galaxy AI](https://www.samsung.com/il/galaxy-ai/)

**Hebrew capability matrix** (✔ = supported in Hebrew per the vendor; ✗ = Hebrew absent from the vendor's list; "users" = user reports only)

| Capability in Hebrew | Gemini on Android (sole Google assistant on phones since Sept 2026) | Siri (iPhone) | Samsung Bixby / Galaxy AI |
|---|---|---|---|
| Conversation and answers in Hebrew | ✔ Gemini app; Gemini Live (Jan 2025, per Gadgety) | ✔ Siri; ✗ Apple Intelligence and "Siri AI" | ✗ Bixby Voice |
| Wake word in Hebrew | ✗ "Hey Google" unsupported for Hebrew (Google footnote) | Siri listed for Hebrew; "Activate with Siri" not listed | ✗ |
| Calls and messages by voice | Partial: "some Gemini action features" unsupported; users report mixed results (below) | Users: calls and sending work; reading messages aloud is disputed (below) | ✗ |
| Works offline | No evidence found | ✔ "On-Device Speech Processing and Offline Requests" | n/a |
| Dictation | Not checked (Gboard) | ✔ incl. on-device; ✗ auto-punctuation and voice editing | ✗ Transcript Assist, Note Assist |
| LLM writing help | ✔ (Gemini app) | ✗ Apple Intelligence | ✔ Writing Assist (since July 2026) |
| Live translation and calls (screening, voicemail, interpreter) | Not checked | ✗ | ✗ Interpreter, Live Translate, call screening |
| Screen reader | TalkBack: no current source (gap) | ✔ VoiceOver, Live Speech | Not checked |
| Voice control for motor impairments | ✗ Voice Access | ✗ Voice Control | Not checked |
| In the car | Phone-projected Android Auto now uses Gemini; one unverified navigation failure | CarPlay available in Israel | — |

**Hebrew-specific user complaints**
- Wake word with Gemini set to Hebrew (Samsung community, 4.2.2025): "כשהשפה של gemini בעברית זה עושה רק נקודה ירוקה ליד הסוללה ... ולא פותח את העוזרת הקולית". Replies: "לפי מה שהבנתי זה תקלה כללית לכולם", and a workaround: "גם לי לא הגיע ולאמא שלי כן אז אני משתמש בג'ימיני באנגלית." — [Samsung community, "Gemini בעברית"](https://community.samsung.com/il/conversations/Galaxy-A/Gemini-%D7%91%D7%A2%D7%91%D7%A8%D7%99%D7%AA/r2_18174777)
- Voice dialing with Gemini in Hebrew (guide, 18.1.2025): replies "בעברית עוד לא מופיע לי רק באנגלית יש את האפשרות הזאת" and "עדיין לא זמין אצלי", and Gemini answered a call request with "מצטער, אני לא יכול לעשות את זה עכשיו". — [Samsung community guide](https://community.samsung.com/il/conversations/%D7%A0%D7%95%D7%A9%D7%90%D7%99%D7%9D-%D7%9B%D7%9C%D7%9C%D7%99%D7%99%D7%9D/%D7%9E%D7%93%D7%A8%D7%99%D7%9A-%D7%9B%D7%99%D7%A6%D7%93-%D7%9C%D7%91%D7%A6%D7%A2-%D7%97%D7%99%D7%95%D7%92-%D7%A7%D7%95%D7%9C%D7%99-%D7%A2%D7%9D-Gemini-%D7%91%D7%A2%D7%91%D7%A8%D7%99%D7%AA-%D7%9B%D7%95%D7%9C%D7%9C-%D7%9E%D7%93%D7%A8%D7%99%D7%9A-%D7%95%D7%99%D7%93%D7%90%D7%95/r2_18008706)
- Hebrew voice dialing, not Bixby or Assistant (Samsung community, Nov 2024): "לא ביקסבי או אסיסטנט כי הן לא תומכות בעברית", and he wants an app "שעובדת בעיקר ובמיוחד ברכב ולא רק בשקט בבית על וויי פיי". — [Samsung community](https://community.samsung.com/il/conversations/%D7%90%D7%A4%D7%9C%D7%99%D7%A7%D7%A6%D7%99%D7%95%D7%AA-%D7%95%D7%A9%D7%99%D7%A8%D7%95%D7%AA%D7%99%D7%9D/%D7%97%D7%99%D7%95%D7%92-%D7%A7%D7%95%D7%9C%D7%99-%D7%91%D7%A2%D7%91%D7%A8%D7%99%D7%AA/r2_17394078)
- mitmachim, July 2025 (thread "גוגל אסיסטנט או סירי", 47 posts, 3,437 views):
  - "סירי AI = אפל אינטליג'נס / לא תומך בעברית, אבל סירי הרגילה (הטיפשה) עובדת בעברית / גוגל אסיסטנט לא תומך בעברית, ללא שום אופציה" — [שניאור שמח](https://mitmachim.top/post/987001)
  - "עם סירי אפשר לשלוח הודעות או לבצע שיחות/לענות לשיחות / לגבי הקראת הודעות לא נראה לי שזה אפשרי" — [שניאור שמח](https://mitmachim.top/post/987213)
  - On Gemini: "הוא לא יכול לבצע פעולות במכשיר בעברית. הוא אולי מבין ומנסה להפעיל אבל בדרך כלל מסתבך." — [א.מ.ד.](https://mitmachim.top/post/989490)
  - "הוא יכול להבין את העברית שלי, אבל הוא עונה לי באנגלית / שלא לדבר על זה שבסוף הוא לא הצליח לשלוח", and later "הוא לא יכול להיכנס לוואטסאפ כנראה אבל סמס הוא שולח מעולה". — [אזולאי](https://mitmachim.top/post/989520), [post](https://mitmachim.top/post/989665)
  - Contradicting reports: "אצלי כן שולח ווצאפ מתקשר" — [נחמן פלח](https://mitmachim.top/post/989491). Reply: "אולי לך זה עובד אבל לאחרים לא" — [א.מ.ד.](https://mitmachim.top/post/989831)
  - "אגב יש את ביקסבי (שגם לא תומכת עברית) בגלקסי" — [פנסאים](https://mitmachim.top/post/987212)

### Inferences
- On Android in Hebrew there is now only one first-party assistant: Gemini, which is online, has no Hebrew wake word, and has partial Hebrew actions. Users without Google services or internet (kosher or filtered devices) get nothing from it. Ozer's niche (offline, Hebrew, reliable actions) did not shrink when Assistant was retired, and may have grown.
- Siri's on-device Hebrew offline requests are the closest competitor in kind, but only on iPhones. Kosher keypad phones are Android.
- The gaps the big three left in Hebrew line up with Ozer's possible differentiators: a Hebrew wake word or key, reliable message reading, voice control for motor impairments (neither Voice Access nor Voice Control supports Hebrew), and dictation with automatic punctuation (Apple's is not available in Hebrew).

### Gaps
- No official Google page was found stating whether classic Google Assistant ever supported Hebrew on phones. The Assistant language help page did not list languages when fetched. The claim rests on user and press reports (mako 2018, mitmachim 2025, Samsung community 2024).
- Which Gemini "action features" are unsupported in Hebrew is not specified by Google. User reports are from early to mid 2025 and may be outdated by December 2026.
- Apple Community threads on Siri failing to read Hebrew messages, and on Siri reading the message but not the Hebrew contact name, appeared in search results but redirected and could not be opened. They are unverified here.
- TalkBack's Hebrew voice quality, and Gboard's offline Hebrew voice typing, were not verified from a primary source.

## 3. Offline and kosher-phone voice assistants and dictation apps in Israel, and what forum users say

### Takeaway
There is a small, very active Haredi-tech ecosystem. Apps are distributed through the forum and the kosher app store "עוגן פליי" (Ogen Play), and Netfree filtering often blocks the links. Two offline Hebrew assistants were found: Yair Daniel's "עוזר אישי" (Android 4.4+) and "עוזר אישי אופליין" ("הלן") by בסדבסד and מוקד המערכות (Android 8+, 989 downloads). There is also an offline Hebrew dictation app with strong engagement (14k views) and an online Gemini-based assistant, Smarty (53k views on its older thread). Recurring complaints are install failures on some devices, accessibility-service problems on keypad phones (F21 Pro), slow model loading, the app crashing or getting stuck while looking up a contact, Netfree blocks, and TTS quality. Kosher constraints are real: rabbinical-committee rules shape device features, and an LLM is seen as possibly crossing the line of a "מכשיר כשר משופר".

### Cited Findings
**Devices and constraints**
- About half a million ultra-Orthodox kosher customers. About 350,000 already had 4G/VoLTE kosher-compatible devices before the 2G/3G shutdown (deadline 31.12.2025). More than 20 basic 4G phones, mostly kosher (QLYX, Cyclone, Xiaomi, Nokia/HMD), cost 150-600 NIS. — [Ynetnews (spring 2025)](https://www.ynetnews.com/business/article/hy6opdnexl)
- Kosher device models discussed by users include P100, K46, Qlix (קיוליקס) 7 and 8, 4X4, Cyclone, Flip 2, D20 and I-TOP. On K46: "בגרסאות החדשות לדרישת ועדת הרבנים לא מקבלים הודעה מלאה" (Home Front alerts). — [cool, 18.6.2025](https://mitmachim.top/post/973897). "המכשירים האלו אכזבה אחת גדולה בגלל הכללים המוגזמים של הוועדה." — [simon](https://mitmachim.top/post/973982)
- Netfree blocks links and downloads: "הקישור שהביאו חסום בנטפרי." — [יוסי הטכנאי](https://mitmachim.top/post/1308422); "הקישור חסום בנטפרי..." — [YOLEVI](https://mitmachim.top/post/1040114). Smarty works with Netfree "אם אתה במסלול שמאפשר api של ג'מיני, למעט פתיחת אתרים ויוטיוב." — [א.מ.ד.](https://mitmachim.top/post/1051993)
- Developers' filtering stance (Smarty): "הסינון הוא לכל אחד כפי רמת הסינון המותקן על המכשיר שלו. אם הסינון לא מאשר את התוכן - לא תוצג התשובה!" — [א.מ.ד.](https://mitmachim.top/post/1040011)
- Kosher concern about LLMs: a user suggests letting users import models "במקום לשלב מודלים אופליין שזה נוגד את חוקי הפורום ... ואז זה לא יהיה עקיפת סינונים" — [קרט](https://mitmachim.top/post/1128349). Yair Daniel, on adding a small model: "אני כבר מתחיל לפקפק האם להכניס את זה, כי אולי זה כבר מעבר למכשיר כשר משופר, אולי נכניס אותו בצורה מוגבלת" — [post](https://mitmachim.top/post/1307920)

**Apps that exist** (capabilities only from each app's own page or developer post)

| App | Type | What its own page or developer says | User feedback |
|---|---|---|---|
| "עוזר אישי" (Yair Daniel) | Offline Hebrew assistant, Android 4.4+ | Section 4 | Section 4 |
| "עוזר אישי אופליין" ("הלן"), by בסדבסד and מוקד המערכות | Offline Hebrew assistant, **Android 8+**, v1.0.35, about 210MB with the speech model, **989 downloads**, tagged "פועלת גם אופליין". Listing: Hebrew on-device speech recognition (model can be replaced from a file); opening apps, calls, WhatsApp messages, camera, flashlight, volume, brightness, silent mode, Wi-Fi/Bluetooth, tapping, typing and scrolling on screen, screenshots, reading the screen; search inside apps; public-transport routes and times; reminders incl. Hebrew-calendar recurring; timer, alarm, calendar, notes, tasks, shopping list, **expense tracking, water tracking**, routines from one phrase; zmanim, Shabbat times, parasha, daf yomi, omer, holidays, Tehillim, **blessings for food**, Shabbat mode; offline knowledge file (Wikipedia-like), calculator, units, **VAT**, facts, **jokes and riddles**; floating button, widget, backup | [Ogen Play listing](https://ogenplay.com/apps/מוקד-המערכות/עוזר-אישי-אופליין) | Reviews on the listing: "לקראת סוף ההתקנה כותב לי האפליקציה לא הותקנה ניסיתי גם במכשירים אחרים" (Android 15); "בשיאומי f21pro הוא לא נותן לי להפעיל את הנגישות והוא קורס כל פעם שמבקשים" |
| "הקלדה קולית ותימלול הקלטות אופליין" (elch) | Offline Hebrew voice typing into any field via an accessibility service, about 85MB, Android 5.1+, on Ogen Play; later added a keyboard and transcription of recordings | [developer post](https://mitmachim.top/post/1268240), [update](https://mitmachim.top/post/1274809), [update](https://mitmachim.top/post/1284194) | 197 posts, 14,377 views ([thread](https://mitmachim.top/topic/102860)). "אגב הדיוק ממש מטורף" ([post](https://mitmachim.top/post/1291730)); requests and complaints below |
| Smarty / "סמארטי" (א.מ.ד.) | **Online**, Gemini API, Android | Calls, SMS, YouTube music, navigation, translation, Bluetooth and Wi-Fi, opening apps, barcode, screenshots, image generation, web search, **weather**, **exchange rates**, shopping list, **WhatsApp**, files, **radio**, alarms and reminders, **notifications**, nearby places, **public transport**, DND, flashlight, open conversation ([developer post, 21.10.2025](https://mitmachim.top/post/1036311)) | 115 posts, 10,001 views ([thread](https://mitmachim.top/topic/89017)); the older thread has 324 posts and 53,635 views ([thread](https://mitmachim.top/topic/78731)) |
| KolScribe "קול סופר" | Windows dictation and transcription with a "Torah Hebrew" boost (Otzaria word model; fixes ט/ת, כ/ח/ק, א/ע/ה and Aramaic phrases) | [developer post, 10.11.2025](https://mitmachim.top/post/1283667) | "הוא מוסיף לי לפעמים מילים מהגמרא ובארמית. זה נראה שהוא תוכנן רק לדברי תורה.." and "איך אני מוריד את המודול תמלול של ivrit.ai בנטפרי?" ([mfmf](https://mitmachim.top/post/1285093)); not for Android ([post](https://mitmachim.top/post/1288837)) |
| Home Assistant with offline Hebrew voice | PC or server setup (Whisper, Ollama, BlueTTS/Piper+Phonikud) | [post, 3.12.2026](https://mitmachim.top/post/1303889) | Needs "16 ראם מנימום וכרטיס גרפי" ([post](https://mitmachim.top/post/1304210)); "בקיצור, אולי ל-5% מהאנשים..." ([post](https://mitmachim.top/post/1304221)) |
| Bip It (Israeli Hebrew voice-command app) | Old app; capabilities only from secondary press, not verified | — | Nov 2025: «האפליקציה שהבאת לא עובדת. כותב לי "בעיה באיכות ההקלטה". כנראה ה-api נחסם על ידי המפתח.» ([א.מ.ד.](https://mitmachim.top/post/1051673)) |
| Hebrew TTS engines used on kosher phones: "אהרן" (Aharon) and "הקריין" | — | The original app needs a Hebrew TTS such as Aharon ([OP](https://mitmachim.top/post/1305687)) | "אהרון שנשמע כמו רובוט לפני 30 שנה" ([post](https://mitmachim.top/post/1305852)); for Android 7+ Yair recommends "הקריין" of נוחעם FM ([post](https://mitmachim.top/post/1308448)) |
| IVR info lines ("קווי מידע", ימות המשיח) | The phone-line alternative for kosher phones: alert lines, info lines, Waze alternatives | [thread](https://mitmachim.top/topic/92739) (76 posts, 7,308 views) | Section 6 |

**What users say about these apps (complaints and requests)**
- Offline dictation app:
  - Punctuation toggle, because a trailing period breaks contact search: "הוא מוסיף לי נקודה וממילא אז נעלם האיש קשר..." — [נוחעם FM](https://mitmachim.top/post/1269149)
  - Digits instead of words: "אני מעוניין בספרות רצופות ללא פסיק" — [ישיבה-בוחער](https://mitmachim.top/post/1271922)
  - Background persistence on F21 Pro: "זה לא עובד כשאני סוגר את האפליקצייה למרות שאישרתי נגישות" — [שלוםפ](https://mitmachim.top/post/1270677)
  - Model load time: "הוא כותב לי טוען מודל איזה חצי דקה" — [לחי](https://mitmachim.top/post/1295005)
  - CPU-architecture install failure (arm64 vs armeabi-v7a) — [post](https://mitmachim.top/post/1275514)
  - Car multimedia: "במולטימדיה של רכב זה לא מצליח להתקין" — [יוני זי](https://mitmachim.top/post/1278375)
  - After toggling the quick-settings tile, the accessibility service must be re-enabled (Jelly Star, Android 13) — [סטלה דקדושה](https://mitmachim.top/post/1276749)
- Smarty:
  - "שליחת sms / הוא כותב מחפש איש קשר ונתקע!" — [אביגדור ברמן](https://mitmachim.top/post/1040198); the same bug for calls — [משה דהן](https://mitmachim.top/post/1047148)
  - It turns Wi-Fi, flashlight and Bluetooth on but not off, and a hotspot is requested — [DYDY6137](https://mitmachim.top/post/1040024). The developer: Wi-Fi toggling "מערכת אנדרואיד לא מאפשרת את זה החל מגרסה 10 בערך" — [post](https://mitmachim.top/post/1040072)
  - "הוא קורס לי מייד אחרי תשובה אחת..." — [נוחעם FM](https://mitmachim.top/post/1110593)
  - **Offline request:** "שהפקודות הפשוטות ששולטות במכשיר יעבדו אופליין?" — [אגסי](https://mitmachim.top/post/1040849). The developer's skepticism: "איך הוא יענה תשובות באופליין? הוא יוכל רק להפעיל ולכבות בלוטוס..." — [א.מ.ד.](https://mitmachim.top/post/1055051)
- A small Hebrew model for phones is in the works: א.מ.ד. is training a 176M-parameter model (about 90MB at 4-bit) for Smarty and may release open weights. His goals: beat DictaLM 3.0 1.7B as a chat model, and reach 90% on Smarty's tool calls. — [post](https://mitmachim.top/post/1305935), [post](https://mitmachim.top/post/1306525)

### Inferences
- The direct competitor to Ozer on Android 8+ is "הלן" on Ogen Play. Its feature list overlaps Ozer's almost entirely and adds expense and water tracking, VAT, blessings for food, jokes and riddles, and on-screen tapping and typing. Feature count alone will not differentiate Ozer. Understanding quality, reliability on kosher devices (F21 Pro accessibility) and installability will.
- Distribution matters as much as features in this audience. Ogen Play, Netfree-friendly hosting (GitHub release links get blocked), installing on 32- and 64-bit devices, and in-app updates are recurring friction points across all these apps.
- Users want simple device commands to work offline even in online assistants (Smarty). This confirms that offline execution is valued for its own sake, not only by people without internet.
- An LLM feature has to be presented carefully to kosher users: optional, limited and off by default. A built-in open chat model could make the app unacceptable to part of the audience.

### Gaps
- I did not find kosher device certification rules (ועדת הרבנים) that say whether a voice assistant or an LLM is allowed on certified devices. The evidence is indirect (forum statements).
- Download counts for Ogen Play apps other than "הלן" (989) were not collected. No usage data exists for "עוזר אישי".
- I did not find a reliable primary source on whether kosher keypad devices (e.g. F21 Pro) ship with any built-in voice assistant or voice dialing. The search found nothing.
- Other kosher app stores were not surveyed.

## 4. Public feedback on the original "עוזר אישי" (Yair Daniel)

### Takeaway
The GitHub repository has no issues and no Discussions tab. All public feedback is in one mitmachim thread, opened 7.12.2026: 163 posts from 27 writers and 6,315 views within a week. Users are enthusiastic. They ask first whether it really "understands", then for a small offline language model to chat with, a wake word, dictation anywhere, faster responses, better TTS, more Jewish learning content and better UX (settings, chat history). The bugs they report are ZIM files not found, slow song search, TTS setup, install failures on Android 16 tablets, keypad navigation and dictation picking up other people in the car.

### Cited Findings
**Channel and scale**
- GitHub Issues: "0 results"; the repository has no Discussions tab. — [GitHub issues page](https://github.com/YairDaniel11/ozer-ishi-android/issues?q=is%3Aissue)
- Forum thread "להורדה | עוזר אישי אופליין - מותאם גם לאנדרואיד 4.4!!!": opened 7.12.2026 by יאיר דניאל, 163 posts, 27 writers, 6,315 views, 24 followers, 22 upvotes on the opening post. The developer asks: "אשמח מאוד למשוב: מה עובד, מה לא, ומה הייתם רוצים שהעוזר ידע לעשות." — [thread](https://mitmachim.top/topic/104743), [OP](https://mitmachim.top/post/1305687)
- Releases came fast: 1.2 (7.12), 1.3 (9.12) and 1.4 (11.12). The release notes list fixes "לפי המשובים שלכם", for example «שמיעה שגויה: "מרחק" מובן כ"מחק"; "ושתיים בצהריים" מובן כ"בשתיים"» and tolerance for «"תפיל" במקום "תפעיל"». — [1.2](https://mitmachim.top/post/1305891), [1.3 plan](https://mitmachim.top/post/1307191), [1.3](https://mitmachim.top/post/1307890), [1.4](https://mitmachim.top/post/1309399)

**Understanding and an offline model (most repeated theme)**
- "הוא גם 'מבין'?" — [צבי דורש ציון](https://mitmachim.top/post/1305691)
- "אם אני יגיד לו להזכיר בצורה טיפה יותר מורכבת מתזכיר לי מחר בתשע לקנות חלב, או שאני ישאל אותו שאלות מתוך הידע בקבצי זים, הוא יבין?" — [צבי דורש ציון](https://mitmachim.top/post/1305695)
- "מודל בינה קטן שאפשר לתקשר איתו והוא מבין..." — [חייא שיאומי](https://mitmachim.top/post/1305852). Clarified: "לא ביקשתי ברמה של גימיני אבל משהו קטן להבנה בסיסית! / זה גם ישפר את העוזר האישי כי הוא יבין הקשרים..." — [post](https://mitmachim.top/post/1305872)
- "יש אפשרות לחבר אליו מודל שפה או שהגזמתי ?" — [argeman](https://mitmachim.top/post/1305907); "מעוניין במודל שפה שלדוגמה אני ירצה לפתוח איזה משחק או סתם לדבר איתו הוא יענה לי..." — [חייא שיאומי](https://mitmachim.top/post/1305921)
- The developer's view: frequent simple uses (contacts, recent calls, reminders, ZIM search) are already covered, and he asked what users dream of beyond that. — [יאיר דניאל](https://mitmachim.top/post/1305877)

**Activation and hands-free use**
- Wake word: "האם ניתן להוסיף אפשרות לעורר את העוזר במשפט התעוררות? / לדוגמא עוזר שומע? / הקשב! / או כל מילה אחרת שמשתמש יבחר ... כמו לדוגמא היי ג'ימני/ היי גוגל". The user accepts slightly higher battery use. — [דוד המלך 3](https://mitmachim.top/post/1305965)
- The developer's assessment: «מילת הפעלה ("היי עוזר"): לא מתאימה ל-Qin. האזנה רציפה על שתי ליבות מכבידה ומרוקנת את הסוללה. (עריכה: אולי ניישם את זה כאופציונלי למכשירים מתקדמים יותר, דורש מחקר מעמיק)» — [post](https://mitmachim.top/post/1307191)
- Set as the system's default digital assistant on newer Android: "במיוחד להוסיף את ההגדרה עוזר דיגיטלי." — [נוחעם FM](https://mitmachim.top/post/1306286). This was added in 1.3 (long-press Home). — [post](https://mitmachim.top/post/1307890)

**Dictation and speech**
- Dictation anywhere: "ברגע שאתה רוצה לכתוב ונפתח מקלדת יהיה חלון צף קטן או אפילו סמל בשורת ההתראות ... יהיה תמלול מופעל" — [חייא שיאומי](https://mitmachim.top/post/1305838)
- Overcapture in the car: "ההכתבה לעוזר עובדת מצוין אבל היא רגישה מדי (נסעתי ברכב ... וזה הכתיב את כל מה שדיברו ברכב ולא רק מה שאני אמרתי)". The same post reports song search taking minutes and TTS not working. — [דוידי34](https://mitmachim.top/post/1308839). Songs still took "בערך 2-3 דקות". — [post](https://mitmachim.top/post/1309009)
- Edit a misheard question and keep answers: "אולי שיהיה אופציה לערוך את השאלה שוב - שמתי לב שהיה לו טעות בתמלול ובמקום לתקן אני צריך לכתוב את השאלה מחדש. / וכן להעתיק את התשובה ... וכן אולי ... כמה וכמה צ'אטים ... וכן אופציה לנעוץ שיחות." — [סטלה דקדושה](https://mitmachim.top/post/1312263)
- English input works: "מעניין שמתי לב שאפשר לדבר אליו גם באנגלית והוא מתרגם לעברית!" — [דוידי34](https://mitmachim.top/post/1306010)
- The developer added a personal "hearing corrections" dictionary that can be shared: "אם אתם רואים שיש לו טעיות קבועות נשמח שתשתפו כאן/בגיטאב את קובץ התיקונים שלכם". — [1.3](https://mitmachim.top/post/1307890)

**Speed, size and reliability**
- "הדבר היחיד שתמיד כדאי לשפר זה מהירות תגובה." — [Batman Returns](https://mitmachim.top/post/1306671)
- Size: "יש דרך לצמצם את הנפח של האפליקציה?" — [מיגו להוציא](https://mitmachim.top/post/1307098); install the app and model separately — [post](https://mitmachim.top/post/1307136)
- ZIM files not found: "הוא כותב שהוא לא מזהה אצלי קבצי זים למרות שיש לי 9..." — [צבי דורש ציון](https://mitmachim.top/post/1306731); "גם אצלי בשתי מכשירים הוא לא מוצא" — [נוחעם FM](https://mitmachim.top/post/1306820); the same — [המלך גורג](https://mitmachim.top/post/1307960)
- Android 16 tablet: "האפליקציה לא הותקנה כי היא אינה תואמת לטאבלט". The developer suspects 32- vs 64-bit packaging. — [יוסלה מלופו](https://mitmachim.top/post/1311379), [developer](https://mitmachim.top/post/1311387)
- Root key shortcut (key 9) shows success in settings but doesn't work — [חזקיהו](https://mitmachim.top/post/1310049)
- Alarm reliability: "השעון מעורר לא סובל מהבעייה המערכתית שלפעמים הוא מצלצל כשכבוי, ולא מצלצל כשמוגדר?" — [מיגו להוציא](https://mitmachim.top/post/1308011)

**Keypad devices and UX**
- "איך סוגרים את חלון ההגדרות, (אני משתמש דרך הגשר של אביי) / החיצים למעלה ולמטה לא עובדים" — [לב טוב](https://mitmachim.top/post/1305830)
- A bug in the hour-wheel picker with the down arrow (keypad) in the companion clock — [אגסי](https://mitmachim.top/post/1308502)
- "נראה לי שכדאי לעשות סדר בהגדרות, וחלוקה לקטגוריות. / זה כבר נהיה משימה לעבור על הכל..." — [מיגו להוציא](https://mitmachim.top/post/1310870)
- Keypad pride: "אולי כבר אין צידוק להיות עם טאצ' אלא צריך לחזור לשיאומי מקשים!!" — [נוחעם FM](https://mitmachim.top/post/1307894)

**Integrations and actions**
- Bluetooth: "הוא יכול לפתוח את הבלוטות'?" — [יעכגדש](https://mitmachim.top/post/1306014) (another user confirmed it works: [post](https://mitmachim.top/post/1306030))
- Custom actions: «"מצב תפילה/ מעריב" יפעיל מאקרו שמעביר את המכשיר למצב שקט ל20 דקות» — [אפרול](https://mitmachim.top/post/1306416). This became "פקודות שלי" with MacroDroid (PR by אפרול). — [1.3](https://mitmachim.top/post/1307890)
- A system-wide offline speech service any app can use: "יותר הגיוני ליצור שירות מערכת כל שהו מבוסס על זיהוי קולי אופליין שאיתו תוכל כל אפליקציה להשתמש." — [אפרול](https://mitmachim.top/post/1307402)

**Jewish content requests** (details in section 6)
- Otzaria/Zayit search poll — [post](https://mitmachim.top/post/1305840); "מניינים קרובים" integration — [post](https://mitmachim.top/post/1305869); synagogue prayer times from Moovidus — [post](https://mitmachim.top/post/1309992); Dirshu "עמוד היומי" and "הדף היומי בהלכה" — [post](https://mitmachim.top/post/1312352)

**Kosher sensitivity**
- "אני מבין את וועדת הרבנים למה הם לא מאשרים אנדרואיד..." (meant as a compliment) — [חייא שיאומי](https://mitmachim.top/post/1307903); the developer's doubts about adding an LLM — [post](https://mitmachim.top/post/1307920)

**Developer decisions that bear on demand**
- Yearly reminders by Hebrew date were first marked "לכאורה לא אכניס את זה, לא חושב שזה כזה שימושי" ([post](https://mitmachim.top/post/1307191)), then shipped in 1.3 ("תוסיף יום זיכרון לסבא בי' שבט", [post](https://mitmachim.top/post/1307890)).
- Keypresses inside an active call are "לא אפשרי בלי root". Auto-dialed extensions after the call is answered are used instead. — [post](https://mitmachim.top/post/1307191)
- "מניינים קרובים" and Moovidus (bus times via "מובידוס") are integrations with other community apps — [OP](https://mitmachim.top/post/1305687)

### Inferences
- Early adopters judge a Hebrew assistant first by whether it "understands" free phrasing and context. Many equate that with an LLM, but their concrete examples are modest: compound reminders, questions over ZIM content, follow-ups ("יבין הקשרים"). This supports the owner's sense that rule-based understanding is the bottleneck.
- Speech-recognition errors are a major source of failure. The developer's own fix list ("מרחק"→"מחק", "תפיל"→"תפעיל", a personal corrections dictionary) shows that misheard words, not only unknown phrasings, break requests.
- Selection bias: these are tech-savvy forum members, many with rooted Qin phones. Older and low-vision users are absent from the thread, and their needs come from other threads (section 5).

### Gaps
- The thread is one week old. There is no long-term retention or abandonment evidence for "עוזר אישי".
- Some feedback was sent privately ("שלח לי באישי את הלוג") or as crash logs and is not public.
- No feedback specific to Ozer (the Android 13 fork) was found publicly.

## 5. Needs of special groups in Hebrew: blind and low-vision users, older adults, drivers, motor impairments, keypad devices

### Takeaway
The clearest Israeli case is an older, low-vision woman who needs to call by name, send WhatsApp messages and hear them read aloud, and play Torah lessons by voice. In July 2025, forum members found no Android assistant that did this well in Hebrew. Platform accessibility leaves Hebrew gaps exactly where voice matters: no Hebrew in Apple Voice Control, Google Voice Access or Live Captions. Israeli law bans holding a phone while driving and bans reading or sending SMS while moving, so Hebrew hands-free calling and message reading is a legal need, and Gemini's Hebrew wake word doesn't work. Older Israelis are online (73.7% of 65+) and mostly use WhatsApp.

### Cited Findings
**Low vision and blind users**
- «סבתא צריכה להתקשר והיא לא רואה למי היא מתקשרת , אני רוצה שהיא תגיד "תתקשר ליצחק הנגר" וזה יפעל טוב / גם לשוח הודעות וואצפ נורא קשה לה להקליד , וכן לקרוא הודעות וואצפ , היא לא מצליחה לקורא , היא צריכה שיקריאו לה ... הא אולי גם להפעיל שיעורים ביוטיוב , גם זה ע"י דיבור ממסך הבית» — [odaya, 16.7.2025](https://mitmachim.top/post/987204); the original request — [post](https://mitmachim.top/post/986968)
- Apple lists Hebrew for VoiceOver, Live Speech and Read & Speak, but not for Live Captions or Personal Voice. — [Apple feature availability](https://www.apple.com/ios/feature-availability/)

**Motor impairments**
- Apple Voice Control: Hebrew not listed. — [Apple feature availability](https://www.apple.com/ios/feature-availability/)
- Google Voice Access: "You can use Voice Access in English, Spanish, German, Italian, French, Portuguese, or Japanese." — [Google Accessibility Help](https://support.google.com/accessibility/android/answer/6151848?hl=en)

**Older adults**
- Israel 65+: 73.7% use the internet, 64.7% at 75+. WhatsApp is the top use (93.1%). — [Brookdale-JDC 2025, table 3.45](https://brookdale.jdc.org.il/wp-content/uploads/2025/12/Chapter3_2025.pdf)
- Research: older adults' errors with voice assistants call for LLM-aided error handling and matching their expectations. — [Mahmood et al. 2024](https://arxiv.org/abs/2403.02421)
- Slow speakers: the original app added an end-of-speech pause setting («קצרה (כשנייה), בינונית (שנייה וחצי) או ארוכה (2.5 שניות). מי שמדבר לאט ונקטע באמצע - שיבחר "ארוכה".»). It also waits longer after "תתקשר" so the whole number can be said. This is a developer feature, not a user study. — [1.2](https://mitmachim.top/post/1305891), [1.4](https://mitmachim.top/post/1309399)

**Drivers**
- Regulation 28(b)(1): "בעת שהרכב בתנועה הנוהג בו לא יאחז בטלפון קבוע או נייד ולא ישתמש בהם ברכב אלא באמצעות דיבורית." and "הנוהג ברכב לא ישלח או יקרא מסרון כאשר הרכב בתנועה". Fine: 1,000 NIS and 8 penalty points. Touching the phone to answer or to launch navigation is an offense unless the phone is mounted. — [mako legal guide, 24.4.2022](https://www.mako.co.il/news-law_guide/2022_q2/Article-dacb0dabc375081026.htm)
- Demand for Hebrew voice dialing in the car — [Samsung community](https://community.samsung.com/il/conversations/%D7%90%D7%A4%D7%9C%D7%99%D7%A7%D7%A6%D7%99%D7%95%D7%AA-%D7%95%D7%A9%D7%99%D7%A8%D7%95%D7%AA%D7%99%D7%9D/%D7%97%D7%99%D7%95%D7%92-%D7%A7%D7%95%D7%9C%D7%99-%D7%91%D7%A2%D7%91%D7%A8%D7%99%D7%AA/r2_17394078); an anecdote that people use assistants mainly while driving — [post](https://mitmachim.top/post/989527)
- Gemini now runs phone-projected Android Auto (no switch back), and one reader reported a navigation-by-contact failure. — [9to5Google, 28.9.2026](https://9to5google.com/2026/09/28/google-assistant-gemini-android)
- Car noise and passengers: dictation transcribed everyone in the car — [post](https://mitmachim.top/post/1308839). The original app added filtering of other speakers in 1.4. — [post](https://mitmachim.top/post/1309399)
- UK daily users: hands-free calls 27% and traffic updates 22%; 9% use car navigation systems as the assistant device. — [YouGov UK](https://yougov.com/en-gb/articles/51221-30-of-brits-use-digital-assistants-daily-heres-what-theyre-doing)

**Keypad (non-touch) devices**
- Users run these apps on keypad Xiaomi Qin phones and through a "bridge" (גשר) app. Arrow-key navigation failures are reported — [post](https://mitmachim.top/post/1305830), [post](https://mitmachim.top/post/1308502). Helen fails to enable accessibility on F21 Pro — [Ogen Play listing](https://ogenplay.com/apps/מוקד-המערכות/עוזר-אישי-אופליין). The dictation app stops in the background on F21 Pro — [post](https://mitmachim.top/post/1270677).
- The original app's design brief for keypads: a long press on a key from anywhere starts listening, and any key stops TTS ("עצירה בכל מקש"). — [1.2](https://mitmachim.top/post/1305891)

### Inferences
- For low-vision and older users the core jobs are 1-2 in section 1 (call by name, read and send WhatsApp), plus playing lessons by voice. Message reading in Hebrew is where Siri and Gemini are weakest according to users. An offline assistant that reliably reads incoming WhatsApp and SMS aloud and answers by voice serves the gap directly.
- Hebrew voice control for motor-impaired users ("tap X", "scroll", "go back") is unserved by both Apple and Google. "הלן" lists on-screen tapping, typing and scrolling. This is a candidate differentiator that runs on the accessibility service.
- For drivers, the legal requirement is hands-free start and operation. Without a Hebrew wake word, a hardware or headset-button trigger and fully spoken confirmations ("לשלוח?" "כן") are needed.

### Gaps
- No current source on TalkBack's Hebrew voices or Israeli blind users' complaints about them. The only items found were AppleVis posts from 2013-2014, which were not used.
- No Israeli organization (e.g. for the blind) was found with guidance or surveys on Hebrew voice assistants.
- No Israeli data on phone use while driving (enforcement statistics, share of drivers) was collected.
- No source on Hebrew-speaking users with speech impairments, stuttering or accents (e.g. immigrants) and assistant accuracy.

## 6. Israeli/Jewish-specific requests: zmanim, Shabbat and holidays, prayers, yahrzeit, public transport, Red Alert, news, weather

### Takeaway
What this audience asks for is Jewish-calendar and learning content (more learning tracks, Torah-text search, minyan and synagogue times, Hebrew-date yahrzeits, Shabbat mode), practical information that kosher phones lack (weather, bus times, Home Front alerts, Waze alternatives), and prayer-time device modes. News is explicitly unwanted by some strict users. Red Alert reception on kosher phones is unreliable, and users fall back to phone lines that call back with a missed call ("צנתוק").

### Cited Findings
**Calendar, zmanim, learning, prayer**
- Both offline Hebrew assistants treat Jewish time as core: "הלן" lists zmanim by city, Shabbat times, parasha, daf yomi, omer, holidays, Tehillim, blessings for food and Shabbat mode — [Ogen Play listing](https://ogenplay.com/apps/מוקד-המערכות/עוזר-אישי-אופליין). "עוזר אישי" covers zmanim, holidays and fasts, omer, Rosh Chodesh, daf yomi, Rambam, Tehillim, date conversion, Shabbat mode and Hebrew-date birthdays and yahrzeits — [OP](https://mitmachim.top/post/1305687).
- More learning tracks: "אולי אתה רוצה להוסיף לעוזר האישי, עוד מסלולי לימוד / לטובת לומדי הדף היומי בהלכה, ועמוד היומי של דרשו / מצ"ב קובץ .json של מסלולי הלימוד של דרשו, לשנה זו" — [חזקיהו, 14.12.2026](https://mitmachim.top/post/1312352)
- Torah-text search: the developer's poll on searching Otzaria/Zayit ("פתח נפש החיים, שער ד פרק ג" vs "חפש באוצריא/זית - מים אחרונים חובה"). Exact match only, with an index of about 1GB built on a PC. — [post](https://mitmachim.top/post/1305840). A reply: "לדעתי אופציונלית. להורדה מתוך האפליקציה" — [הערשלה](https://mitmachim.top/post/1305843)
- Minyanim: "מה המניין הקרוב?" through the "מניינים קרובים" app — [post](https://mitmachim.top/post/1305869). Synagogue prayer times (Nedarim Plus synagogues in Moovidus): "יש מצב שאתה מוסיף את זה לעוזר" — [חזקיהו](https://mitmachim.top/post/1309992)
- A prayer-time device mode, «"מצב תפילה/ מעריב" ... למצב שקט ל20 דקות» — [אפרול](https://mitmachim.top/post/1306416)
- Shabbat-safe alarms: a "ימי חול בלבד" option (no Shabbat or holiday, Eretz Israel custom) in the companion clock, motivated by the stock alarm that "מצלצל לי בשבת" — [post](https://mitmachim.top/post/1307877), [post](https://mitmachim.top/post/1308413)
- Halachic edge cases surface in yahrzeit features (Adar in leap years, day 30 in a 29-day month, death after sunset), handled as settings — [post](https://mitmachim.top/post/1307890), [post](https://mitmachim.top/post/1308542)
- Torah-speech recognition is a distinct need: KolScribe added a "חיזוק לעברית תורנית" (Aramaic, Talmud phrases), but it misfires on ordinary lectures — [post](https://mitmachim.top/post/1283667), [post](https://mitmachim.top/post/1285093)

**Public transport and navigation**
- Kosher info-line wish list (opened 25.1.2026, 76 posts, 7,308 views): "קו פיקוד העורף והתרעות.דרוש", "תחזית מזג אוויר.דרוש", "קווי מידע על אוטובוסים זמינים.דרוש", plus "תחליפים למכשירי וויז ופתרונות לפגעי הטכנולוגיה" and "חנייה ללא צורך באפליקציה". The line should serve "גם ללא סמרטפון, גם למייל בלבד". — [hartkhartk](https://mitmachim.top/post/1091250)
- "עוזר אישי" answers "מתי מגיע קו 1 לתחנה 12345" and "איך מגיעים מבני ברק לירושלים" through the Moovidus app if it is installed — [1.4](https://mitmachim.top/post/1309399). Smarty offers public-transport routes online — [post](https://mitmachim.top/post/1036311)

**Red Alert / Home Front Command**
- Kosher phones and alerts (June 2025, during the war; thread with 44 posts, 6,053 views): "מכשירי דור 3 לא מקבלים הודעות מפיקוד העורף"; on Pelephone users must enable VoLTE; K46 newer versions get truncated messages "לדרישת ועדת הרבנים" — [cool](https://mitmachim.top/post/973897). Qlix 7 shows a white screen and freezes until the battery is removed — [simon](https://mitmachim.top/post/973982)
- Fallback: a phone line "שמצנתק כשמגיע ההודעה הראשונה ... ומצנתק פעם נוספת ואז מצנתק כשאפשר לצאת מהמרחב מוגן" — [חיים יענקל 0](https://mitmachim.top/post/973904)

**News and weather**
- Weather is the top global assistant task (59% US, 62% UK) — [YouGov US](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers), [YouGov UK](https://yougov.com/en-gb/articles/51221-30-of-brits-use-digital-assistants-daily-heres-what-theyre-doing). It is requested on the kosher info line — [post](https://mitmachim.top/post/1091250). "מזג אוויר" appears in "עוזר אישי" 1.3's list of understanding fixes (what it does with weather questions is not specified) — [post](https://mitmachim.top/post/1307191).
- News: a member suggested "קו בסגנון של מה מידע/תחבורה ציבורית/חדשות", and the thread's author answered "ממש לא חדשות" — [post](https://mitmachim.top/post/1091281), [post](https://mitmachim.top/post/1091284). Globally, news is a minor use (22% UK daily users; 22% of US Boomers) — [YouGov UK](https://yougov.com/en-gb/articles/51221-30-of-brits-use-digital-assistants-daily-heres-what-theyre-doing), [YouGov US](https://yougov.com/en-us/articles/52780-americans-use-digital-assistants-mainly-for-weather-music-and-timers)

### Inferences
- Offline-feasible Jewish features that users asked for and that are not in the brief's list: more learning tracks (Dirshu daily amud, daily halacha; static yearly schedules a user even supplied as JSON), Torah-text lookup by reference, Shabbat mode, prayer-time quiet modes, and minyan or synagogue times through installed apps.
- Network-dependent requests (weather, alerts, live bus times) conflict with "offline", but kosher-phone users want them because their phones lack them. If the owner allows optional network add-ons, the evidence ranks them: weather and alerts first, then bus times. News last, and off by default.
- Reading Home Front Command cell-broadcast alerts aloud may be possible without internet, since cell broadcast is part of the cellular network. Feasibility on kosher devices is unverified, given reports of truncated alerts.

### Gaps
- No quantitative data on how often Israeli or Haredi users ask for zmanim, weather or bus times. The evidence is qualitative (forum requests and feature lists).
- Whether Android apps can read Home Front Command cell-broadcast messages on kosher devices (permissions, OEM changes) was not researched.
- Yahrzeit and kaddish reminders and prayer texts (siddur by voice) appear in feature lists but not as explicit user requests. Demand is unmeasured.
