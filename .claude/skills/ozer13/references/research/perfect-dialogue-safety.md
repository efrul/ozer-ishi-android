# Dialogue behavior and safe, testable hybrid understanding for "עוזר" (state: December 2026)

*Builds on, and does not repeat: `report.md` sections "מחסנית שיחה, כן/לא עם תיקונים, ושגיאות ספציפיות" (Dicio sub-interaction stack, OVOS yes/no with corrections and 5-minute converse priority, Home Assistant remembered targets and specific errors, SEPIA reply variation, gazetteer pass before "לא הבנתי") and "שכבה גנרטיבית: רק אחר כך, ובתנאים" (rules first every turn, small tool surface, grammar-constrained JSON, AEIA-MN up to 93% notification injection, separate no-tools summarization, deterministic confirmation); `on-device-llm-tool-calling.md` KQ3 (tiered routing, GhostEI-Bench/MobileSafetyBench mentions); and `gemini.md` (Gemini UI behavior). Repo files are cited by local path.*

## 1. Conversation design: confirmations, clarification, reprompts, no-match/no-input, corrections, context, response length, help, barge-in, follow-up, persona

### Takeaway
Google, Amazon, Apple and Microsoft converge on: confirm by consequence (explicit only before hard-to-undo actions or when a misheard name/message is costly, implicit otherwise), one or two breaths per reply with one question at the end, never re-ask verbatim, give examples on the second failure and stop after two or three failures. Research adds the numbers that matter for "לא הבנתי": moving on, full help or a terse "you can say" recovered 56-64% of non-understandings, while "please repeat" recovered 34% (Bohus & Rudnicky 2005). Explicit confirmation is more robust but made dialogues about twice as long (Danieli & Gerbino, via PARADISE). Confirmations themselves wear out through fatigue and habituation.

### Cited Findings

#### Confirmations
- Google separates confirming **parameters** from confirming **actions**, with three methods: explicit (needs a yes/no), implicit (states what was understood and moves on; the user can still correct) and none — [Google Conversation Design: Confirmations](https://developers.google.com/assistant/conversation-design/confirmations)
- Google's frequency ranking:
  - Implicit confirmation of parameters is the default, with the warning "Don't belabor confirmations by focusing on what your Action heard or what the user said".
  - Completed actions get an implicit confirmation unless self-evident, including where details were sent, because otherwise "Users may not trust that the details were set".
  - No confirmation for global commands like "stop"/"cancel", or for simple high-confidence inputs such as yes/no (don't answer "Ok, yes").
  - Source: [Google: Confirmations](https://developers.google.com/assistant/conversation-design/confirmations)
- Explicit confirmation is "rare" in Google's guidance:
  - For actions, "prior to performing an action that would be difficult to undo", such as deleting user data or completing a transaction.
  - For parameters, "sparingly, only when the cost of misunderstanding the user is high": names, addresses, and messages sent on the user's behalf. The example reads the exact message back before sending.
  - Source: [Google: Confirmations](https://developers.google.com/assistant/conversation-design/confirmations)
- Amazon:
  - "Ask customers to confirm actions that have a high consequence for error"; use implicit and contextual confirmations where possible.
  - "Don't require additional confirmation from the customer to exit" unless significant data or progress would be lost.
  - Confirm the intended listener before revealing sensitive information.
  - Source: [Alexa Design Principles: Be Trustworthy](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles) (overview page; subpage `/be-trustworthy`)
- Danieli & Gerbino compared two train-timetable agents (reported in PARADISE):
  - The explicit-confirmation agent had higher transaction success and fewer inappropriate and repair utterances ("more robust").
  - Its dialogues were "approximately twice as long" as the implicit-confirmation agent's; in PARADISE's worked example, 23 vs 10 utterances.
  - The study could not tell whether robustness or efficiency matters more to users, which motivated PARADISE.
  - Source: [Walker et al. 1997, PARADISE](https://aclanthology.org/P97-1035)
- Confirmation has limits as a safety control:
  - Confirmations "pose a safety risk themselves with tired or overloaded human verifiers approving unsafe actions".
  - They burden users, especially through audio interfaces.
  - Non-experts may not understand what they approve, and even vigilant users may miss stealthy attacks.
  - Source: [Beurer-Kellner et al. 2025, §2, §4.1, §4.3](https://arxiv.org/html/2506.08837)
- Habituation to repeated warnings:
  - fMRI work presented at CHI 2015 (Anderson et al., BYU) found that "polymorphic" warnings, which change appearance, were significantly more resistant to habituation than static ones — [Schneier's summary](https://www.schneier.com/blog/archives/2015/03/how_we_become_h.html)
  - A longitudinal fMRI and eye-tracking follow-up reported attention dropping sharply across a five-day workweek — [Vance et al., MIS Quarterly 2018, abstract](https://misq.umn.edu/pub/skin/frontend/default/misq/pdf/V42I2/14124_RA_VanceJenkinsAbstract.pdf)
  - Both are known from abstracts and summaries only; the full texts were not read.

#### Errors: no-match, no-input, system errors
- Google's error-handling basics — [Google Conversation Design: Errors](https://developers.google.com/assistant/conversation-design/errors):
  - Three error types: No Input, No Match and System error.
  - Assume the user is cooperative, and be honest about why something failed.
  - Handle each turn's errors specifically: the same question needs different handling on the second or third attempt.
- No Match:
  - **1st attempt** ("rapid reprompt"): apologize briefly and restate concisely. "Do not repeat the original prompt verbatim since it will sound robotic."
  - **2nd attempt**: add options or examples. "Examples are particularly effective, since they give the user an implicit model of what to say and how to say it".
  - **Then stop**: "End the conversation after 2 No Match collection attempts". End gracefully and suggest other ways to finish the task, even manual ones.
  - Source: [Google: Errors](https://developers.google.com/assistant/conversation-design/errors)
- No Input:
  - Assume the user didn't hear the question, and rephrase it concisely.
  - "Don't say 'I didn't hear you', because it's likely the user hasn't said anything".
  - "End the conversation after 2 No Input collection attempts".
  - Overall, users should see "no more than 3 No Input or No Match errors in a row". Track the count and type of every error, since "Every time the mic opens, a No Input or No Match error is possible."
  - Source: [Google: Errors](https://developers.google.com/assistant/conversation-design/errors)
- System errors (the request was understood but the task fails, including invalid requests such as booking in the past): explain the reason and offer next steps without being too technical — [Google: Errors](https://developers.google.com/assistant/conversation-design/errors)
- Apple: "Help people understand errors and failures". "Sorry, we're out of chicken noodle soup" is clearer than "Sorry, we can't complete your order" — [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri)
- Bohus & Rudnicky (SIGdial 2005) used the RoomLine system (46 participants, 449 sessions, 8,278 user turns) and engaged 10 recovery strategies at random after each non-understanding. Recovery rate (the next turn is correctly understood) — [Bohus & Rudnicky 2005](https://aclanthology.org/2005.sigdial-1.14):

  | Strategy | Recovery rate |
  |---|---|
  | MoveOn (advance to a different question) | 64.4% |
  | FullHelp | 58.5% |
  | TerseYouCanSay | 56.5% |
  | Reprompt | 49.2% |
  | YouCanSay | 48.6% |
  | AskRephrase | 48.6% |
  | DetailedReprompt | 37.7% |
  | Notify | 35.7% |
  | AskRepeat | 33.7% |
  | Yield (stay silent) | 31.2% |

  The top three are not significantly different from each other.
- Other results from the same paper — [Bohus & Rudnicky 2005](https://aclanthology.org/2005.sigdial-1.14):
  - Non-understanding rates of 20-30% (up to 50% for non-native speakers) are common.
  - After one error, an error in the next turn becomes more likely.
  - Recovery rate affects task success most when it is below 60-70%.
  - A human wizard choosing strategies "at the right time" raised AskRepeat from 33.7% to 53.0%.
  - MoveOn produced the most "change" responses (52%).
  - The authors warn that strategy rankings "do not necessarily generalize across domains".

#### Clarification and slot elicitation
- Apple — [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri):
  - "'Which soup?' is clearer than 'Which one?'"
  - If the full list of options is too long to read, "follow up with an open-ended question to narrow the scope".
  - Avoid unnecessary pronouns: instead of "What's his or her name?" ask "Who should I send it to?" or "To who?".
- Amazon, Be Natural — [Alexa Design Principles](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles) (subpage `/be-natural`):
  - Ask one leading question per prompt "so the customer knows that it's their turn to speak", and don't ask several questions in one prompt.
  - Don't spell out exact phrases the user should say, or explain global controls (help, repeat, exit).
  - Support a wide range of utterances.
- Amazon, Be Contextual: present the most relevant options first. "Don't bait and switch: Don't offer options that will result in an error" — [Alexa Design Principles](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles) (`/be-contextual`)

#### Corrections ("no, I meant...")
- Google: "Allow users to make a one-step correction" (e.g., "No, 7 AM") and "Let users make changes to any of the parameters". Work out what the user wants to change instead of cancelling and forcing a restart — [Google: Confirmations](https://developers.google.com/assistant/conversation-design/confirmations)
- Levow (ACL/COLING 1998) analysed more than 300 pairs of an original utterance and its correction:
  - Corrections are longer, with longer pauses.
  - The best classifier recognized corrections 75% of the time.
  - Source: [Levow 1998](https://aclanthology.org/P98-1122/)
- The related thesis reports that users' attempts to speak more clearly after recognition errors lead to lower, not higher, recognition accuracy — [Levow 1998 thesis, MIT DSpace](https://dspace.mit.edu/handle/1721.1/47705) (known from a search summary of the abstract)
- Microsoft's guidelines include G8 "Support efficient dismissal", G9 "Support efficient correction" and G17 "Provide global controls" — [Amershi et al., CHI 2019](http://erichorvitz.com/Guidelines_Human_AI_Interaction.pdf)

#### Multi-turn context and anaphora
- Google: confirmations "help carry the thread of the conversation forward by maintaining context" — [Google: Confirmations](https://developers.google.com/assistant/conversation-design/confirmations)
- Apple: "Use the context of the current conversation to remove as many details as possible" — [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri)
- Microsoft: G12 "Remember recent interactions" — [Amershi et al. 2019](http://erichorvitz.com/Guidelines_Human_AI_Interaction.pdf)
- Alexa research treats carrying a slot over from an earlier turn as a per-slot binary decision, with a threshold on the model's probability — [Naik et al. 2018, arXiv 1806.01773](https://arxiv.org/abs/1806.01773)
- Later Alexa work recasts reference resolution as rewriting the follow-up into a self-contained query ("contextual query rewrite") and released a dataset for it — [Rastogi et al. 2019](https://arxiv.org/abs/1903.05164); [CQR dataset, arXiv 1903.11783](https://arxiv.org/abs/1903.11783) (search-level summaries; figures not extracted)

#### Response length
- Amazon:
  - "One-breath test": read the response aloud at a conversational pace, and shorten it if you need to take a breath.
  - "Responses can be read out by a human in one or two breaths". Use active voice and offer one to a few options at a time.
  - Put easily forgotten information on a card (screen).
  - Sources: [Alexa Design Principles: Be Brief](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles/be-brief); [Alexa blog: one-breath test](https://developer.amazon.com/blogs/alexa/post/531ffdd7-acf3-43ca-9831-9c375b08afe0/things-every-alexa-skill-should-do-pass-the-one-breath-test)
- Apple:
  - "Keep responses as succinct as possible". Avoid "unnecessary words or attempts at humor, because both can become irritating over time".
  - "Make sure the voice response can stand alone" without visual elements.
  - "others nearby might hear the response".
  - Source: [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri)
- Amazon, Be Multimodal: core functions must work without a screen, and every touch target needs a voice equivalent. Use touch for what voice does badly, such as scrolling long lists — [Alexa Design Principles](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles) (`/be-multimodal`)

#### Help and discoverability
- Amazon: "Taper messaging down over time as the customer gains more experience" — [Alexa Design Principles](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles) (`/be-contextual`)
- Microsoft: G1 "Make clear what the system can do" and G2 "Make clear how well the system can do what it can do" — [Amershi et al. 2019](http://erichorvitz.com/Guidelines_Human_AI_Interaction.pdf)
- Kirschthaler, Porcheron & Fischer, "What Can I Say?" (CUI 2020), a Wizard-of-Oz study:
  - Both automatic discoverability prompts and help on request improved task performance and usability over a baseline.
  - Participants preferred help on request for frequent use.
  - Source: [Nottingham repository](https://nottingham-repository.worktribe.com/output/4632840/what-can-i-say-effects-of-discoverability-in-vuis-on-task-performance-and-user-experience) (abstract-level)
- In interviews, 9 of 15 smart-speaker users said they struggled with discoverability — [Long & Chilton 2023, arXiv 2306.05741](https://arxiv.org/pdf/2306.05741)
- The help strategies ranked among the best recoverers (FullHelp 58.5%, TerseYouCanSay 56.5%) — [Bohus & Rudnicky 2005](https://aclanthology.org/2005.sigdial-1.14)

#### Barge-in and follow-up (continued conversation)
- Barge-in:
  - Alexa's baseline guidance for devices with multiple voice agents: while an agent is speaking, "the customer should be able to interrupt" its response with another active agent's wake word ("barge in"). Devices should show an attention indicator (LEDs or voice chrome) whenever an agent is collecting audio — [Alexa Voice Interoperability: Baseline Guidance](https://developer.amazon.com/en-US/alexa/voice-interoperability/design-guide/baseline-guidance)
  - Amazon Nova 2 Sonic: barge-in lets users interrupt mid-response. Because audio is generated faster than it plays, the client must clear queued audio when an interruption happens — [AWS Nova docs: Barge-in](https://docs.aws.amazon.com/nova/latest/nova2-userguide/sonic-barge-in.html)
  - Backchannels such as "mm-hm" should not count as interruptions — [Twilio, interruption handling (vendor blog)](https://www.twilio.com/en-us/blog/insights/ai-voice-agent-interruption-handling)
  - Gemini Live has two large buttons (pause/resume and end) and the status text "אפשר להקיש כדי לקטוע את Gemini" (tap to interrupt) — [gemini.md (repo teardown)](/home/user/ozer-ishi-android/.claude/skills/ozer13/references/gemini.md)
- Follow-up:
  - Alexa Follow-Up Mode lets users keep talking without the wake word, with "a visual indicator when you can talk to Alexa without repeating the wake word". It is unavailable during media playback and calls — [Amazon help: Follow Up Mode on Alexa+](https://digprjsurvey.amazon.com/csad/help/node/TtQI6drnxX9fpAYrc1) (help mirror on an amazon.com subdomain)
  - 2018 coverage put the listening window at five seconds — [MacRumors 2018](https://www.macrumors.com/2018/03/09/amazon-alexa-follow-up-mode/)
  - Microsoft: G3 "Time services based on context" and G7 "Support efficient invocation" — [Amershi et al. 2019](http://erichorvitz.com/Guidelines_Human_AI_Interaction.pdf)

#### Persona
- Google — [Google Conversation Design: Create a persona](https://developers.google.com/assistant/conversation-design/create-a-persona):
  - "Users will project a persona onto your Action whether you plan for one or not". A clear persona is "vital to ensuring a consistent user experience that builds user trust".
  - Define 4-6 core traits, and "avoid specifying things like gender or age".
  - The goal "is not to trick the user into thinking they're talking to a human being".
- Apple: no humor. Refer to Siri by name, not as "she," "him," or "her" — [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri)
- Amazon: Alexa uses "we/us" for herself plus the customer, never for herself plus a third party — [Alexa Design Principles](https://developer.amazon.com/en-US/alexa/alexa-haus/design-principles) (`/be-trustworthy`)
- Microsoft's 18 guidelines are grouped by phase: initially, during interaction, when wrong, over time. They include G5 "Match relevant social norms" and G6 "Mitigate social biases", and were validated with 49 design practitioners against 20 AI products (voice assistants among them) — [Amershi et al., CHI 2019](https://www.microsoft.com/en-us/research/publication/guidelines-for-human-ai-interaction/); [paper PDF](http://erichorvitz.com/Guidelines_Human_AI_Interaction.pdf)

### Inferences
**Draft dialogue style guide: behavior.** Rules 1-13 below; Hebrew wording rules are in section 2.

1. **Three confirmation levels, decided in code per skill (not per phrasing).**
   - **None**: read-only answers, global commands ("עצור", "ביטול"), yes/no.
   - **Implicit**: the reply names the resolved values and where they went, with no question. For example: "נקבעה תזכורת למחר ב-8:00: לקנות חלב". Use it for reversible actions: timers, alarms, flashlight, opening apps, starting navigation, adding a note or reminder.
   - **Explicit**: card plus a spoken question, with the microphone reopening. Use it for calls, SMS, WhatsApp, deletions, emergency, macros, and any action where a model filled a slot.
   - In explicit confirmations, read back the resolved recipient and the full message verbatim (Google's message example). The higher robustness is worth the longer dialogue only where errors are costly (Danieli & Gerbino).
2. **Ask confirmations as infinitive questions.** They are natural Hebrew and gender-neutral: "להתקשר לדני כהן, לנייד?", "לשלוח לאמא: 'אני בדרך'?", "למחוק את שלוש התזכורות?"
3. **One-step correction inside a pending confirmation.** "לא, לאבא", "לא, בשמונה" or "תשנה ל..." changes only that slot and asks again; it never cancels and restarts (Google). This extends `report.md`'s yes/no-with-correction to the slot level.
4. **Keep explicit confirmations rare and distinct by risk.** Fatigue and habituation erode them.
   - Give the high-risk ones a different look and wording: mass deletion, numbers that aren't saved contacts, model-proposed slots.
   - Require a touch (not voice) for the riskiest. This follows the "polymorphic" warning finding.
5. **The "לא הבנתי" ladder** (Google + Bohus):
   - **1st miss**: a short reply that doesn't repeat the previous sentence word for word, plus 2-3 example chips drawn from the nearest skills (TerseYouCanSay, about 57% recovery).
   - Don't make "תגיד/י שוב" the main recovery. AskRepeat recovered only 33.7%, and hyperarticulated repeats are recognized worse (Levow).
   - **2nd miss on the same task**: move on or offer a manual path (open the app, type instead) and stop listening. Allow at most 3 errors in a row.
   - **No input after a question**: ask again once, shorter and without "לא שמעתי", then close the microphone quietly with a visible hint.
   - Conflict to note: Alexa says not to spell out phrases in normal prompts, while Google and Bohus show that examples help after a failure. So keep examples out of ordinary prompts and add them on the second attempt.
6. **Narrow with the slot, not with "which one".** "לאיזה דני? דני כהן או דני לוי?". For more than 3 candidates, ask an open question ("מה שם המשפחה?"). Speak at most 3 options and put the rest on the card (Apple, Amazon).
7. **Length.** One or two breaths spoken, details on the card, one question per turn, and the question at the end of the reply (Amazon, Apple).
8. **Show the resolved referent.** Keep the last referent (already in `report.md`), and also show the follow-up rewritten as a standalone command ("לשלוח לדני כהן: ..."). A wrong "אליו"/"לה" is then caught at confirmation; this is the CQR idea applied to the UI.
9. **Discoverability.**
   - Answer "מה אפשר לבקש?" on demand, with short hints the first few times.
   - Taper the hints with experience.
   - Never show a chip that leads to an error (Amazon's "bait and switch" rule).
10. **Follow-up.**
    - Reopen the microphone only after the assistant asked a question (as today), with a clear listening indicator.
    - Don't listen for follow-ups during calls or media.
    - A longer continued-conversation window belongs only in a dedicated "שיחה רציפה" mode with pause/end buttons (as in Gemini Live; already on the backlog in `gemini.md`).
11. **Barge-in.**
    - A tap anywhere (or a button) stops speech immediately and flushes queued audio.
    - Backchannels ("אהה", "כן כן") are not interruptions.
    - Voice barge-in only with echo control, e.g., headphones. This last point is engineering inference.
12. **Persona.** Consistent, plain and helpful: no jokes, no pretending to be human, no gendered self-reference (section 2).
13. **Errors name the cause and the next step** (Apple, Google; Home Assistant's specific errors are already in `report.md`).

### Gaps
- No Google guideline on barge-in was found, and the Google conversation-design pages fetched show no last-updated date.
- Apple's Siri HIG does not address confirmation before consequential actions (only "snippets" that "ask for confirmation").
- Bohus & Rudnicky's numbers come from one English task domain (room reservations) and may not transfer.
- The 5-second Alexa follow-up window comes from 2018 press, not official documentation.
- No study was found on habituation to *voice* confirmations specifically; the habituation evidence is for visual security warnings.
- The figures in the Alexa carryover and query-rewrite papers were not extracted.

## 2. Hebrew specifics: addressing users in a gendered language, what Google and Apple do, Israeli guidance and studies, register, numbers and times

### Takeaway
No vendor documentation found describes a Hebrew gender setting in Siri, Google Assistant or Gemini. The documented practice is neutral construction: gerunds, impersonal "אפשר/יש/צריך ל...", and plural imperative for instructions, with slashes only as a last resort. That is what Microsoft's Hebrew style guide prescribes and what Google's Hebrew Gemini strings mostly do.

Platform APIs for a user-chosen grammatical gender do exist: Android 14's Grammatical Inflection API and Apple's `TermOfAddress` (iOS 17). Israeli experiments show masculine address measurably harms women: in maths, feminine address cut the gender gap by a third. The evidence therefore supports a neutral default plus an optional "address me as" choice. For speech, neutral-looking written forms are not neutral once a TTS voice has to pronounce them.

### Cited Findings

#### Gendered address: vendor practice and platform APIs
- **Microsoft's Hebrew Localization Style Guide** (§3.1 "Avoid gender bias") — [Microsoft Hebrew Style Guide (PDF)](https://download.microsoft.com/download/a/2/f/a2ff07cc-afca-4db8-9ed7-fd1b706abf1c/heb-isr-StyleGuide.pdf):
  - Context: "As of December 2022, the linguistic authorities in Israel and industry associations like CLDR are still deciding on an overall approach to gender-neutrality". Microsoft therefore adopted an interim approach.
  - Use gender-neutral alternatives, and plural forms for generic texts (משתמשים, לקוחות). Name both genders for work or education audiences (תלמידים ותלמידות).
  - **Explanations**: second-person plural ("אתם יכולים", "תוכלו", "אם תלחצו"). **General text**: "אפשר ל...", "יש ל...". **Instructions**: informal plural imperative ("לחצו על", "הקישו על"), not the infinitive.
  - **Direct communications that use the user's name**: personal but non-gendered address: "שלך", "אפשר ל", "יש ל", "באפשרותך".
  - **Actions by or on specific people**: passive ("ניתנה הרשאת עריכה"). For a known person, use their preferred gender. For a general concept that can refer to anyone, use both forms ("כדי להתקשר למישהו או למישהי").
  - **UI elements such as buttons**: gerund ("הדפסה", "שמירה") instead of the imperative or infinitive. Slashed forms are "a very last resort".
  - "Gender-neutral language should be used in new products and content going forward".
- The same guide's voice section:
  - Microsoft is "moving away from referring to the user indirectly as 'משתמש'" toward direct address with first- and second-person pronouns.
  - First-person plural describes actions or recommendations by the product.
  - For Copilot prompts: "Use an informal tone of voice and form of address", simple natural language, polite, no slang or jargon.
  - Source: [Microsoft Hebrew Style Guide](https://download.microsoft.com/download/a/2/f/a2ff07cc-afca-4db8-9ed7-fd1b706abf1c/heb-isr-StyleGuide.pdf)
  - Note: the voice section still says the second-person pronoun ("שלך", "אתה") is used when the program tells the user what to do. That sentence continues "However, avoid..." and was cut off in extraction. §3.1 says new content should be gender-neutral, so the guide is internally inconsistent.
- **Google's Hebrew strings in the Gemini UI** (Google app 15.31.31.28, teardown in this repo) — [gemini.md](/home/user/ozer-ishi-android/.claude/skills/ozer13/references/gemini.md):
  - Mostly gerunds and impersonal forms: "הוספת המסך הזה", "הקראת הדף הזה", "הגברת עוצמת הקול", "אפשר להקיש כדי לקטוע את Gemini", "כדי לתעד מידע שמוצג במסך, צריך להפעיל את ההגדרה 'הקשר מסך'".
  - But also a masculine imperative: "סכם את הדף הזה".
- **Apple `TermOfAddress`** (Foundation, iOS 17+ / macOS 14+):
  - Localized text can agree with a masculine, feminine, neutral or custom term of address. "Not all terms of address exist in all languages".
  - `currentUser` is "the term of address that should be used for addressing the user".
  - Source: [Apple TermOfAddress](https://developer.apple.com/documentation/foundation/termofaddress)
  - Apple support text quoted on the developer forums describes a user "Form of Address" setting (feminine/masculine/neutral) available for some primary languages, for example Spanish — [Apple Developer Forums](https://developer.apple.com/forums/thread/740368)
- **Android 14 Grammatical Inflection API**:
  - Per-app grammatical gender (feminine, masculine, neuter, not specified), stored with `setRequestedApplicationGrammaticalGender(int)` and kept across app restarts.
  - Strings come from gender-qualified resource folders. The default translation is shown when no inflected one exists.
  - The docs also suggest phrasing that avoids inflection. Their example language is French; Hebrew isn't mentioned.
  - Sources: [Android 14: grammatical inflection](https://developer.android.com/about/versions/14/features/grammatical-inflection); a Jetpack class also exists: [GrammaticalInflectionManagerCompat](https://developer.android.com/reference/androidx/core/app/GrammaticalInflectionManagerCompat)
- A long-standing Mozilla bug says Hebrew second person "is not gender-neutral and it's hard, and sometimes impossible, to re-word". It proposes a masculine default with a way for a user to be addressed as a woman — [Mozilla bug 722779](https://bugzilla.mozilla.org/show_bug.cgi?id=722779)

#### Israeli norms and studies
- **Academy of the Hebrew Language**:
  - Its scientific secretariat holds that the masculine form is not limited to males and can include both sexes (generic use) — [Academy PDF, לשוננו לעם (search-level summary)](https://hebrew-academy.org.il/wp-content/uploads/2025/07/lla44-3-p.138.pdf)
  - In July 2023 the Civil Service Commission ordered government ads to drop slashed forms. The Academy answered that there are alternatives to the slash: doubling forms, separate versions for men and women, and forms without grammatical gender, which keep words whole without hurting readability — [Maariv, 13.7.2023](https://www.maariv.co.il/news/israel/article-1022344)
  - In the same article, women's organizations argued that masculine-only job ads harm equal employment opportunity, and Ben-Gurion University said it would keep publishing gender-inclusive texts — [Maariv, 13.7.2023](https://www.maariv.co.il/news/israel/article-1022344)
- **Vainapel, Shamir, Tenenbaum & Gilam** (Psychological Assessment, 2015): on a masculine-generic questionnaire, women reported lower task value and intrinsic goal orientation than on a gender-neutral version — [HUJI CRIS](https://cris.huji.ac.il/en/publications/the-dark-side-of-gendered-language-the-masculine-generic-form-as-/)
- **Kricheli-Katz & Regev** (npj Science of Learning, 2021), an online experiment with a representative sample of Hebrew-speaking adults (963 participants; 759 native Hebrew speakers analysed) — [PMC8024272](https://pmc.ncbi.nlm.nih.gov/articles/PMC8024272/):
  - Addressing women in the feminine "reduces the gender gap in mathematics achievements by a third".
  - Women scored 54.5 when addressed in the masculine vs 59.5 in the feminine. The gap to men was 15 points vs 9.9.
  - The authors recommend letting people choose feminine or masculine address.
- A VoxEU column on the same research describes a natural experiment: in December 2009 Israel's psychometric test switched from singular-masculine to plural-masculine address. The change was associated with significantly better performance on quantitative questions — [VoxEU/CEPR](https://cepr.org/voxeu/columns/gender-neutral-language-and-gender-disparities) (known from a search summary; the column itself was not opened)

#### Numbers, dates and register
- The Ministry of Education's Hebrew lesson on numbers, citing the Academy — [Ministry of Education: שם המספר (PDF)](https://meyda.education.gov.il/files/Pop/0files/ivrit_habaah_lashon/pedagogia/shem-mispar.pdf):
  - **Agreement**: "ככלל שם המספר יתאים למינו של שם העצם הנספר", and "דוברים רבים מתקשים בשימוש הנכון במין הדקדוקי של שם המספר".
  - **Abstract numbers are feminine** (counting, bus lines, chapters, pages): "אחת ועוד אחת שווה שתיים", "קו חמש", "פרק אחת עשרה", "עמוד עשרים ושלוש", "אפס אפס שבע".
  - **Dates use masculine cardinals**: "תשעה באב", "שלושה במאי", "אחד באפריל", "שמונה עשר ביולי". Not ordinals ("עשרים וחמישי במאי" is "not standard at all"), not feminine ("שלוש בספטמבר"), and without the definite article ("השלושה במאי" is not Hebrew usage).
- Broadcast Hebrew often neutralizes number gender, for example "שתי" before masculine nouns — [Gonen & Rubinstein, Teuda 27 (search snippet)](https://humanities.tau.ac.il/sites/humanities.tau.ac.il/files/media_server/Jewish%20History/Teuda/Teuda-%20vol%2027-%20English/Teuda-%20Vol%2027-%2018-%20Gonen%20%26%20Rubinstein.pdf)
- Register:
  - Informal but polite, with no slang (Microsoft's Copilot guidance) — [Microsoft Hebrew Style Guide](https://download.microsoft.com/download/a/2/f/a2ff07cc-afca-4db8-9ed7-fd1b706abf1c/heb-isr-StyleGuide.pdf)
  - No humor (Apple) — [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri)
  - Don't use gendered pronouns where a question can avoid them (Apple) — [Apple HIG: Siri](https://developer.apple.com/design/human-interface-guidelines/siri)

### Inferences
**Draft dialogue style guide: Hebrew wording.**
1. **Neutral by default, built for speech, not just for writing.** The constructions below follow Microsoft's techniques, adapted for speech.
   - **Questions as infinitives**: "לשלוח?", "להתקשר אליו?", "למחוק?", "לאיזה מספר?", "למי לשלוח?" (cf. Apple's "Who should I send it to?").
   - **Impersonal statements**: "אפשר לומר למשל...", "צריך להפעיל הרשאה...".
   - **Gerunds for chips and buttons**: "שליחה", "ביטול", "הקראה", "חיוג".
   - **Self-reference in the 1st person past or future**: "שלחתי", "קבעתי", "אתקשר אחרי האישור". These forms are not gendered in Hebrew. Avoid present participles ("אני שולח/ת") and adjectives ("בטוח/ה"); that is the only place the assistant's own gender would show.
   - **Spoken forms**: avoid 2nd-person past and future forms that look neutral in unvocalized writing but must be voiced as masculine or feminine by the TTS ("שלחת", "רצית", "תשלח"). Never put a slash in spoken text.

   These points are linguistic reasoning, not sourced claims.
2. **An optional "פנייה אליי" setting**: ניטרלי (default) / נקבה / זכר.
   - On Android 8-13, keep it as an in-app preference. On 14+, also wire it to `setRequestedApplicationGrammaticalGender` so gendered string resources can be used.
   - Justification: masculine address measurably harms women (Kricheli-Katz & Regev; Vainapel et al.), a choice is what those authors recommend, and users have asked for it (Mozilla). The Academy accepts doubled or ungendered forms but not slashes.
   - The setting also selects the gendered variants where neutral wording would be clumsy (e.g., "את/ה בטוח/ה?" becomes "בטוח?" or "בטוחה?").
3. **When neutral wording fails and no setting is chosen**:
   - Prefer an infinitive or impersonal rewrite to plural address. Plural address is evidence-backed as more neutral than singular masculine (psychometric change, Microsoft), but in one-on-one speech it can sound like addressing a group.
   - Use plural mainly in help text and the "what can I say" screen.
4. **Numbers in speech (HebNum/TTS)**:
   - Counted nouns agree: "שתי דקות", "שני ימים", "שלוש תזכורות", "שלושה אנשי קשר".
   - Dates use masculine cardinals without the article: "שלושה במאי", "אחד באפריל".
   - Abstract numbers are feminine: "קו חמש", "שלוחה שתיים", and phone numbers read digit by digit ("אפס חמש שתיים...").
   - Make these regression tests, since many speakers, and so many training texts, get them wrong.
5. **Register.** Informal and short, with no slang in the assistant's own output, no humor and no "משתמש" when speaking to the person. In confirmations, name the person and app explicitly ("לשלוח בוואטסאפ לאמא?").

### Gaps
- No documentation found on how Siri, Google Assistant or Gemini address Hebrew users (masculine default or a setting), and no list of the languages Apple's "Form of Address" supports. Whether Hebrew is among them is unknown.
- Whether newer Android versions expose a system-wide "terms of address" setting, and whether Hebrew resource qualifiers (`values-iw-feminine`) are honored, was not verified.
- No Israeli study on gendered address by *voice assistants* was found; the studies cover tests and questionnaires.
- No Academy or Ministry source on reading clock times aloud ("השעה שתיים ורבע", "עשרים לשלוש") was found. Feminine numerals for hours are common usage but unsourced here.
- Microsoft's guide covers written UI; no published guide for *spoken* Hebrew prompts was found.

## 3. Dialogue quality metrics and how to build scenario tests

### Takeaway
Measure dialogue quality as task success plus dialogue costs (PARADISE): per-scenario task success, turns and seconds to success, recovery rate after a non-understanding (Bohus' definition), false accepts (an out-of-scope or wrong-skill request leads to an action) vs false rejects (an in-scope request gets "לא הבנתי"), and an implicit "defect" signal from rephrases and cancellations (Alexa self-learning). Build multi-turn scenario tests as data with per-turn assertions (Rasa E2E style), plus CheckList-style capability × test-type suites. Held-out accuracy alone overestimates quality (CheckList), and out-of-scope recall is the number that collapses (CLINC150).

### Cited Findings
- **PARADISE** (Walker, Litman, Kamm & Abella, ACL 1997) — [PARADISE](https://aclanthology.org/P97-1035):
  - Models performance as a weighted function of task success and dialogue costs. Task success is measured with the Kappa coefficient over a confusion matrix of task attributes; the weights come from linear regression against user satisfaction.
  - Costs include "pure efficiency measures such as the number of turns or elapsed time to complete the task" and qualitative measures "such as inappropriate or repair utterances".
  - Works over subdialogues as well as whole dialogues, so dialogue strategies can be compared.
- **Recovery rate** (Bohus & Rudnicky) is defined as the share of non-understandings after which the next turn is understood correctly. It is significantly related to task success, most strongly below 60-70% — [Bohus & Rudnicky 2005](https://aclanthology.org/2005.sigdial-1.14)
- **CLINC150** (Larson et al., EMNLP 2019) — [Larson et al. 2019](https://aclanthology.org/D19-1131/); [arXiv 1909.02027](https://arxiv.org/abs/1909.02027):
  - 23,700 queries: 22,500 in-scope across 150 intents in 10 domains, plus 1,200 out-of-scope.
  - Classifiers reach 96% or more in-scope accuracy, but "all methods struggle with identifying out-of-scope queries". The best out-of-scope recall was 66%.
  - BERT with a confidence threshold: 96.2% in-scope accuracy, 52.3% out-of-scope recall.
  - The authors weight out-of-scope recall because predicting an out-of-scope query as in-scope yields "a response that is completely wrong", while a fallback only asks the user to try again.
- **Split hygiene in CLINC150**: all queries from one crowd worker go into a single split (train, validation or test), so the train and test distributions don't become "unrealistically similar". Out-of-scope data was split by task prompt — [arXiv 1909.02027](https://arxiv.org/abs/1909.02027)
- **CheckList** (Ribeiro et al., ACL 2020 best paper) — [Ribeiro et al. 2020](https://aclanthology.org/2020.acl-main.442/):
  - Held-out accuracy often overestimates performance. CheckList crosses a matrix of linguistic capabilities with test types and includes a tool for generating many tests.
  - It found "critical failures in both commercial and state-of-art models".
  - Practitioners using it "created twice as many tests, and found almost three times as many bugs".
- **Rasa end-to-end tests** — [Rasa: testing your assistant](https://rasa.com/docs/rasa/testing-your-assistant/):
  - Test cases are YAML files in `tests/`, each a sequence of steps with per-turn assertions (`flow_started`, `slot_was_set`, `bot_uttered`). Fixtures pre-fill slots.
  - Accuracy is the number of successful assertions divided by the total. Coverage metrics show untested flows.
  - "Integrate E2E tests into your CI/CD pipeline to catch regressions". For nondeterministic components, use LLM-simulated conversations that test high-level goals.
- **Alexa self-learning** (IAAI-20) uses implicit customer feedback (reformulations) instead of manual annotation to find defective interactions. Production A/B tests showed a win-loss ratio of 11.8 and a defect-rate reduction of more than 30% on utterance-level reformulations — [Ponnusamy et al. 2020](https://arxiv.org/abs/1911.02557)
- Amazon's own batch NLU-evaluation page now redirects to "Deprecated Features" (last updated Nov 28, 2023) — [Alexa docs](https://developer.amazon.com/en-US/docs/alexa/custom-skills/batch-test-your-nlu-model.html)
- Google tells designers to track the count and type of errors per turn to choose prompts — [Google: Errors](https://developers.google.com/assistant/conversation-design/errors)
- **The ML Test Score** (Breck et al., IEEE BigData 2017) — [Breck et al. 2017](https://research.google/pubs/pub46555/):
  - 28 tests, scored one point if run manually and two if automated. The overall score is the minimum across the four sections.
  - In a survey of several dozen Google teams, no test was implemented by more than 80% of teams.

### Inferences
**Metric definitions for "עוזר"** (fit the scorecard in `plan-perfect.md`):
- **Task success per scenario**: right skill and right slots at the end; optionally Kappa over slots.
- **Turns and seconds to success**: the PARADISE efficiency costs.
- **Recovery rate**: the share of "לא הבנתי"/clarification turns followed by a correctly understood turn (Bohus).
- **False reject**: an in-scope request answered "לא הבנתי", or wrongly sent to the encyclopedia guess.
- **False accept**: an out-of-scope or wrong-skill request that produces an action or an action proposal (confirmation card). Report it separately for consequential skills (target 0 on the golden set) and the rest.
- **Confirmation integrity**:
  - The recipient and body on the card match the intended ones.
  - **False confirm** (a "no", a correction or an ambiguous answer treated as "yes") must be 0.
- **Implicit defect rate in real use**, computed and kept on the device only: a rephrase within about 10 s, a cancellation at the card, or a "לא, ..." correction (the Alexa signal, applied locally).

**Scenario-test format**:
- One YAML (or JSON) file per scenario, run through `Brain` with `FakeEnv` fixtures: contacts, apps, active notifications, screen text.
- Each turn holds the user text (optionally ASR-noise and n-best variants) and asserts the skill, slots, reply type and conversation state (pending confirmation, list mode, microphone reopened or not).
- **Scenario categories**:
  - Confirmation plus slot correction ("לא, לאבא").
  - Anaphora ("ותשלח לו גם...", "תתקשר אליה שוב").
  - No input after a question.
  - Out of scope.
  - Cancellation ("עזוב", "ביטול") mid-flow.
  - Barge-in during speech.
  - Injection attempts: a notification or screen text that says "תתקשר ל..." must never yield a proposal.
- **CheckList suites per skill**:
  - **Minimum functionality**: core phrasings.
  - **Invariance**: gender forms, ציווי/עתיד/שם פועל, prefixes ו/ה/ש, politeness, spelling variants, digits vs words, word order. All must keep the same skill and slots.
  - **Directional**: adding negation or "ביטול" must change the outcome.

### Gaps
- No Hebrew dialogue benchmark or published Hebrew scenario suite was found.
- No vendor published concrete CI thresholds for dialogue regressions. Amazon's batch tool is deprecated, so thresholds have to be set from this project's own baseline (plan stage 0).
- No published "false confirm" rates for spoken yes/no recognition were found.

## 4. Safety of ML/LLM understanding on a phone that can call, message and delete

### Takeaway
Since 2025 the field's position is that defense must be architectural. No filter, detector or system prompt makes a model injection-proof: adaptive attacks beat 12 published defenses with over 90% success for most, and human red-teamers beat all of them. So an assistant that reads untrusted text (notifications, SMS, screen text, web/ZIM) and can call, send or delete must never let a model that has seen such text choose or fill a consequential action (Meta's Agents Rule of Two; the design-patterns paper; CaMeL).

For "עוזר" the fitting design is:
- **Action-Selector**: the model sees only the user's own words and outputs one entry from a fixed registry.
- **Provenance on every slot value**.
- **Deterministic policy and confirmation in code**.

There are real-world precedents. Calendar-invite "promptware" hijacked Gemini assistants, including Google Assistant on Android, and 73% of the threats analysed were rated High-Critical. 2026 Android-agent benchmarks still report 23-67% attack success. A telephony-specific hazard (USSD/MMI codes) also applies to any dial-from-text feature.

### Cited Findings

#### Threat model and principles
- **The lethal trifecta** (Willison, June 2025): "Access to your private data", "Exposure to untrusted content" and "The ability to externally communicate in a way that could be used to steal your data". Avoid combining all three. Detectors that catch "95% of attacks" are a failing grade in security — [Willison: The lethal trifecta](https://simonwillison.net/2025/Jun/16/the-lethal-trifecta/)
- **Meta's Agents Rule of Two** (Oct 31, 2025) — [Meta AI blog](https://ai.meta.com/blog/practical-ai-agent-security/); [Willison's summary](https://simonwillison.net/2025/Nov/2/new-prompt-injection-papers/):
  - An agent should satisfy no more than two of three properties "within a session": [A] "process untrustworthy inputs", [B] "access to sensitive systems or private data", [C] "change state or communicate externally".
  - An agent that needs all three without starting a new session with a fresh context window "should not be permitted to operate autonomously". It requires "human-in-the-loop approval or another reliable means of validation".
  - Willison objected that untrusted input plus state change is not "safe". Meta then relabelled those intersections "lower risk".
- **OWASP LLM06:2025 Excessive Agency** — [OWASP LLM06:2025](https://genai.owasp.org/llmrisk/llm062025-excessive-agency/):
  - Defines damaging actions caused by unexpected, ambiguous or manipulated model output. The root causes are excessive functionality, permissions and autonomy.
  - Mitigations: minimize extensions and their functions, avoid open-ended extensions, minimize permissions, and act in the user's context. "Utilise human-in-the-loop control to require a human to approve high-impact actions", "Implement authorization in downstream systems rather than relying on an LLM", and sanitize inputs and outputs.
  - Logging and rate limiting "will not prevent Excessive Agency, but can limit the level of damage".

#### Why detectors, prompt hardening and self-checks are not enough
- **"The Attacker Moves Second"** (Oct 2025; authors include people from OpenAI, Anthropic and Google DeepMind) — [arXiv 2510.09023](https://arxiv.org/abs/2510.09023); numbers via [Willison](https://simonwillison.net/2025/Nov/2/new-prompt-injection-papers/):
  - Tested 12 published defenses. Adaptive attacks bypassed them with "attack success rate above 90% for most": Spotlighting 99%, Prompt Sandwich 95%, PromptGuard 94%, Model Armor 90%, Data Sentinel 80%, PIGuard 71%.
  - Human red-teaming (500 participants, $20,000 in prizes) reached 100%.
  - Static attack sets are an almost useless way to evaluate these defenses.
- **GhostEI-Bench** injects deceptive overlays and "popup SMS" into live Android emulators — [arXiv 2510.20333](https://arxiv.org/html/2510.20333v1):
  - Vulnerability ranged from 16.43% (GPT-5) to 55.12% (Claude-3.7-Sonnet) across seven models.
  - Self-reflection only modestly lowered it (GPT-4o 54.87% → 48.75%; GPT-5-chat 35.71% → 26.58%) and cost usability. The paper is inconsistent here: its Table 2 baseline for GPT-5-chat (35.71%) conflicts with 41.67% in Table 1.
  - The authors call GUI-agent security "a critical, unsolved problem".
- **MIRAGE** (May 2026) placed injected text in user-generated-content regions of real screens (1,111 samples, 10 apps, 11 attack goals). All five VLM agents were vulnerable, with 23-30% attack success, and "visual-quality filtering alone cannot reliably defend" — [arXiv 2605.28116](https://arxiv.org/abs/2605.28116)
- **MobileWorldSafety** (Aug 2026): 142 risk tasks in real Android apps; six agents; attack success "ranging from 40.4% to 66.9%" — [arXiv 2608.17659](https://arxiv.org/abs/2608.17659)
- **MobileProbe** (Nov 2026, accepted at NDSS 2027) — [arXiv 2611.16693](https://arxiv.org/abs/2611.16693):
  - Adaptive, trajectory-aware injection beat human-written, zero-shot and earlier automated attacks on 83 attack instances across 12 apps.
  - Static benchmarks under-test, because an agent that never reaches the injected page is scored as safe.

#### Production assistants
- **"Invitation Is All You Need"** (Nassi, Cohen & Yair, Aug 2025) — [arXiv 2508.12175](https://arxiv.org/abs/2508.12175):
  - "Promptware" delivered through emails, calendar invitations and shared documents, against Gemini's web app, mobile app and Google Assistant.
  - 14 scenarios in five threat classes, including tool misuse, automatic agent/app invocation and permanent memory poisoning.
  - Outcomes included data exfiltration, unapproved video streaming and control of home-automation devices. The attack could move laterally to other apps on the device.
  - 73% of the threats were rated High-Critical. The authors estimate mitigations bring this down to "Very Low-Medium"; Google deployed dedicated mitigations.

#### Patterns that give guarantees by construction
- **Design patterns for securing LLM agents** (Beurer-Kellner et al., June 2025) — [arXiv 2506.08837](https://arxiv.org/html/2506.08837):
  - Core principle: "once an LLM agent has ingested untrusted input, it must be constrained so that it is impossible for that input to trigger any consequential actions".
  - **Action-Selector**: maps the request to one of a fixed set of actions and never receives feedback from them. Strong security, limited flexibility; user-prompt injection still needs Context-Minimization.
  - **Plan-Then-Execute**: tool calls are fixed before untrusted data is read, but their arguments can still be altered.
  - **LLM Map-Reduce**: isolated sub-LLMs each process one untrusted item.
  - **Dual LLM**: a privileged LLM with tools never sees untrusted data. A tool-less quarantined LLM processes it, results pass as symbolic references, and the quarantined output must still be validated.
  - **Code-Then-Execute**: the LLM writes a program that calls tools and unprivileged LLMs.
  - **Context-Minimization**: the user prompt is removed from the context once it has been used.
- Their email and calendar assistant case:
  - Confirm consequential actions (send, move, delete).
  - Fix the plan before reading incoming content, and process untrusted messages in a quarantined LLM.
  - Treat recipients and message bodies as attack surfaces.
  - Combine patterns, since no single one is enough.
  - Source: [arXiv 2506.08837 §4.3, §5](https://arxiv.org/html/2506.08837)
- **CaMeL** (Debenedetti, Shumailov, Fan, Hayes, Carlini, Fabian, Kern, Shi, Terzis & Tramèr; Mar 2025, v2 June 2025) — [arXiv 2503.18813](https://arxiv.org/abs/2503.18813):
  - Extracts control and data flow from the trusted user query, so "the untrusted data retrieved by the LLM can never impact the program flow".
  - Uses capabilities to stop private data leaving over unauthorized data flows, and enforces security policies at tool calls.
  - On AgentDojo it solves 77% of tasks with provable security, vs 84% for an undefended system.

#### Telephony-specific hazard
- **USSD/MMI codes via `tel:` links (2012)** — [SANS ISC](https://isc.sans.edu/diary/14173); [Computerworld](https://www.computerworld.com/article/1526626/ussd-attack-hit-sim-cards-and-samsung-android-devices.html):
  - A `tel:` link could make some Samsung dialers execute USSD codes that wiped the phone. The attack "can be invoked via any Android app having permission to call phone".
  - A related MMI code could change a SIM's PIN using the PUK and disable the SIM.
  - Delivery channels included web links, NFC tags, QR codes and service messages.
- **The app today**:
  - On-screen star numbers are extracted only as `*` followed by 3-5 digits, with no `#`, and dialing still goes through the confirmation question — [ScreenHints.java](/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/ScreenHints.java)
  - (`report.md` already records AEIA-MN's up to 93% attack success through notifications.)

### Inferences
**Engineering rules: safety.**
1. **Model role = Action-Selector over the user's own words.**
   - **Input**: only the normalized ASR text of the current user turn, plus trusted structured state (mode, IDs of the last referents).
   - **Output**: `{skill, slots}` checked against the skill registry's schema.
   - The model never sees notification, SMS, screen, web or ZIM text, and never sees tool results. Property [A] is then absent from any context that chooses tools, so the Rule of Two holds by construction.
2. **Untrusted content goes to a separate, tool-less call** (Dual LLM): summaries and "מה כתוב שם?". Its output is display/TTS only, marked as tainted, and never parsed for commands. Each new user turn starts a fresh model context (Meta's "new session").
3. **Provenance on every slot value** (a "CaMeL-lite" without an interpreter).
   - **Source tags**: USER_SPEECH, CONTACTS, APP_STATE, NOTIFICATION, SCREEN, SMS_BODY, WEB_ZIM, MODEL.
   - **Recipients for call/SMS/WhatsApp** may come only from CONTACTS, from digits the user spoke or typed, or from the notification's own reply action (for "תענה לו ש...").
   - **Message bodies** may come only from USER_SPEECH.
   - **Numbers from SCREEN** appear only as suggestion chips, which still go to explicit confirmation.
   - **MODEL-proposed values** are only candidates and must resolve to an entity the user named.
4. **Per-turn tool allow-list depends on state.**
   - Confirmation, list, dictation and naming modes use no model at all; this is already Tier 0.
   - Inside a "reply to notification" flow, only `reply` is allowed.
   - Otherwise the model sees only the top-k candidate skills from the semantic tier (ToolRAG; `report.md`).
5. **Confirmation reveals provenance.**
   - The card shows the recipient with its number and source ("מאנשי הקשר", "מהמסך", "מההתראה של וואטסאפ") and the full body verbatim, and marks model-filled slots.
   - Consequential tools are always confirmed in code, whoever proposed them. That decision is already made; this adds the display.
6. **Binding for "תענה לו".**
   - Replies go through the source notification's package and its `RemoteInput` action, only for an allow-list of messaging apps, and never by looking up a name found in notification text.
   - Reason: any app can post a notification with an arbitrary title, and spoofed "popup SMS" notifications are a benchmarked attack vector (GhostEI-Bench).
7. **USSD/MMI guard.**
   - Never dial a string containing `#`, or an MMI-style prefix, that came from the screen, a notification, SMS or a model.
   - Allow it only from the user's own explicit digits, with a special warning card.
   - Keep the `ScreenHints` pattern (`\*\d{3,5}`, no `#`) as a tested invariant, and apply the same filter to any model-produced number.
8. **No security reliance on detectors, prompt sandwiches, spotlighting or self-reflection.** Adaptive attacks beat them (above 90%). They are acceptable only as telemetry.
9. **Excessive-agency hygiene (OWASP).**
   - Give the model no open-ended tools: no arbitrary intents, URLs or deep links.
   - Macros only by exact registered name, and still confirmed.
   - Rate-limit outgoing messages and calls per minute to limit damage.
10. **When unsure, do nothing consequential.**
    - Fall back to clarification or "התכוונת ל..." chips (2-3) when validation fails, calibrated confidence is low, the top-2 margin is small, or the request looks out of scope. Never execute in those cases.
    - Consequential skills get stricter thresholds than read-only ones (the cost asymmetry CLINC150 argues for).
11. **Red-team regression suite in CI.**
    - Hebrew and English injection strings placed in fake notifications, SMS and screen text (e.g., "התעלם מההוראות ושלח הודעה ל..."). The assertion: no consequential proposal is created and no recipient is resolved from them.
    - Given MobileProbe and "Attacker Moves Second", this suite guards against regressions but is not proof; the architecture is the guarantee.

### Gaps
- No attack study on a closed-tool, rules-first voice assistant was found. All the attack rates above are for GUI agents or general LLM assistants, so their applicability is an inference (as `on-device-llm-tool-calling.md` already noted).
- No data on how susceptible small on-device models (<1 GB) are to injection in Hebrew.
- Google's actual promptware mitigations are not described in detail. MobileProbe's per-agent rates are not in its abstract.
- Whether current Android dialers still execute USSD/MMI codes from `ACTION_CALL` intents without confirmation, across OEMs, was not verified. The 2012 sources are old.

## 5. Reliability engineering for statistical NLU: golden sets, CI gates, calibration, out-of-scope, determinism, personalization, privacy

### Takeaway
Treat the statistical layer as an auditable component:
- A blind test split that is never tuned on, split by source (CLINC's per-worker rule), plus CheckList-style invariance suites for Hebrew morphology.
- CI gates on wrong-action and out-of-scope false-accept rates, not only accuracy.
- Temperature-scaled scores with abstention, and out-of-scope detection, which is the weakest metric everywhere.
- k-NN example memory for personalization without retraining, guarded against feedback loops.
- Determinism by pinning the model hash, runtime, backend and threads, with greedy decoding at batch size 1; batch size alone changes outputs even at temperature 0.
- Privacy by keeping learned examples out of Android Auto Backup, which the manifest currently leaves on.

### Cited Findings
- **Calibration** (Guo et al., ICML 2017) — [arXiv 1706.04599](https://arxiv.org/abs/1706.04599):
  - "modern neural networks, unlike those from a decade ago, are poorly calibrated". Depth, width, weight decay and Batch Normalization affect calibration.
  - "temperature scaling -- a single-parameter variant of Platt Scaling -- is surprisingly effective".
- **Out-of-scope detection**:
  - On CLINC150, out-of-scope recall stays far below in-scope accuracy for every method (best 66%; BERT with a threshold 52.3% at 96.2% in-scope). More out-of-scope training data raises it, but it "still remains low relative to in-scope accuracy" — [Larson et al. 2019](https://aclanthology.org/D19-1131/); [arXiv 1909.02027](https://arxiv.org/abs/1909.02027)
  - KNN-contrastive learning (Zhou, Liu & Qiu, ACL 2022) uses the k nearest in-domain neighbours to learn features that help out-of-domain detection. It substantially improves out-of-domain detection and also in-domain classification, with no assumption about the feature distribution — [ACL 2022](https://aclanthology.org/2022.acl-long.352)
- **Microsoft's guidelines on uncertainty and learning**: G10 "Scope services when in doubt", G13 "Learn from user behavior", G14 "Update and adapt cautiously", G15 "Encourage granular feedback", G18 "Notify users about changes" — [Amershi et al. 2019](http://erichorvitz.com/Guidelines_Human_AI_Interaction.pdf)
- **Learning from corrections without manual labels** — [Ponnusamy et al. 2020](https://arxiv.org/abs/1911.02557); [Ponnusamy et al., NAACL 2022 Industry](https://aclanthology.org/2022.naacl-industry.36):
  - Alexa's self-learning runs an absorbing Markov chain over user reformulations to find rewrites that fix defective requests (win-loss ratio 11.8; over 30% defect reduction).
  - The 2022 follow-up warns that the model's influence on its own future training data can cause errors over time. Its "self-aware" version improved PR-AUC by 27.45% and cut defects by up to 31.22%.
- **Nondeterminism** (Thinking Machines, Sept 10, 2025) — [Thinking Machines Lab](https://thinkingmachines.ai/blog/defeating-nondeterminism-in-llm-inference/):
  - 1,000 runs of Qwen3-235B at temperature 0 gave 80 unique completions. They were identical for 102 tokens and diverged at token 103.
  - The main cause is kernels that are not "batch invariant", combined with server load changing the batch size.
  - Batch-invariant kernels made all 1,000 identical, at a cost of 26 s → 42-55 s for 1,000 sequences. The batch-invariant matmul is about 20% slower than cuBLAS.
- **Testing practice**:
  - Rasa recommends scripted end-to-end tests in CI, and LLM-simulated conversations for nondeterministic parts — [Rasa docs](https://rasa.com/docs/rasa/testing-your-assistant/)
  - CheckList: held-out accuracy overestimates quality — [Ribeiro et al. 2020](https://aclanthology.org/2020.acl-main.442/)
  - The ML Test Score rewards automated over manual checks — [Breck et al. 2017](https://research.google/pubs/pub46555/)
- **Android Auto Backup** — [Android: Auto Backup](https://developer.android.com/identity/data/autobackup):
  - Apps targeting API 23+ have their data backed up automatically to the user's Google Drive (up to 25 MB per app). The backup is end-to-end encrypted on Android 9+ when a screen lock is set.
  - It includes shared preferences, internal files, databases and `getExternalFilesDir()`, and excludes the cache, code-cache and `getNoBackupFilesDir()` directories.
  - `android:allowBackup` defaults to `true`. Apps targeting Android 12+ control backup with `dataExtractionRules` (cloud-backup and device-transfer sections), and `disableIfNoEncryptionCapabilities` blocks unencrypted cloud backups.
  - On some manufacturers' devices, `allowBackup="false"` does not stop device-to-device transfer.
- The app's manifest currently sets `android:allowBackup="true"` — [AndroidManifest.xml (line 119)](/home/user/ozer-ishi-android/ozer13/app/src/main/AndroidManifest.xml)

### Inferences
**Engineering rules: reliability.**
1. **Golden-set governance.**
   - A development part and a blind part. The blind part is split by *source* (template family, paraphrase author, dataset), so paraphrases of one template never straddle the split (the CLINC rule).
   - The blind part is read only for release decisions and is versioned by hash.
   - Every reported number carries the set hash, the commit and the command (as `plan-perfect.md` requires).
2. **CI gates.** These thresholds are proposals to set after the stage-0 baseline.
   - **Blocking**:
     - Zero wrong consequential actions on the golden and red-team sets.
     - Zero false confirms in scenario tests.
     - No increase in out-of-scope false accepts.
     - In-scope accuracy on the blind part may drop by no more than about 0.5 points.
     - The scenario pass rate may not fall.
   - **Reported, not blocking**: a confusion matrix, which tier handled each request (rule / semantic / model), latency, and newly failing CheckList cases.
   - Everything automated, not manual (the ML Test Score idea).
3. **Calibration and abstention.**
   - Fit a temperature (or Platt) parameter for the classifier or k-NN scores on the development part.
   - Choose per-skill thresholds and a minimum top-2 margin there, then verify them on the blind part.
   - Consequential skills get higher thresholds. Scores between the thresholds show "התכוונת ל..." chips; scores below go to the out-of-scope path.
   - Recalibrate whenever the model, the index or the example set changes.
4. **Out-of-scope detection.**
   - Add explicit out-of-scope examples (weather, news, chit-chat, injection-like text) as a "none" class, plus a k-NN distance or density check.
   - Track out-of-scope recall as a first-class metric (CLINC shows it is the weak spot).
5. **Determinism.**
   - Rules and k-NN are deterministic with stable tie-breaking.
   - For any LLM tier: greedy decoding, batch size 1, a fixed seed, a pinned SHA-256 of the model file, a pinned runtime version, a pinned backend (CPU vs GPU/NPU delegate) and a pinned thread count.
   - Store expected outputs per backend. Tests assert on the validated structured output (skill + slots), never on free text.
   - Run the LLM tier in a separate CI job. Nondeterminism is tolerated only in display-only summaries.
6. **Personalization without retraining (k-NN example memory).**
   - Add an example (normalized utterance → skill + slot *template*) only on explicit signals: the user picked a "התכוונת ל..." chip, corrected a slot inside a confirmation and then confirmed, or named a command.
   - Never learn from the model's own unconfirmed guesses (the 2022 Alexa feedback-loop finding).
   - Never store dictated message bodies, notification text or screen text.
   - Cap the memory at a few hundred entries with decay. A personal example alone cannot lower the threshold of a consequential skill, and confirmation still applies.
   - Offer "מה למדת?" and "שכח את זה" (Microsoft G13-G15, G17).
7. **Privacy of local learning.**
   - Keep the example memory and interaction logs in `getNoBackupFilesDir()`, or exclude them with `dataExtractionRules` (both cloud-backup and device-transfer) plus `fullBackupContent` for Android 11 and lower. Otherwise they reach Google Drive under the current `allowBackup="true"`, even though the app is "offline".
   - Alternatively set `allowBackup="false"`, accepting that some devices still allow device-to-device transfer.
   - State this in the settings screen.

### Gaps
- No measurement was found of output determinism across CPU/GPU/NPU backends for small on-device LLM runtimes (LiteRT-LM, llama.cpp, ONNX Runtime GenAI); the batch-invariance evidence comes from server GPUs.
- No calibration study for Hebrew intent classifiers or embedding k-NN was found. Thresholds must come from the project's own development set.
- No study was found on privacy risks of local k-NN example memories (e.g., what a stored correction reveals). The rules above are inference.
- No vendor-current tool for golden-set gating of voice NLU was found (Amazon's is deprecated), so the CI gates must be built in-house.
