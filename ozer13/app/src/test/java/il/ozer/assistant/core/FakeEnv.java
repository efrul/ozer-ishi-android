package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Env בזיכרון לבדיקות: זמן קבוע, קבצים והגדרות במפה, אנשי קשר ואפליקציות לפי הבדיקה, ותיעוד של כל מה שנשלח. */
class FakeEnv implements Env {
    final Calendar now = Calendar.getInstance();
    final Map<String, String> files = new HashMap<>();
    final Map<String, String> prefs = new HashMap<>();
    final List<Contact> contacts = new ArrayList<>();
    final List<App> apps = new ArrayList<>();
    final List<Call> callLog = new ArrayList<>();
    final List<Sms> inbox = new ArrayList<>();
    final List<CalEvent> calendar = new ArrayList<>();
    final Set<String> denied = new HashSet<>();
    /** "מספר|טקסט". */
    final List<String> sent = new ArrayList<>();
    /** "שם|טקסט|קוד". */
    final List<String> macros = new ArrayList<>();
    final Map<Integer, Long> scheduled = new HashMap<>();
    final List<String> log = new ArrayList<>();
    /** מצבי צלצול שהתבקשו (0 שקט, 1 רטט, 2 רגיל). */
    final List<Integer> ringerCalls = new ArrayList<>();
    Boolean torchOn;
    boolean macroApp;
    int volume = 50;

    FakeEnv(int year, int month, int day, int hour, int minute) {
        now.clear();
        now.set(year, month, day, hour, minute, 0);
    }

    void advance(int minutes) {
        now.add(Calendar.MINUTE, minutes);
    }

    @Override
    public Calendar now() {
        return (Calendar) now.clone();
    }

    @Override
    public long elapsed() {
        return now.getTimeInMillis();
    }

    @Override
    public String read(String name) {
        return files.get(name);
    }

    @Override
    public void write(String name, String text) {
        files.put(name, text);
    }

    @Override
    public String pref(String key, String def) {
        String v = prefs.get(key);
        return v == null ? def : v;
    }

    @Override
    public void setPref(String key, String value) {
        if (value == null) prefs.remove(key);
        else prefs.put(key, value);
    }

    @Override
    public boolean granted(String perm) {
        return !denied.contains(perm);
    }

    @Override
    public void log(String msg) {
        log.add(msg);
    }

    @Override
    public List<Contact> contacts() {
        return new ArrayList<>(contacts);
    }

    @Override
    public List<Call> calls(int max) {
        return new ArrayList<>(callLog.subList(0, Math.min(max, callLog.size())));
    }

    @Override
    public List<Sms> messages(boolean unreadOnly, int max) {
        List<Sms> l = new ArrayList<>();
        for (Sms s : inbox) if ((!unreadOnly || !s.read) && l.size() < max) l.add(s);
        return l;
    }

    @Override
    public boolean canSms() {
        return granted(SMS);
    }

    @Override
    public String sendSms(String number, String text) {
        sent.add(number + "|" + text);
        return null;
    }

    @Override
    public List<CalEvent> events(long from, long to) {
        if (!granted(CALENDAR)) return null;
        List<CalEvent> l = new ArrayList<>();
        for (CalEvent e : calendar) if (e.end > from && e.begin < to) l.add(e);
        return l;
    }

    @Override
    public void schedule(int id, long at, String text) {
        scheduled.put(id, at);
    }

    @Override
    public void unschedule(int id) {
        scheduled.remove(id);
    }

    @Override
    public int[] battery() {
        return new int[]{76, 0};
    }

    @Override
    public String torch(boolean on) {
        torchOn = on;
        return null;
    }

    @Override
    public int volume(String stream, int dir) {
        if (dir == 1) volume = Math.min(100, volume + 10);
        else if (dir == -1) volume = Math.max(0, volume - 10);
        else if (dir == 2) volume = 100;
        else if (dir == -2) volume = 0;
        return volume;
    }

    @Override
    public int setVolume(String stream, int pct) {
        volume = pct;
        return volume;
    }

    @Override
    public List<App> apps() {
        return new ArrayList<>(apps);
    }

    final List<App> navApps = new ArrayList<>();

    @Override
    public List<App> navApps() {
        return new ArrayList<>(navApps);
    }

    @Override
    public boolean macroApp() {
        return macroApp;
    }

    /** מובידוס מזויפת (null = לא מותקנת), השאילתות שנשלחו אליה, ומיקום אחרון ({רוחב, אורך, דיוק, זמן}). */
    FakeMoovidos moovidos;
    final List<String> moovidosQueries = new ArrayList<>();
    double[] location;

    @Override
    public boolean moovidosApp() {
        return moovidos != null;
    }

    @Override
    public String moovidos(String query) {
        moovidosQueries.add(query);
        return moovidos == null ? null : moovidos.answer(query);
    }

    @Override
    public double[] lastLocation() {
        return location;
    }

    @Override
    public String sendMacro(String name, String text, String replyId) {
        macros.add(name + "|" + text + "|" + replyId);
        return null;
    }

    /** מודל ההבנה: בקשה -> הפלט שלו (קריאה בכל שורה); בלי ערך - אין מודל. */
    final Map<String, String> llmOut = new HashMap<>();
    final List<String> llmAsked = new ArrayList<>();

    @Override
    public String llm(String text) {
        llmAsked.add(text);
        return llmOut.get(text);
    }

    /** כרטיסי כלים מ"אפליקציות": {חבילה, שם, JSON}. */
    final List<String[]> appTools = new ArrayList<>();

    @Override
    public List<String[]> appTools() {
        return new ArrayList<>(appTools);
    }

    @Override
    public String ringer(int mode) {
        ringerCalls.add(mode);
        return "לא זמין"; // כמו ברירת המחדל, רק נרשם
    }
}
