import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import il.ozer.assistant.nlu.Nlu;
import il.ozer.assistant.nlu.Prediction;

/** כל שורה מ-stdin -> טקסט ואחריו ההסתברויות של intent_v2 (בסדר התוויות של המודל), מופרד בטאבים. */
public class LrPredict {
    public static void main(String[] a) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        PrintStream out = new PrintStream(System.out, true, "UTF-8");
        for (String l; (l = r.readLine()) != null; ) {
            Prediction p = Nlu.INSTANCE.classify(l);
            StringBuilder sb = new StringBuilder(l.replace('\t', ' '));
            for (double x : p.getProbs()) sb.append('\t').append(x);
            out.println(sb);
        }
    }
}
