package com.example.dsm.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Very small CSV splitter that handles quoted fields containing commas.
 *
 * We keep it minimal for a college viva: similarity logic is implemented manually,
 * and CSV parsing is only to load the dataset correctly.
 */
public final class CsvUtil {
  private CsvUtil() {
  }

  public static List<String> splitCsvLine(String line) {
    List<String> out = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean inQuotes = false;

    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);

      if (c == '"') {
        // In CSV, escaped quotes appear as "" inside a quoted field.
        if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
          current.append('"');
          i++; // skip the escaped quote
        } else {
          inQuotes = !inQuotes;
        }
        continue;
      }

      if (c == ',' && !inQuotes) {
        out.add(current.toString().trim());
        current.setLength(0);
        continue;
      }

      current.append(c);
    }

    out.add(current.toString().trim());
    return out;
  }
}

