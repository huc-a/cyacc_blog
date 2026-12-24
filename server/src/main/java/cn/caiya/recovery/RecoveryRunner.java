package cn.caiya.recovery;

import cn.caiya.auth.AdminAccountService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.recovery-mode", havingValue = "true")
public final class RecoveryRunner implements ApplicationRunner {
  private final AdminAccountService accounts;

  public RecoveryRunner(AdminAccountService accounts) { this.accounts = accounts; }

  @Override
  public void run(ApplicationArguments args) {
    accounts.createForRecovery(
        RecoveryRequest.username(), RecoveryRequest.displayName(), RecoveryRequest.password());
    System.out.println("Recovery account created. Disable it in Admin > Accounts after recovery.");
  }
}
