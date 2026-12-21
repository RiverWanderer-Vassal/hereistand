package vbase.open;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Timer;
import java.util.TimerTask;

/**
 * Says which module is open, so a delivery never replaces a .vmod that Vassal has open and never asks to close one
 * that isn't (Mark, 2026-12-21: "vassal is not open for those modules. Can't you do something so that you know
 * that!!"). Vassal keeps no file handle on a loaded .vmod, so a file-lock check can't tell.
 *
 * While the module is open, a small hidden file {@code .<file>.vmod.open} beside the .vmod holds the computer's name
 * and a heartbeat, rewritten every minute; it goes when the module closes. After a crash it is simply left to go
 * stale: a marker whose heartbeat is more than {@link #STALE_MS} old means nothing. Because it sits beside the .vmod,
 * it is seen from the other Mac too when the folder is shared (iCloud), and by anything that can read the folder.
 *
 * Only for a delivered build: a version stub ({@code <Name>-v<version>.txt} or {@code <Name>.txt}) beside the .vmod.
 * A player's own copy gets no marker.
 */
public final class OpenMarker {
  /** A heartbeat this old or older means the module is no longer open (it crashed or the computer slept). */
  public static final long STALE_MS = 5 * 60_000L;
  static final long BEAT_MS = 60_000L;

  private static Timer timer;
  private static File marker;

  private OpenMarker() {}

  /** Starts the marker for this .vmod, if it is a delivered build. Safe to call more than once. */
  public static synchronized void start(File vmod) {
    if (timer != null || vmod == null) return;
    final File m = markerFor(vmod);
    if (m == null || !delivered(vmod)) return;
    marker = m;
    timer = new Timer("vbase open marker", true);
    timer.schedule(new TimerTask() { @Override public void run() { beat(); } }, 0, BEAT_MS);
    Runtime.getRuntime().addShutdownHook(new Thread(OpenMarker::stop, "vbase open marker stop"));
  }

  /** Removes the marker (the module is closing). */
  public static synchronized void stop() {
    if (timer != null) timer.cancel();
    timer = null;
    if (marker != null) {
      try { Files.deleteIfExists(marker.toPath()); } catch (IOException | RuntimeException e) { /* left to go stale */ }
    }
    marker = null;
  }

  /** @return the marker file for a .vmod: {@code .<file name>.open} in the same folder */
  public static File markerFor(File vmod) {
    final File dir = vmod.getAbsoluteFile().getParentFile();
    return dir == null ? null : new File(dir, "." + vmod.getName() + ".open");
  }

  /** @return true if a version stub sits beside the .vmod (a build delivered by tools/deliver.sh or a UE drop) */
  static boolean delivered(File vmod) {
    final File dir = vmod.getAbsoluteFile().getParentFile();
    final String base = vmod.getName().replaceFirst("(?i)\\.vmod$", "");
    final String[] stubs = dir == null ? null :
      dir.list((d, n) -> n.equals(base + ".txt") || (n.startsWith(base + "-v") && n.endsWith(".txt")));
    return stubs != null && stubs.length > 0;
  }

  /** @return the marker's text: the computer, the process and the heartbeat (milliseconds since 1970) */
  static String text(long now) {
    String host;
    try { host = InetAddress.getLocalHost().getHostName(); } catch (IOException | RuntimeException e) { host = "this computer"; }
    return "open on: " + host + "\npid: " + ProcessHandle.current().pid() + "\nheartbeat: " + now + "\n";
  }

  private static synchronized void beat() {
    if (marker == null) return;
    try {
      final File tmp = new File(marker.getParentFile(), marker.getName() + ".part");
      Files.write(tmp.toPath(), text(System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
      Files.move(tmp.toPath(), marker.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    catch (IOException | RuntimeException e) { /* a read-only folder: no marker */ }
  }

  /**
   * @return the computer that has this .vmod open, or null if no fresh marker says so (for tools and tests;
   * tools/deliver.sh reads the same file)
   */
  public static String openOn(File vmod, long now) {
    final File m = markerFor(vmod);
    try {
      if (m == null || !m.isFile()) return null;
      String host = null;
      long beat = -1;
      for (final String line : Files.readAllLines(m.toPath(), StandardCharsets.UTF_8)) {
        if (line.startsWith("open on: ")) host = line.substring(9).trim();
        if (line.startsWith("heartbeat: ")) beat = Long.parseLong(line.substring(11).trim());
      }
      return beat >= 0 && now - beat < STALE_MS ? (host == null ? "?" : host) : null;
    }
    catch (IOException | RuntimeException e) { return null; }
  }
}
