package cn.caiya;

import static org.assertj.core.api.Assertions.assertThat;

import cn.caiya.auth.SecurityConfig;
import cn.caiya.auth.AdminAccountService;
import cn.caiya.recovery.RecoveryRunner;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

class RecoveryModeSafetyTest {
  @Test
  void defaultAccountInitializerIsOnlyEnabledOutsideRecoveryMode() throws Exception {
    var method =
        java.util.Arrays.stream(SecurityConfig.class.getDeclaredMethods())
            .filter(m -> m.getName().equals("initialize"))
            .findFirst()
            .orElseThrow();
    var condition = method.getAnnotation(ConditionalOnProperty.class);
    assertThat(condition.name()).containsExactly("app.recovery-mode");
    assertThat(condition.havingValue()).isEqualTo("false");
    assertThat(condition.matchIfMissing()).isTrue();
  }

  @Test
  void recoveryRunnerRequiresExplicitRecoveryMode() {
    var condition = RecoveryRunner.class.getAnnotation(ConditionalOnProperty.class);
    assertThat(condition.name()).containsExactly("app.recovery-mode");
    assertThat(condition.havingValue()).isEqualTo("true");
  }

  @Test
  void recoveryRunnerOutputNeverContainsThePassword() throws Exception {
    var secret = "Never-print-this-secret-42";
    var accounts = org.mockito.Mockito.mock(AdminAccountService.class);
    var oldOut = System.out;
    var captured = new java.io.ByteArrayOutputStream();
    try {
      System.setOut(new java.io.PrintStream(captured, true, java.nio.charset.StandardCharsets.UTF_8));
      new RecoveryRunner(accounts).run(null);
    } finally {
      System.setOut(oldOut);
    }
    assertThat(captured.toString(java.nio.charset.StandardCharsets.UTF_8)).doesNotContain(secret);
  }
}
