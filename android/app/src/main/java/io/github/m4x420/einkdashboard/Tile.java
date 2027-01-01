package io.github.m4x420.einkdashboard;

import org.json.JSONException;
import org.json.JSONObject;

/** Eine Kachel, wie sie die HA-Integration aus dem Dashboard ableitet. */
final class Tile {
    final String entityId;
    /** null -> friendly_name der Entity anzeigen */
    final String label;
    /** domain/service/data == null -> reine Anzeige-Kachel, Tap tut nichts. */
    final String domain;
    final String service;
    final JSONObject data;

    // Nur bei Dashboards mit Sections:
    /** Icon-Name ohne "mdi:" oder null */
    final String icon;
    final boolean hideState;
    /** Nachkommastellen laut HA oder -1 */
    final int precision;
    /** Wetterkarte: aktuelles Wetter zeigen, Art der Vorhersage ("daily", "hourly") oder null, Anzahl. */
    final boolean weather;
    final boolean current;
    final String forecast;
    final int slots;

    private Tile(String entityId, String label, String domain, String service, JSONObject data, JSONObject o) {
        this.entityId = entityId;
        this.label = label;
        this.domain = domain;
        this.service = service;
        this.data = data;
        icon = o.optString("icon", null);
        hideState = o.optBoolean("hide_state");
        precision = o.optInt("precision", -1);
        JSONObject w = o.optJSONObject("weather");
        weather = w != null;
        current = w != null && w.optBoolean("current", true);
        forecast = w != null ? w.optString("forecast", null) : null;
        slots = w != null ? w.optInt("slots", 3) : 0;
    }

    /** Schaltet um, der neue Zustand ist also schon beim Tippen absehbar. */
    boolean isToggle() {
        return "toggle".equals(service);
    }

    static String forecastKey(String entityId, String kind) {
        return entityId + "|" + kind;
    }

    String forecastKey() {
        return forecastKey(entityId, forecast);
    }

    /** {"entity_id", "name"?, "action"?: {"domain", "service", "data"}} */
    static Tile fromJson(JSONObject o) throws JSONException {
        String label = o.has("name") && !o.isNull("name") ? o.getString("name") : null;
        JSONObject action = o.optJSONObject("action");
        if (action == null) return new Tile(o.getString("entity_id"), label, null, null, null, o);
        JSONObject data = action.optJSONObject("data");
        return new Tile(o.getString("entity_id"), label, action.getString("domain"),
                action.getString("service"), data != null ? data : new JSONObject(), o);
    }
}
