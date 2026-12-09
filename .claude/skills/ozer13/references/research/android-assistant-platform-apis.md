# Android platform APIs for a sideloaded third-party voice assistant (Android 13-16, with Android 17 notes; state as of Dec 2026)

## Q1. Which platform APIs can a sideloaded third-party assistant actually use on stock Android 13-16 (and 17), what does each give, and which are reserved for system/Google apps?

### Takeaway
A sideloaded app can hold ROLE_ASSISTANT either with a plain ACTION_ASSIST activity (what the app does now) or with a full VoiceInteractionService (VIS). The VIS needs a mandatory RecognitionService and gives real extras:
- screen context (AssistStructure, AssistContent, screenshot, if the user allows it);
- a session that `showSession()` can open at any time;
- launch from the lock screen, and Direct Actions;
- an exemption that lets it start a microphone foreground service from the background;
- a system binding at foreground-service priority with background-activity-start rights;
- per AOSP code, shortcut-host status, i.e. `LauncherApps` access to every app's shortcuts, which otherwise only the default launcher has.

Everything "always-listening" is closed to non-preinstalled apps: hotword, DSP keyphrases and visual query detection are `@SystemApi` and need `MANAGE_HOTWORD_DETECTION` (internal|preinstalled). So are calling other apps' AppFunctions (only system assistants get `EXECUTE_APP_FUNCTIONS`) and App Actions (Google Assistant only, and Assistant is being retired). Usable with friction on stock Android:
- NotificationListener and AccessibilityService. Restricted settings since Android 13, and Enhanced Confirmation Mode (ECM) since 15. Android 15 hides OTP notifications from untrusted listeners. Under Android 17 Advanced Protection, accessibility services that are not tools are blocked.
- RecognitionService and voice IME.
- CallScreeningService (ROLE_CALL_SCREENING; not ECM-protected).
- PROCESS_TEXT and share targets.

### Cited Findings

#### A. ROLE_ASSISTANT, ACTION_ASSIST and VoiceInteractionService (VIS)
- Two ways to qualify for `android.app.role.ASSISTANT` (AOSP `AssistantRoleBehavior`):
  - a VIS whose service permission is `BIND_VOICE_INTERACTION` and whose `android.voice_interaction` XML declares `sessionService`, `recognitionService` and `supportsAssist="true"`; or
  - any exported activity that resolves `Intent.ACTION_ASSIST` with `MATCH_DEFAULT_ONLY`.

  The code has no system-app requirement for either path. — [AssistantRoleBehavior.java (AOSP main)](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/role-controller/java/com/android/role/controller/behavior/AssistantRoleBehavior.java)
- Role definition attributes: `exclusive="true"`, `requestable="false"`, `showNone="true"`, `fallBackToDefaultHolder="true"`, `defaultHolders="config_defaultAssistant"`. Because it is not requestable, an app cannot pop the RoleManager request dialog for it; the user must choose it in Settings. — [roles.xml (AOSP main)](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml)
- The ASSISTANT role grants its holder (activity-based or VIS-based) these permissions:
  - the "sms" permission set: SEND_SMS, RECEIVE_SMS, READ_SMS, RECEIVE_WAP_PUSH, RECEIVE_MMS, READ_CELL_BROADCASTS;
  - READ_CALL_LOG and ACCESS_BLOBS_ACROSS_USERS;
  - READ_ASSISTANT_APP_SEARCH_DATA and SUBSCRIBE_TO_KEYGUARD_LOCKED_STATE (both minSdk 33);
  - EXECUTE_APP_ACTION (34);
  - MANAGE_CONTENT_SUGGESTIONS and EMBED_ANY_APP_IN_UNTRUSTED_MODE (35);
  - the app-op permission SYSTEM_ALERT_WINDOW.

  `Role.grantAsUser()` grants the role's permissions and app-op permissions to the holder. — [roles.xml](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml); [Role.java](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/role-controller/java/com/android/role/controller/model/Role.java)
- Protection levels of those role-only permissions (so they can be granted to a third-party holder only through the role) — [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml):
  - SUBSCRIBE_TO_KEYGUARD_LOCKED_STATE: `signature|module|role`
  - EXECUTE_APP_ACTION: `internal|role`
  - READ_ASSISTANT_APP_SEARCH_DATA: `internal|role`
  - MANAGE_CONTENT_SUGGESTIONS: `signature|role`
  - EMBED_ANY_APP_IN_UNTRUSTED_MODE: `internal|role`
- `AssistantRoleBehavior.grantAsUser()` adds `EXECUTE_APP_FUNCTIONS` only if the holder is a system package: "Permissions to be granted if the application fulfilling the assistant role is also a system or preinstalled app." — [AssistantRoleBehavior.java](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/role-controller/java/com/android/role/controller/behavior/AssistantRoleBehavior.java)
- What VoiceInteractionManagerService does with the role holder:
  - If the holder has a VIS, it writes `Settings.Secure.ASSISTANT` and `VOICE_INTERACTION_SERVICE` to it.
  - If that VIS has no RecognitionService, it logs "The RecognitionService must be set to avoid boot loop on earlier platform version..." and leaves the component empty.
  - If no VIS is found, it sets the package's ACTION_ASSIST activity as `ASSISTANT` and writes "" to `VOICE_INTERACTION_SERVICE`.

  — [VoiceInteractionManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerService.java)
- The VIS meta-data parser fails with "No sessionService specified", "No recognitionService specified", or "Service does not require permission ..." (BIND_VOICE_INTERACTION). — [VoiceInteractionServiceInfo.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/service/voice/VoiceInteractionServiceInfo.java)
- Public VIS reference: [VoiceInteractionService reference](https://developer.android.com/reference/android/service/voice/VoiceInteractionService)
  - Action `android.service.voice.VoiceInteractionService`; the service must require BIND_VOICE_INTERACTION; meta-data `android.voice_interaction` points to a `<voice-interaction-service>` XML.
  - "The current VoiceInteractionService that has been selected by the user is kept always running by the system". "Because this service is always running, it should be kept as lightweight as possible." Heavy work and UI belong in the VoiceInteractionSessionService, "and that service should run in a separate process from this one."
  - `onLaunchVoiceAssistFromKeyguard()` is called only if `supportsLaunchVoiceAssistFromKeyguard` is set, and "must start an activity using FLAG_SHOW_WHEN_LOCKED".
  - Public methods include `showSession(Bundle,int)`, `setDisabledShowContext`, `setUiHints`, `setInvocationEffectEnabled`, `onGetSupportedVoiceActions`, `onPrepareToShowSession`, `onShowSessionFailed` and `isActiveService`.
- API-level additions to the voice classes:
  - API 29 (VoiceInteractionSession): `onHandleAssist(AssistState)`, `requestDirectActions`, `performDirectAction`, `onDirectActionsInvalidated`, and `SHOW_SOURCE_PUSH_TO_TALK` / `SHOW_SOURCE_NOTIFICATION` / `SHOW_SOURCE_AUTOMOTIVE_SYSTEM_UI`. The old `onHandleAssist(Bundle, AssistStructure, AssistContent)` was deprecated. — [API 29 diff](https://developer.android.com/sdk/api_diff/29/changes/android.service.voice.VoiceInteractionSession)
  - API 34 (VoiceInteractionService): `onPrepareToShowSession(Bundle,int)` and `onShowSessionFailed(Bundle)`. — [API 34 diff](https://developer.android.com/sdk/api_diff/34/changes/android.service.voice.VoiceInteractionService)
  - API 35 (VoiceInteractionSession): `KEY_FOREGROUND_ACTIVITIES`. — [API 35 diff](https://developer.android.com/sdk/api_diff/35/changes/android.service.voice.VoiceInteractionSession)
- `onHandleAssist(AssistState)` details — [VoiceInteractionSession.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/service/voice/VoiceInteractionSession.java):
  - It is called once for each visible activity, with an index and count; `AssistState.isFocused()` marks the focused one.
  - Without `SHOW_WITH_ASSIST`, the state carries only the `ActivityId`.
  - `getAssistStructure()` returns null if writing the structure failed.
  - `onLockscreenShown()` and `onCloseSystemDialogs()` call `hide()` by default.
- When the system shows a session, it strips `SHOW_WITH_ASSIST` if `Settings.Secure.ASSIST_STRUCTURE_ENABLED == 0` and `SHOW_WITH_SCREENSHOT` if `ASSIST_SCREENSHOT_ENABLED == 0`. It also fetches data only if `ActivityTaskManager.isAssistDataAllowed()`. — [VoiceInteractionSessionConnection.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionSessionConnection.java)
- Invocation path in AOSP:
  - PhoneWindowManager: power long-press set to `LONG_PRESS_POWER_ASSISTANT` calls `launchAssistAction(... INVOCATION_TYPE_POWER_BUTTON_LONG_PRESS)`; `LONG_PRESS_HOME_ASSIST` uses `INVOCATION_TYPE_HOME_BUTTON_LONG_PRESS`; `KEYCODE_VOICE_ASSIST` launches `Intent.ACTION_VOICE_ASSIST`, through `dismissKeyguardToLaunch` when locked.
  - SystemUI `AssistManager.startAssist()` calls `showSessionForActiveService` if the assistant component is the voice interactor, and otherwise `startAssistActivity()`.

  So power and home long-press reach both VIS-based and activity-based assistants. — [PhoneWindowManager.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/policy/PhoneWindowManager.java); [AssistManager.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/assist/AssistManager.java)
- Activity-based assistants also get some context:
  1. SystemUI reads `ASSIST_STRUCTURE_ENABLED` and calls `SearchManager.getAssistIntent(structureEnabled)`.
  2. With context requested, `ActivityTaskManagerService.getAssistContextExtras()` puts `Intent.EXTRA_ASSIST_PACKAGE` and `EXTRA_ASSIST_UID` of the top activity into the ACTION_ASSIST intent.
  3. It also adds `EXTRA_ASSIST_CONTEXT`, the bundle the foreground app returns.

  — [AssistManager.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/assist/AssistManager.java); [SearchManager.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/app/SearchManager.java); [ActivityTaskManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/wm/ActivityTaskManagerService.java)
- The while-in-use (WIU) exemptions for microphone, camera and location foreground services include "The service starts by an app which provides the `VoiceInteractionService`". — [FGS background-start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- The Android 17 background-audio guide likewise says FGS get WIU when started "by system bindings representing an elevated foreground state to perform dedicated functionality (such as for a VoiceInteractionService)". — [Background audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio)
- How the system binds a VIS-based assistant (AOSP main):
  - `VoiceInteractionManagerServiceImpl.startLocked()` binds the active VIS with `BIND_AUTO_CREATE | BIND_FOREGROUND_SERVICE | BIND_INCLUDE_CAPABILITIES | BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS`.
  - `VoiceInteractionSessionConnection` binds the session service with `BIND_AUTO_CREATE | BIND_WAIVE_PRIORITY | BIND_ALLOW_OOM_MANAGEMENT | BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS`. While a session is shown, it adds a second binding with `BIND_TREAT_LIKE_ACTIVITY | BIND_SCHEDULE_LIKE_TOP_APP | BIND_TREAT_LIKE_VISIBLE_FOREGROUND_SERVICE | BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS`.
  - The BAL process check allows a process holding a background-start token ("Allow if the flag was explicitly set" → "process allowed by token").

  — [VoiceInteractionManagerServiceImpl.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerServiceImpl.java); [VoiceInteractionSessionConnection.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionSessionConnection.java); [BackgroundLaunchProcessController.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/wm/BackgroundLaunchProcessController.java)
- When `VOICE_INTERACTION_SERVICE` resolves to a real component, `VoiceInteractionManagerService.switchImplementationIfNeededNoTracingLocked()` calls `mShortcutServiceInternal.setShortcutHostPackage(TAG, <VIS package>, user)`, and clears it with `null` otherwise. Section D covers what this unlocks. An activity-only assistant leaves `VOICE_INTERACTION_SERVICE` empty, so it never becomes a shortcut host. — [VoiceInteractionManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerService.java)
- AOSP's voice-assistant guide (automotive) — [AOSP voice interaction app development](https://source.android.com/docs/automotive/voice/voice_interaction_guide/app_development):
  - "all VIAs are also voice recognizer services": a RecognitionService with RECORD_AUDIO and `android.speech` meta-data is required.
  - Recommends `USAGE_ASSISTANT` / `CONTENT_TYPE_SPEECH` audio attributes and `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` while recognizing.
  - It calls BIND_VOICE_INTERACTION a "system signature" permission. That permission only restricts who may *bind* the service (the system); the AOSP role code above accepts third-party VIS packages.
- Context: Google Assistant is being replaced by Gemini on Android phones, with a shutdown phase reported from September 2026 (secondary sources). — [9to5Google, 2026-09-28](https://www.9to5google.com/2026/09/28/google-assistant-gemini-android/); [Android Headlines, 2026-09](https://www.androidheadlines.com/2026/09/google-assistant-killed-android-gemini.html)

#### B. Hotword, DSP keyphrase and visual-query detection (system only)
- Every detector factory on `VoiceInteractionService` is `@SystemApi` with `@RequiresPermission(MANAGE_HOTWORD_DETECTION)`: `createAlwaysOnHotwordDetector`, `createHotwordDetector` and `createVisualQueryDetector`; several overloads are also `@Deprecated`. — [VoiceInteractionService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/service/voice/VoiceInteractionService.java)
- Protection levels of the related permissions — [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml); [roles.xml](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml):
  - `MANAGE_HOTWORD_DETECTION`: `internal|preinstalled`
  - `BIND_HOTWORD_DETECTION_SERVICE` and `BIND_VISUAL_QUERY_DETECTION_SERVICE`: `signature`
  - `MANAGE_VOICE_KEYPHRASES`: `signature|privileged`
  - `CAPTURE_AUDIO_HOTWORD`: `signature|privileged|role`, granted only through the `SYSTEM_AMBIENT_AUDIO_INTELLIGENCE` role
- AOSP's guide says software hotword needs `MediaRecorder.AudioSource.HOTWORD` and `CAPTURE_AUDIO_HOTWORD`: "Both these constants are @hide and available only to bundled apps." — [AOSP voice interaction app development](https://source.android.com/docs/automotive/voice/voice_interaction_guide/app_development)

#### C. AppFunctions (Android 16+)
- From the AppFunctions overview — [AppFunctions overview](https://developer.android.com/ai/appfunctions):
  - AppFunctions is "an Android platform API with an accompanying Jetpack library to simplify Android MCP integration", "available on devices running Android 16 or higher".
  - "Callers must have the `EXECUTE_APP_FUNCTIONS` permission to discover and execute AppFunctions".
  - FAQ: "An app can call AppFunctions declared inside its own package. Discovering and calling other apps' AppFunctions requires the privileged EXECUTE_APP_FUNCTIONS permission, which Android grants only to authorized system assistants."
  - Gemini integration goes through the "Connected Apps Platform developer preview". Testing uses `adb shell cmd app_function list-app-functions`.
  - The page still carries an "Experimental ... subject to change" banner.
- Jetpack `androidx.appfunctions` — [androidx.appfunctions releases](https://developer.android.com/jetpack/androidx/releases/appfunctions):
  - 1.0.0 stable on 2026-11-18; 1.1.0-alpha01 on 2026-12-02 (adds `@AppFunctionBehaviorHints` and an `executeAppFunction` overload taking `AppInteractionSession`).
  - Artifacts: `appfunctions`, `appfunctions-compiler` (KSP), `appfunctions-testing` and `appfunctions-evaluation`.
  - `@AppFunction` was renamed `@AppFunctionDeclaration` in alpha13 (Oct 2026). Since alpha10 functions must live inside an `AppFunctionService` annotated `@AppFunctionServiceEntryPoint`.
  - Since alpha08 the libraries emit Java 11 bytecode. alpha03 noted "AppFunctionManagerCompat only supports U+ devices".
- Permission levels: `EXECUTE_APP_FUNCTIONS` and `EXECUTE_APP_FUNCTIONS_TRUSTED` are `internal|role`; `BIND_APP_FUNCTION_SERVICE` is `signature`. In AOSP `roles.xml` the only role granting EXECUTE_APP_FUNCTIONS is the shell/system role block (for adb testing). The assistant role adds it only for system packages (see A). — [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml); [roles.xml](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml)
- Conflict note: the overview still says "experimental preview", while the Jetpack library reached 1.0.0 stable on 2026-11-18. — [overview](https://developer.android.com/ai/appfunctions) vs. [releases](https://developer.android.com/jetpack/androidx/releases/appfunctions)

#### D. App Actions, ShortcutManager, LauncherApps, legacy ACTION_CREATE_SHORTCUT
- App Actions are declared in `res/xml/shortcuts.xml` capabilities using built-in intents (BIIs). Static shortcuts are ingested by Assistant when you upload a release to the Play Console. — [Create shortcuts.xml](https://developer.android.com/guide/app-actions/action-schema)
- A developer forum post (anecdotal) reports that the app's Google Assistant voice shortcuts are "gone" under Gemini and that "Gemini doesn't recognize them". — [Google AI forum thread](https://discuss.ai.google.dev/t/how-to-invoke-custom-dynamic-shortcuts-and-app-functions-with-gemini/103215)
- Querying or launching other apps' shortcuts through `LauncherApps` needs "host permission". `LauncherAppsService.ensureShortcutPermission()` throws "Caller can't access shortcut information" unless `hasShortcutHostPermission()` is true. It guards `getShortcuts`, `getShortcutsAsync`, `registerShortcutChangeCallback`, the shortcut-icon getters and `startShortcut`. `ShortcutService.hasShortcutHostPermission()` is true for:
  - callers holding `ACCESS_SHORTCUTS` (`signature|role|recents`, granted in AOSP only to the `SYSTEM_UI_INTELLIGENCE` role);
  - any registered shortcut "host package" (`canSeeAnyPinnedShortcut` → `ShortcutNonPersistentUser.hasHostPackage()`). VoiceInteractionManagerService registers the active VIS package as one (see A). Host packages also see shortcuts pinned by any launcher (`FLAG_MATCH_PINNED_BY_ANY_LAUNCHER`);
  - otherwise, only the current default launcher.

  — [LauncherAppsService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/LauncherAppsService.java); [ShortcutService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/ShortcutService.java); [ShortcutNonPersistentUser.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/ShortcutNonPersistentUser.java); [VoiceInteractionManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerService.java); [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml); [roles.xml](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml)
- Modern apps answer the legacy ACTION_CREATE_SHORTCUT flow with `ShortcutManager.createShortcutResultIntent()`. That creates a `PinItemRequest` bound to the default launcher's UID: `isCallerValid()` = "caller is same as the default launcher app when this request object was created". A non-launcher (an assistant) therefore cannot accept it, and only apps that still return the old `EXTRA_SHORTCUT_INTENT` work. — [ShortcutRequestPinProcessor.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/ShortcutRequestPinProcessor.java)
- Any app can publish its own static, dynamic and pinned shortcuts through `ShortcutManager`. (Reference page, not re-fetched this session.) — [ShortcutManager reference](https://developer.android.com/reference/android/content/pm/ShortcutManager)

#### E. PROCESS_TEXT, share targets, Slices
- `Intent.ACTION_PROCESS_TEXT` (API 23) puts an app's activity in the text-selection menu. It receives `EXTRA_PROCESS_TEXT` and `EXTRA_PROCESS_TEXT_READONLY`, and may return replacement text. (Reference page, not re-fetched this session.) — [Intent reference](https://developer.android.com/reference/android/content/Intent#ACTION_PROCESS_TEXT)
- An activity becomes a share target with `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intent filters (e.g., `text/plain`). Direct Share targets are sharing shortcuts. Since Android 10 the Sharesheet uses only the `<application>` icon. — [Receive simple data from other apps](https://developer.android.com/training/sharing/receive)
- Android 17 warns that "Starting in Android 18", URI permissions for ACTION_SEND, ACTION_SEND_MULTIPLE and ACTION_IMAGE_CAPTURE will no longer be granted automatically; senders must add `FLAG_GRANT_READ_URI_PERMISSION`. — [Android 17 behavior changes (all apps)](https://developer.android.com/about/versions/17/behavior-changes-all)
- androidx.slice was last updated on 2021-01-13 (1.1.0-alpha02); no stable 1.1. — [Slice releases](https://developer.android.com/jetpack/androidx/releases/slice)

#### F. NotificationListenerService (NLS), restricted settings, ECM, sensitive-notification redaction
- Restricted settings (Android 13+): sideloaded apps cannot simply be enabled as Accessibility or Notification Listener services. The user must first trigger the block, then open App info → "Allow restricted settings". — [Google support: restricted settings](https://support.google.com/android/answer/12623953)
- Android 15 extended the protection to more settings and roles. The Android 15 CDD mandates restricted settings on by default. Android 15 also added "Enhanced Confirmation Mode" (ECM). — [9to5Google, 2024-09-12](https://9to5google.com/2024/09/12/android-15-sideloaded-apps-restrictions/); [Android Authority (ECM)](https://www.androidauthority.com/android-15-enhanced-confirmation-mode-3436697)
- ECM in AOSP (`EnhancedConfirmationService`) — [EnhancedConfirmationService.java](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/service/java/com/android/ecm/EnhancedConfirmationService.java):
  - `PROTECTED_SETTINGS`: SEND_SMS, RECEIVE_SMS, READ_SMS, RECEIVE_MMS, RECEIVE_WAP_PUSH, READ_CELL_BROADCASTS (and the SMS permission group); BIND_DEVICE_ADMIN; app-ops BIND_ACCESSIBILITY_SERVICE, ACCESS_NOTIFICATIONS, SYSTEM_ALERT_WINDOW, GET_USAGE_STATS and LOADER_USAGE_STATS; roles ROLE_DIALER and ROLE_SMS.
  - Behind a flag, REQUEST_INSTALL_PACKAGES is also restricted during untrusted calls.
  - A package is "guarded" if its install source is `PACKAGE_SOURCE_LOCAL_FILE` or `PACKAGE_SOURCE_DOWNLOADED_FILE`, or if it came from an installer that is neither preinstalled nor allowlisted (when an allowlist is configured).
  - Preinstalled and allowlisted packages are exempt; leanback and automotive devices are excluded.
  - ROLE_CALL_SCREENING and ROLE_ASSISTANT are **not** in the list ("TODO: Add role selections as protected settings").
- Android 15 hides OTP-style notifications from untrusted listeners — [KDE bug 495146](https://bugs.kde.org/show_bug.cgi?id=495146); [Android Authority](https://androidauthority.com/android-15-two-factor-authentication-codes-3492585); [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml); [roles.xml](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml); [NotificationListenerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/service/notification/NotificationListenerService.java):
  - KDE Connect on Android 15 receives "Sensitive notification content hidden".
  - The gate is `RECEIVE_SENSITIVE_NOTIFICATIONS` (`signature|role`), granted (minSdk 35) only to these roles: HOME, COMPANION_DEVICE_WATCH, COMPANION_DEVICE_COMPUTER, COMPANION_DEVICE_GLASSES, SYSTEM_AUTOMOTIVE_PROJECTION, SYSTEM_NOTIFICATION_INTELLIGENCE and SYSTEM_UI.
  - `Ranking.hasSensitiveContent()` ("e.g. containing an OTP") is `@SystemApi`.
- Android 16 also redacts OTP notifications on the lock screen. — [Android Authority](https://www.androidauthority.com/android-16-sensitive-notifications-lock-screen-3501564)
- Android 17 SMS OTP protection — [Android 17 (all apps)](https://developer.android.com/about/versions/17/behavior-changes-all); [Android 17 (targeting 37)](https://developer.android.com/about/versions/17/behavior-changes-17):
  - For all apps, WebOTP-format SMS are withheld for 3 hours from any app that is not the verified recipient: the SMS_RECEIVED broadcast is held back and SMS provider queries are filtered.
  - For apps targeting 37, standard OTP SMS are withheld for 3 hours too.
  - Exempt: "the default SMS assistant app, connected device companion apps, etc.".
- `MediaSessionManager.getActiveSessions()` requires `MEDIA_CONTENT_CONTROL` (`signature|privileged`) or an enabled notification listener component. — [MediaSessionManager reference](https://developer.android.com/reference/android/media/session/MediaSessionManager) (not re-fetched); [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml)

#### G. AccessibilityService
- Global actions defined in AOSP main, with values:
  - BACK=1, HOME=2, RECENTS=3, NOTIFICATIONS=4, QUICK_SETTINGS=5, POWER_DIALOG=6, TOGGLE_SPLIT_SCREEN=7, LOCK_SCREEN=8, TAKE_SCREENSHOT=9
  - KEYCODE_HEADSETHOOK=10, ACCESSIBILITY_BUTTON=11, ACCESSIBILITY_BUTTON_CHOOSER=12, ACCESSIBILITY_SHORTCUT=13, ACCESSIBILITY_ALL_APPS=14, DISMISS_NOTIFICATION_SHADE=15
  - DPAD_UP/DOWN/LEFT/RIGHT/CENTER=16-20, MENU=21, MEDIA_PLAY_PAUSE=22

  `takeScreenshot(displayId, …)` and `takeScreenshotOfWindow(…)` exist, rate-limited by `ACCESSIBILITY_TAKE_SCREENSHOT_REQUEST_INTERVAL_TIMES_MS = 333`. — [AccessibilityService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/accessibilityservice/AccessibilityService.java)
- Android 16 lets apps mark views `accessibilityDataSensitive`. "any app requesting accessibility permission that hasn't explicitly declared itself as a legitimate accessibility tool (isAccessibilityTool=true) is denied access to that view". Views using `setFilterTouchesWhenObscured(true)` are treated as sensitive automatically. "If an app is not an accessibility tool but ... sets isAccessibilityTool=true, Play will reject it and Google Play Protect will block it on user devices." — [Android Developers Blog, 2025-12-11](https://developer.android.com/blog/posts/enhancing-android-security-stop-malware-from-snooping-on-your-app-data)
- Android 17 Advanced Protection Mode:
  - Accessibility services not flagged `isAccessibilityTool` lose the permission, including grants they already hold. Users cannot grant it while the mode is on.
  - First seen in Beta 2 (March 2026) and later reported as part of the 17.2 release. Beta coverage described a "Restricted by Advanced Protection Program" message, so final behavior may differ from the beta.
  - Bitdefender documents features that are lost under it. — [Android Authority](https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860); [The Hacker News, 2026-03](https://thehackernews.com/2026/03/android-17-blocks-non-accessibility.html); [Malwarebytes](https://www.malwarebytes.com/blog/mobile/2026/03/google-cracks-down-on-android-apps-abusing-accessibility); [Bitdefender support](https://www.bitdefender.com/consumer/support/answer/133496/)
- Android 16 deprecates `announceForAccessibility` / `TYPE_ANNOUNCEMENT`. — [Android 16 behavior changes (all apps)](https://developer.android.com/about/versions/16/behavior-changes-all)
- The current background-activity-launch page lists these exceptions, among others: a visible window; current IME; a PendingIntent sent by the system; a user-granted SYSTEM_ALERT_WINDOW; "The app is bound by a service that has been granted permission to start background activities". It no longer enumerates the system-bound service types. — [Background activity starts](https://developer.android.com/guide/components/activities/background-starts)

#### H. RecognitionService and voice IME (exposing offline ASR to other apps)
- `<recognition-service>` meta-data accepts `settingsActivity` and `selectableAsDefault` ("Flag indicating whether a recognition service can be selected as default. The default value of this flag is true."). — [attrs.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/res/values/attrs.xml)
- The system default recognizer is `Settings.Secure.VOICE_RECOGNITION_SERVICE`. When it is unset, VIMS picks the package in `config_systemSpeechRecognizer`, otherwise the first `selectableAsDefault` service. — [VoiceInteractionManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerService.java)
- Only "privileged" recognizers get `BIND_INCLUDE_CAPABILITIES | BIND_FOREGROUND_SERVICE`, i.e. microphone while-in-use carried over from the foreground client. Privileged means the default recognizer, the on-device recognizer, or a preinstalled app ("Only certain privileged recognition service can obtain process capabilities from persistent process to hold while-in-use permission in the background"). Other recognizers are bound with `BIND_AUTO_CREATE` only. — [SpeechRecognitionManagerServiceImpl.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/speech/SpeechRecognitionManagerServiceImpl.java); [RemoteSpeechRecognitionService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/speech/RemoteSpeechRecognitionService.java)
- The current input method may start foreground services from the background ("Your app is the device's current input method") and is a background-activity-launch exception. — [FGS restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start); [Background activity starts](https://developer.android.com/guide/components/activities/background-starts)

#### I. Telephony and headset invocation
- CallScreeningService — [CallScreeningService reference](https://developer.android.com/reference/android/telecom/CallScreeningService):
  - Implemented by the default dialer "or a third party app". Telecom binds to the app holding `RoleManager.ROLE_CALL_SCREENING`; request it with `createRequestRoleIntent(ROLE_CALL_SCREENING)`.
  - Telecom binds "when incoming calls are received (prior to ringing) and when outgoing calls are placed".
  - "Only calls where the handle scheme is PhoneAccount.SCHEME_TEL are passed". "only calls which are not in the user's contacts are passed for screening, unless the CallScreeningService has been granted READ_CONTACTS".
  - Restricted, unknown, unavailable and payphone presentations are not provided.
  - The service must call `respondToCall()` within 5 seconds, "even if it is primarily performing caller ID operations". "the user's device will not begin ringing until the response is received (or the timeout is hit)".
  - Caller-ID apps "should launch an activity to show the caller ID information from onScreenCall".
- CallResponse options in AOSP — [CallScreeningService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/telecomm/java/android/telecom/CallScreeningService.java):
  - Available: `setDisallowCall`, `setRejectCall`, `setSilenceCall` (no ringtone, call still shown) and `setSkipNotification`.
  - `setSkipCallLog`: "Only the carrier and system call screening apps can use this parameter".
  - `setShouldScreenCallViaAudioProcessing` is `@hide`, needs `CAPTURE_AUDIO_OUTPUT`, and is "only honored if the CallScreeningService shares the same uid as the system dialer app".
- InCallService — [InCallService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/telecomm/java/android/telecom/InCallService.java); [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml); [EnhancedConfirmationService.java](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/service/java/com/android/ecm/EnhancedConfirmationService.java):
  - The UI InCallService requires the app to fill ROLE_DIALER, with meta-data `android.telecom.IN_CALL_SERVICE_UI` / `IN_CALL_SERVICE_RINGING`.
  - The non-dialer path is only for companion apps: declare `MANAGE_ONGOING_CALLS` (`signature|appop`) and associate a wearable through CompanionDeviceManager.
  - ROLE_DIALER is an ECM-protected setting for sideloaded apps.
- `TelecomManager.acceptRingingCall()` needs `ANSWER_PHONE_CALLS` (`dangerous|runtime`). `endCall()` needs ANSWER_PHONE_CALLS or MODIFY_PHONE_STATE. Both are `@Deprecated`: "Companion apps for wearable devices should use the InCallService API instead. Apps performing call screening should use the CallScreeningService API instead." — [TelecomManager.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/telecomm/java/android/telecom/TelecomManager.java)
- Headset invocation:
  - Bluetooth HFP voice-recognition activation starts `Intent.ACTION_VOICE_COMMAND` with FLAG_ACTIVITY_NEW_TASK.
  - A headset-hook long-press (`MediaSessionService.startVoiceInput`) starts `RecognizerIntent.ACTION_WEB_SEARCH` when the device is unlocked with the screen on; otherwise it starts `ACTION_VOICE_SEARCH_HANDS_FREE`, with `EXTRA_SECURE` set when the device is securely locked.

  — [HeadsetSystemInterface.java](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/main/android/app/src/com/android/bluetooth/hfp/HeadsetSystemInterface.java); [MediaSessionService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/media/MediaSessionService.java)

#### J. Platform constraints (Android 14-17) and distribution
- Foreground services (FGS) and while-in-use (WIU) permissions — [FGS restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start):
  - On Android 14+, an FGS that needs a while-in-use permission (e.g., microphone) must be started while the app has a visible activity. Otherwise "your app gets the exception as soon as it tries to create the foreground service", unless an exemption applies.
  - WIU exemptions: started by a system component; by widget interaction; by notification interaction; by a PendingIntent from a visible app; by a device-owner DPC; by the app providing the VoiceInteractionService; by an app with START_ACTIVITIES_FROM_BACKGROUND.
  - General background-start exemptions also include: current IME; exact alarms; user action on a widget or notification; battery-optimization exemption; and SYSTEM_ALERT_WINDOW plus "a visible overlay window" (target 35).
- `START_ACTIVITIES_FROM_BACKGROUND` is `signature|privileged|vendorPrivileged|oem|verifier|role`. — [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml)
- Since Android 14, BOOT_COMPLETED receivers may not launch `microphone` FGS. Android 15 adds dataSync, camera, mediaPlayback, phoneCall and mediaProjection for apps targeting 35. — [Android 15 behavior changes (targeting 35)](https://developer.android.com/about/versions/15/behavior-changes-15)
- Background activity launch (BAL): senders targeting 34+ must opt in when sending PendingIntents (`MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE` added in SDK 36). Creators targeting 35+ must opt in. Android 17 extends this to `IntentSender.sendIntent()` and adds an opt-in task-hijacking protection (`allowCrossUidActivitySwitchFromBelow`), which "may break" integrations with assistants that launch on top. — [Background activity starts](https://developer.android.com/guide/components/activities/background-starts); [Android 17 (targeting 37)](https://developer.android.com/about/versions/17/behavior-changes-17)
- Full-screen intents — [AOSP FSI limits](https://source.android.com/docs/core/permissions/fsi-limits); [core AndroidManifest.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml):
  - `USE_FULL_SCREEN_INTENT` is `normal|appop`, and is enabled by default for all apps installed on Android 14.
  - The Play Store revokes it at install for apps without calling or alarm features.
  - Apps check `NotificationManager.canUseFullScreenIntent()`; users can revoke it under Special app access.
- Android 17 background audio hardening — [Background audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio):
  - All apps: playback, audio focus and volume APIs need a visible activity or a non-`SHORT_SERVICE` FGS.
  - Apps targeting 37 in the background need an FGS **with WIU**. This is waived for apps with the exact-alarm permission using `USAGE_ALARM` streams.
  - Failures are silent; audio focus requests return `AUDIOFOCUS_REQUEST_FAILED`.
- UI and target-SDK changes — [Android 16 (targeting 36)](https://developer.android.com/about/versions/16/behavior-changes-16); [Android 16 (all apps)](https://developer.android.com/about/versions/16/behavior-changes-all); [Android 17 (targeting 37)](https://developer.android.com/about/versions/17/behavior-changes-17):
  - Edge-to-edge is enforced for target 35; for target 36 `windowOptOutEdgeToEdgeEnforcement` is deprecated and disabled.
  - Predictive back for target 36: `onBackPressed` is not called and `KEYCODE_BACK` is not dispatched; temporary opt-out is `android:enableOnBackInvokedCallback="false"`. Android 16 also brings predictive back to 3-button navigation.
  - Target 36 ignores orientation, resizability and aspect-ratio restrictions on screens with smallest width ≥600dp; the opt-out is removed for target 37.
- Other Android 16 changes — [Android 16 (all apps)](https://developer.android.com/about/versions/16/behavior-changes-all); [Android 16 (targeting 36)](https://developer.android.com/about/versions/16/behavior-changes-16):
  - Intent-redirection hardening for all apps, with opt-out `Intent.removeLaunchSecurityProtection()`.
  - Opt-in strict intent matching (`android:intentMatchingFlags="enforceIntentFilter"`).
  - JobScheduler runtime quotas now also apply to jobs that start while the app is visible and keep running after it becomes invisible, and to jobs running concurrently with an FGS.
  - Local Network Protection is opt-in in 16; Android 17 makes `ACCESS_LOCAL_NETWORK` mandatory for target 37.
- Other Android 17 changes (API 37; its docs already mention 17 QPR1/QPR2):
  - App memory limits based on total RAM (exit reason `REASON_MEMORY_LIMITER` from 37.2).
  - For target 37: files loaded with `System.load()` must be read-only ("Safer Native DCL"); `setContentCaptureEnabled(false)` no longer disables Content Capture (use FLAG_SECURE); certificate transparency (CT) on by default.

  — [Android 17 (all apps)](https://developer.android.com/about/versions/17/behavior-changes-all); [Android 17 (targeting 37)](https://developer.android.com/about/versions/17/behavior-changes-17)
- 16 KB page size — [16 KB page sizes guide](https://developer.android.com/guide/practices/page-sizes); [Android 16 (all apps)](https://developer.android.com/about/versions/16/behavior-changes-all):
  - Play: apps targeting 35+ must support 16 KB on 64-bit devices; "Starting February 1, 2027" non-compliant updates are blocked.
  - Build: AGP ≥8.5.1 with uncompressed, 16 KB zip-aligned libraries; NDK r28+ aligns by default (r27 and lower need `-Wl,-z,max-page-size=16384`); prebuilt libraries must be rebuilt; check RELRO alignment too.
  - Verify with `zipalign -c -P 16 -v 4` or `check_elf_alignment.sh`.
  - Android 16 runs 4 KB-aligned apps in a "page size compat mode" with a warning dialog. `android:pageSizeCompat` suppresses the dialog. Android 17 adds a `fatal` adb option.
  - The developer option to boot in 16 KB mode exists on Pixel 8/8a/9/9a.
- ONNX Runtime and 16 KB: PR #24947 ("Fix libonnxruntime4j_jni.so 16KB page size compatibility on Android ARM64", merged 2025-06-04) adds `-Wl,-z,max-page-size=16384` to MODULE linker flags. It says `libonnxruntime.so` "was already compatible" and that the Java JNI library was not. — [onnxruntime PR #24947](https://github.com/microsoft/onnxruntime/pull/24947)
- The v1.23.0 release notes do not mention 16 KB. — [onnxruntime v1.23.0 release](https://github.com/microsoft/onnxruntime/releases/tag/v1.23.0)
- Developer verification for sideloading (Android Developers Blog, 2026-03-19) — [Android developer verification blog](https://android-developers.googleblog.com/2026/03/android-developer-verification.html):
  - An "advanced flow" lets power users install unverified apps. They enable developer mode, pass a check confirming no one is pressuring them to turn off security, restart, wait one day, and re-authenticate with biometrics or PIN. Then they allow installs for 7 days or indefinitely; a warning with "Install Anyway" still appears.
  - Free "limited distribution" accounts (no ID, no fee) let a developer share an app with "up to 20 devices".
  - Both were said to arrive in August 2026, "before the new developer verification requirements take effect".

### Inferences
- **Usable by a sideloaded app on stock Android 13-17:**
  - ROLE_ASSISTANT via an ACTION_ASSIST activity (current approach) or via VIS + VoiceInteractionSessionService + RecognitionService (strictly better capabilities).
  - showSession from anywhere in the app; AssistStructure and screenshot (if the user enables "use text from screen" / "use screenshot"; Settings keys `assist_structure_enabled` / `assist_screenshot_enabled`); Direct Actions; launch from the lock screen.
  - With a VIS only: `LauncherApps.getShortcuts()` / `startShortcut()` over all apps' shortcuts, through the shortcut-host registration in AOSP VIMS. Verified in AOSP main code only, not on a device.
  - RecognitionService (system-wide only if chosen as default); voice IME; PROCESS_TEXT and ACTION_SEND; own shortcuts, widget and QS tile.
  - CallScreeningService (ROLE_CALL_SCREENING, plus READ_CONTACTS to see contact calls).
  - NLS and AccessibilityService after "Allow restricted settings". On Android 17 under Advanced Protection, accessibility is blocked unless the service is a genuine `isAccessibilityTool`.
- **Reserved for system / preinstalled / Google:**
  - AlwaysOnHotwordDetector, HotwordDetectionService and VisualQueryDetectionService.
  - Executing other apps' AppFunctions.
  - App Actions/BIIs (Google Assistant, now being retired).
  - LauncherApps access to other apps' shortcuts for an activity-only assistant, and accepting PinItemRequests (default launcher only).
  - MEDIA_CONTENT_CONTROL (use the NLS route instead); RECEIVE_SENSITIVE_NOTIFICATIONS (OTP content); CAPTURE_AUDIO_OUTPUT call-audio screening; `setSkipCallLog`.
- The role grant list implies that holding ROLE_ASSISTANT auto-grants SMS permissions, READ_CALL_LOG and the overlay app-op — even for a sideloaded holder, provided the permissions are declared in the manifest (the role framework normally grants only requested permissions). That could bypass the ECM block on SMS and overlay that a sideloaded app otherwise meets. Not verified on a device; treat as a hypothesis to test.
- A VIS-based assistant inherits the documented "app which provides the VoiceInteractionService" WIU exemption. It could therefore start a `microphone` FGS straight from the accessibility volume long-press or a tile, without bringing an activity forward. Per the Android 17 audio guide's VIS example, it should also satisfy Android 17's target-37 "FGS with WIU" requirement for TTS in the background.
- The VIS binding flags suggest three things:
  - `BIND_FOREGROUND_SERVICE` keeps the VIS process alive at foreground-service priority without the app's own FGS or notification.
  - `BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS` lets the VIS and session processes start activities from the background.
  - `BIND_INCLUDE_CAPABILITIES` from system_server may carry while-in-use capabilities (microphone) into the VIS process.

  All three are code-reading inferences to confirm on a device. Google's guidance is still to keep the VIS itself "as lightweight as possible" and do heavy work in a separate session process.
- On the power key, behavior is OEM/Pixel-configurable, but AOSP routes long-press to "the assistant" regardless of type. So no VIS is needed just for invocation; VIS matters for context, background mic, and the lock screen.
- As a sideloaded app, it is not bound by Play's 16 KB deadline. But 16 KB devices run non-aligned apps in compat mode with a dialog (Android 16+), so aligning is still worthwhile. ORT's own fix means an onnxruntime-android AAR built after June 2025 (likely 1.23.0+) should have both libraries aligned; this needs checking on the actual AAR.

### Gaps
- AOSP `main` on googlesource may lag shipped Android 16/17 (AOSP moved to periodic source drops in 2025). Role and ECM details could differ on Pixel/OEM builds, and OEMs (Samsung, Xiaomi) may override power-key and assist behavior.
- I could not verify on a device whether role-granted SMS, call-log and overlay permissions are actually given to a sideloaded (ECM-guarded) assistant, or whether ECM blocks them.
- The VIS shortcut-host behavior (LauncherApps access) and the VIS binding flags come from AOSP `main` source only. I found no developer documentation for either, and no device or OEM confirmation. OEM builds could change them, and Google could change them without notice.
- The exact Settings UI where a user picks the default speech recognizer (`voice_recognition_service`) on Pixel / Android 13-16 is unconfirmed. The AOSP Settings source for the "Voice input" picker could not be fetched; `adb shell settings put secure voice_recognition_service <pkg>/<cls>` is the known fallback.
- "Added in API level" for GLOBAL_ACTION_MENU and GLOBAL_ACTION_MEDIA_PLAY_PAUSE, and for some VIS methods (`setUiHints`, `setInvocationEffectEnabled`), was not verified.
- Whether FLAG_SECURE windows are excluded from AssistStructure (as opposed to the screenshot) was not checked.
- I did not find an official Google developer page documenting OTP redaction for listeners; evidence is AOSP permissions plus third-party reports.
- I found no explicit deprecation notice on the Slice release page; it is simply unmaintained since 2021.
- Developer-verification enforcement dates and countries, and whether ADB installs are affected, are not stated in the March 2026 post. Check developer.android.com/developer-verification.
- The exact-alarm permission rules (USE_EXACT_ALARM vs. SCHEDULE_EXACT_ALARM) were not re-verified this session.
- Whether `TelecomManager.acceptRingingCall()` still works for apps targeting 29+ was not verified.
- The ORT release that first shipped the JNI 16 KB fix is not named in the release notes; inferred as 1.23.0+.

## Q2. How do open-source Android assistants and voice apps integrate with the OS?

### Takeaway
None of the surveyed open-source projects ships a VoiceInteractionService; their manifests do not declare one. They integrate through a few simple entry points:
- an ACTION_ASSIST / VOICE_COMMAND activity (Dicio, Kõnele);
- a RECOGNIZE_SPEECH activity plus a RecognitionService, so other apps get system speech-to-text (Dicio, Kõnele, FUTO, Sayboard, Transcribro);
- a voice-keyboard InputMethodService (Kõnele, FUTO, Sayboard, Transcribro).

Every working RecognitionService they ship declares `foregroundServiceType="microphone"` (FUTO also has a stub `DummyService` without one). Dicio additionally uses a NotificationListener and a wake-word microphone FGS. Licenses vary: Apache-2.0 (Kõnele) and ISC (Transcribro) allow reuse; GPL-3.0 (Dicio, Sayboard) is copyleft; FUTO's "Source First" license is not open source.

### Cited Findings
- **Dicio** (GPL-3.0). Manifest declares:
  - the main activity with `android.intent.action.ASSIST` and `android.intent.action.VOICE_COMMAND` (plus `com.android.systemui.action_assist_icon` meta-data);
  - an activity for `android.speech.action.RECOGNIZE_SPEECH`;
  - an exported `SttService` RecognitionService (`android:permission="android.permission.RECORD_AUDIO"`, `android.speech` meta-data pointing to `@xml/stt_service_metadata`), with microphone FGS type;
  - a `NotifyHandler` NotificationListenerService for a "notify" skill;
  - a `WakeService` (microphone FGS) started from a BOOT_COMPLETED receiver;
  - no `android.service.voice` component.

  — [Dicio AndroidManifest.xml](https://raw.githubusercontent.com/Stypox/dicio-android/master/app/src/main/AndroidManifest.xml); [Dicio LICENSE (GPL-3.0)](https://raw.githubusercontent.com/Stypox/dicio-android/master/LICENSE)
- **Kõnele** (Apache-2.0). Manifest declares:
  - two RecognitionService entries (microphone FGS type) and an IME (`BIND_INPUT_METHOD`, microphone FGS type);
  - activities for RECOGNIZE_SPEECH, WEB_SEARCH, VOICE_COMMAND, ASSIST, SEARCH_LONG_PRESS, VOICE_SEARCH_HANDS_FREE, GET_LANGUAGE_DETAILS (with `android.speech.DETAILS`) and SEND.

  Its README describes a RecognizerIntent panel, a speech keyboard and two SpeechRecognizer implementations. It calls those implementations deprecated and points to a separate "Kõnele service" app; servers are kaldi-gstreamer-server (recommended) and ruby-pocketsphinx-server (marked as not maintained). — [Kõnele AndroidManifest.xml](https://raw.githubusercontent.com/Kaljurand/K6nele/master/app/src/main/AndroidManifest.xml); [Kõnele GitHub page](https://github.com/Kaljurand/K6nele)
- **FUTO Voice Input** ("FUTO Source First License 1.0", not an OSI license): IME (`android.view.InputMethod`), a `WhisperRecognizerService` RecognitionService (microphone FGS type, `recognition_service` meta-data), a stub `DummyService` (RecognitionService action with category TEST), and a RECOGNIZE_SPEECH activity. — [FUTO voice-input AndroidManifest.xml](https://raw.githubusercontent.com/futo-org/voice-input/master/app/src/main/AndroidManifest.xml); [FUTO LICENSE.md](https://raw.githubusercontent.com/futo-org/voice-input/master/LICENSE.md)
- **Sayboard** (GPL-3.0): IME (microphone FGS type), RecognitionService (microphone FGS type), and a separate `specialUse` FGS; declares FOREGROUND_SERVICE_MICROPHONE and FOREGROUND_SERVICE_SPECIAL_USE. — [Sayboard AndroidManifest.xml](https://raw.githubusercontent.com/ElishaAz/Sayboard/master/app/src/main/AndroidManifest.xml); [Sayboard LICENSE.txt](https://raw.githubusercontent.com/ElishaAz/Sayboard/master/LICENSE.txt)
- **Transcribro** (ISC):
  - Manifest: RecognitionService (microphone FGS type, `android.speech` meta-data pointing to `@xml/recognition_service`), IME, and a RECOGNIZE_SPEECH activity.
  - README: "private and on-device speech recognition keyboard and service"; uses whisper.cpp with Silero VAD; other apps can use it explicitly or when it is set as the user-selected speech-to-text app. It "currently only supports English".

  — [Transcribro AndroidManifest.xml](https://raw.githubusercontent.com/soupslurpr/Transcribro/master/app/src/main/AndroidManifest.xml); [Transcribro GitHub page](https://github.com/soupslurpr/Transcribro)
- **OVOS/Mycroft**: no dedicated OpenVoiceOS Android client was found. The closest is `mycroft-aosp`, a companion app that talks to Mycroft-core over its websocket messagebus. — [mycroft-aosp](https://github.com/ddanon/mycroft-aosp); [ovos-core](https://github.com/OpenVoiceOS/ovos-core/)
- System-side reason these apps handle WEB_SEARCH, VOICE_SEARCH_HANDS_FREE and VOICE_COMMAND: AOSP launches those intents from headset-hook long-press and Bluetooth HFP voice activation. — [MediaSessionService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/media/MediaSessionService.java); [HeadsetSystemInterface.java](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/main/android/app/src/com/android/bluetooth/hfp/HeadsetSystemInterface.java)

### Inferences
- Declaring microphone FGS types on every working RecognitionService fits the AOSP rule that non-default, non-preinstalled recognizers do not inherit the client's WIU microphone capability. The services likely go foreground themselves while recording.
- For code reuse in a Java 17 app, Kõnele (Apache-2.0) and Transcribro (ISC) are the license-safe references for RecognitionService and IME structure. Dicio and Sayboard (GPL-3.0) can be studied but not copied into a non-GPL app. FUTO's source-first license should be avoided for code reuse.
- No open-source assistant uses VIS or AssistStructure screen context. That would be a differentiator, but there is little open-source prior art to copy, so the AOSP sources and reference docs would be the guide.

### Gaps
- I did not inspect the Java/Kotlin sources (e.g., whether these RecognitionServices call `startForeground`, or how Dicio handles Android 14/15 BOOT_COMPLETED microphone-FGS restrictions). GitHub API access was unavailable; only raw manifests and pages were read.
- Latest release dates and activity levels for Kõnele, Transcribro, Sayboard and FUTO were not visible in the fetched pages.
- Sayboard's ASR engine was not confirmed in the fetched files.
- I did not fetch the contents of Dicio's `stt_service_metadata.xml` or Transcribro's `recognition_service.xml`, so whether they set `settingsActivity` or `selectableAsDefault` is unknown.

## Q3. What would most improve the app? (prioritized ideas)

### Takeaway
The highest-value change is turning the existing ACTION_ASSIST activity into a full VoiceInteractionService, with a session service and a RecognitionService that wraps the existing offline ASR. That one change brings:
- screen context (AssistStructure and screenshot);
- a session that can be opened programmatically;
- launch from the lock screen;
- the documented background-microphone exemption, which also satisfies Android 17's background-audio rule for TTS;
- a ready-made system-wide Hebrew speech recognizer for other apps;
- per AOSP code, `LauncherApps` access to every installed app's shortcuts, so users could voice-launch them (e.g., a chat or a navigation shortcut);
- per AOSP code, a system binding at foreground-service priority that might replace the "ready" specialUse FGS and its persistent notification (to test on a device).

Next come cheap wins: read EXTRA_ASSIST_PACKAGE now; add PROCESS_TEXT and share targets, handlers for VOICE_COMMAND / VOICE_SEARCH_HANDS_FREE / WEB_SEARCH, and a CallScreeningService that announces callers. Alongside, harden the platform side: 16 KB alignment, onboarding for restricted settings and ECM, readiness for target 36/37, and the developer-verification risk. Skip hotword, AppFunctions calling, App Actions, Slices and LauncherApps.

### Cited Findings
- VIS gives these capabilities:
  - AssistStructure, screenshot and Direct Actions — [API 29 diff](https://developer.android.com/sdk/api_diff/29/changes/android.service.voice.VoiceInteractionSession)
  - `showSession` and keyguard launch — [VIS reference](https://developer.android.com/reference/android/service/voice/VoiceInteractionService)
  - WIU exemption for microphone FGS — [FGS restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
  - VIS-bound FGS counted as WIU for Android 17 audio — [Background audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio)
  - The user-consent gates (`assist_structure_enabled` / `assist_screenshot_enabled`) — [VoiceInteractionSessionConnection.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionSessionConnection.java)
- AOSP registers the active VIS package as a shortcut host, and LauncherApps' shortcut APIs accept host packages. — [VoiceInteractionManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerService.java); [LauncherAppsService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/LauncherAppsService.java); [ShortcutService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/ShortcutService.java)
- The VIS is bound with `BIND_FOREGROUND_SERVICE | BIND_INCLUDE_CAPABILITIES | BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS`, and the session service with `BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS`. — [VoiceInteractionManagerServiceImpl.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionManagerServiceImpl.java); [VoiceInteractionSessionConnection.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/voiceinteraction/java/com/android/server/voiceinteraction/VoiceInteractionSessionConnection.java)
- A RecognitionService is mandatory for VIS role eligibility. — [AssistantRoleBehavior.java](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/role-controller/java/com/android/role/controller/behavior/AssistantRoleBehavior.java); [VoiceInteractionServiceInfo.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/service/voice/VoiceInteractionServiceInfo.java)
- An activity-based assistant already receives `EXTRA_ASSIST_PACKAGE` / `EXTRA_ASSIST_UID` when "use text from screen" is on. — [ActivityTaskManagerService.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/wm/ActivityTaskManagerService.java); [AssistManager.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/assist/AssistManager.java)
- ROLE_CALL_SCREENING is requestable through RoleManager and not ECM-protected. Contacts' calls are screened only with READ_CONTACTS, and there is a 5 s response deadline. — [CallScreeningService reference](https://developer.android.com/reference/android/telecom/CallScreeningService); [EnhancedConfirmationService.java](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/service/java/com/android/ecm/EnhancedConfirmationService.java)
- The Android 17 Advanced Protection accessibility block applies to non-`isAccessibilityTool` services. — [Android Authority](https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860)
- Android 16+ shows a compat-mode dialog for 4 KB-aligned native libraries. — [Android 16 (all apps)](https://developer.android.com/about/versions/16/behavior-changes-all); [16 KB guide](https://developer.android.com/guide/practices/page-sizes)
- Developer verification has an advanced flow and limited-distribution accounts (August 2026). — [Android developer verification blog](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)

### Inferences
Prioritized ideas, from highest value to lowest. Effort is a rough guess.

1. **Convert to a VoiceInteractionService assistant (P1, medium-high effort).**
   - Components:
     - a VIS that is tiny and always running, holding no model;
     - a `VoiceInteractionSessionService` in a separate process that hosts the UI or starts the existing activity via `startAssistantActivity`;
     - a `RecognitionService` wrapping the existing ONNX Runtime recognizer;
     - an XML with `supportsAssist="true"`, `supportsLaunchVoiceAssistFromKeyguard="true"` and `settingsActivity`.
     - Keep the ACTION_ASSIST activity as a fallback.
   - Gains:
     - Rule-based "read / act on what's on screen" commands from AssistStructure: read the focused text, extract phone numbers, addresses or dates, "call / save / remind from screen". This works even where accessibility is blocked (restricted settings, Android 17 Advanced Protection).
     - The volume long-press (accessibility) can call the VIS's `showSession(SHOW_WITH_ASSIST)` instead of launching an activity.
     - Microphone FGS and TTS from the background become allowed under the VIS exemption.
     - A lock-screen entry point.
     - Voice access to other apps' shortcuts. List them with `LauncherApps.getShortcuts()` (dynamic, manifest and pinned), match the spoken name against their labels with the existing fuzzy matcher, and launch with `startShortcut()`. This replaces the legacy ACTION_CREATE_SHORTCUT capture for apps that only offer modern shortcuts.
     - Possibly retire the "ready" specialUse FGS and its persistent notification, since the system keeps the VIS bound at foreground-service priority. Hosting the ASR model in the VIS process goes against Google's "as lightweight as possible" guidance, so measure memory and process kills on a device first.
   - Caveats:
     - Hotword is impossible.
     - Screen context requires the user's "use text from screen / screenshot" toggles.
     - If the app's recognizer becomes the system default, it replaces Google's recognizer for every app; this should be a separate, optional user choice.
2. **Immediate low-cost win (P1, small effort).** In the current ACTION_ASSIST activity, read `Intent.EXTRA_ASSIST_PACKAGE` to know which app the user was in ("in WhatsApp → reply / read the last message") and route commands accordingly.
3. **System-wide offline Hebrew dictation (P2).**
   - (a) A `RECOGNIZE_SPEECH` activity: the simplest step, picked from the chooser by apps that call RecognizerIntent.
   - (b) An exported `RecognitionService` with `selectableAsDefault` that apps can bind explicitly; it becomes "privileged" (inherits the client's microphone capability) only if chosen as the default recognizer.
   - (c) A voice-IME (InputMethodService) mic keyboard, the most broadly useful way to dictate into any text field. Reference structure: Kõnele (Apache-2.0) and Transcribro (ISC).
4. **CallScreeningService caller announcement (P2).**
   - Request ROLE_CALL_SCREENING plus READ_CONTACTS, respond to the call within 5 s, then announce "מתקשר: <name>" with TTS.
   - Starting with Android 17, TTS needs a running FGS; for target 37 it must have WIU, which the VIS exemption or an alarm-style stream may provide.
   - Fallback: read the dialer's incoming-call notification through the existing NotificationListener.
5. **Hands-free entry points (P2, small effort).** Add intent filters for `ACTION_VOICE_COMMAND` (Bluetooth HFP button), `ACTION_VOICE_SEARCH_HANDS_FREE` (headset long-press when locked; honor `EXTRA_SECURE`), `ACTION_WEB_SEARCH`, and possibly `ACTION_VOICE_ASSIST` (KEYCODE_VOICE_ASSIST). These follow what Kõnele and Dicio do.
6. **PROCESS_TEXT and share targets (P3, small effort).** Text-selection actions such as "הקרא בקול", "שמור כפתק" and "הוסף לרשימת קניות", plus `ACTION_SEND text/plain` to read or save shared text.
7. **16 KB compliance (P2, small effort).**
   - Pin onnxruntime-android to a release built after June 2025 (≥1.23.0) and use AGP ≥8.5.1.
   - Add `zipalign -c -P 16 -v 4` and a `check_elf_alignment` step to CI, and fail the build on any unaligned arm64 or x86_64 library.
8. **Onboarding for restricted settings and ECM (P2, small-medium effort).**
   - Detect a blocked state and guide the user to App info → "Allow restricted settings" before enabling Accessibility, the NotificationListener, the SMS permission or the overlay.
   - Check whether holding ROLE_ASSISTANT already grants SMS, call-log and overlay permissions (see Q1 inference).
9. **Target-SDK readiness (P3).**
   - Predictive back: no `onBackPressed` or `KEYCODE_BACK` for target 36.
   - Edge-to-edge with no opt-out at target 36.
   - Android 17 background-audio rules: route reminder TTS through `USAGE_ALARM` with the exact-alarm permission, or through a WIU FGS.
   - Android 17 SMS OTP delays, which affect any "read my SMS" feature.
   - Android 17 memory limits, a concern when keeping the ASR model resident in the background.
10. **Distribution risk (P1 to monitor).** Developer verification could block installs of GitHub-distributed APKs on certified devices once enforced. Register a free limited-distribution account (up to 20 devices) or complete full verification, or document the advanced flow for users.
- **Do not pursue:**
  - AlwaysOnHotwordDetector, HotwordDetectionService and VisualQueryDetectionService (preinstalled only).
  - Calling other apps' AppFunctions. Exposing the app's own AppFunctions has value only for Gemini or other system agents, needs Kotlin/KSP and the Connected Apps preview, and is irrelevant offline in Hebrew.
  - App Actions (tied to Google Assistant, which is being replaced); Slices (dormant since 2021); LauncherApps shortcut queries without first moving to a VIS (they fail with SecurityException for a non-launcher, non-host app).
  - InCallService (requires becoming the dialer; ROLE_DIALER is ECM-protected).

### Gaps
- Not measured: how much memory and latency a separate session process adds on low-RAM devices, or whether keeping the VIS process alive conflicts with the existing specialUse "ready" FGS.
- How often AssistStructure contains useful text in popular Israeli apps (WhatsApp, banking apps that set accessibilityDataSensitive or FLAG_SECURE) is unknown.
- Whether CallScreeningService can start an FGS for TTS while the phone rings (background-start exemption) is not verified; the old background-activity-launch list of system-bound services is no longer published.
- OEM behavior (Samsung Side key, Xiaomi) for long-press assistant invocation of third-party assistants was not researched.
- Not tested on a device: whether `LauncherApps.startShortcut()` from the VIS or session process works on Pixel, Samsung and Xiaomi builds, and whether all apps' shortcuts really appear (the work profile and package visibility may limit results).
