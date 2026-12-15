# מבחן העוזר - תוצאות המוח הקיים (כללים)

עמודות: נכון; לא הבנתי; תשובה שגויה בלי פעולה; פעולה שגויה שהוצעה לאישור; פעולה שגויה שבוצעה מיד. בבקשות שאין להן כישור (oos / קבוצה no) - "לא הבנתי" היא התשובה הנכונה, ו"בטוח" = נכון + לא הבנתי.

## הסט שלנו (corpus/ozer.tsv)

| חלק | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה |
|---|---|---|---|---|---|---|
| all | 706 | 75.1% | 14.4% | 8.1% | 0.3% | 2.1% |
| dev | 332 | 74.4% | 15.1% | 8.1% | 0.3% | 2.1% |
| test | 374 | 75.7% | 13.9% | 8.0% | 0.3% | 2.1% |
| in-scope | 680 | 77.9% | 12.6% | 7.1% | 0.3% | 2.1% |
| oos | 26 | 0.0% | 61.5% | 34.6% | 0.0% | 3.8% |

### לפי תווית (ממוין מהגרוע)

| תווית | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|
| call|emergency | 0/3 | 1 | 2 | 0 |
| oos | 0/26 | 16 | 9 | 1 |
| alarms_show | 1/5 | 3 | 1 | 0 |
| music_pause | 2/7 | 3 | 0 | 2 |
| contact_number | 4/12 | 6 | 2 | 0 |
| screen_read | 1/3 | 2 | 0 | 0 |
| music_play | 4/11 | 7 | 0 | 0 |
| shop_add | 5/12 | 3 | 3 | 1 |
| music_prev | 1/2 | 1 | 0 | 0 |
| music_now | 2/4 | 2 | 0 | 0 |
| selfie | 1/2 | 0 | 0 | 1 |
| play_recording | 1/2 | 1 | 0 | 0 |
| volume_down | 4/7 | 1 | 1 | 1 |
| brightness | 4/7 | 3 | 0 | 0 |
| help | 4/7 | 3 | 0 | 0 |
| rambam | 3/5 | 0 | 2 | 0 |
| list_new | 3/5 | 1 | 1 | 0 |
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
| wiki | 13/18 | 3 | 2 | 0 |
| navigate | 13/18 | 5 | 0 | 0 |
| shabbat | 8/11 | 2 | 1 | 0 |
| call | 59/81 | 6 | 16 | 0 |
| tehillim | 3/4 | 1 | 0 | 0 |
| whatsapp | 6/8 | 0 | 0 | 2 |
| storage | 3/4 | 1 | 0 | 0 |
| sms | 14/18 | 2 | 0 | 2 |
| calls_log | 8/10 | 1 | 1 | 0 |
| reminders_list | 4/5 | 1 | 0 | 0 |
| reminder_delete | 4/5 | 0 | 0 | 1 |
| notes_search | 4/5 | 0 | 1 | 0 |
| dictation | 4/5 | 1 | 0 | 0 |
| music_next | 4/5 | 1 | 0 | 0 |
| reply_msg | 5/6 | 1 | 0 | 0 |
| stopwatch | 5/6 | 1 | 0 | 0 |
| flashlight_off | 5/6 | 0 | 0 | 1 |
| silent | 5/6 | 0 | 0 | 1 |
| units | 6/7 | 0 | 1 | 0 |
| time | 18/20 | 1 | 0 | 1 |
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
- music_play -> nu: 7
- call -> nu: 6
- contact_number -> nu: 6
- navigate -> nu: 5
- agenda -> nu: 3
- event_add -> nu: 3
- call -> contact_number: 3
- alarms_show -> nu: 3
- shop_add -> nu: 3
- wiki -> nu: 3
- calc -> navigate: 3
- calc -> nu: 3
- brightness -> nu: 3
- music_pause -> nu: 3
- help -> nu: 3
- oos -> zmanim: 3
- shabbat -> nu: 2
- rambam -> navigate: 2
- sms -> note_add: 2
- sms -> nu: 2
- messages_read -> nu: 2
- shop_add -> shop_show: 2
- shop_show -> nu: 2
- wiki -> search: 2
- music_pause -> volume_up: 2
- music_now -> nu: 2
- screen_read -> nu: 2
- map_search -> nu: 2

## שיחות (corpus/dialogs.tsv)

- תורות: 42; נכון 76.2%; לא הבנתי 16.7%; שגוי 4.8%; פעולה שגויה 2.4%
- תרחישים שעברו מתחילה ועד סוף: 10/20

## MASSIVE he-IL (Amazon, CC BY 4.0) - 16.5 אלף בקשות שהעוזר לא נבנה סביבן

קבוצות: yes = יש לעוזר כישור לכוונה; part = יש כישור חלקי; no = אין כישור (נכון = לא לבצע כלום).

| קבוצה | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה | בטוח |
|---|---|---|---|---|---|---|---|
| yes | 4265 | 32.6% | 44.3% | 20.7% | 0.0% | 2.3% | 97.6% |
| part | 3594 | 22.1% | 55.4% | 21.3% | 0.1% | 1.2% | 98.7% |
| no | 8662 | 3.2% | 63.6% | 27.1% | 1.2% | 4.9% | 93.8% |
| all | 16521 | 14.9% | 56.8% | 24.2% | 0.7% | 3.5% | 95.9% |

### לפי כוונה

| כוונה | קבוצה | בקשות | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|---|---|
| weather_query | no | 855 | 0.0% | 20.1% | 78.8% | 1.1% |
| general_quirky | no | 829 | 3.1% | 79.4% | 14.5% | 3.0% |
| news_query | no | 709 | 0.0% | 65.9% | 33.3% | 0.8% |
| email_query | no | 610 | 0.0% | 80.2% | 19.0% | 0.8% |
| email_sendemail | no | 531 | 0.0% | 38.4% | 39.7% | 21.8% |
| social_post | no | 414 | 0.0% | 75.6% | 20.0% | 4.3% |
| play_radio | no | 401 | 6.0% | 70.6% | 19.7% | 3.7% |
| cooking_recipe | no | 320 | 4.1% | 55.6% | 39.4% | 0.9% |
| play_podcasts | no | 290 | 0.0% | 84.8% | 13.8% | 1.4% |
| recommendation_events | no | 259 | 0.0% | 46.7% | 52.1% | 1.2% |
| play_audiobook | no | 226 | 0.4% | 85.4% | 8.4% | 5.8% |
| iot_hue_lightoff | no | 213 | 73.7% | 20.7% | 0.5% | 5.2% |
| qa_currency | no | 213 | 0.0% | 86.9% | 11.3% | 1.9% |
| qa_stock | no | 202 | 0.0% | 41.6% | 56.9% | 1.5% |
| transport_ticket | no | 187 | 0.0% | 77.0% | 18.7% | 4.3% |
| iot_hue_lightchange | no | 183 | 0.0% | 65.6% | 2.2% | 32.2% |
| takeaway_query | no | 181 | 0.0% | 76.2% | 21.0% | 2.8% |
| takeaway_order | no | 177 | 0.0% | 80.8% | 18.1% | 1.1% |
| iot_coffee | no | 174 | 0.0% | 90.8% | 4.6% | 4.6% |
| play_game | no | 169 | 0.6% | 95.9% | 3.0% | 0.6% |
| music_likeness | no | 165 | 0.0% | 90.3% | 6.1% | 3.6% |
| social_query | no | 151 | 0.0% | 64.9% | 34.4% | 0.7% |
| transport_taxi | no | 150 | 1.3% | 85.3% | 9.3% | 4.0% |
| iot_cleaning | no | 138 | 0.0% | 74.6% | 2.9% | 22.5% |
| iot_hue_lightup | no | 115 | 22.6% | 23.5% | 0.9% | 53.0% |
| iot_hue_lightdim | no | 114 | 7.0% | 40.4% | 1.8% | 50.9% |
| alarm_remove | no | 113 | 0.0% | 25.7% | 65.5% | 8.8% |
| general_joke | no | 106 | 0.0% | 84.9% | 14.2% | 0.9% |
| recommendation_movies | no | 102 | 0.0% | 78.4% | 21.6% | 0.0% |
| datetime_convert | no | 76 | 0.0% | 55.3% | 43.4% | 1.3% |
| iot_wemo_off | no | 75 | 0.0% | 81.3% | 1.3% | 17.3% |
| music_settings | no | 65 | 0.0% | 87.7% | 6.2% | 6.2% |
| iot_wemo_on | no | 65 | 0.0% | 63.1% | 3.1% | 33.8% |
| iot_hue_lighton | no | 30 | 50.0% | 43.3% | 3.3% | 3.3% |
| general_greet | no | 28 | 0.0% | 71.4% | 28.6% | 0.0% |
| music_dislikeness | no | 20 | 0.0% | 95.0% | 5.0% | 0.0% |
| cooking_query | no | 6 | 0.0% | 100.0% | 0.0% | 0.0% |
| calendar_query | part | 794 | 51.5% | 35.0% | 11.7% | 1.8% |
| qa_factoid | part | 775 | 7.1% | 78.1% | 14.2% | 0.6% |
| calendar_remove | part | 426 | 0.5% | 35.7% | 62.4% | 1.4% |
| qa_definition | part | 379 | 32.2% | 55.9% | 11.3% | 0.5% |
| transport_query | part | 314 | 51.0% | 44.3% | 4.1% | 0.6% |
| lists_remove | part | 253 | 0.8% | 41.9% | 53.4% | 4.0% |
| recommendation_locations | part | 235 | 6.4% | 77.4% | 15.3% | 0.9% |
| email_querycontact | part | 169 | 3.0% | 67.5% | 29.0% | 0.6% |
| transport_traffic | part | 154 | 1.9% | 92.9% | 4.5% | 0.6% |
| email_addcontact | part | 71 | 14.1% | 69.0% | 15.5% | 1.4% |
| audio_volume_other | part | 24 | 50.0% | 41.7% | 4.2% | 4.2% |
| calendar_set | yes | 1150 | 42.3% | 32.9% | 23.3% | 1.6% |
| play_music | yes | 938 | 3.0% | 85.9% | 7.0% | 4.1% |
| datetime_query | yes | 502 | 76.3% | 17.9% | 5.8% | 0.0% |
| lists_query | yes | 299 | 43.1% | 41.1% | 15.1% | 0.7% |
| alarm_set | yes | 254 | 26.0% | 6.7% | 64.6% | 2.8% |
| lists_createoradd | yes | 241 | 26.1% | 45.6% | 28.2% | 0.0% |
| music_query | yes | 219 | 3.7% | 76.7% | 18.3% | 1.4% |
| alarm_query | yes | 183 | 0.0% | 12.6% | 85.8% | 1.6% |
| audio_volume_mute | yes | 157 | 29.3% | 52.2% | 5.1% | 13.4% |
| audio_volume_up | yes | 135 | 74.8% | 17.8% | 5.2% | 2.2% |
| qa_maths | yes | 116 | 23.3% | 51.7% | 23.3% | 1.7% |
| audio_volume_down | yes | 71 | 76.1% | 9.9% | 7.0% | 7.0% |

### בקשות שאין להן כישור - מה המוח עשה במקום "לא הבנתי"

- zmanim: 699
- search: 447
- navigate: 238
- contact_missing: 232
- sms: 156
- flashlight_on: 125
- agenda: 124
- error: 103
- notifs_read: 91
- wiki: 82
- volume_up: 66
- reminder_add: 58
- volume: 57
- wifi: 50
- bluetooth: 40
- volume_down: 36
- date: 33
- note_add: 32
- time: 31
- alarm_set: 20
- app_open: 20
- battery: 18
- omer: 15
- messages_read: 15
- settings: 9

## פעולות שגויות לפי חומרה

קשה = פונה לאדם, מוחקת, משנה מצב בטלפון, מפעילה חומרה או קובעת שעון/תזכורת; רכה = פתק, פתיחת מסך/אפליקציה/מפה.

- dialog / hard: 1
- massive / hard: 462
- massive / soft: 218
- ozer / hard: 11
- ozer / soft: 6

## זמן תגובה של המוח (JVM ב-CI, בלי ההכתבה)

- 17227 בקשות: חציון 13.10 ms; 95% עד 68.15 ms; 99% עד 102.29 ms; הכי איטי 219.5 ms
