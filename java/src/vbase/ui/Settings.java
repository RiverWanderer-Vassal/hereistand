// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.ui;

/**
 * What player text calls Vassal's Preferences, and where it is (Mark, 2026-12-18: "should be Settings for more recent
 * versions of macOS"). On macOS 13 and later the application menu's item reads "Settings..." (Vassal registers it with
 * Desktop.setPreferencesHandler, and macOS names it); earlier Macs show "Preferences...", and Windows and Linux have
 * File &gt; Preferences. The dialog itself is still titled "Preferences" everywhere.
 */
public final class Settings {
  private Settings() { }

  /** "Settings" on macOS 13 and later, else "Preferences". */
  public static String name() { return name(System.getProperty("os.name", ""), System.getProperty("os.version", "")); }

  /** Where to find it: "Settings (Cmd+,)" on a Mac (its application menu bears the module's or Vassal's name), "File &gt; Preferences" elsewhere. */
  public static String where() { return where(System.getProperty("os.name", ""), System.getProperty("os.version", "")); }

  static boolean mac(String os) { return os.toLowerCase().contains("mac"); }

  static String name(String os, String version) {
    if (!mac(os)) return "Preferences";
    int major = 0;
    try { major = Integer.parseInt(version.trim().split("\\.")[0]); } catch (RuntimeException e) { /* unknown: older */ }
    return major >= 13 ? "Settings" : "Preferences";
  }

  static String where(String os, String version) {
    return mac(os) ? name(os, version) + " (Cmd+,)" : "File > Preferences";
  }
}
