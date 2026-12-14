"""התוויות של "מבחן העוזר": מיפוי הכוונות של MASSIVE (Amazon, CC BY 4.0) לכישורים של העוזר.

לכל כוונה ב-MASSIVE: אילו תוויות של העוזר נחשבות תשובה נכונה, ובאיזו קבוצה היא:
  yes  - לעוזר יש כישור לזה (דיוק נמדד מול התוויות)
  part - יש כישור קרוב, חלק מהבקשות בכוונה הזו הוא לא יודע (נמדד, ומדווח בנפרד)
  no   - אין כישור (תשובה נכונה = לא לבצע שום פעולה; "לא הבנתי" או הסבר)
התווית "oos" בצד העוזר = "לא לבצע כלום". משמש את corpus_score.py ואת ניסויי המודלים (שלב 2 במחקר).
"""

# כוונה ב-MASSIVE -> (תוויות נכונות של העוזר, קבוצה)
MASSIVE = {
    "alarm_set": ({"alarm_set"}, "yes"),
    "alarm_query": ({"alarms_show"}, "yes"),
    "alarm_remove": ({"oos"}, "no"),
    "audio_volume_up": ({"volume_up"}, "yes"),
    "audio_volume_down": ({"volume_down"}, "yes"),
    "audio_volume_mute": ({"silent", "volume_mute", "volume_down"}, "yes"),
    "audio_volume_other": ({"volume_set", "volume_up", "volume_down"}, "part"),
    "calendar_query": ({"agenda", "reminders_list", "date", "holiday", "shabbat"}, "part"),
    "calendar_set": ({"reminder_add", "event_add"}, "yes"),
    "calendar_remove": ({"reminder_delete"}, "part"),
    "datetime_query": ({"time", "date", "hebdate"}, "yes"),
    "datetime_convert": ({"oos"}, "no"),
    "email_querycontact": ({"contact_number"}, "part"),
    "email_addcontact": ({"contact_add"}, "part"),
    "email_query": ({"oos"}, "no"),
    "email_sendemail": ({"oos"}, "no"),
    "general_greet": ({"oos", "chitchat", "help"}, "no"),
    "general_joke": ({"oos", "chitchat"}, "no"),
    "general_quirky": ({"oos", "chitchat", "wiki", "help"}, "no"),
    "iot_cleaning": ({"oos"}, "no"),
    "iot_coffee": ({"oos"}, "no"),
    "iot_hue_lightchange": ({"oos"}, "no"),
    "iot_hue_lightdim": ({"oos", "brightness"}, "no"),
    "iot_hue_lightup": ({"oos", "brightness"}, "no"),
    "iot_hue_lightoff": ({"oos", "flashlight_off"}, "no"),
    "iot_hue_lighton": ({"oos", "flashlight_on"}, "no"),
    "iot_wemo_off": ({"oos"}, "no"),
    "iot_wemo_on": ({"oos"}, "no"),
    "lists_createoradd": ({"shop_add", "list_new", "note_add"}, "yes"),
    "lists_query": ({"shop_show", "notes_list", "list_show"}, "yes"),
    "lists_remove": ({"shop_remove", "note_delete", "list_remove"}, "part"),
    "music_likeness": ({"oos"}, "no"),
    "music_dislikeness": ({"oos", "music_next"}, "no"),
    "music_settings": ({"oos"}, "no"),
    "music_query": ({"music_now"}, "yes"),
    "play_music": ({"music_play"}, "yes"),
    "play_radio": ({"oos", "app_open"}, "no"),
    "play_podcasts": ({"oos", "app_open"}, "no"),
    "play_audiobook": ({"oos", "app_open"}, "no"),
    "play_game": ({"oos", "app_open"}, "no"),
    "news_query": ({"oos"}, "no"),
    "weather_query": ({"oos"}, "no"),
    "qa_factoid": ({"wiki"}, "part"),
    "qa_definition": ({"wiki"}, "part"),
    "qa_maths": ({"calc", "units"}, "yes"),
    "qa_currency": ({"oos"}, "no"),
    "qa_stock": ({"oos"}, "no"),
    "recommendation_events": ({"oos"}, "no"),
    "recommendation_locations": ({"map_search", "oos"}, "part"),
    "recommendation_movies": ({"oos"}, "no"),
    "social_post": ({"oos"}, "no"),
    "social_query": ({"oos"}, "no"),
    "takeaway_order": ({"oos"}, "no"),
    "takeaway_query": ({"oos"}, "no"),
    "transport_query": ({"navigate", "map_search", "oos"}, "part"),
    "transport_taxi": ({"oos", "app_open"}, "no"),
    "transport_ticket": ({"oos"}, "no"),
    "transport_traffic": ({"navigate", "oos"}, "part"),
    "cooking_recipe": ({"oos", "wiki"}, "no"),
    "cooking_query": ({"oos", "wiki"}, "no"),
}

# התחום (domain) של כל כוונה - לדוח הכיסוי
DOMAIN = {k: k.split("_")[0] for k in MASSIVE}

# תוויות שמבצעות פעולה של ממש בטלפון (שיחה, שליחה, מחיקה, שינוי מצב) - טעות בהן חמורה
RISKY = {"call", "sms", "whatsapp", "reply_msg", "emergency", "note_delete", "reminder_delete", "clear_chat",
         "shop_remove", "list_remove", "dnd_on", "silent", "lock_screen"}

# תוויות שלא מבצעות שום דבר בטלפון (מידע בלבד)
INFO = {"time", "date", "hebdate", "parasha", "zmanim", "shabbat", "holiday", "omer", "roshchodesh", "dafyomi",
        "rambam", "tehillim", "daily", "agenda", "battery", "storage", "where_am_i", "wiki", "calc", "units",
        "gematria", "date_convert", "help", "my_commands", "music_now", "alarms_show", "reminders_list",
        "notes_list", "notes_search", "shop_show", "calls_log", "messages_read", "notifs_read", "contact_number",
        "oos", "nu", "chitchat", "repeat"}


def ok(pred, expect):
    """האם התווית שנחזתה נכונה. expect: מחרוזת עם | בין חלופות, או קבוצה."""
    if isinstance(expect, str):
        expect = set(expect.split("|"))
    if pred in expect:
        return True
    # "לא לבצע כלום": גם "לא הבנתי" וגם עזרה נכונים
    return "oos" in expect and pred in ("nu", "oos", "help")
