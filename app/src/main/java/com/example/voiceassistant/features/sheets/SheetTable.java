package com.example.voiceassistant.features.sheets;

import java.util.ArrayList;
import java.util.List;

/** A table ready to draw on screen: headers, rows and a totals row (all text). Pure Java. */
public final class SheetTable {
    public String[] headers = new String[0];
    public final List<String[]> rows = new ArrayList<>();
    public String[] totals;
    /** Columns drawn right-aligned (numbers). */
    public boolean[] right = new boolean[0];
    /** One line above the table: what the numbers add up to. */
    public String summary = "";
    /** Shown instead of the table when there is nothing to show. */
    public String empty = "";
}
