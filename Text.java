package pl.minestar.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;

/** Pomocnicze funkcje do tekstu (kody &amp;). Autor: n_2_ */
public final class Text {

    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer SEC = LegacyComponentSerializer.legacySection();

    private Text() {}

    public static Component c(String s) {
        return AMP.deserialize(s == null ? "" : s);
    }

    /** Tekst do uzycia w nazwach/lore przedmiotow (bez domyslnej kursywy). */
    public static Component item(String s) {
        return c(s).decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> items(List<String> lines) {
        List<Component> out = new ArrayList<>();
        for (String l : lines) out.add(item(l));
        return out;
    }

    /** Zamienia &amp;-kody na stary format sekcji (np. do nazw druzyn). */
    public static String legacy(String s) {
        return SEC.serialize(c(s));
    }

    public static String plain(Component c) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c);
    }

    public static String time(long seconds) {
        if (seconds < 0) return "0s";
        long d = seconds / 86400, h = seconds % 86400 / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.length() == 0) sb.append(s).append("s");
        return sb.toString().trim();
    }

    /** Parsuje czas typu 30s, 15m, 2h, 7d. Zwraca sekundy lub -1 gdy blad, 0 dla "perm". */
    public static long parseDuration(String in) {
        if (in == null || in.isEmpty()) return -1;
        String s = in.toLowerCase();
        if (s.equals("perm") || s.equals("permanent") || s.equals("na-zawsze")) return 0;
        try {
            long mul = switch (s.charAt(s.length() - 1)) {
                case 's' -> 1;
                case 'm' -> 60;
                case 'h' -> 3600;
                case 'd' -> 86400;
                case 'w' -> 604800;
                default -> -1;
            };
            if (mul < 0) return -1;
            long n = Long.parseLong(s.substring(0, s.length() - 1));
            return n <= 0 ? -1 : n * mul;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
