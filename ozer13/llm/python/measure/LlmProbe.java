package il.ozer.assistant.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** כלי מדידה זמני (לא במאגר): מריץ כל שורה מ-probe.in דרך מוח טרי ב-FakeEnv וכותב JSON לכל שורה ל-probe.out. */
public class LlmProbe {
    static FakeEnv env() {
        FakeEnv env = new FakeEnv(2026, Calendar.DECEMBER, 14, 8, 30);
        String[][] cs = {{"משה כהן", "050-1234567"}, {"רחל לוי", "054-1112222"}, {"אבא", "052-7654321"}, {"אמא", "052-1111111"},
                {"טליה", "053-4445555"}, {"סבתא", "02-5555555"}, {"יעקב כהן", "053-3333333"}, {"דוד", "054-2222222"}};
        for (String[] c : cs) env.contacts.add(new Env.Contact(c[0], c[1]));
        String[][] as = {{"רדיו FM", "com.example.radio"}, {"WhatsApp", "com.whatsapp"}, {"מחשבון", "com.example.calc"},
                {"ספוטיפיי", "com.example.music"}, {"קולמוס", "com.example.kulmus"}, {"גלריה", "com.example.gallery"},
                {"מובידוס", "ari.moovidos.com"}, {"Waze", "com.waze"}};
        for (String[] a : as) env.apps.add(new Env.App(a[0], a[1]));
        env.moovidos = new FakeMoovidos(env::now);
        return env;
    }

    @org.junit.Test
    public void run() throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
        List<String> lines = Files.readAllLines(Paths.get(System.getProperty("probe.in")), StandardCharsets.UTF_8);
        String lp = System.getProperty("probe.llm");
        JSONObject llm = lp == null ? null : new JSONObject(new String(Files.readAllBytes(Paths.get(lp)), StandardCharsets.UTF_8));
        List<String> out = new ArrayList<>();
        for (String s : lines) {
            if (s.isBlank()) continue;
            FakeEnv env = env();
            if (llm != null && llm.has(s)) env.llmOut.put(s, llm.getString(s));
            Brain b = new Brain(env);
            Reply r = b.handle(s);
            JSONObject o = new JSONObject();
            o.put("in", s);
            o.put("title", r.title == null ? "" : r.title);
            o.put("icon", r.icon == null ? "" : r.icon);
            o.put("error", r.error);
            o.put("ask", r.ask);
            o.put("hero", r.hero == null ? "" : r.hero);
            o.put("text", r.text == null ? "" : r.text.length() > 160 ? r.text.substring(0, 160) : r.text);
            JSONArray acts = new JSONArray();
            for (Action a : r.actions) acts.put(a.kind + ":" + a.arg);
            o.put("actions", acts);
            o.put("log", new JSONArray(env.log));
            o.put("moovidos", new JSONArray(env.moovidosQueries));
            o.put("asked", !env.llmAsked.isEmpty());
            out.add(o.toString());
        }
        Files.write(Paths.get(System.getProperty("probe.out")), out, StandardCharsets.UTF_8);
    }
}
