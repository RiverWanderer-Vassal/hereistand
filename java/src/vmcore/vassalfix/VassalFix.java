// CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
package vmcore.vassalfix;

/**
 * The Vassal fixes moved to vassal-base ({@link vbase.vassalfix.VassalFix}; RiverWanderer-Vassal/vassal-base,
 * docs/vassal-fixes.md). This class only passes the call on, so modules that call {@code vmcore.vassalfix.VassalFix}
 * keep working after a sync. Call {@code vbase.vassalfix.VassalFix.install} instead; this goes in a later core.
 */
public final class VassalFix {
  private VassalFix() { }

  /** Same as {@link vbase.vassalfix.VassalFix#install(Runnable)}. */
  public static boolean install(Runnable ownAbout) { return vbase.vassalfix.VassalFix.install(ownAbout); }

  /** Same as {@link vbase.vassalfix.VassalFix#vassalBadge(java.awt.Color)}. */
  public static javax.swing.JComponent vassalBadge(java.awt.Color fg) { return vbase.vassalfix.VassalFix.vassalBadge(fg); }
}
