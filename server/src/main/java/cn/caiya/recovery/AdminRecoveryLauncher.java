package cn.caiya.recovery;

import java.io.Console;
import java.util.Arrays;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** Deliberately separate, interactive entry point for one-account recovery. */
public final class AdminRecoveryLauncher {
  private AdminRecoveryLauncher() {}

  public static void run(String[] args) {
    Console console = System.console();
    if (console == null) throw new IllegalStateException("Recovery requires an interactive console");
    String username = option(args, "--username");
    String displayName = option(args, "--display-name");
    if (username == null || displayName == null || args.length != 5)
      throw new IllegalArgumentException("Use --recovery-mode --username <name> --display-name <name>");
    String dbUrl = System.getenv("DB_URL");
    if (dbUrl == null || dbUrl.isBlank())
      throw new IllegalStateException("Recovery requires an explicit DB_URL");
    String target = RecoveryTarget.label(dbUrl);
    String expected = console.readLine("Target database: %s\nType exactly RECOVER %s: ", target, target);
    if (!(RecoveryTarget.confirmation(target)).equals(expected))
      throw new IllegalStateException("Target confirmation did not match; no database was opened");
    char[] password = console.readPassword("Temporary administrator password (hidden): ");
    if (password == null) throw new IllegalStateException("No password entered");
    try {
      RecoveryRequest.set(username, displayName, new String(password));
      try (var context =
          new SpringApplicationBuilder(cn.caiya.BlogApplication.class)
              .web(WebApplicationType.NONE)
              .run("--app.recovery-mode=true", "--spring.flyway.enabled=false")) {
        // Closing the non-web context keeps scheduled infrastructure from outliving this command.
      }
    } finally {
      Arrays.fill(password, '\0');
      RecoveryRequest.clear();
    }
  }

  private static String option(String[] args, String name) {
    for (int i = 0; i + 1 < args.length; i++) if (name.equals(args[i])) return args[i + 1];
    return null;
  }
}
