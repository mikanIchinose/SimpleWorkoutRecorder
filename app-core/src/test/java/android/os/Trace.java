package android.os;

/** molecule が呼ぶ。host テストの android.jar には実装がない */
public final class Trace {
  public static void beginSection(String name) {}

  public static void endSection() {}

  public static boolean isEnabled() {
    return false;
  }
}
