package il.ozer.assistant.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Test harness (not part of the app): loads a tool-card file with the app's own parser and matcher. */
public final class CardCheck {
    public static void main(String[] a) throws Exception {
        String json = new String(Files.readAllBytes(Paths.get(a[0])), StandardCharsets.UTF_8);
        List<String> errors = new ArrayList<>();
        List<Tools.Tool> tools = Tools.parse("file:test", false, json, errors);
        System.out.println("tools parsed: " + tools.size() + ", errors: " + errors.size());
        for (String e : errors) System.out.println("  ERROR " + e);
        Tools.Scorer sc = (type, v) -> {
            if (Tools.MINUTES.equals(type)) return ToolMinutes.ok(v) ? 1 : -1;
            return 0;
        };
        int bad = 0, n = 0;
        // every example, with optional words kept and with them dropped, must come back to its own tool
        for (Tools.Tool t : tools) {
            for (String e : t.examples) {
                for (String s : new String[]{e.replace("[", "").replace("]", ""), e.replaceAll("\\[[^\\]]*\\]\\s*", "")}) {
                    s = s.replace("{זמן}", "חמש דקות");
                    n++;
                    Tools.Match m = Tools.match(tools, Txt.normalize(s), sc);
                    if (m == null || m.tool != t) {
                        bad++;
                        System.out.println("  MISMATCH \"" + s + "\" -> " + (m == null ? "null" : m.tool.id) + " (expected " + t.id + ")");
                    }
                }
            }
        }
        System.out.println("example sentences checked: " + n + ", wrong: " + bad);
        // sentences from a file: "expected id or -" TAB sentence
        if (a.length > 1) {
            int wrong = 0, total = 0;
            for (String line : Files.readAllLines(Paths.get(a[1]), StandardCharsets.UTF_8)) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\t", 2);
                total++;
                Tools.Match m = Tools.match(tools, Txt.normalize(p[1]), sc);
                String got = m == null ? "-" : m.tool.id;
                String text = m == null ? "" : Tools.fill(m.tool.text, fillMinutes(m.values), false);
                if (!got.equals(p[0])) {
                    wrong++;
                    System.out.println("  WRONG \"" + p[1] + "\" -> " + got + " (expected " + p[0] + ")");
                } else if (m != null && p[1].contains("אחרי")) {
                    System.out.println("  ok \"" + p[1] + "\" -> " + got + " text=\"" + text + "\"");
                }
            }
            System.out.println("test sentences: " + total + ", wrong: " + wrong);
        }
    }

    static Map<String, String> fillMinutes(Map<String, String> v) {
        Map<String, String> out = new java.util.LinkedHashMap<>(v);
        for (Map.Entry<String, String> e : v.entrySet()) out.put(e.getKey(), String.valueOf(ToolMinutes.minutes(e.getValue())));
        return out;
    }
}
/** Same logic as ToolSkills.minutes (copied for the test harness). */
final class ToolMinutes {
    static int minutes(String v) {
        String[] w = v.split(" ");
        int[] used = {0};
        int m = HebNum.duration(w, 0, used);
        return used[0] == w.length ? m : 0;
    }
    static boolean ok(String v) { return minutes(v) > 0; }
}
