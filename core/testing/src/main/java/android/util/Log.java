package android.util;

/** molecule が呼ぶ。host テストの android.jar には実装がない */
public final class Log {
  public static int d(String tag, String message) {
    return 0;
  }

  public static int w(String tag, String message) {
    return 0;
  }

  public static int e(String tag, String message, Throwable error) {
    return 0;
  }
}
