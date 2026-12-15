package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON קטן ב-Java טהור (ה-core לא יכול להשתמש ב-org.json של אנדרואיד): אובייקט = {@code Map<String,Object>},
 * מערך = {@code List<Object>}, מחרוזת, מספר (Long או Double), Boolean, null. קלט לא תקין - {@link IllegalArgumentException}
 * עם המיקום. בשביל כרטיסי כלים ({@link Tools}), שמגיעים מקבצים ומאפליקציות אחרות - לכן גם מגבלת עומק.
 */
public final class Json {
    private final String s;
    private int i;
    private int depth;

    private Json(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        if (text == null) throw new IllegalArgumentException("ריק");
        Json p = new Json(text.startsWith("﻿") ? text.substring(1) : text);
        Object v = p.value();
        p.ws();
        if (p.i < p.s.length()) throw p.err("תווים מיותרים בסוף");
        return v;
    }

    private IllegalArgumentException err(String what) {
        int line = 1;
        for (int k = 0; k < i && k < s.length(); k++) if (s.charAt(k) == '\n') line++;
        return new IllegalArgumentException(what + " (שורה " + line + ")");
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private Object value() {
        ws();
        if (i >= s.length()) throw err("חסר ערך");
        char c = s.charAt(i);
        if (c == '{') return object();
        if (c == '[') return array();
        if (c == '"') return string();
        if (s.startsWith("true", i)) {
            i += 4;
            return Boolean.TRUE;
        }
        if (s.startsWith("false", i)) {
            i += 5;
            return Boolean.FALSE;
        }
        if (s.startsWith("null", i)) {
            i += 4;
            return null;
        }
        if (c == '-' || (c >= '0' && c <= '9')) return number();
        throw err("תו לא צפוי '" + c + "'");
    }

    private Map<String, Object> object() {
        if (++depth > 32) throw err("קינון עמוק מדי");
        Map<String, Object> m = new LinkedHashMap<>();
        i++;
        ws();
        if (i < s.length() && s.charAt(i) == '}') {
            i++;
            depth--;
            return m;
        }
        while (true) {
            ws();
            if (i >= s.length() || s.charAt(i) != '"') throw err("חסר שם שדה במירכאות");
            String k = string();
            ws();
            if (i >= s.length() || s.charAt(i) != ':') throw err("חסר ':'");
            i++;
            m.put(k, value());
            ws();
            if (i >= s.length()) throw err("חסר '}'");
            char c = s.charAt(i++);
            if (c == '}') break;
            if (c != ',') throw err("חסר ',' או '}'");
        }
        depth--;
        return m;
    }

    private List<Object> array() {
        if (++depth > 32) throw err("קינון עמוק מדי");
        List<Object> l = new ArrayList<>();
        i++;
        ws();
        if (i < s.length() && s.charAt(i) == ']') {
            i++;
            depth--;
            return l;
        }
        while (true) {
            l.add(value());
            ws();
            if (i >= s.length()) throw err("חסר ']'");
            char c = s.charAt(i++);
            if (c == ']') break;
            if (c != ',') throw err("חסר ',' או ']'");
        }
        depth--;
        return l;
    }

    private String string() {
        StringBuilder b = new StringBuilder();
        i++;
        while (true) {
            if (i >= s.length()) throw err("מחרוזת לא נסגרה");
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') {
                b.append(c);
                continue;
            }
            if (i >= s.length()) throw err("מחרוזת לא נסגרה");
            char e = s.charAt(i++);
            switch (e) {
                case '"': b.append('"'); break;
                case '\\': b.append('\\'); break;
                case '/': b.append('/'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'n': b.append('\n'); break;
                case 'r': b.append('\r'); break;
                case 't': b.append('\t'); break;
                case 'u':
                    if (i + 4 > s.length()) throw err("\\u לא שלם");
                    try {
                        b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    } catch (NumberFormatException x) {
                        throw err("\\u לא תקין");
                    }
                    i += 4;
                    break;
                default:
                    throw err("בריחה לא מוכרת \\" + e);
            }
        }
    }

    private Object number() {
        int start = i;
        if (s.charAt(i) == '-') i++;
        while (i < s.length() && "0123456789.eE+-".indexOf(s.charAt(i)) >= 0) i++;
        String n = s.substring(start, i);
        try {
            if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.parseLong(n);
            return Double.parseDouble(n);
        } catch (NumberFormatException x) {
            throw err("מספר לא תקין");
        }
    }

    /** מחרוזת JSON במירכאות, עם בריחה. */
    public static String quote(String v) {
        StringBuilder b = new StringBuilder("\"");
        for (int k = 0; k < v.length(); k++) {
            char c = v.charAt(k);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }
}
