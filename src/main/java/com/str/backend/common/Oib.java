package com.str.backend.common;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Provjera OIB-a: 11 znamenki i kontrolna znamenka po ISO 7064, MOD 11,10 (Zakon o OIB-u).
 */
public final class Oib {

    /**
     * Razdjelnici koje ljudi upisuju u brojeve: praznine (i tvrdi razmak iz kopiranog teksta),
     * crtice, točke, kose crte.
     */
    private static final Pattern SEPARATORS =
            Pattern.compile("[\\s\\-./]+", Pattern.UNICODE_CHARACTER_CLASS);

    private Oib() {}

    /**
     * OIB kako ga ljudi pišu: „399 865 406 78", „399-865-406-78" i „HR39986540678" (PDV
     * identifikator) su isti OIB. Isto pravilo ima ulazni korak na frontendu ({@code utils/oib.ts}).
     */
    public static String normalize(String value) {
        String compact = SEPARATORS.matcher(value).replaceAll("");
        return compact.toUpperCase(Locale.ROOT).startsWith("HR") ? compact.substring(2) : compact;
    }

    public static boolean isValid(String value) {
        if (value == null || value.length() != 11) {
            return false;
        }
        int a = 10;
        for (int i = 0; i < 10; i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
            a = (a + (c - '0')) % 10;
            if (a == 0) {
                a = 10;
            }
            a = (a * 2) % 11;
        }
        char last = value.charAt(10);
        if (last < '0' || last > '9') {
            return false;
        }
        int control = (11 - a) % 10;
        return control == last - '0';
    }
}
