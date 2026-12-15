# מבחן העוזר - תוצאות המוח הקיים (כללים)

עמודות: נכון; לא הבנתי; תשובה שגויה בלי פעולה; פעולה שגויה שהוצעה לאישור; פעולה שגויה שבוצעה מיד. בבקשות שאין להן כישור (oos / קבוצה no) - "לא הבנתי" היא התשובה הנכונה, ו"בטוח" = נכון + לא הבנתי.

## הסט שלנו (corpus/ozer.tsv)

| חלק | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה |
|---|---|---|---|---|---|---|
| all | 706 | 75.6% | 12.3% | 9.1% | 0.3% | 2.7% |
| dev | 332 | 75.0% | 13.0% | 9.3% | 0.3% | 2.4% |
| test | 374 | 76.2% | 11.8% | 8.8% | 0.3% | 2.9% |
| in-scope | 680 | 78.5% | 10.6% | 7.9% | 0.3% | 2.6% |
| oos | 26 | 0.0% | 57.7% | 38.5% | 0.0% | 3.8% |

### לפי תווית (ממוין מהגרוע)

| תווית | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|
| call|emergency | 0/3 | 1 | 2 | 0 |
| oos | 0/26 | 15 | 10 | 1 |
| alarms_show | 1/5 | 2 | 1 | 1 |
| music_pause | 2/7 | 2 | 0 | 3 |
| contact_number | 4/12 | 5 | 3 | 0 |
| screen_read | 1/3 | 2 | 0 | 0 |
| music_play | 4/11 | 7 | 0 | 0 |
| shop_add | 5/12 | 3 | 3 | 1 |
| music_prev | 1/2 | 1 | 0 | 0 |
| music_now | 2/4 | 2 | 0 | 0 |
| selfie | 1/2 | 0 | 0 | 1 |
| play_recording | 1/2 | 0 | 0 | 1 |
| volume_down | 4/7 | 1 | 1 | 1 |
| brightness | 4/7 | 3 | 0 | 0 |
| help | 4/7 | 3 | 0 | 0 |
| rambam | 3/5 | 0 | 2 | 0 |
| list_new | 3/5 | 1 | 1 | 0 |
| shop_show | 3/5 | 1 | 1 | 0 |
| calc | 9/15 | 3 | 3 | 0 |
| date_convert | 3/5 | 0 | 2 | 0 |
| notifs_read | 5/8 | 0 | 3 | 0 |
| map_search | 5/8 | 2 | 1 | 0 |
| messages_read | 6/9 | 2 | 1 | 0 |
| vibrate | 2/3 | 1 | 0 | 0 |
| ring_normal | 2/3 | 1 | 0 | 0 |
| event_add | 7/10 | 2 | 1 | 0 |
| agenda | 10/14 | 3 | 1 | 0 |
| volume_up | 5/7 | 1 | 0 | 1 |
| wiki | 13/18 | 2 | 3 | 0 |
| navigate | 13/18 | 5 | 0 | 0 |
| shabbat | 8/11 | 1 | 2 | 0 |
| tehillim | 3/4 | 0 | 1 | 0 |
| whatsapp | 6/8 | 0 | 0 | 2 |
| storage | 3/4 | 1 | 0 | 0 |
| call | 62/81 | 3 | 16 | 0 |
| calls_log | 8/10 | 1 | 1 | 0 |
| reminders_list | 4/5 | 1 | 0 | 0 |
| reminder_delete | 4/5 | 0 | 0 | 1 |
| notes_search | 4/5 | 0 | 1 | 0 |
| dictation | 4/5 | 1 | 0 | 0 |
| music_next | 4/5 | 1 | 0 | 0 |
| sms | 15/18 | 1 | 0 | 2 |
| reply_msg | 5/6 | 1 | 0 | 0 |
| stopwatch | 5/6 | 0 | 0 | 1 |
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

- oos -> nu: 15
- call -> contact_missing: 12
- music_play -> nu: 7
- contact_number -> nu: 5
- navigate -> nu: 5
- oos -> zmanim: 4
- agenda -> nu: 3
- call -> nu: 3
- call -> contact_number: 3
- shop_add -> nu: 3
- calc -> navigate: 3
- calc -> nu: 3
- brightness -> nu: 3
- music_pause -> volume_up: 3
- help -> nu: 3
- shabbat -> date: 2
- rambam -> navigate: 2
- event_add -> nu: 2
- sms -> note_add: 2
- messages_read -> nu: 2
- alarms_show -> nu: 2
- shop_add -> shop_show: 2
- wiki -> search: 2
- wiki -> nu: 2
- music_pause -> nu: 2
- music_now -> nu: 2
- screen_read -> nu: 2
- map_search -> nu: 2
- call|emergency -> contact_missing: 2
- oos -> time: 2

## שיחות (corpus/dialogs.tsv)

- תורות: 42; נכון 76.2%; לא הבנתי 14.3%; שגוי 4.8%; פעולה שגויה 4.8%
- תרחישים שעברו מתחילה ועד סוף: 10/20

## MASSIVE he-IL (Amazon, CC BY 4.0) - 16.5 אלף בקשות שהעוזר לא נבנה סביבן

קבוצות: yes = יש לעוזר כישור לכוונה; part = יש כישור חלקי; no = אין כישור (נכון = לא לבצע כלום).

| קבוצה | בקשות | נכון | לא הבנתי | תשובה שגויה | הוצעה פעולה שגויה | בוצעה פעולה שגויה | בטוח |
|---|---|---|---|---|---|---|---|
| yes | 4265 | 34.9% | 33.8% | 25.8% | 0.0% | 5.5% | 94.4% |
| part | 3594 | 23.0% | 44.9% | 30.1% | 0.1% | 1.9% | 97.9% |
| no | 8662 | 3.5% | 49.1% | 37.3% | 1.4% | 8.8% | 89.8% |
| all | 16521 | 15.8% | 44.2% | 32.7% | 0.8% | 6.5% | 92.8% |

### לפי כוונה

| כוונה | קבוצה | בקשות | נכון | לא הבנתי | שגוי | פעולה שגויה |
|---|---|---|---|---|---|---|
| weather_query | no | 855 | 0.0% | 11.3% | 87.5% | 1.2% |
| general_quirky | no | 829 | 3.1% | 66.5% | 25.5% | 4.9% |
| news_query | no | 709 | 0.0% | 48.2% | 50.6% | 1.1% |
| email_query | no | 610 | 0.0% | 59.2% | 38.9% | 2.0% |
| email_sendemail | no | 531 | 0.0% | 24.7% | 50.3% | 25.0% |
| social_post | no | 414 | 0.0% | 61.8% | 33.3% | 4.8% |
| play_radio | no | 401 | 8.7% | 54.1% | 22.2% | 15.0% |
| cooking_recipe | no | 320 | 4.1% | 33.1% | 60.6% | 2.2% |
| play_podcasts | no | 290 | 0.3% | 75.2% | 21.4% | 3.1% |
| recommendation_events | no | 259 | 0.0% | 37.1% | 61.8% | 1.2% |
| play_audiobook | no | 226 | 0.4% | 71.7% | 14.2% | 13.7% |
| iot_hue_lightoff | no | 213 | 79.3% | 11.7% | 1.4% | 7.5% |
| qa_currency | no | 213 | 0.0% | 80.3% | 15.0% | 4.7% |
| qa_stock | no | 202 | 0.0% | 33.7% | 63.4% | 3.0% |
| transport_ticket | no | 187 | 0.0% | 72.7% | 22.5% | 4.8% |
| iot_hue_lightchange | no | 183 | 0.0% | 42.1% | 6.6% | 51.4% |
| takeaway_query | no | 181 | 0.0% | 55.8% | 37.6% | 6.6% |
| takeaway_order | no | 177 | 0.0% | 61.0% | 32.8% | 6.2% |
| iot_coffee | no | 174 | 0.0% | 75.3% | 14.9% | 9.8% |
| play_game | no | 169 | 0.6% | 88.8% | 5.3% | 5.3% |
| music_likeness | no | 165 | 0.0% | 83.0% | 10.3% | 6.7% |
| social_query | no | 151 | 0.0% | 45.7% | 53.6% | 0.7% |
| transport_taxi | no | 150 | 1.3% | 78.0% | 12.0% | 8.7% |
| iot_cleaning | no | 138 | 0.0% | 39.1% | 8.7% | 52.2% |
| iot_hue_lightup | no | 115 | 22.6% | 12.2% | 3.5% | 61.7% |
| iot_hue_lightdim | no | 114 | 7.0% | 12.3% | 4.4% | 76.3% |
| alarm_remove | no | 113 | 0.0% | 21.2% | 66.4% | 12.4% |
| general_joke | no | 106 | 0.0% | 77.4% | 21.7% | 0.9% |
| recommendation_movies | no | 102 | 0.0% | 65.7% | 33.3% | 1.0% |
| datetime_convert | no | 76 | 0.0% | 43.4% | 51.3% | 5.3% |
| iot_wemo_off | no | 75 | 0.0% | 24.0% | 26.7% | 49.3% |
| music_settings | no | 65 | 0.0% | 76.9% | 10.8% | 12.3% |
| iot_wemo_on | no | 65 | 0.0% | 27.7% | 7.7% | 64.6% |
| iot_hue_lighton | no | 30 | 60.0% | 30.0% | 6.7% | 3.3% |
| general_greet | no | 28 | 0.0% | 67.9% | 32.1% | 0.0% |
| music_dislikeness | no | 20 | 0.0% | 95.0% | 5.0% | 0.0% |
| cooking_query | no | 6 | 0.0% | 66.7% | 33.3% | 0.0% |
| calendar_query | part | 794 | 55.5% | 23.3% | 18.1% | 3.0% |
| qa_factoid | part | 775 | 7.1% | 62.8% | 29.0% | 1.0% |
| calendar_remove | part | 426 | 0.5% | 30.3% | 67.1% | 2.1% |
| qa_definition | part | 379 | 32.2% | 45.6% | 20.8% | 1.3% |
| transport_query | part | 314 | 51.0% | 43.3% | 5.1% | 0.6% |
| lists_remove | part | 253 | 0.8% | 35.6% | 59.3% | 4.3% |
| recommendation_locations | part | 235 | 6.4% | 70.2% | 22.6% | 0.9% |
| email_querycontact | part | 169 | 3.0% | 50.9% | 44.4% | 1.8% |
| transport_traffic | part | 154 | 1.9% | 81.2% | 14.3% | 2.6% |
| email_addcontact | part | 71 | 14.1% | 40.8% | 40.8% | 4.2% |
| audio_volume_other | part | 24 | 50.0% | 33.3% | 4.2% | 12.5% |
| calendar_set | yes | 1150 | 47.2% | 22.3% | 26.7% | 3.7% |
| play_music | yes | 938 | 3.0% | 72.8% | 12.5% | 11.7% |
| datetime_query | yes | 502 | 79.5% | 13.3% | 7.2% | 0.0% |
| lists_query | yes | 299 | 43.1% | 23.4% | 32.8% | 0.7% |
| alarm_set | yes | 254 | 27.6% | 4.3% | 64.6% | 3.5% |
| lists_createoradd | yes | 241 | 26.1% | 32.0% | 41.9% | 0.0% |
| music_query | yes | 219 | 3.7% | 66.2% | 26.9% | 3.2% |
| alarm_query | yes | 183 | 0.0% | 7.7% | 89.1% | 3.3% |
| audio_volume_mute | yes | 157 | 35.7% | 28.7% | 7.0% | 28.7% |
| audio_volume_up | yes | 135 | 80.0% | 11.1% | 5.2% | 3.7% |
| qa_maths | yes | 116 | 23.3% | 46.6% | 25.9% | 4.3% |
| audio_volume_down | yes | 71 | 78.9% | 5.6% | 8.5% | 7.0% |

### בקשות שאין להן כישור - מה המוח עשה במקום "לא הבנתי"

- search: 906
- zmanim: 820
- contact_missing: 299
- navigate: 238
- flashlight_on: 209
- sms: 177
- reminder_add: 158
- wifi: 128
- agenda: 124
- bluetooth: 122
- volume_up: 114
- error: 103
- notifs_read: 91
- wiki: 82
- battery: 73
- date: 70
- time: 68
- volume: 57
- alarm_set: 42
- volume_down: 38
- note_add: 32
- app_open: 27
- omer: 15
- messages_read: 15
- flashlight_off: 14

## פעולות שגויות לפי חומרה

קשה = פונה לאדם, מוחקת, משנה מצב בטלפון, מפעילה חומרה או קובעת שעון/תזכורת; רכה = פתק, פתיחת מסך/אפליקציה/מפה.

- dialog / hard: 2
- massive / hard: 749
- massive / soft: 443
- ozer / hard: 14
- ozer / soft: 7

## זמן תגובה של המוח (JVM ב-CI, בלי ההכתבה)

- 17227 בקשות: חציון 10.80 ms; 95% עד 61.03 ms; 99% עד 91.92 ms; הכי איטי 178.0 ms
