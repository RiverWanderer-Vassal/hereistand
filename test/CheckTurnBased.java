import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.command.MovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * CORE FILE (from the core repo, kept up to date by tools/sync-core.sh: change it in core, not here).
 * Turn-based play (core-rules, "Turn-based play"): vbase.room.LogTap follows every logged move. With a local Fair
 * Play service (TEST_PROPS=-Dvbase.diceUrl=http://127.0.0.1:8787 ./build.sh, after `npm run dev` in fairplay-service)
 * it also plays a game through a room: start, a move sent, a move received, joining from the room on the other side.
 * The module's classes are reached through its own class loader, as Vassal loads them. A module that never starts
 * turn-based play (no TurnBased.start) is skipped.
 */
final class CheckTurnBased extends VassalTest {
  private static ClassLoader cl;

  private static Class<?> cls(String n) throws Exception { return Class.forName(n, true, cl); }

  /** Calls the method of that name with that many arguments (static when o is a Class). */
  private static Object call(Object o, String name, Object... args) throws Exception {
    final Class<?> c = o instanceof Class ? (Class<?>) o : o.getClass();
    for (Method m : c.getMethods()) {
      if (m.getName().equals(name) && m.getParameterCount() == args.length) return m.invoke(o instanceof Class ? null : o, args);
    }
    throw new NoSuchMethodException(c.getName() + "." + name);
  }

  private static Object field(Object o, String name) throws Exception { return o.getClass().getField(name).get(o); }

  static void run(GameModule gm) throws Exception {
    final Class<?> tap;
    try { tap = gm.getDataArchive().loadClass("vbase.room.LogTap"); }
    catch (ClassNotFoundException e) { expect("vbase.room is in the module", e.toString(), "found"); return; }
    cl = tap.getClassLoader();
    boolean inUse = false;
    for (Object g : gm.getGameState().getGameComponents()) if (g.getClass().getName().equals("vbase.room.TurnBased")) inUse = true;
    if (!inUse) { System.out.println("ok   turn-based play: not used by this module (it never calls TurnBased.start)"); return; }
    final java.lang.reflect.Field out = VASSAL.build.module.BasicLogger.class.getDeclaredField("logOutput");
    out.setAccessible(true);
    expect("turn-based play follows every logged move", out.get(gm.getBasicLogger()).getClass().getName(), "vbase.room.LogTap$Tap");
    // Tools > Turn-based games… and Sign in with Discord…, as in the C&C UE modules
    final StringBuilder tools = new StringBuilder();
    SwingUtilities.invokeAndWait(() -> {
      final javax.swing.JMenuBar mb = gm.getPlayerWindow().getJMenuBar();
      for (int i = 0; mb != null && i < mb.getMenuCount(); i++) {
        final javax.swing.JMenu m = mb.getMenu(i);
        if (m == null || !VASSAL.i18n.Resources.getString("General.tools").equals(m.getText())) continue;
        for (int j = 0; j < m.getItemCount(); j++) if (m.getItem(j) != null) tools.append(m.getItem(j).getText()).append('|');
      }
    });
    expect("Tools has Turn-based games… and Sign in with Discord…", tools.indexOf("Turn-based games…|Sign in with Discord…") >= 0, true);
    if (System.getProperty("vbase.diceUrl") == null) { System.out.println("turn-based: no local service, room play not checked"); return; }
    final String idDir = java.nio.file.Files.createTempDirectory("tb-id").toString();
    System.setProperty("vbase.identityDir", idDir);
    final Class<?> tb = cls("vbase.room.TurnBased");
    final String[] said = new String[1];
    final Consumer<String> started = m -> said[0] = m;
    SwingUtilities.invokeAndWait(() -> { try { call(tb, "startGame", "Blue", 0.0, started); } catch (Exception e) { throw new RuntimeException(e); } });
    for (int i = 0; i < 100 && call(tb, "code") == null; i++) Thread.sleep(100);
    final String code = (String) call(tb, "code");
    expect("started (" + said[0] + ")", code != null && code.matches("[0-9a-f]{32}"), true);
    if (code == null) return;
    final Object room = cls("vbase.room.RoomLink").getConstructor(String.class).newInstance(code);
    final int startParts = (Integer) field(call(room, "state"), "count");

    // a move here goes to the room as Vassal's own command
    final GamePiece p = all().get(0);
    final Point to = new Point(p.getPosition().x + 37, p.getPosition().y + 11);
    SwingUtilities.invokeAndWait(() -> {
      final Command c = new MovePiece(p.getId(), p.getMap().getIdentifier(), to, null, p.getMap().getIdentifier(), p.getPosition(), null, GameModule.getUserId());
      c.execute();
      gm.sendAndLog(c);
      try { call(tb, "flushPending"); } catch (Exception e) { throw new RuntimeException(e); }
    });
    for (int i = 0; i < 100 && (Integer) field(call(room, "state"), "count") == startParts; i++) Thread.sleep(100);
    final List<?> as = (List<?>) call(room, "actions", startParts);
    final Object asm = cls("vbase.room.Frames$Assembler").getConstructor().newInstance();
    final Object sent = as.isEmpty() ? null : call(asm, "add", field(as.get(0), "action"));
    expect("the move reached the room", sent != null && ((String) call(sent, "text")).contains(p.getId()), true);

    // a move from the room is played here (sent as this seat: the room lets only the side to move send)
    final Point back = new Point(to.x + 50, to.y);
    final String moveText = gm.encode(new MovePiece(p.getId(), p.getMap().getIdentifier(), back, null, p.getMap().getIdentifier(), to, null, "other"));
    final Object id = call(cls("vbase.room.Identity"), "in", java.nio.file.Paths.get(idDir));
    final Object tk = call(id, "seatToken", code);
    final int n = (Integer) field(call(room, "state"), "count") + 1;
    final Object part = ((List<?>) call(cls("vbase.room.Frames"), "split", 'C', moveText)).get(0);
    final Object next = cls("vbase.room.RoomLink$Awaiting").getConstructor(String.class, String.class, String.class).newInstance("Blue", "turn", null);
    for (Method m : room.getClass().getMethods()) {
      if (m.getName().equals("send") && m.getParameterCount() == 6) { m.invoke(room, "Blue", tk, n, part, false, next); break; }
    }
    SwingUtilities.invokeAndWait(() -> { try { call(tb, "fetch"); } catch (Exception e) { throw new RuntimeException(e); } });
    for (int i = 0; i < 100 && (Integer) call(tb, "applied") < n; i++) { Thread.sleep(100); SwingUtilities.invokeAndWait(() -> { }); }
    expect("a move from the room is played here", p.getPosition(), back);

    // joining on the other side: the game opens from the room as it stands
    SwingUtilities.invokeAndWait(() -> { gm.getGameState().setModified(false); gm.getGameState().setup(false); });
    final String[] joined = {"-"};
    final Consumer<String> done = m -> joined[0] = m;
    SwingUtilities.invokeAndWait(() -> { try { call(tb, "joinGame", code, "Red", done); } catch (Exception e) { throw new RuntimeException(e); } });
    for (int i = 0; i < 100 && "-".equals(joined[0]); i++) { Thread.sleep(100); SwingUtilities.invokeAndWait(() -> { }); }
    expect("joined", joined[0], null);
    GamePiece again = null;
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece q : m.getAllPieces()) {
        if (q instanceof VASSAL.counters.Stack) { for (GamePiece r : ((VASSAL.counters.Stack) q).asList()) if (r.getId().equals(p.getId())) again = r; }
        else if (q.getId().equals(p.getId())) again = q;
      }
    }
    expect("the joined game has every move", again == null ? null : again.getPosition(), back);
    expect("the joined game is this room", call(tb, "code"), code);
  }
}
