# Android automation-app interop for a voice assistant (Tasker, MacroDroid, Automate, Termux, Shizuku, Home Assistant and friends): state as of December 2026

Scope note: these notes cover the integration surfaces an Android 13+ voice assistant (minSdk 26, targetSdk 35, sideloaded) can offer to automation apps and use from them. "The assistant" means the app this research serves. Where a fact comes only from a search-engine summary of a page that could not be fetched directly, it is marked "(via search summary)". The MacroDroid community wiki and Medium returned HTTP 403 to direct fetches.

---

## Q1a. How can the assistant trigger tasks in Tasker, MacroDroid, Automate (and Termux) and get a result back?

### Takeaway
Every major host has an inbound channel, and only some return data. For Tasker, the robust channels are the permission-gated, explicit ones: **TaskerIntent** (run a named task, with a completion broadcast) and the newer **Tasker Command system** (an explicit service plus permission). MacroDroid and Automate are reached by explicit (package-targeted) broadcasts. In practice the result comes back the same way everywhere: the macro, task or flow sends an explicit broadcast (or fires a PendingIntent) back to the assistant, matched by a one-time token. The assistant's existing MACRO/REPLY protocol already follows this pattern and should be generalized to all hosts.

### Cited Findings
**Tasker: TaskerIntent API (run a named task from another app)**
- Setup: declare `net.dinglisch.android.tasker.PERMISSION_RUN_TASKS` in the manifest, and the user must enable "Misc / Allow External Access" in Tasker. Use `TaskerIntent.testStatus(ctx)`, which returns `OK` or an error: `NotInstalled`, `NoPermission`, `NotEnabled`, `AccessBlocked` or `NoReceiver`. For `AccessBlocked`, show `TaskerIntent.getExternalAccessPrefsIntent()`. — [Tasker: Invoking Tasks Programatically](https://tasker.joaoapps.com/invoketasks.html)
- Run with `sendBroadcast(new TaskerIntent("TASK_NAME"))`. The call is asynchronous. `addParameter("v")` sets `%par1`, `%par2` and so on. `addVariable("%name","value")` sets local variables, and names must be all lower-case. Ad-hoc action lists use `addAction(ActionCodes.X).addArg(...)`. — [Tasker invoketasks](https://tasker.joaoapps.com/invoketasks.html)
- Results: register a receiver with `i.getCompletionFilter()`, using one receiver per task, and read the boolean `TaskerIntent.EXTRA_SUCCESS_FLAG`. Add a timeout in case Tasker's queue is full. A task picker is available via `startActivityForResult(TaskerIntent.getTaskSelectIntent(), …)` (Tasker 1.0.18+). — [Tasker invoketasks](https://tasker.joaoapps.com/invoketasks.html)
- Exact constants in `TaskerIntent.java` (file version 1.3.3; **no license or copyright header**):
  - `ACTION_TASK = "net.dinglisch.android.tasker.ACTION_TASK"`, `ACTION_TASK_COMPLETE = "net.dinglisch.android.tasker.ACTION_TASK_COMPLETE"`
  - `EXTRA_SUCCESS_FLAG = "success"`, `EXTRA_TASK_NAME = "task_name"`, `EXTRA_VAR_NAMES_LIST = "varNames"`, `EXTRA_VAR_VALUES_LIST = "varValues"`, `EXTRA_TASK_OUTPUT = "output"`
  - The Play-store package is `net.dinglisch.android.taskerm`.
  - The completion filter is `ACTION_TASK_COMPLETE` with data scheme `task` and data path equal to the task name.
  - External access is checked by querying `content://net.dinglisch.android.tasker/prefs`, columns `ext_access` and `enabled`.
  - `PERMISSION_RUN_TASKS` is a private constant whose value is `TASKER_PACKAGE + ".PERMISSION_RUN_TASKS"`.
  - — [TaskerIntent.java](https://tasker.joaoapps.com/code/TaskerIntent.java)
- `havePermission()` "may return false if your app was installed before Tasker". — [Tasker invoketasks](https://tasker.joaoapps.com/invoketasks.html)

**Tasker: native Command system (newer, explicit, permission-gated)**
- Third-party apps declare `net.dinglisch.android.tasker.PERMISSION_SEND_COMMAND` and request it **at runtime**. Apps targeting API 30+ also declare `QUERY_ALL_PACKAGES`. They start the explicit service `net.dinglisch.android.taskerm / com.joaomgcd.taskerm.command.ServiceSendCommand`, with the command string in extra `command`, using `startForegroundService` on API 26+. — [Tasker Command System](https://tasker.joaoapps.com/commandsystem.html)
- Command format example: the sender sends `launchapp=:=Chrome`, and a profile with the **Command** event filters `launchapp=:=*`, maps the parts to `%app` through the event's "Variables" field, and runs Launch App with `%app`. It "works in the same way as the AutoApps Command System". — [Tasker Command System](https://tasker.joaoapps.com/commandsystem.html)

**Tasker: Intent Received event, Send Intent action, HTTP server**
- **Intent Received** only receives intents sent to **broadcast receiver** components. "Intents sent to a specific package or component cannot be received." — [Tasker userguide: Intents](https://tasker.joaoapps.com/userguide/en/intents.html)
  - Variables: `%intent_data`; `%evtprm1` (action), `%evtprm2`/`%evtprm3` (categories), `%evtprm4` (scheme), `%evtprm5` (MIME).
  - Each extra becomes a local variable. The name is lower-cased, prefixed `var_` if shorter than 3 characters, non-alphanumerics become `_`, and clashes get `_dup`.
  - String[] and ArrayList extras become arrays (`%fruits1`, `%fruits2`).
  - Priority and "Stop Event" apply to ordered broadcasts.
- Since 6.2, Bundle extras in Intent Received are output as JSON. — [Tasker 6.2 changelog](https://tasker.joaoapps.com/changes/changes6.2.html)
- **Send Intent** fields: Action, Cat, Mime-Type or Data, Extras (`key:value`, types inferred, `L` suffix for long, `D` for double, Bundles created via Java Function), Package, Class, and Target (component type). — [Tasker userguide: Intents](https://tasker.joaoapps.com/userguide/en/intents.html)
- Tasker 6.2.18 (2023-11-15) added the **HTTP Request event** and **HTTP Response action**: "Tasker can now be a web server!" — [Tasker 6.2 changelog](https://tasker.joaoapps.com/changes/changes6.2.html)
- Current line: Tasker 6.6 was published 2026-02-09 (with Shizuku integration and a Java Code action), and a 6.7 post and 6.7.x betas exist. — [joaoapps: Tasker 6.6](https://joaoapps.com/tasker-6-6-live-update-notifications-sunset-sunrise-java-code-shizuku-and-more/); [APKMirror Tasker 6.7.3-beta](https://www.apkmirror.com/?p=13490129)

**MacroDroid**
- The **Intent Received** trigger can pattern-match extra values (wildcards) and store them in local or global variables, including dictionary keys. — [MacroDroid wiki: Intent Received](https://macrodroidforum.com/wiki/index.php/Trigger:_Intent_Received) (via search summary)
- The **Webhook (URL)** trigger uses the cloud URL `trigger.macrodroid.com/<device-id>/<identifier>`. Query parameters set variables (`?VARNAME1=Hello`), and the body is limited to 3800 characters. — [MacroDroid wiki: Webhook (URL)](https://macrodroidforum.com/wiki/index.php/Trigger:_Webhook_(URL)) (via search summary)
- The **HTTP Server Request** trigger runs a local server at `http://[device_ip]:[port]/[identifier]`. It has "Send Response", "Response Text", "Response Code" and "Header Parameters" options, and works on the local network only. — [MacroDroid wiki: HTTP Server Request](https://macrodroidforum.com/wiki/index.php/Trigger:_HTTP_Server_Request) (via search summary)
- MacroDroid hosts Locale/Tasker plugins, and plugin output variables can be mapped to MacroDroid variables (documented on the plugin trigger page). — [MacroDroid wiki: Tasker/Locale Plugin](https://macrodroidforum.com/wiki/index.php/Trigger:_Tasker/Locale_Plugin) (via search summary)

**Automate (LlamaLab)**
- **Broadcast send** block inputs: Package, Receiver class (explicit when set), Action, Data URI, MIME, Category, an Extras dictionary, and Flags. "The fiber will proceed immediately". No result outputs are documented. — [Automate: Broadcast send](https://llamalab.com/automate/doc/block/broadcast_send.html)
- **Broadcast receive** block: it waits for a broadcast matching action, URI scheme, authority or path (glob), MIME and categories, and outputs the action, URI, categories and an **extras dictionary**. No package filter is documented. — [Automate: Broadcast receive](https://llamalab.com/automate/doc/block/broadcast_receive.html)
- The **Flow beginning** block's output variable "Payload" stores data passed in by the app that starts the flow, and "Flow URI" identifies the beginning block. — [Automate: Flow beginning](https://llamalab.com/automate/doc/block/flow_beginning.html)
- Starting a flow externally (community and developer forum answers, not official docs): `am broadcast -a com.llamalab.automate.intent.action.START_FLOW -d <Flow URI>`, with a URI like `content://com.llamalab.automate.provider/flows/7/statements/1`. Other forum answers report an activity variant (`com.llamalab.automate.StartServiceActivity`) and `…STOP_FLOW`. — [automate-user: Start a flow via ADB](https://groups.google.com/g/automate-user/c/IPmrJ4HjXwk?pli=1); [App Inventor thread](https://community.appinventor.mit.edu/t/can-a-mit-app-inventor-app-send-a-broadcast/50490) (via search summary)
- Flow URIs are unique to each installation, and LlamaLab advises a picker block instead of hard-coding them. — [Automate: Flow start](https://www.llamalab.com/automate/doc/block/flow_start.html) (via search summary)

**Termux (power-user command target)**
- RUN_COMMAND:
  - Action `com.termux.RUN_COMMAND` to service `com.termux/com.termux.app.RunCommandService`.
  - The caller declares `com.termux.permission.RUN_COMMAND`, and the user must grant it in the app's permission settings.
  - Termux needs `allow-external-apps=true` in `~/.termux/termux.properties`.
  - Extras: `com.termux.RUN_COMMAND_PATH` (mandatory), `…_ARGUMENTS` (String[]), `…_WORKDIR`, `…_BACKGROUND`, `…_SESSION_ACTION`, plus `EXTRA_STDIN`, `EXTRA_COMMAND_LABEL` and `EXTRA_PENDING_INTENT` (≥0.109).
  - — [Termux wiki: RUN_COMMAND Intent](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)
- Results come back via the caller's PendingIntent, in a bundle with stdout, stderr, exit code, `err` (-1 = OK) and `errmsg`, plus original lengths.
  - stdout and stderr are truncated to 100 KB, and `errmsg` to 25 KB.
  - The intent limit is about 500 KB, and command plus arguments about 128 KB.
  - On Android 10+, foreground sessions need "Draw over apps" because of background-activity-start limits.
  - Callers targeting API 30+ must handle package visibility.
  - — [Termux wiki: RUN_COMMAND](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)

### Inferences
- **Generalize the existing protocol.** Use the same out-and-back shape for every host: an outbound request carrying `name`, `text` and `reply_id` (one-time, 60 s), and an inbound `<pkg>.REPLY` carrying `reply_id`, `text` and optional `status`, read aloud on arrival.
  - **MacroDroid**: as today, a broadcast with `setPackage("com.arlosoft.macrodroid")`.
  - **Automate**: an explicit broadcast with `setPackage("com.llamalab.automate")` and an action the user puts in a Broadcast receive block. The reply comes from a Broadcast send block with Package = the assistant.
  - **Tasker**: prefer the **Command system** or **TaskerIntent** over Intent Received. Both are explicit and permission-gated. Intent Received cannot receive package-targeted intents, so text sent to it would have to be an implicit broadcast that any app can eavesdrop on.
  - Example Tasker command: `assistant=:=<name>=:=<text>=:=<reply_id>`, filtered as `assistant=:=*` with Variables `%name,%text,%rid`. The Tasker task replies with **Send Intent**: Target = Broadcast Receiver, Package = the assistant, Action = `<pkg>.REPLY`, extras `reply_id:%rid`, `text:%answer`.
- **TaskerIntent alone gives only a success flag** (documented). Returning data needs the task to call back, as above. Alternatively, the assistant can run a Tasker task by name with `%par1 = answer` to *push* results into Tasker.
- **Synchronous HTTP to loopback** (MacroDroid HTTP Server trigger, Tasker HTTP Request event) is a viable request/response channel for advanced users. Whether the response can carry values computed by later actions is unverified (see Gaps).
- **Termux RUN_COMMAND** is a good model to copy for the assistant's *own* inbound API: an explicit service, a user-granted permission, an opt-in switch inside the app, a PendingIntent result channel, and documented size limits. As a consumer, offering "run Termux script" as a command type is cheap but niche.

### Gaps
- MacroDroid wiki pages returned 403 to direct fetches. The trigger and action details come from search summaries. Not verified:
  - whether MacroDroid's **plugin actions** (not only triggers) return output variables;
  - whether the HTTP Server Request response text can include variables set by the macro's actions.
- `TaskerIntent.EXTRA_TASK_OUTPUT = "output"` exists in the source, but whether Tasker puts a task's return value in the completion broadcast is undocumented.
- No official LlamaLab page for `START_FLOW` or the payload extra name was found. The Automate plug-in block docs URL returned 404.
- The protection level of `PERMISSION_RUN_TASKS` is not documented. The runtime-request instruction for `PERMISSION_SEND_COMMAND` implies "dangerous", but this was not seen in a manifest.

---

## Q1b. How can automation apps (and other tools) trigger the assistant: "speak this text", "start listening", "run this request and return the answer"?

### Takeaway
All the hosts can send explicit broadcasts and can start activities or services with an explicit package and class. So the assistant should expose:
1. A manifest-declared **exported receiver or service** for headless commands (speak, run request, return answer).
2. An **exported trampoline activity** (plus static and CREATE_SHORTCUT shortcuts) for UI or microphone actions such as "start listening".

The microphone part is the hard constraint. Since Android 14, a microphone foreground service cannot be *created* from the background unless an exemption applies. One exemption is "an app which provides the VoiceInteractionService", which strongly favours implementing the assistant role through a real `VoiceInteractionService`.

### Cited Findings
**What senders can produce**
- Tasker Send Intent: Package, Class and Target (component type). — [Tasker userguide: Intents](https://tasker.joaoapps.com/userguide/en/intents.html)
- Automate Broadcast send: Package and Receiver class. — [Automate: Broadcast send](https://llamalab.com/automate/doc/block/broadcast_send.html)
- Home Assistant companion: notification commands `command_broadcast_intent` (requires `intent_package_name` and `intent_action`; optional `intent_class_name`, `intent_extras`) and `command_activity` (`intent_action`, `intent_uri`, `intent_package_name`, `intent_class_name`, `intent_type`, `intent_extras`). The extras syntax is `name:value,name2:value2`, with types such as `EXTRA:101:int`, arrays `101;102:int[]`, and a `.urlencoded` variant for values containing `,`, `:` or `;`. — [HA: Notification Commands](https://companion.home-assistant.io/docs/notifications/notification-commands)
- Key Mapper has an **Intent** action (added in 2.3.0) with Activity and Broadcast targets, documented as the way to talk to automation apps. — [Key Mapper docs: Actions](https://docs.keymapper.club/user-guide/actions) (via search summary; direct fetch 404)
- One Key Mapper user notes the target app generally has to be on screen to act on such intents. — [Key Mapper discussion #1012](https://www.github.com/keymapperorg/KeyMapper/discussions/1012) (via search summary)

**What the receiving side is allowed to do**
- Android 8+: manifest receivers in apps targeting 26+ don't get implicit broadcasts "unless the broadcast is restricted to that app specifically". Explicit broadcasts and runtime-registered receivers still work, and signature-permission broadcasts are exempt. — [Android 8 background limits](https://developer.android.com/about/versions/oreo/background)
- Background service limits: an app counts as **foreground** if it has a visible activity, a foreground service, or "another foreground app is connected to the app… binds to its IME, Wallpaper service, **Notification listener**, **Voice or text service**". Otherwise a background app can't create background services. `startForegroundService()` requires `startForeground()` within 5 s. — [Android 8 background limits](https://developer.android.com/about/versions/oreo/background)
- Android 12+ (target 31): no foreground service starts from the background except listed exemptions. The exemptions include:
  - the app can start an activity from the background;
  - the user acts on a notification, widget or activity;
  - BOOT_COMPLETED;
  - battery optimization turned off;
  - `SYSTEM_ALERT_WINDOW`, which for target 35 also requires a *visible overlay*.
  - — [FGS background-start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- **While-in-use (microphone) FGS**: on Android 14+, creating a mic FGS while in the background throws `SecurityException` unless:
  - a system component starts it;
  - it is started via an app widget or a notification;
  - it is started by "a PendingIntent that is sent from a different, visible app";
  - it is started by a device-owner DPC;
  - it is started "by an app which provides the **VoiceInteractionService**";
  - it is started by an app with `START_ACTIVITIES_FROM_BACKGROUND`.
  - — [FGS restrictions: while-in-use](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- `BOOT_COMPLETED` receivers can't launch `microphone` FGS (since Android 14), and Android 15 adds dataSync, camera, mediaPlayback, phoneCall and mediaProjection. — [Android 15 behavior changes](https://developer.android.com/about/versions/15/behavior-changes-15)
- **Background activity launch (BAL)** exceptions (current page):
  - the app has a visible window;
  - it is the current IME;
  - it is started by a PendingIntent sent by the system (e.g., a notification);
  - `SYSTEM_ALERT_WINDOW`;
  - `START_ACTIVITIES_FROM_BACKGROUND`;
  - "bound by a service that has been granted permission to start background activities";
  - the launcher or a widget.
  - — [Background activity starts](https://developer.android.com/guide/components/activities/background-starts)
- The documented system-bound services "which might need to launch UI" include AccessibilityService, AutofillService, CallRedirectionService, HostApduService, InCallService and TileService. — [Background starts / secure BAL](https://developer.android.com/guide/components/activities/secure-bal?hl=en) (via search summary)
- Tiles: for target 34, `TileService#startActivityAndCollapse(Intent)` throws, so use the PendingIntent overload. — [Android 14 behavior changes](https://developer.android.com/about/versions/14/behavior-changes-14)
- Package visibility: apps that start or bind a service in your app, access your content provider, or call `startActivityForResult()` on you are **automatically visible** to your app. Starting another app's activity works regardless of visibility. — [Package visibility: automatic](https://developer.android.com/training/package-visibility/automatic)

**Shortcut surfaces that automation apps and launchers can call**
- Static shortcuts:
  - `<meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts"/>` on the MAIN/LAUNCHER activity;
  - each `<shortcut>` needs `shortcutId` and `shortcutShortLabel`;
  - its `<intent>` **must** have `android:action`;
  - dynamic shortcuts use `ShortcutManagerCompat.pushDynamicShortcut()`.
  - — [Create shortcuts](https://developer.android.com/develop/ui/views/launch/shortcuts/creating-shortcuts)
- **Custom shortcut activity**: an activity with `ACTION_CREATE_SHORTCUT` in its intent filter lets the user configure options, then returns `createShortcutResultIntent()` via `setResult()`. — [Create shortcuts](https://developer.android.com/develop/ui/views/launch/shortcuts/creating-shortcuts)

**Precedents and lessons**
- Termux's inbound API is an explicit service, a user-granted permission, an in-app opt-in property, and a PendingIntent for results. — [Termux RUN_COMMAND](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)
- The Tasker Command system is an explicit foreground service plus a runtime permission. — [Tasker Command System](https://tasker.joaoapps.com/commandsystem.html)
- KDE Connect has no intent API for Run Command. Users rely on a `kdeconnect://` URL that launches an activity, which fails from the background under BAL rules. An "Intent Listener to Trigger Commands" feature request is open. — [KDE bug 512641](https://bugs.kde.org/show_bug.cgi?id=512641); [Phabricator D13447](https://phabricator.kde.org/D13447) (via search summary)
- Home Assistant companion: the "Last Update Trigger" sensor can register arbitrary intents, which then fire an `android.intent_received` event with the action and extras. — [HA Android 2021 Q1 release](https://www.home-assistant.io/blog/2021/03/04/android-2021-q1-releases/) (via search summary)

### Inferences
- **Recommended inbound surface (explicit, package-targeted).**
  - (1) An exported manifest `<receiver>` for actions like `<pkg>.action.SPEAK`, `<pkg>.action.ASK` and `<pkg>.action.LISTEN`. Explicit broadcasts reach manifest receivers even when the process is dead (Android 8 rules). Do the work via `goAsync()` or an expedited job.
  - (2) An exported `<service>` variant for hosts that prefer startService. It works while the assistant counts as "foreground", for example while its notification listener is bound.
  - (3) An exported trampoline `<activity>` for "open assistant / start listening". A visible activity gives while-in-use microphone access.
- **"Start listening" from a background trigger.**
  - If the assistant is the active `VoiceInteractionService`, it can create a mic FGS from the background (documented exemption). It can likely also show its session UI through the VIS session mechanism (not verified here).
  - Without a VIS, the options are: an activity launch, legal only via a BAL exemption (e.g., the enabled accessibility service is a system-bound service per the docs, which needs testing); a notification tap; or a PendingIntent sent by a *visible* app.
  - In practice, Tasker and MacroDroid run in the background, so a VIS is the most robust choice.
- **"Run this request and return the answer"** should accept an optional `PendingIntent` extra (`reply_pi`, the Termux pattern) and/or `reply_package` + `reply_action`, and answer only to that explicit target. Personal data must never go out in implicit broadcasts.
- **Provide a CREATE_SHORTCUT activity** ("Ask assistant: …", "Speak: …", "Start listening") so users of MacroDroid's and Tasker's shortcut actions, Key Mapper, or launchers can create pinned actions without knowing intent syntax. Also add a few static shortcuts (`android:action` required).
- **Document copy-paste recipes** for Tasker (Send Intent fields), MacroDroid (Send Intent), Automate (Broadcast send) and Home Assistant (`command_broadcast_intent` with `intent_package_name`). Explicit targeting avoids the Android 8 implicit-broadcast problem.

### Gaps
- Not verified whether an enabled **AccessibilityService** still grants a BAL exemption on Android 15/16 under the newer opt-in model. The current page rewords the exception list.
- The VoiceInteractionService session-UI behaviour from background triggers (showSession and similar) was not researched in primary docs in this session.
- MacroDroid's Send Intent field list could not be fetched (403).

---

## Q1c. How can the assistant act as a Tasker/Locale plugin (action + event + condition)?

### Takeaway
The plugin contract is small and documented:
- Locale's Apache-2.0 intent API: EDIT/FIRE/QUERY/REQUEST_QUERY with a Bundle under 25 KB plus a blurb.
- Tasker's extensions: variable replacement, synchronous results with returned variables, events with pass-through data, and `%err`/`%errmsg`.
- Hosts: Tasker, MacroDroid (with output-variable mapping) and Automate.

joaomgcd's convenience library is **GPL-3.0**. The assistant can implement the contract directly from the documented constants.

### Cited Findings
**Locale plug-in API**
- Exact constants (Apache License 2.0, © 2014 two forty four a.m. LLC):
  - `ACTION_EDIT_SETTING = "com.twofortyfouram.locale.intent.action.EDIT_SETTING"`, `ACTION_FIRE_SETTING = "…action.FIRE_SETTING"`, `ACTION_EDIT_CONDITION = "…action.EDIT_CONDITION"`, `ACTION_QUERY_CONDITION = "…action.QUERY_CONDITION"`, `ACTION_REQUEST_QUERY = "…action.REQUEST_QUERY"`
  - `EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"`, `EXTRA_STRING_BLURB = "…extra.BLURB"`, `EXTRA_STRING_BREADCRUMB = "…extra.BREADCRUMB"`, `EXTRA_STRING_ACTIVITY_CLASS_NAME = "…extra.ACTIVITY"`
  - `RESULT_CONDITION_SATISFIED = 16`, `RESULT_CONDITION_UNSATISFIED = 17`, `RESULT_CONDITION_UNKNOWN = 18`
  - — [Locale API Intent.java](https://raw.githubusercontent.com/twofortyfouram/android-plugin-api-for-locale/master/pluginApiLib/src/main/java/com/twofortyfouram/locale/api/Intent.java)
- Contract rules:
  - The edit Activity (started with startActivityForResult, explicit) and the BroadcastReceiver must both be **exported and enabled**. Hosts reject plug-ins with more than one FIRE or QUERY receiver.
  - The serialized `EXTRA_BUNDLE` must be under 25 KB, using only platform types and Serializable (no Parcelables, no private Serializable subclasses).
  - Don't store credentials in the bundle.
  - `FLAG_INCLUDE_STOPPED_PACKAGES` MUST be set on FIRE and QUERY and MUST NOT be set on REQUEST_QUERY.
  - Stop requesting requeries if there is no response within 1 minute.
  - FIRE_SETTING may be an ordered broadcast if the host wants to block.
  - The repo was **archived 2021-07-18** (moved to a monorepo).
  - — [twofortyfouram/android-plugin-api-for-locale](https://github.com/twofortyfouram/android-plugin-api-for-locale)

**Tasker extensions (TaskerPlugin.java)**
- Behaviour (most extensions need Tasker 4.2+):
  - **Variable replacement** via `setVariableReplaceKeys`.
  - **Synchronous execution**: `requestTimeoutMS` in the edit activity. In the FireReceiver, `isOrderedBroadcast()` means the host waits; use `setResultCode`, return `RESULT_CODE_PENDING` and later call `signalFinish(context, intent, resultCode, varsBundle)`.
  - **Returning variables**: `addVariableBundle(getResultExtras(true), vars)`.
  - **Relevant variables** advertised to the host.
  - **Events** (Tasker 4.3+): the edit activity uses `net.dinglisch.android.tasker.ACTION_EDIT_EVENT`, the plugin fires REQUEST_QUERY with `addPassThroughMessageID()` and `addPassThroughData()`, and only SATISFIED triggers. The message ID "prevents spoofed queries".
  - **Errors** go in `%err` (custom codes from `RESULT_CODE_FAILED_PLUGIN_FIRST`) and `%errmsg`.
  - Since 4.8u2, plugins are identified by package plus EditActivity class. Since 5.1.5b, Tasker uses IntentServices to call plugins.
  - — [Tasker: Plugins](https://tasker.joaoapps.com/plugins.html)
- Exact strings (TaskerPlugin.java v1.8, 2016-10-02; **no license header**):
  - `net.dinglisch.android.tasker.extras.VARIABLE_REPLACE_KEYS`, `…extras.HOST_CAPABILITIES`, `…extras.REQUESTED_TIMEOUT`, `…extras.HINTS` (key `.hints.TIMEOUT`), `…extras.COMPLETION_INTENT`, `…extras.RESULT_CODE`, `…extras.VARIABLES`, `net.dinglisch.android.tasker.RELEVANT_VARIABLES`, `…extras.PASS_THROUGH_DATA`, `net.dinglisch.android.tasker.MESSAGE_ID`, `net.dinglisch.android.tasker.EXTRA_CALL_SERVICE(_PACKAGE|_FOREGROUND)`
  - Error-message variable `%errmsg`.
  - Capability bits: SETTING_RETURN_VARIABLES=2, CONDITION_RETURN_VARIABLES=4, SETTING_FIRE_VARIABLE_REPLACEMENT=8, RELEVANT_VARIABLES=16, SYNCHRONOUS_EXECUTION=32, REQUEST_QUERY_DATA_PASS_THROUGH=64, ENCODING_JSON=128.
  - Timeouts: NONE=0, MAX=3599000, NEVER=3600000 ms.
  - `RESULT_CODE_PENDING = RESULT_FIRST_USER+2`, `RESULT_CODE_FAILED_PLUGIN_FIRST = RESULT_FIRST_USER+9`.
  - — [TaskerPlugin.java](https://tasker.joaoapps.com/code/TaskerPlugin.java)
- Tasker 6.2: "plugin actions can run without the foreground and reuse Tasker's foreground status". — [Tasker 6.2 changelog](https://tasker.joaoapps.com/changes/changes6.2.html)

**joaomgcd Tasker Plugin library**
- Coordinates: `com.joaomgcd:taskerpluginlibrary:0.4.10`. It needs `android.permission.FOREGROUND_SERVICE`.
- Actions: an exported activity with `…EDIT_SETTING` plus `TaskerPluginConfig`, `TaskerPluginConfigHelper` and `TaskerPluginRunnerAction` returning `TaskerPluginResultSucess`/`TaskerPluginResultError`.
- Events: `…ACTION_EDIT_EVENT` plus `TaskerPluginRunnerConditionEvent`, triggered with `ActivityConfigX::class.java.requestQuery(context, update)`.
- States: `…EDIT_CONDITION` plus `getSatisfiedCondition`.
- Inputs use `@TaskerInputRoot`/`@TaskerInputField("key")` and outputs `@TaskerOutputObject`/`@TaskerOutputVariable`. Array outputs become Tasker arrays.
- — [Tasker Plugin Library docs](https://tasker.joaoapps.com/pluginslibrary.html)
- License: **GPL-3.0** (repo page). — [joaomgcd/TaskerPluginSample](https://github.com/joaomgcd/TaskerPluginSample)

**Other hosts and an example plugin**
- MacroDroid can map plugin output variables to its own variables. — [MacroDroid wiki: Tasker/Locale Plugin](https://macrodroidforum.com/wiki/index.php/Trigger:_Tasker/Locale_Plugin) (via search summary)
- Automate's listing says it can "Use Tasker and Locale action, condition and event plug-in". — [APKMirror: Automate](https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-llamalab-1-20-5-release/) (via search summary)
- Termux:Tasker is a real-world example. Its plugin action returns `%stdout`, `%stderr` and `%result` (exit code), with `%err`/`%errmsg` for plugin failures. Scripts live in `~/.termux/tasker/`. Current version is v0.9.0. — [termux/termux-tasker](https://github.com/termux/termux-tasker)

### Inferences
- **License strategy.**
  - The GPL-3.0 library would force GPL on the assistant if linked.
  - The Locale constants are Apache-2.0.
  - TaskerPlugin.java and TaskerIntent.java carry **no license**, so copying them verbatim is legally unclear. Re-implementing the few documented string constants and bit flags in the assistant's own code is the safe route (a small amount of code: an ordered-broadcast receiver plus Bundle helpers).
- **Proposed plugin set** (use a neutral variable prefix, e.g. `%as_`):
  - **Event "Assistant heard a command"**: filter by phrase, wildcard or regex with named groups; outputs the full text, text minus the filter, words array, named-group variables, input mode (voice/typed) and confidence. Fired via REQUEST_QUERY with a pass-through message ID and data.
  - **Action "Ask the assistant"**: input text, synchronous; returns the answer text, spoken text, title and success. Uses ordered-broadcast result extras or `signalFinish`, with a timeout.
  - **Action "Speak text"**: optional stream and voice; finishes when TTS completes.
  - **Action "Start listening"**: optional prompt; returns the recognized text.
  - **Condition "Assistant state"**: listening, speaking, idle, or in dictation/list mode.
- The plugin route also gives **MacroDroid and Automate** users the same features, so it is the highest-leverage single integration.
- Event plugins depend on REQUEST_QUERY broadcasts to the host. Tasker 5.1.5b+ calls plugins through services, which interacts with Android 8+ background-start rules. Test with Tasker, MacroDroid and Automate on Android 14–16.

### Gaps
- No primary documentation found for MacroDroid's or Automate's support of the **Tasker-specific extensions**: synchronous results, returned variables in actions, and event plugins (ACTION_EDIT_EVENT). Behaviour must be tested per host.
- Neither the joaomgcd library's last-release date nor its Android 14/15 foreground-service-type handling was verified.

---

## Q2. What do power users expect (AutoVoice-style "when I say X with variable Y, run task Z"), and which voice apps already use these mechanisms?

### Takeaway
The de facto standard is AutoVoice's model: an event fires on a recognized phrase, the filter can be a plain phrase or a regex with **named groups**, and results are exposed as `%variables` (whole command, command minus filter, word array, named groups) to the user's task. Tasker's own `prefix=:=params` Command convention and Join's "text as Tasker command" are the transport idioms power users already know. The Google Assistant route ("ask AutoVoice…") disappeared with Conversational Actions in June 2023, which leaves room for an assistant that emits such events itself.

### Cited Findings
- **AutoVoice variables**:
  - `%avcomm` (whole command), `%avcommnofilter` (command minus filter text, e.g., "Google birds" with filter "google" gives "birds"), `%avword1…n`;
  - user variables from regex **named groups**, e.g., `Turn lights to (?<level>.+) in the (?<room>.+)` gives `%level` and `%room`;
  - "you need to name EVERY group… or else the named variables will not be correctly populated."
  - — [joaoapps: AutoVoice variables](https://joaoapps.com/?p=358)
- AutoVoice requires ticking "Regex" for regex filters. — [joaomgcd group thread](https://groups.google.com/g/joaomgcd/c/-NSAuq64O-E) (via search summary)
- An AutoVoice 4.0.10 release note is dated 2023-04-12. — [joaoapps 4.0.10](https://joaoapps.com/?p=404) (via search summary)
- **Tasker Command system**: `launchapp=:=Chrome` matched by the filter `launchapp=:=*`, with parts mapped to variables. It descends from the AutoApps Command System. — [Tasker Command System](https://tasker.joaoapps.com/commandsystem.html)
- **Tasker's own voice features**:
  - **Get Voice** stores results in `%VOICE` as a comma-separated list of alternatives; `%VOICE` is cleared on failure or timeout; a "Language Model" hint is available. — [Tasker: Get Voice](https://tasker.joaoapps.com/userguide/en/help/ah_get_voice.html) (via search summary)
  - The **Assistance Request** event fires "when the user requests assistance within a specified app". — [Tasker Event index](https://tasker.joaoapps.com/userguide/en/help/eh_index.html)
  - Tasker 6.2: "A Search action from Google Assistant now runs the named task directly". — [Tasker 6.2 changelog](https://tasker.joaoapps.com/changes/changes6.2.html)
- **Join**:
  - pushes carry `text`, "usually used as a Tasker or EventGhost command";
  - other parameters include `say` + `language`, `app`/`appPackage` and `find`;
  - targets are `deviceId`, `deviceIds`, `deviceNames` or groups such as `group.android`;
  - device list: `https://joinjoaomgcd.appspot.com/_ah/api/registration/v1/listDevices?apikey=…`.
  - — [Join API](https://joaoapps.com/join/api)
- Google turned down Assistant **Conversational Actions** on 2023-06-13 and pointed developers to App Actions. — [Google: Conversational Actions sunset](https://developers.google.com/assistant/ca-sunset)
- **Home Assistant Assist on Android**: the companion app can be set as the default digital assistant, with experimental on-device wake words (microWakeWord: "Hey Nabu", "Hey Jarvis" and others). A community thread reports wake-word problems in 2026.3. — [HA: Assist on Android](https://www.home-assistant.io/voice_control/android/) (via search summary); [HA community 2026.3 thread](https://community.home-assistant.io/t/assist-on-android-with-2026-3-wake-word-only-works-once/994274) (via search summary)
- The HA app has a `command_wake_word_detection` notification command, and `media_stream: assistant_stream` exists for "Android 17+, and the app must be the default assistant". — [HA: Notification Commands](https://companion.home-assistant.io/docs/notifications/notification-commands)
- **Dicio** (open-source Android assistant): GPL-3.0, Kotlin, Vosk STT, skill system. No Tasker hooks were found. A Home Assistant skill merge request was pending in February 2026. — [Dicio GitHub](https://github.com/Stypox/dicio-android); [Fairphone forum](https://forum.fairphone.com/t/privacy-friendly-and-sovereign-voice-assistant/130035) (via search summary)
- **EU DMA decision of 2026-07-16**: Alphabet must open 11 Android features to rival assistants. These include custom wake-word models (with DSP first stage where hardware allows), invocation from the long-press home gesture, and no dependence on holding the default-assistant role. Deadline: the next major release (Android 18) by 2027-08-01, with concurrent hotword detection by Android 19 (no later than 2028-08-01). — [Open Home Foundation](https://openhomefoundation.org/blog/a-big-win-for-android-interoperability/); [EC DMA news, 16 July 2026](https://digital-markets-act.ec.europa.eu/commission-provides-guidance-google-ai-interoperability-android-and-sharing-google-search-data-under-2026-07-16_en?prefLang=de); [EC press release IP/26/1634](https://europa.eu/newsroom/ecpc-failover/pdf/ip-26-1634_en.pdf) (via search summary)

### Inferences
- **Power users expect four things.**
  - (1) Name a phrase, optionally with slots, and have an automation app receive an event with **named variables**.
  - (2) Choose plain/wildcard vs **regex with named groups**.
  - (3) Get the **remaining words** after the trigger phrase (the assistant's existing `REST` flag maps to `%avcommnofilter`).
  - (4) Let the automation **answer back** so the assistant reads the reply aloud (the assistant's existing `REPLY` flag).
- The assistant's "My commands" feature already covers (1), (3) and (4) for MacroDroid. Exposing the same command table as a Tasker/Locale **event plugin** and as **Tasker commands** (`=:=`) would cover Tasker, MacroDroid and Automate in one design.
- Hebrew specifics: regex named groups work on any Unicode text. Folding (niqqud and final letters) should be applied *before* matching, and both the raw and folded text should be exported as variables.
- The DMA timeline means better wake-word and assist-gesture hooks may arrive for EU devices from Android 18 (2027). Nothing changes for Android 13–17 devices.

### Gaps
- AutoVoice's natural-language mode (Dialogflow) variable names are on a separate page that was not fetched. Whether AutoVoice's Google Assistant integration still works in any form after the 2023 sunset was not confirmed. (Inference: it relied on Conversational Actions.)
- No 2025–2026 primary source found for which open-source voice assistants other than Home Assistant (e.g., Dicio) expose Tasker or automation events.

---

## Q3. How should the assistant secure its exported entry points?

### Takeaway
Generic automation apps cannot declare an arbitrary custom permission in their own manifests, so permission gating alone doesn't work for Tasker, MacroDroid or Automate. They accept **user opt-in plus explicit targeting plus tokens**: Tasker's "Allow External Access", Termux's `allow-external-apps`, MacroDroid's device-ID webhook URL.

The recommended design:
- an off-by-default "allow other apps" switch;
- explicit package-targeted delivery in both directions;
- one-time reply tokens (as already done);
- caller identity where the platform provides it (Binder UID, `getCallingPackage`, opt-in broadcast identity), checked against a signature;
- confirmation in the assistant's own UI for risky actions (calls, SMS, emergency, deleting).

### Cited Findings
- Protection levels:
  - `normal`: auto-granted.
  - `dangerous`: may require user confirmation.
  - `signature`: same certificate.
  - `knownSigner`: listed certificate digests.
  - The system doesn't let another package declare the same permission name unless it has the same certificate (the first definer wins). Recommended naming is `com.example.app.permission.NAME`.
  - — [Manifest &lt;permission&gt;](https://developer.android.com/guide/topics/manifest/permission-element); [Define custom permissions](https://developer.android.com/guide/topics/permissions/defining)
- Android 12+ `knownCerts` plus the `knownSigner` flag grant a signature permission to apps whose signing lineage matches the listed SHA-256 digests. — [Define custom permissions](https://developer.android.com/guide/topics/permissions/defining)
- Caller identity:
  - **don't** trust `PendingIntent.getCreator*()` as the sender;
  - use a Service or ContentProvider with `Binder.getCallingUid()`;
  - or, on API 34+, `BroadcastReceiver.getSentFromUid()`/`getSentFromPackage()`, which work only if the sender opted in (`BroadcastOptions` share-identity);
  - "always check if the calling package has the expected signature, as sideloaded packages can have package names overlapping with ones from the Play Store."
  - — [Android security: Sender of Pending Intents](https://developer.android.com/privacy-and-security/risks/sender-of-pending-intents)
- If the receiver can't see the sender identity, `getSentFromUid()` returns `Process#INVALID_UID`. — [BroadcastReceiver reference](https://developer.android.com/reference/android/content/BroadcastReceiver) (via search summary)
- Android 14 (target 34): implicit intents go only to exported components, and a mutable PendingIntent without a component or package throws. — [Android 14 behavior changes](https://developer.android.com/about/versions/14/behavior-changes-14)
- Android 16 (all apps): default hardening against **Intent redirection** (launching an Intent taken from another Intent's extras). Opt out per Intent with `removeLaunchSecurityProtection()`. — [Android 16 changes: all apps](https://developer.android.com/about/versions/16/behavior-changes-all)
- Android 16 "Safer Intents" (opt-in): `android:intentMatchingFlags="enforceIntentFilter"` (also `none` and `allowNullAction`) makes explicit intents match the filter and rejects action-less intents. It may become the default later. — [Android 16 changes: target 36](https://developer.android.com/about/versions/16/behavior-changes-16)
- Termux warns against `allow-external-apps` "if a relatively untrusted app has the RUN_COMMAND permission". — [termux-tasker README](https://github.com/termux/termux-tasker)
- Locale: plug-ins must not keep credentials in the bundle. Tasker's pass-through message ID exists to stop spoofed event queries. — [Locale API repo](https://github.com/twofortyfouram/android-plugin-api-for-locale); [Tasker Plugins](https://tasker.joaoapps.com/plugins.html)
- HA companion: commands needing special access (draw over apps, notification-policy access, phone) send the user to the settings screen on first use, and malformed commands are shown as normal notifications. — [HA: Notification Commands](https://companion.home-assistant.io/docs/notifications/notification-commands)

### Inferences
- **Tiered policy for the assistant's API.**
  - **Tier 0 (harmless)**: speak or show text, start listening, open the assistant. Allowed when the global switch is on.
  - **Tier 1 (reads personal data)**: "run request and return the answer", e.g., notifications, contacts, calendar. The answer goes only to the requester: its `PendingIntent`, the explicit `reply_package`, or plugin result extras. Never use an implicit broadcast.
  - **Tier 2 (acts)**: call, SMS, emergency contact, deleting notes or reminders, launching arbitrary intents. Require confirmation in the assistant's own UI, or a per-command "allow from automation" flag the user set, or a user-generated secret token extra that the user pastes into Tasker/MacroDroid.
- **Identify callers where possible.**
  - Bound or started services and ContentProvider `call()` give the UID. The trampoline activity can use `getCallingPackage()` when started for result, and `getLaunchedFromPackage()` on API 34+ (not verified in this session).
  - Map the UID to a package plus signing certificate, and keep a user-approved allowlist ("Tasker may control the assistant? Allow / Deny").
- **The existing REPLY receiver** must stay `RECEIVER_EXPORTED` so MacroDroid can reach it.
  - Keep the one-time `reply_id` (SecureRandom, 60 s) and enforce exact match plus single use.
  - Cap the text length (Termux uses 100 KB caps; a spoken reply needs far less).
  - Ignore broadcasts without a pending request.
  - Optionally check `getSentFromPackage()` when present.
- **Stored shortcut intents** (legacy `EXTRA_SHORTCUT_INTENT` → `Intent.toUri`):
  - Keep sanitizing them: strip the selector, ClipData and URI-grant flags, and reject own-package targets.
  - On Android 16 the platform's redirection hardening adds protection for intents taken from extras. Round-tripping through `toUri`/`parseUri` creates a fresh Intent, so the app's own sanitization remains the real defence. This is an inference; the hardening's mechanism wasn't read in primary docs.

### Gaps
- `Activity.getLaunchedFromUid()`/`getLaunchedFromPackage()` and `ActivityOptions` share-identity (API 34) semantics were not fetched in this session.
- Whether automation apps (Tasker, MacroDroid) opt in to broadcast share-identity is unknown. Probably not.

---

## Q4. Which Android 13–16 (and 17) restrictions affect these flows?

### Takeaway
The flows that break are the ones that start UI or the microphone from the background. Three rule sets apply:
- **BAL** (Android 10+): sender opt-in at target 34, creator opt-in at target 35, the new ALLOW_IF_VISIBLE mode at SDK 36.
- **FGS from background** (Android 12+): while-in-use microphone blocked at creation since Android 14; mic FGS not allowed from BOOT_COMPLETED.
- **Implicit-broadcast limits** (Android 8+).

Explicit broadcasts to manifest receivers, bound or started services while the app counts as foreground, and plugin ordered broadcasts keep working. On Android 16, cross-process ordered-broadcast priority is no longer global, and a local-network permission is being phased in.

### Cited Findings
- Android 13 introduced the export flags for runtime receivers. Apps targeting 34 **must** pass `RECEIVER_EXPORTED` or `RECEIVER_NOT_EXPORTED`, except receivers for system broadcasts only. — [Android 14 behavior changes](https://developer.android.com/about/versions/14/behavior-changes-14)
- **BAL by target SDK**:
  - Target 34 senders must opt in with `ActivityOptions.setPendingIntentBackgroundActivityStartMode(MODE_BACKGROUND_ACTIVITY_START_ALLOWED)`.
  - Target 34 apps binding services need `BIND_ALLOW_ACTIVITY_STARTS` to share BAL privileges. — [Android 14 behavior changes](https://developer.android.com/about/versions/14/behavior-changes-14)
  - Target 35 PendingIntent **creators** grant nothing by default; opt in with `setPendingIntentCreatorBackgroundActivityStartMode(...)`.
  - SDK 36 adds `MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE`, the recommended mode.
  - Android 16 adds `StrictMode…detectBlockedBackgroundActivityLaunch()`.
  - Blocked launches fail silently, apart from a "Background activity launch blocked!" logcat line.
  - API 37: `IntentSender.sendIntent()` needs a sender opt-in, and in-task hijack protection is opt-in via `android:allowCrossUidActivitySwitchFromBelow="false"`. The docs warn this "may break" assistant integrations.
  - — [Background activity starts](https://developer.android.com/guide/components/activities/background-starts)
- Android 15 secured BAL (target 35): PendingIntent creators block BAL by default, the PendingIntent sender must allow bringing an app to the foreground, and invisible windows don't count. Android 15 also added `StrictMode…detectUnsafeIntentLaunch()`. — [Android 15 behavior changes](https://developer.android.com/about/versions/15/behavior-changes-15)
- FGS background-start ban (target 31), while-in-use exemptions (VoiceInteractionService provider and others), and the Android 15 `SYSTEM_ALERT_WINDOW` visible-overlay requirement. — [FGS background-start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- BOOT_COMPLETED can't start `microphone` FGS (since Android 14) or the five other types listed in Android 15. — [Android 15 behavior changes](https://developer.android.com/about/versions/15/behavior-changes-15)
- Android 16 (all apps): ordered-broadcast priority is respected only within one process and confined to the range (SYSTEM_LOW_PRIORITY+1, SYSTEM_HIGH_PRIORITY−1). JobScheduler runtime quotas tighten, including jobs started while the app is in the top state or running alongside an FGS. — [Android 16 changes: all apps](https://developer.android.com/about/versions/16/behavior-changes-all)
- Android 16 **Local Network Permission**:
  - It is opt-in during the 25Q2→26Q2 rollout and "will be enforced at a later Android release".
  - It gates TCP/UDP to RFC1918, CGNAT and link-local addresses and mDNS (`.local`). During the opt-in phase, access is restored by granting `NEARBY_WIFI_DEVICES`.
  - It affects calls to Home Assistant on the LAN, MacroDroid's HTTP server trigger, and Tasker's HTTP Request event from another device.
  - — [Android 16 changes: target 36](https://developer.android.com/about/versions/16/behavior-changes-16)
- Package visibility (target 30+): queries are filtered, `<queries>` widens them, and `QUERY_ALL_PACKAGES` is a Play-policy matter. Automatic visibility covers apps that bind or start your service, use your provider, or call startActivityForResult. — [Package visibility](https://developer.android.com/training/package-visibility); [Automatic visibility](https://developer.android.com/training/package-visibility/automatic)
- `LauncherApps.hasShortcutHostPermission()` access is available to "The current launcher… [and] The currently active **voice interaction service**". `getShortcuts()` and `startShortcut()` require it. — [LauncherApps reference](https://developer.android.com/reference/android/content/pm/LauncherApps)
- **AppFunctions** (Android 16+, *experimental*): apps expose "tools" via `AppFunctionService` and `@AppFunctionDeclaration`. Two sources conflict on who can call other apps' functions:
  - The overview FAQ says discovering or calling other apps' functions needs `EXECUTE_APP_FUNCTIONS`, "which Android grants only to authorized system assistants". — [AppFunctions overview](https://developer.android.com/ai/appfunctions)
  - The permission reference lists `EXECUTE_APP_FUNCTIONS` as protection level "normal" with "allowlist checks… enforced at runtime". — [Manifest.permission](https://developer.android.com/reference/android/Manifest.permission#EXECUTE_APP_FUNCTIONS)
- The same reference lists `EXECUTE_APP_ACTION` ("only granted to the Assistant application selected by the user", `internal|role`) and `MANAGE_ASSISTANT_AUDIO` (`signature|preinstalled|role|appop`). — [Manifest.permission](https://developer.android.com/reference/android/Manifest.permission#EXECUTE_APP_FUNCTIONS)

### Inferences
- With targetSdk 35 today, the assistant is already subject to the target-34 and target-35 BAL opt-ins. Two cases matter:
  - (a) When the assistant hands a PendingIntent to automation apps, for example in a reply or a notification action, set the **creator** opt-in only where a background launch is intended.
  - (b) When it sends PendingIntents received from others, set the **sender** opt-in only for user-initiated actions.
- **Being the active VoiceInteractionService unlocks three things at once**: (1) creating a mic FGS from the background (while-in-use exemption); (2) access to other apps' **modern shortcuts** via `LauncherApps.getShortcuts()`/`startShortcut()` (shortcut host permission), which is far richer than legacy `ACTION_CREATE_SHORTCUT`; (3) counting as "foreground" for background-service limits while the system binds the voice service.
- Android 16's priority change makes Tasker's Intent Received "Priority / Stop Event" unreliable across apps. Don't design flows that depend on ordered-broadcast interception.
- On a loopback address, the Local Network Permission probably doesn't apply, because 127.0.0.1 is not in the documented local-network ranges. LAN Home Assistant calls will need the permission once it is enforced.
- AppFunctions is not a viable consumer channel for a sideloaded assistant today, because the runtime allowlist applies. Exposing the assistant's own skills as AppFunctions is optional future-proofing.

### Gaps
- No primary source found for Android 17 (API 37) release timing or its full list of behaviour changes. Only the BAL page's API 37 notes and HA's "Android 17+" stream note were seen.
- The API or feature that uses `EXECUTE_APP_ACTION` was not identified.
- The exact Local Network Permission enforcement release was not found.

---

## Q5. What do Termux, Shizuku, Key Mapper, KDE Connect, Home Assistant, MQTT, Join and Easer offer, and which are worth integrating?

### Takeaway
Worth integrating:
- **Home Assistant**: a REST conversation API to consume, and notification-command intents the assistant can receive.
- **Termux RUN_COMMAND**: a power-user target, and a model for the assistant's own API.
- **Shizuku**: optional privileged actions without root; Tasker adopted it in 2026.

Usable through generic intents but without dedicated APIs: **Key Mapper**, **Join** and **MQTT** (via plugins). **KDE Connect** has no intent API. **Easer** is effectively stale.

### Cited Findings
**Home Assistant**
- Conversation API: `POST /api/conversation/process` (WebSocket `conversation/process`).
  - Request fields: `text` (required), `language`, `agent_id` (default `conversation.home_assistant`), `conversation_id`, `device_id`, `satellite_id`.
  - Response fields: `response.response_type`, `response.speech.plain.speech`, `data.success`/`data.failed` targets, `conversation_id`, `continue_conversation`.
  - Error codes: `no_intent_match`, `no_valid_targets`, `failed_to_handle`, `unknown`.
  - — [HA Conversation API](https://contributors.home-assistant.io/core/internals/conversation-api/)
- REST auth uses `Authorization: Bearer TOKEN`, with a long-lived token created on the user profile under Security, on port 8123 by default. `POST /api/services/<domain>/<service>` accepts `?return_response`, and `POST /api/intent/handle` exists. — [HA REST API](https://contributors.home-assistant.io/core/internals/rest-api/)
- Notification commands to the phone include `command_activity`, `command_broadcast_intent`, `command_launch_app`, `command_webview`, `command_volume_level`, `command_dnd`, `command_media`, `command_stop_tts`, `command_wake_word_detection` and `command_update_sensors`. — [HA: Notification Commands](https://companion.home-assistant.io/docs/notifications/notification-commands)
- Community Tasker plugins exist: "Home Assistant Plug-In for Tasker" (Call Service, Get State, Render Template) and TaskerHA (websocket-driven profiles). — [kloodhu/home-assistant-plugin-for-tasker](https://github.com/kloodhu/home-assistant-plugin-for-tasker); [TaskerHA](https://github.com/db1996/TaskerHa) (via search summary)

**Termux**
- RUN_COMMAND details are given in Q1a. — [Termux RUN_COMMAND](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)
- Termux:Tasker v0.9.0. F-Droid builds are signed with F-Droid keys, GitHub builds are debuggable and "not compatible with other sources", and Google Play builds are deprecated. — [termux/termux-tasker](https://github.com/termux/termux-tasker)

**Shizuku**
- The API is **MIT** licensed (`dev.rikka.shizuku:api` plus `:provider`, newest changelog entry 13.1.5).
  - Manifest: `rikka.shizuku.ShizukuProvider`, authority `${applicationId}.shizuku`, protected by `INTERACT_ACROSS_USERS_FULL`.
  - Permission flow: `Shizuku.checkSelfPermission()` / `requestPermission(code)`.
  - `ShizukuBinderWrapper` for system-service binder calls.
  - **UserService** runs your code as UID 0 (root) or 2000 (shell); `newProcess` is deprecated.
  - Minimum API 23; Sui is the Magisk-module variant.
  - — [RikkaApps/Shizuku-API](https://github.com/RikkaApps/Shizuku-API)
- Start-up: wireless debugging on Android 11+, no PC needed. It must be redone **after each reboot** without root. The page was last updated 2023-06-21. — [Shizuku setup guide](https://shizuku.rikka.app/guide/setup/)
- Tasker 6.6 (2026-02-09) integrated Shizuku for shell commands, toggling system settings and managing permissions without root. Airplane mode, Wi-Fi and mobile data use it automatically, it makes Wi-Fi tether work on Android 16+, and it restores the Logcat Entry event. — [joaoapps: Tasker 6.6](https://joaoapps.com/tasker-6-6-live-update-notifications-sunset-sunrise-java-code-shizuku-and-more/)

**Key Mapper**
- The Intent action (2.3.0+) has Activity and Broadcast targets; for Tasker, the docs recommend a unique action string matched by an Intent Received event. — [Key Mapper docs: Actions](https://docs.keymapper.club/user-guide/actions) (via search summary)
- The latest GitHub-flavour build seen is 3.1.1. — [APKMirror Key Mapper 3.1.1](https://www.apkmirror.com/?p=11361034) (via search summary)

**KDE Connect**
- No intent API for Run Command. An open feature request asks for an "Intent Listener to Trigger Commands". The Run Command widget and Android 11+ Device Controls exist. — [KDE bug 512641](https://bugs.kde.org/show_bug.cgi?id=512641); [KDE Discuss request](https://discuss.kde.org/t/request-for-intent-listener-feature-in-kdeconnect-android/42041) (via search summary)

**Join**
- See Q2 for the API. The page gives no maintenance status beyond a "© 2026" footer. — [Join API](https://joaoapps.com/join/api)

**MQTT**
- No native MQTT in Tasker or MacroDroid was found.
- TaskerMqtt (Apache-2.0) provides Tasker actions to connect, subscribe and publish. — [stesie/TaskerMqtt](https://github.com/stesie/TaskerMqtt) (via search summary)
- The commercial "MQTT Client – Tasker & IoT&JS" app advertises Tasker events and actions and MacroDroid support. — [APKPure listing](https://apkpure.net/mqtt-client-tasker-iot-js/com.shan.livemq) (via search summary)

**Easer**
- GPL-3.0 (with `utils/` under Apache 2.0). Maintenance has slowed since the second half of 2020. Its "remote skills" (plugins, from v0.7) support only Operations. — [renyuneyun/Easer](https://github.com/renyuneyun/Easer)

### Inferences
- **Home Assistant**:
  - *Consume*: a "Home Assistant" command type that POSTs free text to `/api/conversation/process` and reads `speech.plain.speech` aloud. This is the cleanest "smart home by voice" path, but it uses the network, so it breaks a fully offline design unless the HA server is on the LAN. Plan for the Local Network Permission.
  - *Offer*: document HA `command_broadcast_intent` → the assistant's SPEAK or ASK receiver, so HA automations can make the phone speak (in Hebrew TTS) or ask.
- **Shizuku**, as an optional add-on, could give the assistant shell-level actions without root:
  - toggling Wi-Fi, mobile data and airplane mode;
  - writing secure settings;
  - granting itself permissions such as `WRITE_SECURE_SETTINGS`;
  - `input keyevent`;
  - force-stopping apps.
  - These capabilities are inferred from Tasker's use of Shizuku and the UID 2000 privilege model.
  - Cost: re-pairing after each reboot, plus a security-sensitive surface. Every Shizuku-backed command should require user confirmation.
- **Termux**: offer "run script" as a command type for power users (explicit service plus permission plus PendingIntent result). Low effort; niche.
- **Key Mapper, Join, MQTT**: no dedicated work. They can all reach the assistant through its explicit intent API or Tasker/MacroDroid.
- **KDE Connect**: skip. It has no inbound API, and its URL approach is BAL-blocked.
- **Easer**: skip (stale).

### Gaps
- Key Mapper's license, current version (2026) and any "trigger a key map from other apps" API were not verified; the docs page returned 404 to direct fetch.
- Termux:Tasker's license type was not stated on the fetched page.
- The status of Join's backend in 2026 was not verified.

---

## Q6. What should the assistant add? (prioritized recommendation)

### Takeaway
In order of value:
1. Make the assistant a **Tasker/Locale plugin**: event "heard command", actions "ask", "speak" and "listen", and a "state" condition. Implement it directly (not with the GPL library) so it works in Tasker, MacroDroid and Automate.
2. Publish a small, documented, **explicit intent API** (SPEAK, ASK with a reply via PendingIntent or explicit package, LISTEN via a trampoline activity), gated by an off-by-default switch and tiered confirmations.
3. Generalize the MacroDroid MACRO/REPLY protocol to **Tasker** (Command system or TaskerIntent) and **Automate** (explicit broadcast).
4. Add a **CREATE_SHORTCUT** activity and static shortcuts.
5. Implement or confirm a real **VoiceInteractionService** for the assistant role, which unlocks background mic start and modern-shortcut launching.
6. Optional: Home Assistant conversation, Termux RUN_COMMAND, and Shizuku-backed actions.

### Cited Findings
- Plugin contract and constants: Locale API (Apache-2.0) and the Tasker extensions. The joaomgcd library is GPL-3.0. — [Locale API](https://github.com/twofortyfouram/android-plugin-api-for-locale); [Tasker Plugins](https://tasker.joaoapps.com/plugins.html); [TaskerPluginSample](https://github.com/joaomgcd/TaskerPluginSample)
- MacroDroid and Automate host Locale/Tasker plugins. — [MacroDroid wiki: Tasker/Locale Plugin](https://macrodroidforum.com/wiki/index.php/Trigger:_Tasker/Locale_Plugin) (via search summary); [APKMirror: Automate](https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-llamalab-1-20-5-release/) (via search summary)
- The Tasker Command system and TaskerIntent are explicit and permission-gated. — [Tasker Command System](https://tasker.joaoapps.com/commandsystem.html); [Tasker invoketasks](https://tasker.joaoapps.com/invoketasks.html)
- Explicit broadcasts reach manifest receivers (Android 8+). — [Android 8 background limits](https://developer.android.com/about/versions/oreo/background)
- VoiceInteractionService benefits: the while-in-use FGS exemption and shortcut host permission. — [FGS restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start); [LauncherApps](https://developer.android.com/reference/android/content/pm/LauncherApps)
- The CREATE_SHORTCUT custom activity pattern. — [Create shortcuts](https://developer.android.com/develop/ui/views/launch/shortcuts/creating-shortcuts)
- The Termux-style PendingIntent result channel. — [Termux RUN_COMMAND](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)
- HA conversation endpoint. — [HA Conversation API](https://contributors.home-assistant.io/core/internals/conversation-api/)

### Inferences
**Proposed concrete API.** Names are illustrative; `<pkg>` is the assistant's package.

- **Manifest receiver** (exported, explicit-only use):
  - `<pkg>.action.SPEAK`: extras `text` (String, required), `interrupt` (bool), `stream` (optional).
  - `<pkg>.action.ASK`: extras `text`; `reply_id` (caller token, echoed back); then **either** `reply_pi` (PendingIntent; fired with fill-in extras `reply_id`, `text`, `speech`, `title`, `ok`) **or** `reply_package` + `reply_action` (explicit broadcast back); `speak` (bool, default true).
  - `<pkg>.action.LISTEN`: brings up listening, using the VoiceInteractionService session if active, else the trampoline activity.
  - All are no-ops unless "Allow automation apps" is on. Tier-2 results (calls, SMS) require confirmation in the assistant's UI.
- **Exported trampoline activity** `<pkg>.action.LISTEN_UI` / `ASK_UI` for hosts that only start activities (Key Mapper "Activity", HA `command_activity`). It may also return the answer via `setResult()` when started for result, which also gives `getCallingPackage()` for allowlisting.
- **Tasker/Locale plugin**: see Q1c. Output variables: full text, text after trigger, words array, regex named groups, answer text. Use a JSON key encoding only if needed.
- **Outbound generalization**: keep MacroDroid as is; add Tasker via the Command system, e.g. `assistant=:=<name>=:=<rest>=:=<reply_id>`, or TaskerIntent, and Automate via an explicit broadcast. The same REPLY receiver serves all of them.
- **Shortcuts**: a CREATE_SHORTCUT activity ("Ask…", "Speak…", "Listen") plus 2–3 static shortcuts. When the assistant is the active VIS, add a "launch other apps' shortcuts by name" command type via `LauncherApps.getShortcuts()`, complementing legacy `ACTION_CREATE_SHORTCUT`.
- **Docs inside the app**: copy-paste recipes for each host (field values), as the assistant already does for MacroDroid.
- **Testing matrix**: Android 13, 14, 15 and 16, with the assistant in the foreground, in the background, and with its process killed, for SPEAK, ASK and LISTEN from Tasker, MacroDroid, Automate and HA. Check logcat for "Background activity launch blocked!" and "Foreground service started from background can not have … microphone access".

### Gaps
- None of the proposed flows were tested on devices in this research. Behaviour of LISTEN from a killed process on Android 15/16 with and without a VoiceInteractionService needs empirical confirmation.
- Whether the assistant already implements a full `VoiceInteractionService`, rather than an ACTION_ASSIST activity only, was not known from the brief. Several recommendations depend on it.
