import VASSAL.build.GameModule;
import VASSAL.command.Command;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;

/**
 * CORE FILE (from the core repo, kept up to date by tools/sync-core.sh: change it in core, not here).
 * Sealed choices (core-rules, "Sealed choices"): in Vassal, a sealed choice tells the other computers nothing but that
 * it was made, survives the saved game, and opens to the same choice, checked. The module's classes are reached through
 * its own class loader, as Vassal loads them. A module with no secret simultaneous choices never starts Sealed: skipped.
 */
final class CheckSealed extends VassalTest {
  private static Object call(Class<?> c, String name, Object... args) throws Exception {
    for (Method m : c.getMethods()) {
      if (m.getName().equals(name) && m.getParameterCount() == args.length) return m.invoke(null, args);
    }
    throw new NoSuchMethodException(c.getName() + "." + name);
  }

  static void run(GameModule gm) throws Exception {
    final Class<?> s;
    try { s = gm.getDataArchive().loadClass("vbase.sealed.Sealed"); }
    catch (ClassNotFoundException e) { expect("vbase.sealed is in the module", e.toString(), "found"); return; }
    boolean started = false;
    for (Object g : gm.getGameState().getGameComponents()) if (g.getClass() == s) started = true;
    if (!started) { System.out.println("ok   sealed choices: not used by this module (it never calls Sealed.start)"); return; }
    final String what = "Turn 1: test", side = "Blue", choice = "Blue tanks to the hill";
    final Object[] got = new Object[1];
    SwingUtilities.invokeAndWait(() -> { try {
      call(s, "alsoWanted", (BooleanSupplier) () -> true);   // as in a game between two computers
      final Command c = (Command) call(s, "seal", what, side, choice);
      got[0] = gm.encode(c);
      c.execute();
    } catch (Exception e) { throw new RuntimeException(e); } });
    expect("a sealed choice tells the others nothing", String.valueOf(got[0]).contains("tanks"), false);
    expect("the side has sealed", call(s, "sealed", what, side), true);
    expect("the choice is not open yet", call(s, "opened", what, side), null);

    // the saved game keeps the seal, and this computer can still open it
    final String saved = gm.encode(gm.getGameState().getRestoreCommand());
    expect("the saved game holds no choice", saved.contains("tanks"), false);
    SwingUtilities.invokeAndWait(() -> { try {
      gm.getGameState().setModified(false);
      gm.getGameState().setup(false);
      gm.decode(saved).execute();
    } catch (Exception e) { throw new RuntimeException(e); } });
    expect("the seal is back after loading", call(s, "sealed", what, side), true);
    SwingUtilities.invokeAndWait(() -> { try {
      final Command o = (Command) call(s, "open", what, side);
      got[0] = o == null ? null : gm.encode(o);
      if (o != null) o.execute();
    } catch (Exception e) { throw new RuntimeException(e); } });
    expect("this computer opens its own seal", got[0] != null, true);
    expect("the opened choice is the sealed one", call(s, "opened", what, side), choice);
    SwingUtilities.invokeAndWait(() -> { try { call(s, "alsoWanted", (BooleanSupplier) () -> false); } catch (Exception e) { throw new RuntimeException(e); } });
  }
}
