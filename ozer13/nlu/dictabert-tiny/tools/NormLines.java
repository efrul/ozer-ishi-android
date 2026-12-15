import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** כל שורה מ-stdin -> Txt.normalize שלה (הטקסט שהמוח מעביר למסווג), בשורה אחת ב-stdout. */
public class NormLines {
    public static void main(String[] a) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        PrintStream out = new PrintStream(System.out, true, "UTF-8");
        for (String l; (l = r.readLine()) != null; ) out.println(il.ozer.assistant.core.Txt.normalize(l));
    }
}
