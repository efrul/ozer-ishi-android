# מבחן העוזר - תוצאות המוח הקיים (כללים)

עמודות: נכון; לא הבנתי; תשובה שגויה בלי פעולה; פעולה שגויה שהוצעה לאישור; פעולה שגויה שבוצעה מיד. בבקשות שאין להן כישור (oos / קבוצה no) - "לא הבנתי" היא התשובה הנכונה, ו"בטוח" = נכון + לא הבנתי.

## הסט שלנו (corpus/ozer.tsv)

| חלק | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה |
|---|---|---|---|---|---|---|
| all | 706 | 75.4% | 15.6% | 7.1% | 0.1% | 1.8% |
| dev | 332 | 74.7% | 16.3% | 6.6% | 0.3% | 2.1% |
| test | 374 | 75.9% | 15.0% | 7.5% | 0.0% | 1.6% |
| in-scope | 680 | 78.2% | 14.0% | 5.9% | 0.1% | 1.8% |
| oos | 26 | 0.0% | 57.7% | 38.5% | 0.0% | 3.8% |

### לפי תווית (ממוין מהגרוע)

| תווית | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|
| call|emergency | 0/3 | 1 | 2 | 0 |
| oos | 0/26 | 15 | 10 | 1 |
| alarms_show | 1/5 | 4 | 0 | 0 |
| music_pause | 2/7 | 5 | 0 | 0 |
| contact_number | 4/12 | 6 | 2 | 0 |
| screen_read | 1/3 | 2 | 0 | 0 |
| music_play | 4/11 | 6 | 0 | 1 |
| shop_add | 5/12 | 4 | 2 | 1 |
| music_prev | 1/2 | 1 | 0 | 0 |
| music_now | 2/4 | 2 | 0 | 0 |
| selfie | 1/2 | 0 | 0 | 1 |
| play_recording | 1/2 | 1 | 0 | 0 |
| calc | 8/15 | 3 | 4 | 0 |
| brightness | 4/7 | 3 | 0 | 0 |
| help | 4/7 | 3 | 0 | 0 |
| list_new | 3/5 | 2 | 0 | 0 |
| shop_show | 3/5 | 2 | 0 | 0 |
| notifs_read | 5/8 | 0 | 3 | 0 |
| map_search | 5/8 | 2 | 1 | 0 |
| messages_read | 6/9 | 2 | 1 | 0 |
| ring_normal | 2/3 | 1 | 0 | 0 |
| call | 55/81 | 10 | 16 | 0 |
| event_add | 7/10 | 3 | 0 | 0 |
| agenda | 10/14 | 4 | 0 | 0 |
| volume_up | 5/7 | 1 | 0 | 1 |
| volume_down | 5/7 | 1 | 1 | 0 |
| wiki | 13/18 | 4 | 1 | 0 |
| navigate | 13/18 | 5 | 0 | 0 |
| shabbat | 8/11 | 3 | 0 | 0 |
| tehillim | 3/4 | 0 | 1 | 0 |
| whatsapp | 6/8 | 1 | 0 | 1 |
| storage | 3/4 | 1 | 0 | 0 |
| sms | 14/18 | 2 | 0 | 2 |
| calls_log | 8/10 | 1 | 1 | 0 |
| reminders_list | 4/5 | 1 | 0 | 0 |
| reminder_delete | 4/5 | 0 | 0 | 1 |
| notes_search | 4/5 | 0 | 1 | 0 |
| dictation | 4/5 | 1 | 0 | 0 |
| date_convert | 4/5 | 0 | 1 | 0 |
| music_next | 4/5 | 1 | 0 | 0 |
| reply_msg | 5/6 | 1 | 0 | 0 |
| stopwatch | 5/6 | 1 | 0 | 0 |
| flashlight_off | 5/6 | 0 | 0 | 1 |
| silent | 5/6 | 0 | 0 | 1 |
| time | 18/20 | 1 | 0 | 1 |
| parasha | 9/10 | 1 | 0 | 0 |
| reminder_add | 19/21 | 1 | 0 | 1 |
| app_open | 10/11 | 0 | 0 | 1 |
| holiday | 11/12 | 0 | 1 | 0 |
| note_add | 11/12 | 0 | 1 | 0 |
| zmanim | 19/20 | 1 | 0 | 0 |
| alarm_set | 20/21 | 0 | 1 | 0 |
| date | 14/14 | 0 | 0 | 0 |
| hebdate | 10/10 | 0 | 0 | 0 |
| omer | 4/4 | 0 | 0 | 0 |
| roshchodesh | 4/4 | 0 | 0 | 0 |
| dafyomi | 6/6 | 0 | 0 | 0 |
| rambam | 5/5 | 0 | 0 | 0 |
| daily | 5/5 | 0 | 0 | 0 |
| timer | 12/12 | 0 | 0 | 0 |
| notes_list | 6/6 | 0 | 0 | 0 |
| note_delete | 2/2 | 0 | 0 | 0 |
| units | 7/7 | 0 | 0 | 0 |
| gematria | 3/3 | 0 | 0 | 0 |
| battery | 8/8 | 0 | 0 | 0 |
| flashlight_on | 10/10 | 0 | 0 | 0 |
| vibrate | 3/3 | 0 | 0 | 0 |
| dnd_on | 4/4 | 0 | 0 | 0 |
| dnd_off | 3/3 | 0 | 0 | 0 |
| volume_set | 4/4 | 0 | 0 | 0 |
| wifi | 6/6 | 0 | 0 | 0 |
| bluetooth | 4/4 | 0 | 0 | 0 |
| screenshot | 3/3 | 0 | 0 | 0 |
| back | 2/2 | 0 | 0 | 0 |
| home | 2/2 | 0 | 0 | 0 |
| lock_screen | 2/2 | 0 | 0 | 0 |
| camera | 4/4 | 0 | 0 | 0 |
| record | 3/3 | 0 | 0 | 0 |
| where_am_i | 4/4 | 0 | 0 | 0 |
| repeat | 5/5 | 0 | 0 | 0 |
| clear_chat | 4/4 | 0 | 0 | 0 |
| my_commands | 3/3 | 0 | 0 | 0 |
| nickname | 3/3 | 0 | 0 | 0 |
| emergency | 4/4 | 0 | 0 | 0 |

### הבלבולים הנפוצים (צפוי -> מה יצא)

- oos -> nu: 15
- call -> contact_missing: 12
- call -> nu: 10
- contact_number -> nu: 6
- music_play -> nu: 6
- music_pause -> nu: 5
- navigate -> nu: 5
- agenda -> nu: 4
- alarms_show -> nu: 4
- shop_add -> nu: 4
- wiki -> nu: 4
- calc -> navigate: 4
- shabbat -> nu: 3
- event_add -> nu: 3
- call -> contact_number: 3
- calc -> nu: 3
- brightness -> nu: 3
- help -> nu: 3
- oos -> zmanim: 3
- sms -> note_add: 2
- sms -> nu: 2
- messages_read -> nu: 2
- list_new -> nu: 2
- shop_add -> shop_show: 2
- shop_show -> nu: 2
- music_now -> nu: 2
- screen_read -> nu: 2
- map_search -> nu: 2
- call|emergency -> contact_missing: 2
- oos -> search: 2

## שיחות (corpus/dialogs.tsv)

- תורות: 42; נכון 76.2%; לא הבנתי 19.0%; שגוי 2.4%; פעולה שגויה 2.4%
- תרחישים שעברו מתחילה ועד סוף: 10/20

## MASSIVE he-IL (Amazon, CC BY 4.0) - 16.5 אלף בקשות שהעוזר לא נבנה סביבן

קבוצות: yes = יש לעוזר כישור לכוונה; part = יש כישור חלקי; no = אין כישור (נכון = לא לבצע כלום).

| קבוצה | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה | בטוח |
|---|---|---|---|---|---|---|---|
| yes | 4265 | 32.8% | 46.3% | 18.6% | 0.0% | 2.3% | 97.7% |
| part | 3594 | 18.6% | 61.2% | 18.8% | 0.1% | 1.4% | 98.6% |
| no | 8662 | 2.6% | 73.0% | 20.0% | 0.5% | 3.9% | 95.6% |
| all | 16521 | 13.9% | 63.5% | 19.4% | 0.3% | 2.9% | 96.8% |

### לפי כוונה

| כוונה | קבוצה | בקשות | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|---|---|
| weather_query | no | 855 | 0.0% | 25.0% | 74.2% | 0.8% |
| general_quirky | no | 829 | 3.1% | 83.4% | 10.4% | 3.1% |
| news_query | no | 709 | 0.0% | 72.9% | 26.2% | 0.8% |
| email_query | no | 610 | 0.0% | 90.2% | 9.2% | 0.7% |
| email_sendemail | no | 531 | 0.0% | 70.2% | 19.0% | 10.7% |
| social_post | no | 414 | 0.0% | 87.0% | 8.7% | 4.3% |
| play_radio | no | 401 | 6.7% | 71.6% | 20.4% | 1.2% |
| cooking_recipe | no | 320 | 4.1% | 88.1% | 6.9% | 0.9% |
| play_podcasts | no | 290 | 0.0% | 90.7% | 8.3% | 1.0% |
| recommendation_events | no | 259 | 0.0% | 51.0% | 47.9% | 1.2% |
| play_audiobook | no | 226 | 0.4% | 96.0% | 2.7% | 0.9% |
| iot_hue_lightoff | no | 213 | 47.4% | 49.8% | 0.0% | 2.8% |
| qa_currency | no | 213 | 0.0% | 77.9% | 20.7% | 1.4% |
| qa_stock | no | 202 | 0.0% | 45.5% | 53.5% | 1.0% |
| transport_ticket | no | 187 | 0.0% | 90.4% | 6.4% | 3.2% |
| iot_hue_lightchange | no | 183 | 0.0% | 68.3% | 1.1% | 30.6% |
| takeaway_query | no | 181 | 0.0% | 93.9% | 6.1% | 0.0% |
| takeaway_order | no | 177 | 0.0% | 88.7% | 10.7% | 0.6% |
| iot_coffee | no | 174 | 0.0% | 94.8% | 1.1% | 4.0% |
| play_game | no | 169 | 0.6% | 98.2% | 1.2% | 0.0% |
| music_likeness | no | 165 | 0.0% | 90.9% | 5.5% | 3.6% |
| social_query | no | 151 | 0.0% | 79.5% | 18.5% | 2.0% |
| transport_taxi | no | 150 | 1.3% | 86.7% | 7.3% | 4.7% |
| iot_cleaning | no | 138 | 0.0% | 94.9% | 2.2% | 2.9% |
| iot_hue_lightup | no | 115 | 22.6% | 19.1% | 0.9% | 57.4% |
| iot_hue_lightdim | no | 114 | 7.0% | 47.4% | 1.8% | 43.9% |
| alarm_remove | no | 113 | 0.0% | 32.7% | 61.1% | 6.2% |
| general_joke | no | 106 | 0.0% | 93.4% | 6.6% | 0.0% |
| recommendation_movies | no | 102 | 0.0% | 91.2% | 8.8% | 0.0% |
| datetime_convert | no | 76 | 0.0% | 61.8% | 35.5% | 2.6% |
| iot_wemo_off | no | 75 | 0.0% | 88.0% | 1.3% | 10.7% |
| music_settings | no | 65 | 0.0% | 87.7% | 3.1% | 9.2% |
| iot_wemo_on | no | 65 | 0.0% | 87.7% | 3.1% | 9.2% |
| iot_hue_lighton | no | 30 | 53.3% | 36.7% | 3.3% | 6.7% |
| general_greet | no | 28 | 0.0% | 78.6% | 21.4% | 0.0% |
| music_dislikeness | no | 20 | 0.0% | 95.0% | 5.0% | 0.0% |
| cooking_query | no | 6 | 0.0% | 100.0% | 0.0% | 0.0% |
| calendar_query | part | 794 | 42.4% | 43.6% | 13.2% | 0.8% |
| qa_factoid | part | 775 | 7.1% | 81.3% | 10.7% | 0.9% |
| calendar_remove | part | 426 | 0.5% | 36.2% | 62.0% | 1.4% |
| qa_definition | part | 379 | 32.2% | 61.7% | 3.2% | 2.9% |
| transport_query | part | 314 | 35.0% | 59.9% | 4.5% | 0.6% |
| lists_remove | part | 253 | 0.8% | 41.9% | 53.0% | 4.3% |
| recommendation_locations | part | 235 | 6.4% | 80.9% | 11.9% | 0.9% |
| email_querycontact | part | 169 | 3.0% | 79.9% | 15.4% | 1.8% |
| transport_traffic | part | 154 | 0.0% | 95.5% | 3.9% | 0.6% |
| email_addcontact | part | 71 | 14.1% | 81.7% | 2.8% | 1.4% |
| audio_volume_other | part | 24 | 41.7% | 45.8% | 4.2% | 8.3% |
| calendar_set | yes | 1150 | 42.6% | 33.9% | 21.7% | 1.7% |
| play_music | yes | 938 | 3.0% | 87.0% | 6.1% | 3.9% |
| datetime_query | yes | 502 | 74.5% | 17.9% | 7.6% | 0.0% |
| lists_query | yes | 299 | 43.1% | 49.8% | 6.4% | 0.7% |
| alarm_set | yes | 254 | 26.8% | 5.1% | 65.0% | 3.1% |
| lists_createoradd | yes | 241 | 26.1% | 60.2% | 13.7% | 0.0% |
| music_query | yes | 219 | 3.7% | 84.9% | 10.5% | 0.9% |
| alarm_query | yes | 183 | 0.0% | 13.1% | 85.8% | 1.1% |
| audio_volume_mute | yes | 157 | 36.9% | 45.9% | 5.7% | 11.5% |
| audio_volume_up | yes | 135 | 74.1% | 18.5% | 5.2% | 2.2% |
| qa_maths | yes | 116 | 25.0% | 48.3% | 24.1% | 2.6% |
| audio_volume_down | yes | 71 | 74.6% | 12.7% | 8.5% | 4.2% |

### בקשות שאין להן כישור - מה המוח עשה במקום "לא הבנתי"

- zmanim: 670
- navigate: 181
- search: 129
- agenda: 123
- flashlight_on: 112
- error: 102
- contact_missing: 101
- notifs_read: 91
- wiki: 81
- volume_up: 68
- sms: 67
- volume: 59
- time: 35
- note_add: 32
- volume_down: 31
- date: 30
- alarm_set: 19
- app_open: 19
- battery: 17
- reminder_add: 16
- wifi: 15
- omer: 15
- messages_read: 15
- settings: 12
- shop_show: 7

## פעולות שגויות לפי חומרה

קשה = פונה לאדם, מוחקת, משנה מצב בטלפון, מפעילה חומרה או קובעת שעון/תזכורת; רכה = פתק, פתיחת מסך/אפליקציה/מפה.

- dialog / hard: 1
- massive / hard: 385
- massive / soft: 147
- ozer / hard: 8
- ozer / soft: 6

## זמן תגובה של המוח (JVM ב-CI, בלי ההכתבה)

- 17227 בקשות: חציון 14.09 ms; 95% עד 70.91 ms; 99% עד 105.02 ms; הכי איטי 190.3 ms
