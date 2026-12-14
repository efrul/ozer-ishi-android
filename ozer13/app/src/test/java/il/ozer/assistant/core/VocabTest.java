package il.ozer.assistant.core;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/**
 * אוצר המילים של התיקון ({@link Vocab}) תואם את הקוד: כל מילה עברית בתבנית של כלל (מחרוזת עם תווי regex,
 * או ארגומנט ישיר של matches/contains/startsWith/endsWith/equals/compile) ובקובצי הלקסיקון.
 * יצירה מחדש אחרי שינוי בכללים: להריץ את הבדיקה עם -Dvocab.write=true (למשל
 * {@code .claude/skills/ozer13/scripts/lint/coretest.sh --write-vocab}).
 */
public class VocabTest {
    /** קבצים שכל המחרוזות בהם נכנסות (רשימות מילים, לא תשובות). */
    static final Set<String> LEXICON = new HashSet<>(Arrays.asList(
            "Examples.java", "Suggest.java", "Holidays.java", "Units.java", "NavApps.java", "Parasha.java", "HebNum.java"));
    private static final Pattern WORD = Pattern.compile("[א-ת]{2,}");
    private static final Pattern CALL = Pattern.compile("(matches|contains|startsWith|endsWith|equals|compile|indexOf)\\(\\s*$");

    static File coreDir() {
        String[] tries = {"src/main/java/il/ozer/assistant/core", "app/src/main/java/il/ozer/assistant/core",
                "ozer13/app/src/main/java/il/ozer/assistant/core"};
        for (String t : tries) {
            File f = new File(t);
            if (new File(f, "Brain.java").isFile()) return f;
        }
        return null;
    }

    /** המחרוזות בקובץ Java (בלי הערות ובלי תווים בודדים), כל אחת עם הטקסט שלפניה בשורה. */
    static List<String[]> literals(String src) {
        List<String[]> out = new ArrayList<>();
        int i = 0, n = src.length();
        while (i < n) {
            char c = src.charAt(i);
            if (c == '/' && i + 1 < n && src.charAt(i + 1) == '/') {
                while (i < n && src.charAt(i) != '\n') i++;
            } else if (c == '/' && i + 1 < n && src.charAt(i + 1) == '*') {
                int e = src.indexOf("*/", i + 2);
                i = e < 0 ? n : e + 2;
            } else if (c == '\'') {
                i++;
                while (i < n && src.charAt(i) != '\'') i += src.charAt(i) == '\\' ? 2 : 1;
                i++;
            } else if (c == '"') {
                int start = ++i;
                StringBuilder sb = new StringBuilder();
                while (i < n && src.charAt(i) != '"') {
                    if (src.charAt(i) == '\\' && i + 1 < n) {
                        sb.append(src.charAt(i)).append(src.charAt(i + 1));
                        i += 2;
                    } else {
                        sb.append(src.charAt(i++));
                    }
                }
                int lineStart = src.lastIndexOf('\n', start - 1) + 1;
                out.add(new String[]{sb.toString(), src.substring(lineStart, start - 1)});
                i++;
            } else {
                i++;
            }
        }
        return out;
    }

    static boolean regexLike(String lit) {
        return lit.matches(".*([|^$\\[]|\\\\\\\\s|\\.\\*).*");
    }

    /** אוצר המילים כפי שהוא נגזר מהקוד עכשיו. */
    static TreeSet<String> derive(File dir) throws IOException {
        TreeSet<String> words = new TreeSet<>();
        File[] files = dir.listFiles((d, name) -> name.endsWith(".java") && !name.equals("Vocab.java"));
        assertTrue(files != null && files.length > 0);
        for (File f : files) {
            String src = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            boolean lex = LEXICON.contains(f.getName());
            for (String[] l : literals(src)) {
                if (!lex && !regexLike(l[0]) && !CALL.matcher(l[1]).find()) continue;
                Matcher m = WORD.matcher(l[0]);
                while (m.find()) words.add(m.group());
            }
        }
        return words;
    }

    static String generated(TreeSet<String> words) {
        StringBuilder sb = new StringBuilder("    static final String WORDS = \"\"");
        StringBuilder line = new StringBuilder();
        for (String w : words) {
            if (line.length() + w.length() > 90) {
                sb.append("\n            + \"").append(line).append('"');
                line.setLength(0);
            }
            line.append(w).append(' ');
        }
        if (line.length() > 0) sb.append("\n            + \"").append(line.toString().trim()).append('"');
        return sb.append(";\n").toString();
    }

    @Test
    public void vocabularyMatchesRules() throws IOException {
        File dir = coreDir();
        if (dir == null) fail("core sources not found from " + new File(".").getAbsolutePath());
        TreeSet<String> derived = derive(dir);
        File vocab = new File(dir, "Vocab.java");
        if (Boolean.getBoolean("vocab.write")) {
            String src = new String(Files.readAllBytes(vocab.toPath()), StandardCharsets.UTF_8);
            int a = src.indexOf("    // BEGIN GENERATED\n"), b = src.indexOf("    // END GENERATED");
            assertTrue(a >= 0 && b > a);
            src = src.substring(0, a) + "    // BEGIN GENERATED\n" + generated(derived) + src.substring(b);
            Files.write(vocab.toPath(), src.getBytes(StandardCharsets.UTF_8));
            System.out.println("Vocab.java: " + derived.size() + " words");
            return;
        }
        Set<String> have = new HashSet<>(Arrays.asList(Vocab.list()));
        TreeSet<String> missing = new TreeSet<>(derived), stale = new TreeSet<>(have);
        missing.removeAll(have);
        stale.removeAll(derived);
        if (!missing.isEmpty() || !stale.isEmpty()) {
            fail("Vocab.java לא תואם את הכללים - ליצור מחדש: .claude/skills/ozer13/scripts/lint/coretest.sh --write-vocab"
                    + "\nחסרות: " + missing + "\nמיותרות: " + stale);
        }
    }
}
