package cn.caiya.recovery;

import java.net.URI;
import java.net.URISyntaxException;

/** Produces the only target text allowed in interactive recovery output. */
public final class RecoveryTarget {
  private RecoveryTarget() {}

  public static String label(String jdbcUrl) {
    try {
      if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:postgresql://"))
        return "configured database target";
      URI uri = new URI(jdbcUrl.substring("jdbc:".length()));
      String host = uri.getHost();
      String path = uri.getPath();
      if (host == null || path == null || path.length() < 2)
        return "configured database target";
      String database = path.substring(1);
      if (!host.matches("[A-Za-z0-9.:-]+") || !database.matches("[A-Za-z0-9_.-]+"))
        return "configured database target";
      return host + "/" + database;
    } catch (URISyntaxException | IllegalArgumentException ignored) {
      return "configured database target";
    }
  }

  public static String confirmation(String label) {
    return "RECOVER " + label;
  }
}
