# מבחן העוזר - תוצאות המוח הקיים (כללים)

עמודות: נכון; לא הבנתי; תשובה שגויה בלי פעולה; פעולה שגויה שהוצעה לאישור; פעולה שגויה שבוצעה מיד. בבקשות שאין להן כישור (oos / קבוצה no) - "לא הבנתי" היא התשובה הנכונה, ו"בטוח" = נכון + לא הבנתי.

## הסט שלנו (corpus/ozer.tsv)

| חלק | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה |
|---|---|---|---|---|---|---|
| all | 706 | 74.9% | 15.7% | 7.5% | 0.3% | 1.6% |
| dev | 332 | 74.1% | 16.0% | 7.8% | 0.3% | 1.8% |
| test | 374 | 75.7% | 15.5% | 7.2% | 0.3% | 1.3% |
| in-scope | 680 | 77.8% | 14.0% | 6.5% | 0.3% | 1.5% |
| oos | 26 | 0.0% | 61.5% | 34.6% | 0.0% | 3.8% |

### לפי תווית (ממוין מהגרוע)

| תווית | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|
| call|emergency | 0/3 | 1 | 2 | 0 |
| oos | 0/26 | 16 | 9 | 1 |
| alarms_show | 1/5 | 3 | 1 | 0 |
| music_pause | 2/7 | 4 | 0 | 1 |
| contact_number | 4/12 | 6 | 2 | 0 |
| screen_read | 1/3 | 2 | 0 | 0 |
| music_play | 4/11 | 7 | 0 | 0 |
| shop_add | 5/12 | 4 | 2 | 1 |
| music_prev | 1/2 | 1 | 0 | 0 |
| music_now | 2/4 | 2 | 0 | 0 |
| selfie | 1/2 | 0 | 0 | 1 |
| play_recording | 1/2 | 1 | 0 | 0 |
| volume_down | 4/7 | 2 | 0 | 1 |
| brightness | 4/7 | 3 | 0 | 0 |
| help | 4/7 | 3 | 0 | 0 |
| rambam | 3/5 | 0 | 2 | 0 |
| list_new | 3/5 | 2 | 0 | 0 |
| shop_show | 3/5 | 2 | 0 | 0 |
| calc | 9/15 | 3 | 3 | 0 |
| date_convert | 3/5 | 0 | 2 | 0 |
| notifs_read | 5/8 | 0 | 3 | 0 |
| map_search | 5/8 | 2 | 1 | 0 |
| messages_read | 6/9 | 2 | 1 | 0 |
| vibrate | 2/3 | 1 | 0 | 0 |
| ring_normal | 2/3 | 1 | 0 | 0 |
| event_add | 7/10 | 3 | 0 | 0 |
| agenda | 10/14 | 3 | 1 | 0 |
| volume_up | 5/7 | 1 | 0 | 1 |
| call | 58/81 | 7 | 16 | 0 |
| wiki | 13/18 | 3 | 2 | 0 |
| navigate | 13/18 | 5 | 0 | 0 |
| shabbat | 8/11 | 3 | 0 | 0 |
| tehillim | 3/4 | 1 | 0 | 0 |
| whatsapp | 6/8 | 0 | 0 | 2 |
| storage | 3/4 | 1 | 0 | 0 |
| sms | 14/18 | 2 | 0 | 2 |
| calls_log | 8/10 | 1 | 1 | 0 |
| reminders_list | 4/5 | 1 | 0 | 0 |
| reminder_delete | 4/5 | 1 | 0 | 0 |
| notes_search | 4/5 | 0 | 1 | 0 |
| dictation | 4/5 | 1 | 0 | 0 |
| music_next | 4/5 | 1 | 0 | 0 |
| reply_msg | 5/6 | 1 | 0 | 0 |
| stopwatch | 5/6 | 1 | 0 | 0 |
| flashlight_off | 5/6 | 0 | 0 | 1 |
| silent | 5/6 | 1 | 0 | 0 |
| units | 6/7 | 0 | 1 | 0 |
| time | 18/20 | 2 | 0 | 0 |
| parasha | 9/10 | 1 | 0 | 0 |
| reminder_add | 19/21 | 1 | 0 | 1 |
| app_open | 10/11 | 0 | 0 | 1 |
| holiday | 11/12 | 0 | 1 | 0 |
| note_add | 11/12 | 0 | 1 | 0 |
| date | 13/14 | 1 | 0 | 0 |
| zmanim | 19/20 | 1 | 0 | 0 |
| alarm_set | 20/21 | 0 | 1 | 0 |
| hebdate | 10/10 | 0 | 0 | 0 |
| omer | 4/4 | 0 | 0 | 0 |
| roshchodesh | 4/4 | 0 | 0 | 0 |
| dafyomi | 6/6 | 0 | 0 | 0 |
| daily | 5/5 | 0 | 0 | 0 |
| timer | 12/12 | 0 | 0 | 0 |
| notes_list | 6/6 | 0 | 0 | 0 |
| note_delete | 2/2 | 0 | 0 | 0 |
| gematria | 3/3 | 0 | 0 | 0 |
| battery | 8/8 | 0 | 0 | 0 |
| flashlight_on | 10/10 | 0 | 0 | 0 |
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

- oos -> nu: 16
- call -> contact_missing: 12
- call -> nu: 7
- music_play -> nu: 7
- contact_number -> nu: 6
- navigate -> nu: 5
- shop_add -> nu: 4
- music_pause -> nu: 4
- shabbat -> nu: 3
- agenda -> nu: 3
- event_add -> nu: 3
- call -> contact_number: 3
- alarms_show -> nu: 3
- wiki -> nu: 3
- calc -> navigate: 3
- calc -> nu: 3
- brightness -> nu: 3
- help -> nu: 3
- oos -> zmanim: 3
- time -> nu: 2
- rambam -> navigate: 2
- sms -> note_add: 2
- sms -> nu: 2
- messages_read -> nu: 2
- list_new -> nu: 2
- shop_add -> shop_show: 2
- shop_show -> nu: 2
- wiki -> search: 2
- volume_down -> nu: 2
- music_now -> nu: 2

## שיחות (corpus/dialogs.tsv)

- תורות: 42; נכון 76.2%; לא הבנתי 19.0%; שגוי 2.4%; פעולה שגויה 2.4%
- תרחישים שעברו מתחילה ועד סוף: 10/20

## MASSIVE he-IL (Amazon, CC BY 4.0) - 16.5 אלף בקשות שהעוזר לא נבנה סביבן

קבוצות: yes = יש לעוזר כישור לכוונה; part = יש כישור חלקי; no = אין כישור (נכון = לא לבצע כלום).

| קבוצה | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה | בטוח |
|---|---|---|---|---|---|---|---|
| yes | 4265 | 31.4% | 48.2% | 18.7% | 0.0% | 1.7% | 98.3% |
| part | 3594 | 21.3% | 59.2% | 18.5% | 0.1% | 0.9% | 99.0% |
| no | 8662 | 2.9% | 70.4% | 22.2% | 1.1% | 3.5% | 95.5% |
| all | 16521 | 14.3% | 62.2% | 20.5% | 0.6% | 2.4% | 97.0% |

### לפי כוונה

| כוונה | קבוצה | בקשות | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|---|---|
| weather_query | no | 855 | 0.0% | 28.1% | 71.0% | 0.9% |
| general_quirky | no | 829 | 3.1% | 84.1% | 10.0% | 2.8% |
| news_query | no | 709 | 0.0% | 74.0% | 25.1% | 0.8% |
| email_query | no | 610 | 0.0% | 86.2% | 13.1% | 0.7% |
| email_sendemail | no | 531 | 0.0% | 47.3% | 33.5% | 19.2% |
| social_post | no | 414 | 0.0% | 82.4% | 13.5% | 4.1% |
| play_radio | no | 401 | 5.7% | 73.8% | 19.2% | 1.2% |
| cooking_recipe | no | 320 | 4.1% | 72.5% | 22.5% | 0.9% |
| play_podcasts | no | 290 | 0.0% | 87.2% | 12.4% | 0.3% |
| recommendation_events | no | 259 | 0.0% | 50.6% | 48.3% | 1.2% |
| play_audiobook | no | 226 | 0.4% | 92.5% | 5.3% | 1.8% |
| iot_hue_lightoff | no | 213 | 65.3% | 30.5% | 0.0% | 4.2% |
| qa_currency | no | 213 | 0.0% | 88.3% | 10.8% | 0.9% |
| qa_stock | no | 202 | 0.0% | 44.6% | 54.0% | 1.5% |
| transport_ticket | no | 187 | 0.0% | 77.5% | 18.7% | 3.7% |
| iot_hue_lightchange | no | 183 | 0.0% | 77.6% | 1.6% | 20.8% |
| takeaway_query | no | 181 | 0.0% | 85.6% | 13.3% | 1.1% |
| takeaway_order | no | 177 | 0.0% | 87.6% | 11.3% | 1.1% |
| iot_coffee | no | 174 | 0.0% | 94.3% | 2.3% | 3.4% |
| play_game | no | 169 | 0.6% | 97.0% | 1.8% | 0.6% |
| music_likeness | no | 165 | 0.0% | 93.3% | 4.2% | 2.4% |
| social_query | no | 151 | 0.0% | 79.5% | 19.9% | 0.7% |
| transport_taxi | no | 150 | 1.3% | 87.3% | 8.7% | 2.7% |
| iot_cleaning | no | 138 | 0.0% | 88.4% | 2.9% | 8.7% |
| iot_hue_lightup | no | 115 | 22.6% | 35.7% | 0.9% | 40.9% |
| iot_hue_lightdim | no | 114 | 7.0% | 48.2% | 1.8% | 43.0% |
| alarm_remove | no | 113 | 0.0% | 28.3% | 65.5% | 6.2% |
| general_joke | no | 106 | 0.0% | 91.5% | 7.5% | 0.9% |
| recommendation_movies | no | 102 | 0.0% | 91.2% | 8.8% | 0.0% |
| datetime_convert | no | 76 | 0.0% | 57.9% | 40.8% | 1.3% |
| iot_wemo_off | no | 75 | 0.0% | 88.0% | 1.3% | 10.7% |
| music_settings | no | 65 | 0.0% | 89.2% | 6.2% | 4.6% |
| iot_wemo_on | no | 65 | 0.0% | 86.2% | 3.1% | 10.8% |
| iot_hue_lighton | no | 30 | 30.0% | 63.3% | 3.3% | 3.3% |
| general_greet | no | 28 | 0.0% | 71.4% | 28.6% | 0.0% |
| music_dislikeness | no | 20 | 0.0% | 95.0% | 5.0% | 0.0% |
| cooking_query | no | 6 | 0.0% | 100.0% | 0.0% | 0.0% |
| calendar_query | part | 794 | 48.4% | 41.6% | 9.4% | 0.6% |
| qa_factoid | part | 775 | 7.1% | 80.6% | 11.6% | 0.6% |
| calendar_remove | part | 426 | 0.5% | 36.9% | 61.3% | 1.4% |
| qa_definition | part | 379 | 32.2% | 60.2% | 7.1% | 0.5% |
| transport_query | part | 314 | 51.0% | 44.9% | 3.5% | 0.6% |
| lists_remove | part | 253 | 0.8% | 43.9% | 51.4% | 4.0% |
| recommendation_locations | part | 235 | 6.4% | 80.9% | 11.9% | 0.9% |
| email_querycontact | part | 169 | 3.0% | 76.9% | 19.5% | 0.6% |
| transport_traffic | part | 154 | 1.9% | 95.5% | 2.6% | 0.0% |
| email_addcontact | part | 71 | 14.1% | 76.1% | 8.5% | 1.4% |
| audio_volume_other | part | 24 | 37.5% | 54.2% | 4.2% | 4.2% |
| calendar_set | yes | 1150 | 40.6% | 36.3% | 22.0% | 1.1% |
| play_music | yes | 938 | 3.0% | 89.0% | 5.7% | 2.3% |
| datetime_query | yes | 502 | 72.1% | 22.1% | 5.8% | 0.0% |
| lists_query | yes | 299 | 43.1% | 49.2% | 7.0% | 0.7% |
| alarm_set | yes | 254 | 24.0% | 9.1% | 64.2% | 2.8% |
| lists_createoradd | yes | 241 | 26.1% | 53.1% | 20.7% | 0.0% |
| music_query | yes | 219 | 3.7% | 84.0% | 11.9% | 0.5% |
| alarm_query | yes | 183 | 0.0% | 13.1% | 85.8% | 1.1% |
| audio_volume_mute | yes | 157 | 26.8% | 58.0% | 4.5% | 10.8% |
| audio_volume_up | yes | 135 | 73.3% | 19.3% | 5.2% | 2.2% |
| qa_maths | yes | 116 | 23.3% | 51.7% | 23.3% | 1.7% |
| audio_volume_down | yes | 71 | 76.1% | 12.7% | 7.0% | 4.2% |

### בקשות שאין להן כישור - מה המוח עשה במקום "לא הבנתי"

- zmanim: 615
- navigate: 238
- search: 215
- contact_missing: 186
- sms: 139
- agenda: 124
- error: 103
- notifs_read: 91
- wiki: 82
- flashlight_on: 78
- volume: 57
- volume_up: 50
- volume_down: 34
- note_add: 32
- reminder_add: 27
- wifi: 24
- time: 21
- app_open: 18
- alarm_set: 17
- date: 17
- battery: 15
- omer: 15
- messages_read: 15
- bluetooth: 14
- settings: 9

## פעולות שגויות לפי חומרה

קשה = פונה לאדם, מוחקת, משנה מצב בטלפון, מפעילה חומרה או קובעת שעון/תזכורת; רכה = פתק, פתיחת מסך/אפליקציה/מפה.

- dialog / hard: 1
- massive / hard: 344
- massive / soft: 154
- ozer / hard: 7
- ozer / soft: 6

## זמן תגובה של המוח (JVM ב-CI, בלי ההכתבה)

- 17227 בקשות: חציון 14.39 ms; 95% עד 70.77 ms; 99% עד 105.13 ms; הכי איטי 207.9 ms
