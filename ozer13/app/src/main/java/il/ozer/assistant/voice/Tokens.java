package il.ozer.assistant.voice;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** מילון הטוקנים (tokens.txt): "חלק-מילה מזהה" בכל שורה; '▁' מסמן רווח. */
public final class Tokens {
    private final List<String> pieces = new ArrayList<>();

    public Tokens(InputStream in) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.replace("\r", "");
                int sp = line.lastIndexOf(' ');
                if (sp <= 0) continue;
                int id;
                try {
                    id = Integer.parseInt(line.substring(sp + 1).trim());
                } catch (NumberFormatException e) {
                    continue;
                }
                while (pieces.size() <= id) pieces.add("");
                String piece = line.substring(0, sp);
                // <blk>, <unk> וכדומה - לא חלק מהטקסט
                pieces.set(id, piece.startsWith("<") && piece.endsWith(">") ? "" : piece);
            }
        }
        if (pieces.size() < 100) throw new IOException("tokens.txt: only " + pieces.size() + " tokens");
    }

    public int size() {
        return pieces.size();
    }

    public String text(int[] ids) {
        StringBuilder sb = new StringBuilder();
        for (int id : ids) if (id >= 0 && id < pieces.size()) sb.append(pieces.get(id));
        return sb.toString().replace('▁', ' ').replaceAll("\\s+", " ").trim();
    }
}
