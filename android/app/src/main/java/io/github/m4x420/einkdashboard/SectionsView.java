package io.github.m4x420.einkdashboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Zeichnet Dashboards mit Sections so nach, wie sie in HA angelegt sind: gleiche Zeilen und
 * Breiten, Trennlinie zwischen den Sections. Wie gross der Inhalt einer Karte erscheint, haengt
 * von ihrer Breite ab. Karten mit Aktion bekommen einen Rahmen, reine Anzeigen nicht.
 *
 * Alle Masse beziehen sich auf 1072 Pixel Breite und werden mit u() umgerechnet.
 */
final class SectionsView extends DashboardView {
    private static final int SECTION_GAP = 52;
    /** Eine HA-Rasterzeile (56 px plus 8 px Abstand), umgerechnet auf diese Breite */
    private static final float HA_ROW = 130;
    private static final float HA_ROW_GAP = 17;

    /** Groessenklasse aus der Breite: volle Breite, zwei oder mehr nebeneinander. */
    private static final int LARGE = 2;
    private static final int MEDIUM = 1;
    private static final int COMPACT = 0;

    private static final String[] CONDITIONS = {
            "clear-night", "cloudy", "exceptional", "fog", "hail", "lightning", "lightning-rainy",
            "partlycloudy", "pouring", "rainy", "snowy", "snowy-rainy", "sunny", "windy", "windy-variant"};

    private final Layout layout;
    private final Map<String, Forecast[]> forecasts;
    private final Rect[] rects;
    private final int[] pageOf;
    private PagePlan plan;
    private final Typeface iconFont;
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private final Rect hit = new Rect();
    private final RectF round = new RectF();
    private float unit = 1;
    private int contentTop;

    /** @param forecasts wird von der Activity weiter befuellt, Schluessel siehe Tile.forecastKey() */
    SectionsView(Context context, Tile[] tiles, Layout layout, Map<String, Forecast[]> forecasts, int page) {
        super(context, tiles, 1, null, page);
        this.layout = layout;
        this.forecasts = forecasts;
        rects = new Rect[tiles.length];
        pageOf = new int[tiles.length];
        Set<String> names = new HashSet<>();
        boolean weather = false;
        for (int i = 0; i < tiles.length; i++) {
            rects[i] = new Rect();
            if (tiles[i].icon != null) names.add(tiles[i].icon);
            weather |= tiles[i].weather;
        }
        if (weather) for (String c : CONDITIONS) names.add(Forecast.icon(c));
        names.add("wifi");
        names.add("wifi-off");
        Icons.load(context, names);
        iconFont = Icons.typeface(context);
        if (iconFont != null) icon.setTypeface(iconFont);
        line.setStyle(Paint.Style.STROKE);
    }

    @Override
    boolean isStyled() {
        return true;
    }

    private int u(float px) {
        return Math.round(px * unit);
    }

    // ---- Aufteilung ----

    private static int sizeClass(float width) {
        return width > 0.7f ? LARGE : width > 0.4f ? MEDIUM : COMPACT;
    }

    @Override
    void computePages() {
        unit = getWidth() / 1072f;
        int gap = u(GAP);
        contentTop = HEADER_H + u(12);
        Layout.Row[] rows = layout.rows;
        int[] min = new int[rows.length];
        int[] pref = new int[rows.length];
        int[] section = new int[rows.length];
        boolean[] heading = new boolean[rows.length];
        for (int r = 0; r < rows.length; r++) {
            section[r] = rows[r].section;
            heading[r] = rows[r].heading != null;
            if (heading[r]) {
                min[r] = u(44);
                pref[r] = u(50);
            } else if (rows[r].list) {
                min[r] = u(72);
                pref[r] = u(88);
            }
            for (Layout.Cell c : rows[r].cells) {
                if (rows[r].list) break;
                int[] h = cellHeight(c);
                min[r] = Math.max(min[r], u(h[0]));
                pref[r] = Math.max(pref[r], u(h[1]));
            }
        }
        int area = getHeight() - gap - contentTop;
        int pagedArea = getHeight() - STATUS_H - NAV_H - gap / 2 - contentTop;
        plan = new PagePlan(min, pref, section, heading, gap, u(SECTION_GAP), area, pagedArea);
        pageCount = plan.pageCount;
        page = Math.max(0, Math.min(page, pageCount - 1));

        for (int r = 0; r < rows.length; r++) {
            float total = getWidth() - gap; // jede Zelle bringt einen Abstand mit
            float x = gap;
            int y = contentTop + plan.top[r];
            for (Layout.Cell c : rows[r].cells) {
                if (c.x >= 0) x = gap + total * c.x;
                float w = total * c.width;
                rects[c.tile].set(Math.round(x), y, Math.round(x + w) - gap, y + plan.height[r]);
                pageOf[c.tile] = plan.page[r];
                x += w;
            }
        }
    }

    /** {Mindesthoehe, Wunschhoehe} in Einheiten fuer 1072 Pixel Breite. */
    private int[] cellHeight(Layout.Cell c) {
        Tile t = tiles[c.tile];
        int size = sizeClass(c.width);
        int min;
        int pref;
        if (t.weather) {
            boolean both = t.current && t.forecast != null;
            min = both ? 380 : size == LARGE ? 190 : 170;
            pref = both ? 600 : size == LARGE ? 320 : 230;
        } else if (t.service != null) {
            min = size == COMPACT ? 170 : 150;
            pref = size == LARGE ? 190 : 225;
        } else {
            min = size == LARGE ? 170 : size == MEDIUM ? 130 : t.icon != null ? 170 : 96;
            pref = size == LARGE ? 280 : size == MEDIUM ? 180 : t.icon != null ? 220 : 120;
        }
        if (c.rows > 0) {
            // So flach wie in HA, aber nie flacher, als Icon, Name und Wert untereinander brauchen
            int content = size == COMPACT && t.icon != null && !t.hideState && !t.weather ? 160 : 0;
            pref = Math.max(content, Math.round(c.rows * HA_ROW + (c.rows - 1) * HA_ROW_GAP));
            min = Math.min(min, pref);
        }
        return new int[]{min, pref};
    }

    @Override
    boolean isOnPage(int i) {
        return pageOf[i] == page;
    }

    @Override
    Rect tileRect(int i, Rect out) {
        out.set(rects[i]);
        return out;
    }

    /** Nur Knoepfe zaehlen, Anzeigen haben keine Aktion. */
    @Override
    int hitTile(int x, int y) {
        for (int i = 0; i < tiles.length; i++) {
            if (pageOf[i] != page || tiles[i].service == null) continue;
            hit.set(rects[i]);
            hit.inset(-u(GAP) / 2, -u(GAP) / 2);
            if (hit.contains(x, y)) return i;
        }
        return -1;
    }

    /** Hier gibt es keine Statuszeile, das Menue liegt auf der Kopfzeile (Hoehe wie sonst unten). */
    @Override
    boolean isExitZone(int y) {
        return y < HEADER_H + GAP;
    }

    @Override
    void invalidateStatus() {
        invalidateHeader();
    }

    // ---- Zeichnen ----

    @Override
    void drawContent(Canvas c) {
        drawTopLine(c);
        Layout.Row[] rows = layout.rows;
        for (int r = 0; r < rows.length; r++) {
            if (plan.page[r] != page) continue;
            int top = contentTop + plan.top[r];
            if (r > 0 && plan.page[r - 1] == page && rows[r - 1].section != rows[r].section) {
                float y = (contentTop + plan.top[r - 1] + plan.height[r - 1] + top) / 2f;
                line.setColor(Color.BLACK);
                line.setStrokeWidth(u(4));
                c.drawLine(u(GAP), y, getWidth() - u(GAP), y, line);
            }
            if (rows[r].heading != null) {
                text.setTypeface(Typeface.DEFAULT_BOLD);
                left(c, rows[r].heading, u(GAP), top + plan.height[r] / 2f + u(13), u(36),
                        getWidth() - 2 * u(GAP), Color.BLACK);
            }
            for (Layout.Cell cell : rows[r].cells) {
                int i = cell.tile;
                if (rows[r].list) drawList(c, i, rects[i]);
                else if (tiles[i].weather) drawWeather(c, i, rects[i], sizeClass(cell.width));
                else drawTile(c, i, rects[i], sizeClass(cell.width));
            }
        }
        if (paged()) drawNav(c);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextAlign(Paint.Align.CENTER);
    }

    /** Datum links, Verbindung neben dem Akku. Stoerungen stehen in der Mitte. */
    private void drawTopLine(Canvas c) {
        drawHeader(c);
        text.setTextSize(26);
        float right = batteryPercent < 0 ? getWidth() - GAP
                : getWidth() - GAP - 66 - text.measureText(batteryLabel()) - 18;
        drawIcon(c, online ? "wifi" : "wifi-off", right - 17, HEADER_H / 2f, 34, Color.BLACK);

        String date = new SimpleDateFormat(L10n.t("date_format"), L10n.locale()).format(new Date());
        text.setTypeface(Typeface.DEFAULT_BOLD);
        left(c, date, GAP, HEADER_H / 2f + 10, 28, getWidth() * 0.45f, Color.BLACK);
        if (status.length() > 0) {
            float x = GAP + text.measureText(date) + 24;
            text.setTypeface(Typeface.DEFAULT);
            left(c, status, x, HEADER_H / 2f + 9, 22, right - 50 - x, Color.BLACK);
        }
    }

    /**
     * An = schwarz gefuellt. Solange auf HA gewartet wird: beim Umschalten schon den erwarteten Zustand
     * zeigen, bei anderen Aktionen ist er unbekannt, dort nur ein zweiter Rahmen.
     */
    private int drawBackground(Canvas c, int i, Rect r) {
        if (tiles[i].service == null) return Color.BLACK;
        boolean active = (states[i] != null && isActive(states[i].state)) != (pending[i] && tiles[i].isToggle());
        float half = u(4) / 2f;
        round.set(r.left + half, r.top + half, r.right - half, r.bottom - half);
        line.setColor(Color.BLACK);
        line.setStrokeWidth(u(4));
        line.setStyle(active ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        c.drawRoundRect(round, u(24), u(24), line);
        line.setStyle(Paint.Style.STROKE);
        if (pending[i] && !tiles[i].isToggle()) {
            round.inset(u(10), u(10));
            line.setColor(active ? Color.WHITE : Color.BLACK);
            c.drawRoundRect(round, u(16), u(16), line);
        }
        return active ? Color.WHITE : Color.BLACK;
    }

    private void drawTile(Canvas c, int i, Rect r, int size) {
        int fg = drawBackground(c, i, r);
        boolean button = tiles[i].service != null;
        String label = label(i);
        String value = value(i);
        boolean hasIcon = iconFont != null && Icons.glyph(tiles[i].icon).length() > 0;

        if (size == COMPACT) {
            float max = r.width() - u(16);
            float cx = r.exactCenterX();
            // Zeilen: Icon, Name, Wert - was fehlt, ruecken die anderen zusammen
            float iconSize = hasIcon ? Math.min(r.height() * 0.42f, r.width() * 0.5f) : 0;
            if (hasIcon && value != null) iconSize = Math.min(iconSize, r.height() - u(116));
            float block = (hasIcon ? iconSize + u(8) : 0) + u(38) + (value != null ? u(54) : 0);
            float y = r.exactCenterY() - block / 2;
            if (hasIcon) {
                drawIcon(c, tiles[i].icon, cx, y + iconSize / 2, iconSize, fg);
                y += iconSize + u(8);
            }
            text.setTypeface(button ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            center(c, label, cx, y + u(30), u(32), max, fg);
            if (value == null) return;
            text.setTypeface(button ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD);
            center(c, value, cx, y + u(84), button ? u(32) : u(50), max, fg);
            return;
        }

        boolean big = size == LARGE && !button && r.height() >= u(200);
        float iconSize = Math.min(r.height() * (big ? 0.8f : 0.5f), big ? u(300) : u(130));
        float x = r.left + (button ? u(24) : 0);
        if (hasIcon) {
            float center = big ? r.left + r.width() * 0.27f : x + iconSize / 2;
            drawIcon(c, tiles[i].icon, center, r.exactCenterY(), iconSize, fg);
            x = big ? r.left + r.width() * 0.5f : x + iconSize + u(20);
        }
        float max = r.right - u(18) - x;
        float y = r.exactCenterY();
        if (button) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            left(c, label, x, value == null ? y + u(15) : y - u(6), u(42), max, fg);
            text.setTypeface(Typeface.DEFAULT);
            if (value != null) left(c, value, x, y + u(44), u(32), max, fg);
        } else if (value == null) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            left(c, label, x, y + u(15), big ? u(64) : u(42), max, fg);
        } else if (big) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            left(c, value, x, y + u(20), Math.min(u(120), r.height() * 0.5f), max, fg);
            text.setTypeface(Typeface.DEFAULT);
            left(c, label, x, y + u(84), u(44), max, fg);
        } else {
            text.setTypeface(Typeface.DEFAULT);
            left(c, label, x, y - u(16), u(32), max, fg);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            left(c, value, x, y + u(42), u(56), max, fg);
        }
    }

    private void drawList(Canvas c, int i, Rect r) {
        int fg = drawBackground(c, i, r);
        int pad = tiles[i].service != null ? u(24) : 0;
        float x = r.left + pad;
        float y = r.exactCenterY();
        if (tiles[i].icon != null) {
            drawIcon(c, tiles[i].icon, x + u(24), y, u(48), fg);
            x += u(68);
        }
        String value = value(i);
        float right = r.right - pad;
        if (value != null) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextAlign(Paint.Align.RIGHT);
            text.setColor(fg);
            fit(value, u(38), r.width() * 0.45f);
            c.drawText(value, right, y + u(13), text);
            right -= text.measureText(value) + u(20);
        }
        text.setTypeface(Typeface.DEFAULT);
        left(c, label(i), x, y + u(13), u(38), right - x, fg);
    }

    private void drawWeather(Canvas c, int i, Rect r, int size) {
        Tile t = tiles[i];
        int split = t.forecast == null ? r.bottom : !t.current ? r.top
                : r.top + Math.round(r.height() * (size == COMPACT ? 0.5f : 0.64f));
        if (t.current) drawCurrent(c, i, r, split, size);
        if (t.forecast != null) drawForecast(c, t, r, split, size);
    }

    private void drawCurrent(Canvas c, int i, Rect r, int bottom, int size) {
        EntityState s = states[i];
        boolean known = s != null && s.state != null && !"unavailable".equals(s.state) && !"unknown".equals(s.state);
        String condition = known ? L10n.weather(s.state) : "";
        String temp = known ? temperature(s) : s == null ? "..." : L10n.t("unavailable");
        String glyph = known ? Forecast.icon(s.state) : null;
        int h = bottom - r.top;
        float midY = (r.top + bottom) / 2f;

        if (size == COMPACT) {
            float cx = r.exactCenterX();
            float max = r.width() - u(12);
            drawIcon(c, glyph, cx, r.top + h * 0.28f, Math.min(h * 0.5f, r.width() * 0.6f), Color.BLACK);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            center(c, temp, cx, r.top + h * 0.77f, Math.min(u(56), h * 0.25f), max, Color.BLACK);
            text.setTypeface(Typeface.DEFAULT);
            center(c, condition, cx, r.top + h * 0.95f, Math.min(u(32), h * 0.15f), max, Color.BLACK);
            return;
        }
        boolean large = size == LARGE;
        float iconSize = Math.min(h * 0.9f, large ? u(360) : r.width() * 0.4f);
        drawIcon(c, glyph, r.left + r.width() * (large ? 0.27f : 0.22f), midY, iconSize, Color.BLACK);
        float x = r.left + r.width() * (large ? 0.5f : 0.47f);
        float max = r.right - x;
        float big = Math.min(large ? u(150) : u(84), h * 0.42f);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        left(c, temp, x, midY + big * 0.2f, big, max, Color.BLACK);
        text.setTypeface(Typeface.DEFAULT);
        left(c, condition, x, midY + big * 0.72f, Math.max(u(30), big * 0.37f), max, Color.BLACK);
    }

    private void drawForecast(Canvas c, Tile t, Rect r, int top, int size) {
        Forecast[] all = forecasts.get(t.forecastKey());
        if (all == null || all.length == 0) return;
        // In schmalen Karten nur so viele, wie lesbar nebeneinander passen
        int fitting = Math.max(1, r.width() / u(150));
        int n = Math.min(Math.min(t.slots, all.length), fitting);
        float w = r.width() / (float) n;
        int h = r.bottom - top;
        float midY = (top + r.bottom) / 2f;
        for (int i = 0; i < n; i++) {
            Forecast f = all[i];
            float x = r.left + i * w;
            if (w >= u(320)) {
                float iconSize = Math.min(u(120), h * 0.8f);
                drawIcon(c, Forecast.icon(f.condition), x + iconSize * 0.6f, midY, iconSize, Color.BLACK);
                float tx = x + iconSize * 1.2f + u(12);
                float max = x + w - u(12) - tx;
                text.setTypeface(Typeface.DEFAULT);
                left(c, f.label(), tx, midY - u(36), u(32), max, Color.BLACK);
                text.setTypeface(Typeface.DEFAULT_BOLD);
                left(c, f.temperatures(), tx, midY + u(14), u(46), max, Color.BLACK);
                text.setTypeface(Typeface.DEFAULT);
                left(c, L10n.weather(f.condition), tx, midY + u(58), u(32), max, Color.BLACK);
            } else {
                float cx = x + w / 2;
                float max = w - u(10);
                text.setTypeface(Typeface.DEFAULT);
                center(c, f.label(), cx, top + h * 0.17f, Math.min(u(32), h * 0.16f), max, Color.BLACK);
                drawIcon(c, Forecast.icon(f.condition), cx, top + h * 0.5f, Math.min(h * 0.45f, w * 0.7f), Color.BLACK);
                text.setTypeface(Typeface.DEFAULT_BOLD);
                center(c, f.temperatures(), cx, top + h * 0.94f, Math.min(u(38), h * 0.18f), max, Color.BLACK);
            }
        }
    }

    // ---- Texte ----

    private String label(int i) {
        if (tiles[i].label != null) return tiles[i].label;
        return states[i] != null && states[i].name != null ? states[i].name : tiles[i].entityId;
    }

    /** null = keinen Zustand zeigen. Nicht erreichbare Geraete erkennt man aber immer. */
    private String value(int i) {
        EntityState s = states[i];
        if (tiles[i].hideState && (s == null || !"unavailable".equals(s.state))) return null;
        if (s != null && s.state != null && s.unit != null) {
            String number = Numbers.format(s.state, s.unit, tiles[i].precision, L10n.locale());
            if (number != null) return number + " " + s.unit;
        }
        return formatValue(s);
    }

    private static String temperature(EntityState s) {
        if (s.temperature == null) return "";
        try {
            return Math.round(Double.parseDouble(s.temperature)) + " " + (s.unit != null ? s.unit : "°");
        } catch (NumberFormatException e) {
            return s.temperature;
        }
    }

    private void drawIcon(Canvas c, String name, float cx, float cy, float size, int color) {
        String glyph = Icons.glyph(name);
        if (glyph.length() == 0 || iconFont == null) return;
        icon.setColor(color);
        icon.setTextSize(size);
        icon.getTextBounds(glyph, 0, glyph.length(), bounds);
        c.drawText(glyph, cx - bounds.exactCenterX(), cy - bounds.exactCenterY(), icon);
    }

    private void left(Canvas c, String str, float x, float baseline, float size, float max, int color) {
        draw(c, str, x, baseline, size, max, color, Paint.Align.LEFT);
    }

    private void center(Canvas c, String str, float x, float baseline, float size, float max, int color) {
        draw(c, str, x, baseline, size, max, color, Paint.Align.CENTER);
    }

    private void draw(Canvas c, String str, float x, float y, float size, float max, int color, Paint.Align align) {
        text.setTextAlign(align);
        text.setColor(color);
        c.drawText(fit(str, size, max), x, y, text);
    }

    /** Verkleinert die Schrift, bis der Text passt, und kuerzt ihn notfalls. */
    private String fit(String str, float size, float max) {
        float smallest = Math.max(16, size * 0.6f);
        text.setTextSize(size);
        while (size > smallest && text.measureText(str) > max) {
            size -= 2;
            text.setTextSize(size);
        }
        if (text.measureText(str) <= max) return str;
        int n = text.breakText(str, true, Math.max(0, max - text.measureText("…")), null);
        return str.substring(0, n).trim() + "…";
    }
}
