# מה נלמד מהליבה של האפליקציה הישנה (לוגיקה בלבד)

סיכום שנכתב בתחילת העבודה על ozer13, מקריאת הקוד הלוגי של האפליקציה הישנה - "עוזר אישי" של יאיר דניאל (`il.ozerishi`). קובצי העיצוב שלה לא נפתחו - ולא נפתחים גם עכשיו: `Ui.java`, `MainActivity.java`, `SettingsActivity.java`, `ChipFlowLayout.java`, `Widget.java`, `app/src/main/res/**`, ה-README שלה ו-`docs/icon.png`.

**איפה הקוד הישן עכשיו**: מ-9.12.2026 הוא לא בעץ - רק בהיסטוריה ובמאגר המקורי. קובץ לוגיקה בשמו: `git show 2d7fa41:app/src/main/java/il/ozerishi/Assistant.java` (וכך `Commands.java`, `Suggest.java`, `Wiki.java`, `Contacts.java`...). ההוראות שלו: `git show 2d7fa41:CLAUDE.md`. רשימת קבצים: `git ls-tree --name-only 2d7fa41 app/src/main/java/il/ozerishi/` (שמות בלבד). חילוץ לתיקייה בלי קובצי העיצוב - בראש `scripts/research/origin.py`. הגרסה החדשה במאגר המקורי - `lessons.md` §5.

כל התכונות שכאן כבר הועברו ל-ozer13 (נבדק בדצמבר 2026). הקובץ שימושי כשנוגעים בהכתבה (הפרמטרים המדויקים של fbank, המקודד וזיהוי סוף הדיבור), בהתאמת אנשי קשר או ב-"לא הבנתי" - כדי לא לשבור התנהגות שהמשתמש רגיל אליה.

## הרשימות המקוריות
- Reply{title,text,speech,actions,choices,error,append,tight,sep}; Action{kind,label,arg}; label==null => auto-execute
- Action kinds: CALL COPY MORE SPEAK CONFIRM CANCEL ASK ALARM TIMER SMS_APP OPEN CLEAR_CHAT CLEAR_LAST SHARE SAVE_FILE INTENT PERMIT(perms|retry) PHOTO VIEW MEMO PLAY LOCATE CITY
- normalize: geresh/gershayim unify, SMS spellings->סמס, strip ?!,.:; , collapse spaces
- YES/NO regex for pending confirmations; any other input cancels pending and is processed normally
- pending: call, sms(number,name,text), clear notes, clear reminders, delete cmd
- "repeat that" handled before pending. lastReply saved if no auto actions & not error
- Rule order: list mode > naming > undo name > pending > emergency > user commands > dictation/list start > help > continue(wiki) > extra(clear chat, minyan, shopping, phoneTools[calendar add, reply sms, nickname, GUARD returns null for remind/note/call/sms prefixes, call log, inbox, add contact, camera, screenshot, memo, location, storage, night mode, stopwatch, clipboard, tehillim, gematria, dictionary], note search, alarm, timer, sms, GUARD, "what is" -> calc only, moreTools, battery, torch, ringer, volume, radios, open app, omer/rosh chodesh/holiday, zmanim, calc) > time > parasha > date > agenda > call > number > remind > delete reminder > list reminders > clear reminders > add note > list notes > clear notes > wiki explicit > fuzzy command > wiki guess > notUnderstood(Suggest)
- Contacts: find(ctx,name,4) returns Person{name,numbers,score}; ties -> choices; nicknames map first (also with ל prefix)
- SMS: first 1-3 words = name (best score; nickname wins), strip "הודעה/תכתוב/תגיד/לו/לה/ש", "שאני"->"אני"; direct number via HebNum.digits
- Reminders: one-shot (HebNum.parseWhen), zman-relative (zmanIn: "10 דקות לפני השקיעה", default 10 min), repeating (REPEAT regex: כל יום/ערב/לילה/שבת/יום X; rule "D@HH:MM", "W6@z99-10")
- Wiki: paragraphs chunk ~600 chars, MORE action, append to same card
- Calls log: missed / recent, lastCaller for "call back"; inbox SMS by sender/unread; reply "תענה לו ש..."
- add contact -> Insert intent; calendar event -> ACTION_INSERT intent with parsed time
- camera: open camera intent / silent photo w/ delay; screenshot via accessibility (API28+); memo record/play/list
- location -> nearest city from Zmanim city list, offer "zmanim by this city"
- storage free; night mode (DND schedule via Guard); stopwatch; clipboard read; tehillim (daily by month day / week day, chapter from ZIM); gematria; dictionary via wiktionary zim
- radios: wifi/bt toggle or open settings; open app by label (Phone.findApp)
- shopping list: create with items, add "תוסיף X לרשימה", remove "תמחק X מהרשימה"/"קניתי X", clear, show (copy/share/save)
- zmanim: city from prefs; ZMAN_WORDS map; shabbat enter (candle minutes by city) / exit (+RT); zmanim list w/ disclaimer
- holidays: Holidays.find(t), next(h,today), multi-day, evening start
- minyanim: content provider of other app
- ASR (asr_jni.cpp): fbank kaldi 80 mel, povey win 400, shift 160, FFT 512, preemph .97 (x0-=.97x0), DC removal, reflect edges, mel 20..7600, log(max(e,FLT_EPS)); samples /32768
  encoder T=141 (meta "T"), shift 128 ("decode_chunk_len"), joiner_dim meta (joiner), vocab_size meta (decoder); input[0]="x" [1,T,80]; other inputs states zeros (dyn dims->1); outputs index-paired (out[0]=encoder_out, then new states)
  decoder in "y" int64 [1,2] -> "decoder_out" ; joiner "encoder_out","decoder_out" [1,dim] -> "logit"; greedy argmax, blank=0, hyp starts [0,0]
  finish: append 1.5s zeros; FramesReady(n,fin): nf=(n+80)/160; if !fin drop frames whose window exceeds n; run chunk while processed+T < numFrames
  files: encoder.int8.onnx decoder.int8.onnx joiner.int8.onnx tokens.txt (piece id; ▁=space); HF ivrit-ai/zipformer2-66m-streaming-he rev ee769a2a13b887f91572eec349458bfb0fe79e7a /sherpa-onnx/, SHA256 in old build.yml (`git show 2d7fa41:.github/workflows/build.yml`) and in ozer13/tools/get-model.sh
- Recognizer: AudioRecord VOICE_RECOGNITION 16k mono, 0.1s buffers, VAD: noise floor adaptive, thr speech? max(150,noise*1.8):max(200,noise*2.5), speech after 2 loud bufs, end after endSilence(15=1.5s) silent bufs, give up after 7s no speech, max 60s (manual 5min); beep ToneGenerator; batch queue up to 2s; partial on token count change
- Speaker: TTS he-IL, sentence split, QUEUE_ADD per sentence, audio focus transient may duck, gen counter for stop
- Contacts.score: exact 100; each query word must match a name word: equal 3, prefix(len>=2) 2, edit<=1 (len>=3) 1; s=40+exact*10+fuzzy*4-extra name words*3; keep within best-15; tie -> choose
- Suggest: KNOWN list {request, keywords}; stem strips ו/ה/ב/ל/ש/מ prefix (len>3) + final letters; stopwords; word overlap + 1-edit
- Core: singleton, brain thread, history.json, release model when bg long, askOnReturn
