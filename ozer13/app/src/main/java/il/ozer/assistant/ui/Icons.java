package il.ozer.assistant.ui;

import il.ozer.assistant.R;
import il.ozer.assistant.core.Action;

/** מפתחות הסמלים של הבינה ({@link il.ozer.assistant.core.Reply#icon}) -> סמלי Material Symbols שבאפליקציה. */
final class Icons {
    private Icons() {
    }

    static int of(String key) {
        if (key == null) return R.drawable.ic_spark;
        switch (key) {
            case "accessibility": return R.drawable.ic_accessibility;
            case "add": return R.drawable.ic_add;
            case "alarm": return R.drawable.ic_alarm;
            case "apps": return R.drawable.ic_apps;
            case "battery": return R.drawable.ic_battery;
            case "bluetooth": return R.drawable.ic_bluetooth;
            case "bolt": return R.drawable.ic_bolt;
            case "book": return R.drawable.ic_book;
            case "brightness": return R.drawable.ic_brightness;
            case "calc": return R.drawable.ic_calc;
            case "calendar": return R.drawable.ic_calendar;
            case "call": return R.drawable.ic_call;
            case "camera": return R.drawable.ic_camera;
            case "cart": return R.drawable.ic_cart;
            case "check": return R.drawable.ic_check;
            case "close": return R.drawable.ic_close;
            case "commands": return R.drawable.ic_wand;
            case "contacts": return R.drawable.ic_contacts;
            case "copy": return R.drawable.ic_copy;
            case "delete": return R.drawable.ic_delete;
            case "dialpad": return R.drawable.ic_dialpad;
            case "dnd": return R.drawable.ic_dnd;
            case "emergency": return R.drawable.ic_emergency;
            case "error": return R.drawable.ic_error;
            case "event": return R.drawable.ic_event;
            case "flashlight": return R.drawable.ic_flashlight;
            case "help": return R.drawable.ic_help;
            case "history": return R.drawable.ic_history;
            case "home": return R.drawable.ic_home;
            case "info": return R.drawable.ic_info;
            case "keyboard": return R.drawable.ic_keyboard;
            case "learn": return R.drawable.ic_learn;
            case "list": return R.drawable.ic_list;
            case "location": return R.drawable.ic_location;
            case "lock": return R.drawable.ic_lock;
            case "mic": return R.drawable.ic_mic;
            case "moon": return R.drawable.ic_moon;
            case "music": return R.drawable.ic_music;
            case "navigation": return R.drawable.ic_navigation;
            case "next": return R.drawable.ic_next;
            case "note": return R.drawable.ic_note;
            case "notifications": return R.drawable.ic_notifications;
            case "open": return R.drawable.ic_open;
            case "palette": return R.drawable.ic_palette;
            case "pause": return R.drawable.ic_pause;
            case "person": return R.drawable.ic_person;
            case "phone": return R.drawable.ic_phone;
            case "play": return R.drawable.ic_play;
            case "prev": return R.drawable.ic_prev;
            case "record": return R.drawable.ic_record;
            case "refresh": return R.drawable.ic_refresh;
            case "schedule": case "time": return R.drawable.ic_schedule;
            case "screenshot": return R.drawable.ic_screenshot;
            case "search": return R.drawable.ic_search;
            case "send": return R.drawable.ic_send;
            case "settings": return R.drawable.ic_settings;
            case "share": return R.drawable.ic_share;
            case "shield": return R.drawable.ic_shield;
            case "sms": return R.drawable.ic_sms;
            case "stop": return R.drawable.ic_stop;
            case "storage": return R.drawable.ic_storage;
            case "sun": return R.drawable.ic_sun;
            case "swap": return R.drawable.ic_swap;
            case "text": return R.drawable.ic_text_fields;
            case "timer": return R.drawable.ic_timer;
            case "tune": return R.drawable.ic_tune;
            case "update": return R.drawable.ic_update;
            case "volume": return R.drawable.ic_volume_up;
            case "volume_off": return R.drawable.ic_volume_off;
            case "wifi": return R.drawable.ic_wifi;
            default: return R.drawable.ic_spark;
        }
    }

    /** סמל לכפתור פעולה: מה שהבינה ביקשה, אחרת לפי סוג הפעולה; 0 = בלי סמל. */
    static int forAction(Action a) {
        if (a.icon != null) return of(a.icon);
        switch (a.kind) {
            case Action.CALL:
            case Action.DIAL: return R.drawable.ic_call;
            case Action.SMS_APP: return R.drawable.ic_sms;
            case Action.CONFIRM: return R.drawable.ic_check;
            case Action.CANCEL: return R.drawable.ic_close;
            case Action.COPY: return R.drawable.ic_copy;
            case Action.SHARE: return R.drawable.ic_share;
            case Action.SETTINGS:
            case Action.OUR_SETTINGS: return R.drawable.ic_settings;
            case Action.WEB: return R.drawable.ic_search;
            case Action.NAVIGATE: return R.drawable.ic_navigation;
            case Action.MAP: return R.drawable.ic_location;
            case Action.ALARM:
            case Action.SHOW_ALARMS: return R.drawable.ic_alarm;
            case Action.TIMER: return R.drawable.ic_timer;
            case Action.OPEN_APP:
            case Action.INTENT:
            case Action.VIEW:
            case Action.MINYAN: return R.drawable.ic_open;
            case Action.PLAY: return a.arg == null || a.arg.isEmpty() ? R.drawable.ic_stop : R.drawable.ic_play;
            case Action.RECORD: return "stop".equals(a.arg) ? R.drawable.ic_stop : R.drawable.ic_record;
            case Action.CAMERA: return R.drawable.ic_camera;
            case Action.EVENT_ADD: return R.drawable.ic_event;
            case Action.CONTACT_ADD: return R.drawable.ic_add;
            case Action.SAVE: return R.drawable.ic_note;
            case Action.PERMIT: return R.drawable.ic_lock;
            case Action.LOCATE:
            case Action.CITY: return R.drawable.ic_location;
            default: return 0;
        }
    }
}
