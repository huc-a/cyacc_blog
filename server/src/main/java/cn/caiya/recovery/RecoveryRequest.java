package cn.caiya.recovery;

final class RecoveryRequest {
  private static String username;
  private static String displayName;
  private static String password;

  static synchronized void set(String user, String name, String secret) {
    username = user;
    displayName = name;
    password = secret;
  }

  static synchronized String username() { return username; }
  static synchronized String displayName() { return displayName; }
  static synchronized String password() { return password; }

  static synchronized void clear() {
    username = null;
    displayName = null;
    password = null;
  }
}
