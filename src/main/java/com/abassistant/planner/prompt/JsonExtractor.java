package com.abassistant.planner.prompt;

public final class JsonExtractor {
  private JsonExtractor() {}

  public static String extractFirstJsonObject(String text) {
    if (text == null) {
      return null;
    }
    int start = text.indexOf('{');
    if (start < 0) {
      return null;
    }

    boolean inString = false;
    boolean escaped = false;
    int depth = 0;
    for (int i = start; i < text.length(); i++) {
      char c = text.charAt(i);

      if (escaped) {
        escaped = false;
        continue;
      }

      if (inString && c == '\\') {
        escaped = true;
        continue;
      }

      if (c == '"') {
        inString = !inString;
        continue;
      }

      if (inString) {
        continue;
      }

      if (c == '{') {
        depth++;
        continue;
      }

      if (c == '}') {
        depth--;
        if (depth == 0) {
          return text.substring(start, i + 1).trim();
        }
      }
    }

    return null;
  }
}
