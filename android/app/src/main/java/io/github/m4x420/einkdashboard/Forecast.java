package io.github.m4x420.einkdashboard;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

/** Ein Tag oder eine Stunde einer Wettervorhersage (Befehl "forecast" der Integration). */
final class Forecast {
    final String condition;
    private final String date;
    private final int hour;
    private final boolean night;
    private final double high;
    private final double low;

    private Forecast(JSONObject o) throws JSONException {
        condition = o.optString("condition", "");
        date = o.getString("date");
        hour = o.optInt("hour", -1);
        night = o.optBoolean("night");
        high = o.optDouble("temp", Double.NaN);
        low = o.optDouble("low", Double.NaN);
    }

    static Forecast[] fromJson(JSONArray arr) throws JSONException {
        Forecast[] result = new Forecast[arr.length()];
        for (int i = 0; i < result.length; i++) result[i] = new Forecast(arr.getJSONObject(i));
        return result;
    }

    /** Zeigen beide dasselbe an? */
    static boolean same(Forecast[] a, Forecast[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            Forecast x = a[i];
            Forecast y = b[i];
            if (x.hour != y.hour || x.night != y.night || !x.date.equals(y.date) || !x.condition.equals(y.condition)
                    || !x.temperatures().equals(y.temperatures())) return false;
        }
        return true;
    }

    /** "14 Uhr", "Heute", "Morgen" oder der Wochentag, nachts mit Zusatz ("Heute Nacht"). */
    String label() {
        if (hour >= 0) return L10n.t("hour", hour);
        String day = dayLabel();
        if (!night) return day;
        return day.equals(L10n.t("today")) ? L10n.t("tonight") : L10n.t("night", day);
    }

    private String dayLabel() {
        String[] p = date.split("-");
        Calendar day = Calendar.getInstance();
        day.clear();
        day.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]), 12, 0);
        Calendar other = Calendar.getInstance();
        if (sameDay(day, other)) return L10n.t("today");
        other.add(Calendar.DAY_OF_MONTH, 1);
        if (sameDay(day, other)) return L10n.t("tomorrow");
        return new java.text.SimpleDateFormat("EEEE", L10n.locale()).format(day.getTime());
    }

    String temperatures() {
        if (Double.isNaN(high)) return "";
        if (Double.isNaN(low)) return Math.round(high) + "°";
        return L10n.t("from_to", Math.round(low), Math.round(high));
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** Icon-Name zu einem Wetterzustand von HA. */
    static String icon(String condition) {
        if ("clear-night".equals(condition)) return "weather-night";
        if ("partlycloudy".equals(condition)) return "weather-partly-cloudy";
        if ("exceptional".equals(condition)) return "alert-circle-outline";
        return "weather-" + condition;
    }
}
