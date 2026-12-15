// מקור: "עוזר אישי" של יאיר דניאל (github.com/YairDaniel11/ozer-ishi-android, Calc.java), כמעט כמו שהוא.
package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * מחשבון בעברית מדוברת: "כמה זה שבע כפול שמונה", "15 אחוז מ-240", "100 חלקי 3", "12+5*2",
 * "2 בחזקת 10", "השורש של 144", "שליש של 600".
 * מחזיר null אם הטקסט אינו תרגיל.
 */
final class Calc {
    private Calc() { }

    /** תוצאה: הביטוי כפי שהובן, והערך. */
    static final class Result {
        final String expr;
        final double value;
        final String error;

        Result(String expr, double value, String error) {
            this.expr = expr;
            this.value = value;
            this.error = error;
        }
    }

    private static final String PCT = "%";

    /** משפט שהוא תרגיל חשבון מלא ותקין (לבדיקה מוקדמת, לפני כללים רחבים כמו תחבורה). */
    static boolean isMath(String text) {
        Result r = eval(text);
        return r != null && r.error == null;
    }

    static Result eval(String text) {
        String s = " " + text + " ";
        // סימנים -> מילים מופרדות
        s = s.replace("×", " * ").replace("÷", " / ").replace("+", " + ").replace("*", " * ").replace("^", " ^ ").replace("√", " שורש ")
                .replace("/", " / ").replace("(", " ( ").replace(")", " ) ").replace("%", " אחוז ");
        // מינוס בין מספרים (לא "מ-240")
        s = s.replaceAll("(\\d)\\s*-\\s*(\\d)", "$1 - $2");
        s = s.replaceAll(" מ-", " מ");
        String[] w = s.trim().split("\\s+");
        List<String> tok = new ArrayList<>();
        StringBuilder shown = new StringBuilder();
        int i = 0;
        boolean anyOp = false;
        while (i < w.length) {
            String a = w[i];
            String op = op(w, i);
            if (op != null) {
                // "לחלק ל 3", "מחולק ב 3" - מילת היחס שייכת לאופרטור
                int used = (a.equals("לחלק") || a.equals("מחולק")) && i + 1 < w.length
                        && (w[i + 1].equals("ל") || w[i + 1].equals("ב")) ? 2 : 1;
                tok.add(op);
                // "15% מ-240" - בלי רווחים סביב האחוז, כמו שכותבים בעברית
                if (op.equals(PCT)) shown.append("% מ-");
                else shown.append(' ').append(op).append(' ');
                anyOp = true;
                i += used;
                // "לחלק ל3", "לחלק לשלוש"
                if (op.equals("/") && i < w.length && w[i].length() > 1 && (w[i].charAt(0) == 'ל' || w[i].charAt(0) == 'ב')
                        && (Character.isDigit(w[i].charAt(1)) || HebNum.parse(new String[]{w[i].substring(1)}, 0) != null)) {
                    w[i] = w[i].substring(1);
                }
                // "אחוז מ240" / "אחוז מ 240": ה-מ' שייכת לאופרטור
                if (op.equals(PCT) && i < w.length) {
                    if (w[i].equals("מ") || w[i].equals("מתוך")) i++;
                    else if (w[i].startsWith("מ") && w[i].length() > 1 && Character.isDigit(w[i].charAt(1))) w[i] = w[i].substring(1);
                }
                continue;
            }
            if (a.equals("(") || a.equals(")")) {
                tok.add(a);
                shown.append(a);
                i++;
                continue;
            }
            if (a.matches("\\d+(\\.\\d+)?")) {
                tok.add(a);
                shown.append(a);
                i++;
                continue;
            }
            HebNum.Num n = HebNum.parse(w, i);
            if (n != null) {
                tok.add(String.valueOf(n.value));
                shown.append(n.value);
                i += n.words;
                continue;
            }
            // "חצי מ-90", "שליש של 600", "רבע מ 80"
            String frac = a.equals("חצי") ? "0.5" : a.equals("שליש") ? "(1/3)" : a.equals("רבע") ? "0.25" : null;
            if (frac != null && i + 1 < w.length) {
                String nx = w[i + 1];
                int skip = 0;
                if (nx.equals("מ") || nx.equals("של") || nx.equals("מתוך")) skip = 2;
                else if (nx.length() > 1 && nx.charAt(0) == 'מ'
                        && (Character.isDigit(nx.charAt(1)) || HebNum.parse(new String[]{nx.substring(1)}, 0) != null)) {
                    w[i + 1] = nx.substring(1);
                    skip = 1;
                }
                if (skip > 0) {
                    if (frac.startsWith("(")) {
                        tok.add("(");
                        tok.add("1");
                        tok.add("/");
                        tok.add("3");
                        tok.add(")");
                    } else {
                        tok.add(frac);
                    }
                    tok.add("*");
                    shown.append(a).append(" מ-");
                    anyOp = true;
                    i += skip;
                    continue;
                }
            }
            // "שורש של 144", "השורש הריבועי של 81"
            if (a.equals("שורש") || a.equals("השורש")) {
                int j = i + 1;
                if (j < w.length && (w[j].equals("ריבועי") || w[j].equals("הריבועי"))) j++;
                if (j < w.length && w[j].equals("של")) j++;
                if (j < w.length) {
                    tok.add("√");
                    shown.append("√");
                    anyOp = true;
                    i = j;
                    continue;
                }
            }
            // "5 בריבוע"
            if (a.equals("בריבוע") && !tok.isEmpty()) {
                tok.add("^");
                tok.add("2");
                shown.append("²");
                anyOp = true;
                i++;
                continue;
            }
            return null; // מילה שאינה חלק מתרגיל
        }
        if (!anyOp || tok.isEmpty()) return null;
        String expr = shown.toString().replaceAll("\\s+", " ").trim();
        try {
            Parser p = new Parser(tok);
            double v = p.expr();
            if (p.pos != tok.size()) return null;
            if (Double.isInfinite(v) || Double.isNaN(v)) return new Result(expr, 0, "אי אפשר לחלק באפס.");
            return new Result(expr, v, null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String op(String[] w, int i) {
        String a = w[i];
        switch (a) {
            case "+": case "ועוד": case "פלוס": case "וגם": return "+";
            case "-": case "פחות": case "מינוס": return "-";
            case "*": case "כפול": case "כפל": case "פעמים": case "x": case "X": return "*";
            case "/": case "חלקי": case "חלק": case "חילוק": return "/";
            case "^": case "בחזקת": case "חזקת": return "^";
            case "אחוז": case "אחוזים": return PCT;
            case "לחלק": case "מחולק": return "/";
            default: return null;
        }
    }

    // ---------- מנתח רקורסיבי: expr = term (+|- term)* ; term = factor (*|/|% factor)* ----------

    private static final class Parser {
        final List<String> l;
        int pos;

        Parser(List<String> l) { this.l = l; }

        boolean at(String t) { return pos < l.size() && l.get(pos).equals(t); }

        double expr() {
            double v = term();
            while (at("+") || at("-")) {
                String o = l.get(pos++);
                double r = term();
                v = o.equals("+") ? v + r : v - r;
            }
            return v;
        }

        double term() {
            double v = factor();
            while (at("*") || at("/") || at(PCT)) {
                String o = l.get(pos++);
                double r = factor();
                if (o.equals("*")) v *= r;
                else if (o.equals("/")) v /= r;
                else v = v * r / 100.0;
            }
            return v;
        }

        double factor() {
            double v = atom();
            if (at("^")) {
                pos++;
                v = Math.pow(v, factor());
            }
            return v;
        }

        double atom() {
            String t = l.get(pos++);
            if (t.equals("√")) {
                double x = atom();
                if (x < 0) throw new IllegalStateException();
                return Math.sqrt(x);
            }
            if (t.equals("-")) return -atom();
            if (t.equals("(")) {
                double v = expr();
                if (!l.get(pos++).equals(")")) throw new IllegalStateException();
                return v;
            }
            return Double.parseDouble(t);
        }
    }

    /** 56 / 2.5 / 33.3333 */
    static String format(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) return String.valueOf((long) Math.rint(v));
        String s = String.format(Locale.ROOT, "%.4f", v);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }
}
