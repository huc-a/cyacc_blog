package cn.caiya.content;

import cn.caiya.common.ApiException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** The small front matter subset supported by the article editor. */
record MarkdownImport(String title, String summary, String body, Set<String> tags) {
  private static final Pattern DELIMITER = Pattern.compile("(?m)^---[ \\t]*$");

  static MarkdownImport parse(String filename, byte[] bytes) {
    if (bytes.length > 1024 * 1024) throw new ApiException(400, "文件超过 1 MB");
    String body;
    try {
      body = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    } catch (CharacterCodingException e) {
      throw new ApiException(400, "请将文件保存为 UTF-8 编码");
    }
    if (body.startsWith("\uFEFF")) body = body.substring(1);
    if (body.indexOf('\0') >= 0) throw new ApiException(400, "文件包含无效字符");

    String title = "", summary = "";
    var tags = new LinkedHashSet<String>();
    var delimiter = DELIMITER.matcher(body);
    if (delimiter.lookingAt() && delimiter.find()) {
      var header = body.substring(3, delimiter.start());
      body = body.substring(delimiter.end()).stripLeading();
      boolean tagList = false;
      for (String line : header.lines().toList()) {
        String trimmed = line.strip();
        if (tagList && trimmed.startsWith("- ")) {
          addTag(tags, trimmed.substring(2));
          continue;
        }
        tagList = false;
        int colon = line.indexOf(':');
        if (colon < 0) continue;
        String value = line.substring(colon + 1).strip();
        switch (line.substring(0, colon).strip().toLowerCase(Locale.ROOT)) {
          case "title" -> title = unquote(value);
          case "summary", "description" -> summary = unquote(value);
          case "tags" -> {
            tagList = value.isEmpty();
            for (String tag : value.replaceAll("^\\[|\\]$", "").split(",")) addTag(tags, tag);
          }
        }
      }
    }
    if (body.length() > ContentInput.MAX_BODY) throw new ApiException(400, "正文超过 50 万字符");
    if (title.isBlank()) {
      title = body.lines().filter(line -> line.startsWith("# ")).map(line -> line.substring(2).strip())
          .filter(line -> !line.isEmpty()).findFirst()
          .orElseGet(() -> filename.replaceFirst("(?i)\\.(md|markdown)$", "").strip());
    }
    if (title.isBlank() || title.length() > 200) throw new ApiException(400, "无法确定文章标题或标题过长");
    if (summary.isBlank()) {
      String first = body.lines().map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#")).findFirst().orElse("");
      summary = first.length() <= 200 ? first : first.substring(0, Character.isLowSurrogate(first.charAt(200)) ? 199 : 200);
    }
    if (summary.length() > 5000) throw new ApiException(400, "摘要超过 5000 个字符");
    return new MarkdownImport(title, summary, body, tags);
  }

  private static void addTag(Set<String> tags, String raw) {
    String name = unquote(raw.strip()).strip();
    if (name.length() > 60) throw new ApiException(400, "标签超过 60 个字符");
    if (!name.isEmpty()) tags.add(name);
    if (tags.size() > 30) throw new ApiException(400, "每篇文章最多 30 个标签");
  }

  private static String unquote(String value) {
    if (value.length() >= 2
        && ((value.startsWith("\"") && value.endsWith("\""))
            || (value.startsWith("'") && value.endsWith("'")))) {
      return value.substring(1, value.length() - 1);
    }
    return value;
  }
}
