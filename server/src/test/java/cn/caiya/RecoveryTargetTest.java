package cn.caiya;

import static org.assertj.core.api.Assertions.assertThat;

import cn.caiya.recovery.RecoveryTarget;
import org.junit.jupiter.api.Test;

class RecoveryTargetTest {
  @Test
  void promptAndConfirmationExposeOnlyHostAndDatabaseName() {
    String url = "jdbc:postgresql://recovery-user:top-secret@db.example.test:5432/blogdb?user=url-user&password=url-secret&sslmode=require";
    String label = RecoveryTarget.label(url);
    String prompt = "Target database: " + label + "\nType exactly " + RecoveryTarget.confirmation(label);

    assertThat(label).isEqualTo("db.example.test/blogdb");
    assertThat(prompt)
        .doesNotContain(url, "recovery-user", "top-secret", "url-user", "url-secret", "sslmode");
  }

  @Test
  void unparseableTargetsUseAConstantSafeLabel() {
    assertThat(RecoveryTarget.label("secret-bearing-invalid-url"))
        .isEqualTo("configured database target");
  }
}
