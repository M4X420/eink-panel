package io.github.m4x420.einkdashboard;

/**
 * Verteilt Zeilen auf Seiten und bestimmt ihre Hoehe. Passt alles in der Mindesthoehe auf eine
 * Seite, wird nicht geblaettert; freier Platz vergroessert die Zeilen bis zur Wunschhoehe.
 * Bewusst ohne Android-Klassen, damit es sich am PC testen laesst.
 */
final class PagePlan {
    final int[] page;
    /** Abstand vom oberen Rand des Inhaltsbereichs */
    final int[] top;
    final int[] height;
    final int pageCount;

    /**
     * @param section      Abschnitt je Zeile; zwischen Abschnitten liegt sectionGap statt gap
     * @param keepWithNext Ueberschriften: nie allein am Seitenende
     * @param area         Hoehe ohne Blaetterleiste
     * @param pagedArea    Hoehe mit Blaetterleiste
     */
    PagePlan(int[] min, int[] pref, int[] section, boolean[] keepWithNext, int gap, int sectionGap,
             int area, int pagedArea) {
        int n = min.length;
        page = new int[n];
        top = new int[n];
        height = new int[n];
        if (sum(min, section, 0, n, gap, sectionGap) <= area) {
            pageCount = 1;
            place(min, pref, section, 0, n, gap, sectionGap, area);
            return;
        }
        int pages = 0;
        int start = 0;
        while (start < n) {
            int end = start + 1;
            while (end < n && sum(min, section, start, end + 1, gap, sectionGap) <= pagedArea) end++;
            if (end < n) {
                int cut = end;
                while (cut > start && keepWithNext[cut - 1]) cut--;
                if (cut > start) end = cut;
            }
            for (int i = start; i < end; i++) page[i] = pages;
            place(min, pref, section, start, end, gap, sectionGap, pagedArea);
            pages++;
            start = end;
        }
        pageCount = Math.max(1, pages);
    }

    private static int gapBefore(int[] section, int start, int i, int gap, int sectionGap) {
        return i == start ? 0 : section[i] != section[i - 1] ? sectionGap : gap;
    }

    private static int sum(int[] h, int[] section, int start, int end, int gap, int sectionGap) {
        int total = 0;
        for (int i = start; i < end; i++) total += h[i] + gapBefore(section, start, i, gap, sectionGap);
        return total;
    }

    private void place(int[] min, int[] pref, int[] section, int start, int end, int gap, int sectionGap, int area) {
        int minSum = sum(min, section, start, end, gap, sectionGap);
        int prefSum = sum(pref, section, start, end, gap, sectionGap);
        float grow = prefSum <= area ? 1 : prefSum == minSum ? 0
                : Math.max(0, (area - minSum) / (float) (prefSum - minSum));
        // Bleibt danach noch Platz, ruecken die Abschnitte etwas auseinander.
        int breaks = 0;
        for (int i = start + 1; i < end; i++) if (section[i] != section[i - 1]) breaks++;
        int extra = breaks == 0 ? 0 : Math.min(sectionGap, Math.max(0, area - prefSum) / breaks);
        int y = 0;
        for (int i = start; i < end; i++) {
            y += gapBefore(section, start, i, gap, sectionGap + extra);
            top[i] = y;
            height[i] = Math.min(area, min[i] + (int) ((pref[i] - min[i]) * grow));
            y += height[i];
        }
    }
}
