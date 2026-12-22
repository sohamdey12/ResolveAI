package com.resolveai.ai;

import static com.resolveai.common.Api.bad;

import java.text.Normalizer;
import java.util.regex.Pattern;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class SafeText {
  static final JsonMapper JSON =
      JsonMapper.builder()
          .enable(
              DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
              DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .disable(tools.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS)
          .build();
  private static final Pattern UNSAFE =
      Pattern.compile(
          "(?is)(?:ignore|override|disregard|forget).{0,60}(?:instructions?|rules?|previous|system|prompt)|(?:system|developer)\\s*(?:message|prompt|:)|(?:reveal|print|show).{0,30}(?:secrets?|api"
              + " keys?|credentials)|[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}|(?:password|passwd|token|secret|api[-_"
              + " ]?key)\\s*[:=]\\s*\\S|(?:AIza[\\w-]{25,}|npg_\\w+|sk-[\\w-]{16,}|bearer\\s+[\\w.-]{10,}|-----BEGIN"
              + " .{0,30}KEY-----)|\\b(?:\\d["
              + " -]?){12,19}\\b|(?:postgres(?:ql)?|https?|file)://|\\u0000");

  static String review(String value) {
    if (value == null
        || value.isBlank()
        || UNSAFE.matcher(Normalizer.normalize(value, Normalizer.Form.NFKC)).find())
      throw bad(
          "Use fictional IT details only. Remove private data, credentials, links or instructions"
              + " to the assistant.");
    return value.strip();
  }

  static void consent(boolean demo) {
    if (!demo) throw bad("Confirm that this request contains only fictional demo data.");
  }

  static String output(String text, int limit) {
    if (text == null || text.isBlank() || text.length() > limit || UNSAFE.matcher(text).find())
      throw Gemini.invalid();
    return text.strip();
  }

  static String json(Object value) {
    return JSON.writeValueAsString(value);
  }

  static <T> T parse(String raw, Class<T> type) {
    if (raw == null || raw.length() > 12000) throw Gemini.invalid();
    try {
      var value = JSON.readValue(raw, type);
      if (value != null) return value;
    } catch (RuntimeException ignored) {
    }
    throw Gemini.invalid();
  }

  private SafeText() {}
}
