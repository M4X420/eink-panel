package io.github.m4x420.einkdashboard;

import java.util.Locale;

/** Messwerte lesbar runden. Ohne Android-Klassen, damit es sich am PC testen laesst. */
final class Numbers {
    /**
     * Temperaturen hoechstens mit einer Nachkommastelle, sonst so viele wie in HA eingestellt
     * (precision, -1 = unbekannt). Ohne Vorgabe bleiben bis zu drei Stellen stehen; laengere
     * Werte werden gekuerzt, kleine aber nie auf 0.
     *
     * @return null, wenn state kein Dezimalwert ist: dann unveraendert anzeigen
     */
    static String format(String state, String unit, int precision, Locale locale) {
        int dot = state.indexOf('.');
        if (dot < 0) return null;
        double value;
        try {
            value = Double.parseDouble(state);
        } catch (NumberFormatException e) {
            return null;
        }
        boolean temperature = unit.startsWith("°");
        int digits;
        if (precision >= 0) {
            digits = temperature ? Math.min(precision, 1) : precision;
        } else if (temperature) {
            digits = 1;
        } else {
            digits = state.length() - dot - 1;
            if (digits > 3 || state.indexOf('e') >= 0 || state.indexOf('E') >= 0) {
                digits = 2;
                for (double v = Math.abs(value); v > 0 && v < 1 && digits < 8; v *= 10) digits++;
            }
        }
        return String.format(locale, "%." + Math.min(digits, 10) + "f", value);
    }

    private Numbers() {
    }
}
