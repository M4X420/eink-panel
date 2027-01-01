package io.github.m4x420.einkdashboard;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Anordnung der Kacheln, wie sie die HA-Integration aus den Sections des Dashboards ableitet. */
final class Layout {
    /** Entweder eine Ueberschrift oder nebeneinander liegende Zellen. */
    static final class Row {
        final int section;
        final String heading;
        final Cell[] cells;
        /** Zeile einer entities-Karte: Name links, Wert rechts. */
        final boolean list;

        Row(int section, String heading, Cell[] cells, boolean list) {
            this.section = section;
            this.heading = heading;
            this.cells = cells;
            this.list = list;
        }
    }

    static final class Cell {
        final int tile;
        /** Anteil an der Bildschirmbreite, 0..1 */
        final float width;
        /** Linker Rand, 0..1, oder negativ = direkt neben der vorigen Zelle */
        final float x;
        /** Hoehe in HA-Rasterzeilen oder 0 = automatisch */
        final float rows;

        Cell(int tile, float x, float width, float rows) {
            this.tile = tile;
            this.x = x;
            this.width = width;
            this.rows = rows;
        }
    }

    final Row[] rows;

    private Layout(Row[] rows) {
        this.rows = rows;
    }

    /** null, wenn das Dashboard keine Sections hat oder die Integration sie noch nicht schickt. */
    static Layout fromJson(JSONArray sections, int tileCount) throws JSONException {
        if (sections == null || sections.length() == 0) return null;
        java.util.List<Row> rows = new java.util.ArrayList<>();
        for (int s = 0; s < sections.length(); s++) {
            JSONArray arr = sections.getJSONObject(s).getJSONArray("rows");
            for (int r = 0; r < arr.length(); r++) {
                JSONObject row = arr.getJSONObject(r);
                if (row.has("heading")) {
                    rows.add(new Row(s, row.getString("heading"), new Cell[0], false));
                    continue;
                }
                JSONArray cellArr = row.getJSONArray("cells");
                Cell[] cells = new Cell[cellArr.length()];
                for (int c = 0; c < cells.length; c++) {
                    JSONObject cell = cellArr.getJSONObject(c);
                    int tile = cell.getInt("tile");
                    if (tile < 0 || tile >= tileCount) throw new JSONException("tile " + tile);
                    cells[c] = new Cell(tile, (float) cell.optDouble("x", -1) / 12f,
                            (float) cell.getDouble("w") / 12f, (float) cell.optDouble("rows", 0));
                }
                rows.add(new Row(s, null, cells, row.optBoolean("list")));
            }
        }
        return new Layout(rows.toArray(new Row[rows.size()]));
    }
}
