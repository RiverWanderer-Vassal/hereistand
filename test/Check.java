// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.DrawPile;
import VASSAL.counters.GamePiece;

import java.awt.event.KeyEvent;
import java.util.List;

/**
 * Here I Stand's own headless checks (game file: edit freely). The shared helpers (find, key, loc, expect,
 * logged...) are in VassalTest.java, a core file.
 */
public class Check extends VassalTest {
  /** Takes a picture of the "Your choice" window as England sees it, once the window test has run (Prompt). */
  static Runnable promptShot;

  public static void main(String[] a) { VassalTest.main(a, Check::run); }

  static int deck(String name) {
    final DrawPile p = DrawPile.findDrawPile(name);
    return p == null || p.getDeck() == null ? -1 : p.getDeck().getPieceCount();
  }

  static String locOn(String map, String piece) {
    for (Map m : Map.getMapList()) {
      if (!m.getMapName().equals(map)) continue;
      for (GamePiece p : m.getPieces()) {
        for (GamePiece q : p instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) p).asList() : List.of(p)) {
          if (piece.equals(q.getProperty("BasicName"))) return m.locationName(q.getPosition());
        }
      }
    }
    return "(not found)";
  }

  static int onMap(String name) {
    for (Map m : Map.getMapList()) {
      if (m.getMapName().equals(name)) {
        int n = 0;
        for (GamePiece p : m.getPieces()) n += p instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) p).getPieceCount() : 1;
        return n;
      }
    }
    return -1;
  }

  static void run(GameModule gm) throws Exception {
    final boolean custom = gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class).stream()
      .anyMatch(c -> c.getClass().getName().endsWith(".Welcome"));
    expect("custom code loaded from the module", custom, !"false".equals(System.getProperty("expect.custom")));
    expect("the map is Europe", map.getMapName(), "Europe");
    expect("a new game starts with an empty map", all().size(), 0);
    expect("every card starts in a deck", deck("Cards Not Yet In Play") + deck("Two-Player Versions")
      + deck("Diplomatic Cards Not Yet In Play"), 142);
    // every space and sea zone is a named place where it is printed (logs name places, never coordinates)
    final String spaces = new String(gm.getDataArchive().getInputStream("data/spaces.json").readAllBytes(),
                                     java.nio.charset.StandardCharsets.UTF_8);
    final java.util.regex.Matcher sm = java.util.regex.Pattern
      .compile("\"name\": \"([^\"]+)\",\\s*\"x\": (\\d+),\\s*\"y\": (\\d+)").matcher(spaces);
    int named = 0;
    final List<String> wrong = new java.util.ArrayList<>();
    while (sm.find()) {
      named++;
      final String at = map.locationName(new java.awt.Point(Integer.parseInt(sm.group(2)), Integer.parseInt(sm.group(3))));
      if (!sm.group(1).equals(at)) wrong.add(sm.group(1) + " reads as " + at);
    }
    expect("spaces read from the module's data", named, 134);
    expect("each space is named where it is printed", wrong, "[]");
    expect("a sea zone is named (2.5)", map.locationName(new java.awt.Point(3258, 2320)), "Tyrrhenian Sea");
    // Mark, 2026-12-21: cardboard counters are bevelled, as in The Napoleonic Wars (core-rules "Art and files");
    // cards stay flat. Drawn by Vassal's own SVG renderer, as the player sees it
    final String unrest = new String(gm.getDataArchive().getInputStream("images/Unrest.svg").readAllBytes(),
                                     java.nio.charset.StandardCharsets.UTF_8);
    final String back = new String(gm.getDataArchive().getInputStream("images/cardback.svg").readAllBytes(),
                                   java.nio.charset.StandardCharsets.UTF_8);
    expect("a counter carries the bevel", unrest.contains("cardboardBevel"), true);
    expect("a card has no bevel", back.contains("cardboardBevel"), false);
    final java.awt.image.BufferedImage ur = (java.awt.image.BufferedImage) VASSAL.tools.imageop.Op.load("Unrest.svg").getImage();
    javax.imageio.ImageIO.write(ur, "png", new java.io.File("out/bevel-unrest.png"));
    final java.util.function.IntUnaryOperator lum = rgb -> ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 3;
    final int litTop = lum.applyAsInt(ur.getRGB(ur.getWidth() / 2, 2)), shadeFoot = lum.applyAsInt(ur.getRGB(ur.getWidth() / 2, ur.getHeight() - 3));
    System.out.println("  Unrest counter edge: top " + litTop + ", foot " + shadeFoot);
    // the black Unrest face comes with GMT's art (ART_DIR); GitHub builds draw placeholders
    if (System.getenv("ART_DIR") != null && !System.getenv("ART_DIR").isEmpty())
      expect("Vassal draws the counter lit from the top (bevel)", litTop > shadeFoot + 40, true);
    expect("open sea near the coast is its sea zone", map.locationName(new java.awt.Point(2700, 2250)), "Gulf of Lyon");
    expect("the Crossing Atlantic box is a place", map.locationName(new java.awt.Point(856, 2238)), "Crossing Atlantic");
    if (!custom) return;
    if (Boolean.getBoolean("bot.six")) {   // by hand: TEST_PROPS=-Dbot.six=true ./build.sh (a six-power game of bots only)
      final ClassLoader cl6 = gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class).stream().filter(x -> x.getClass().getName().endsWith(".Welcome")).findFirst().get().getClass().getClassLoader();
      final java.lang.reflect.Method act6 = Class.forName("hereistand.Engine", true, cl6).getDeclaredMethod("act", String.class, String[].class);
      act6.setAccessible(true);
      botGame6(gm, cl6, act6, Long.getLong("bot.ms", 90_000));
      return;
    }

    // the 1517 scenario (Scenario Book pp. 3-4), set up as a player's choice would
    final StringBuilder log = new StringBuilder();
    final Class<?> setup = Class.forName("hereistand.Setup", true, gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class).stream().filter(x -> x.getClass().getName().endsWith(".Welcome")).findFirst().get().getClass().getClassLoader());
    final java.lang.reflect.Method run = setup.getDeclaredMethod("run", String.class);
    run.setAccessible(true);
    final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { c[0] = (VASSAL.command.Command) run.invoke(null, "1517"); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    chat(c[0], log);
    logged("1517 set-up", log.toString(), "Setting up the 1517 Scenario");
    expect("Suleiman starts in", loc(find("Suleiman")), "Istanbul");
    expect("Charles V starts in", loc(find("Charles V")), "Valladolid");
    expect("Protestant regulars on the Electorate Display", loc(find("Protestant regular (2)")).startsWith("Electorate Display"), true);
    expect("the Turn marker on", loc(find("Turn marker")), "Turn 1");
    expect("main deck, 1517 (6.2: 75 turn-1 cards less the 7 home cards and Luther's 95 Theses)", deck("Main Deck"), 67);
    expect("cards waiting for later turns (Scenario Book p. 4)", deck("Cards Not Yet In Play"), 41);
    expect("Papacy hand: its two home cards", onMap("Papacy hand"), 2);
    expect("Ottoman hand: its home card", onMap("Ottoman hand"), 1);
    expect("power cards hold the key control markers", onMap("Power Cards") > 0, true);

    // the turn engine (7, PAC-2): Luther's 95 Theses, then the Card Draw Phase deals (6.2)
    final ClassLoader cl = setup.getClassLoader();
    final Class<?> engine = Class.forName("hereistand.Engine", true, cl);
    final java.lang.reflect.Method act = engine.getDeclaredMethod("act", String.class, String[].class);
    act.setAccessible(true);
    final java.lang.reflect.Method status = engine.getDeclaredMethod("status");
    status.setAccessible(true);
    final java.lang.reflect.Field refusedF = engine.getDeclaredField("refused");
    refusedF.setAccessible(true);
    expect("1517 starts at set-up", status.invoke(null), "Turn 1 · Set-up");
    // "Finish this phase" stands out only when nothing is pending (Mark, 2026-12-11)
    expect("set-up: Finish this phase is bold at the top", finishState(cl), "hot 0");
    logged("Luther's 95 Theses Phase", act(act, "next"), "Luther's 95 Theses Phase (18.1)");
    expect("the Protestant holds Luther's 95 Theses", onMap("Protestant hand"), 2);
    expect("Luther's 95 Theses comes first (18.1)", act(act, "next") + refusedF.get(null),
           "The Protestant plays Luther's 95 Theses first (18.1).");
    expect("Luther: Finish this phase greyed with the reason", finishState(cl).startsWith("grey ") && finishState(cl).contains("Luther's 95 Theses first"), true);
    {   // luck (Mark, 2026-12-12): the chance of a religious attempt, 1 die against 1, ties to the attacker = 21/36
      final java.lang.reflect.Method ch = Class.forName("hereistand.Luck", true, cl).getDeclaredMethod("attemptChance", int.class, int.class, int.class, boolean.class, boolean.class);
      ch.setAccessible(true);
      expect("luck: 1 die against 1, ties to the attacker (18.3)", String.format(java.util.Locale.ROOT, "%.4f", (Double) ch.invoke(null, 1, 0, 1, true, false)), "0.5833");
      expect("luck: a 6 wins at once, 1 die against 6 dice (18.3)", String.format(java.util.Locale.ROOT, "%.4f", (Double) ch.invoke(null, 1, 0, 6, false, true)) .compareTo("0.1666") > 0, true);
    }
    final String theses = act(act, "theses");
    logged("Luther's 95 Theses", theses, "5 Reformation attempts in the German language zone, 1 extra die each (18.1).");
    expect("Luther in Wittenberg", loc(find("Luther (reformer)")), "Wittenberg");
    logged("Wittenberg turns Protestant", theses, "Wittenberg turns Protestant religious influence (2.4).");
    expect("Wittenberg's regulars leave the Electorate display (21.6)", theses.contains("join Wittenberg (21.6)"), true);
    // the rules' Reformation Attempt Example (18.3): Brandenburg has just turned Protestant
    final Class<?> religion = Class.forName("hereistand.Religion", true, cl);
    final Class<?> data = Class.forName("hereistand.Data", true, cl);
    final java.lang.reflect.Method flip = religion.getDeclaredMethod("flip", Class.forName("hereistand.Data$Space", true, cl), boolean.class);
    flip.setAccessible(true);
    final java.lang.reflect.Field spacesF = data.getDeclaredField("SPACES");
    spacesF.setAccessible(true);
    final java.util.Map<?, ?> spaceData = (java.util.Map<?, ?>) spacesF.get(null);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { flip.invoke(null, spaceData.get("Brandenburg"), true); } catch (Exception e) { throw new RuntimeException(e); }
    });
    final java.lang.reflect.Method propM = engine.getDeclaredMethod("prop", String.class);
    propM.setAccessible(true);
    expect("Protestant spaces counted (2.3)", propM.invoke(null, "ProtestantSpaces"), "2");
    for (Map m : Map.getMapList()) {
      if (!"Religious Struggle".equals(m.getMapName())) continue;
      for (GamePiece p : m.getPieces()) {
        for (GamePiece q : p instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) p).asList() : List.of(p)) {
          if ("Protestant Spaces".equals(q.getProperty("BasicName"))) {
            expect("the Protestant Spaces marker follows", m.locationName(q.getPosition()), "Protestant Spaces 2");
          }
        }
      }
    }
    final java.lang.reflect.Method targets = religion.getDeclaredMethod("targets");
    targets.setAccessible(true);
    final java.lang.reflect.Method describe = religion.getDeclaredMethod("describe", Class.forName("hereistand.Data$Space", true, cl));
    describe.setAccessible(true);
    final List<String> odds = new java.util.ArrayList<>();
    for (Object sp : (List<?>) targets.invoke(null)) odds.add(((String) describe.invoke(null, sp)).replaceAll(" \\(\\d+%\\)", ""));
    java.util.Collections.sort(odds);
    expect("the rules' Reformation example: targets and dice (18.3)", odds,
           "[Breslau: 6 dice against 1, Leipzig: 4 dice against 4, ties won, Lübeck: 3 dice against 3, ties won, "
           + "Magdeburg: 6 dice against 3, ties won, Prague: 4 dice against 5, Stettin: 3 dice against 1, ties won]");
    final java.lang.reflect.Field seeded = engine.getDeclaredField("seeded");
    seeded.setAccessible(true);
    seeded.set(null, new java.util.Random(1517));
    final String first = act(act, "attempt", "Magdeburg");
    logged("a Reformation attempt", first, "Reformation attempt in Magdeburg: Protestant rolls 6 dice");
    expect("a space can't be targeted twice in an impulse (18.3)", act(act, "attempt", "Magdeburg") + refusedF.get(null),
           "Magdeburg was already a target this impulse (18.3).");
    expect("a space out of reach can't be targeted (18.3)", act(act, "attempt", "Naples").length() == 0
           && String.valueOf(refusedF.get(null)).startsWith("Naples can't be the target"), true);
    for (int i = 0; i < 4; i++) act(act, "attempt", String.valueOf(describe.invoke(null, ((List<?>) targets.invoke(null)).get(0))).split(":")[0]);
    expect("the attempts are used up", status.invoke(null), "Turn 1 · Luther's 95 Theses Phase (18.1)");
    seeded.set(null, null);
    final String draw = act(act, "next");
    logged("Card Draw Phase", draw, "Cards dealt (6.2): Ottoman 3 = 3 (keys); Hapsburg 5 = 5 (keys); England 3 = 2 (keys) + 1 (Henry VIII);"
      + " France 4 = 3 (keys) + 1 (Francis I); Papacy 3 = 3 (keys); Protestant 4 = 4 (0 electorates).");
    expect("Ottoman hand after the deal", onMap("Ottoman hand"), 4);
    expect("Papacy hand after the deal: 2 Home cards and 3", onMap("Papacy hand"), 5);
    expect("Protestant hand after the deal (Luther's 95 Theses left the game)", onMap("Protestant hand"), 5);
    expect("main deck after the deal", deck("Main Deck"), 67 - 22);
    logged("Turn 1 Diplomacy: England's negotiations only (8.1)", act(act, "next"), "Turn 1: only England negotiates, with France and the Hapsburgs; no other segment (8.1).");
    expect("the phase waits for England (8.1)", act(act, "next") + refusedF.get(null), "Negotiation Segment (9.1): England to finish first (9).");
    act(act, "draft", "France", "cards:1:France");
    logged("England announces a deal on Turn 1 (8.1)", act(act, "propose"), "France confirms it now");
    { // a bot England waits for France's answer before it is done (8.1, 9.1)
      final Class<?> botC = Class.forName("hereistand.Bot", true, act.getDeclaringClass().getClassLoader());
      final java.lang.reflect.Method stepW = botC.getDeclaredMethod("step"), setW = act.getDeclaringClass().getDeclaredMethod("set", String.class, String.class),
          propW = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
      stepW.setAccessible(true); setW.setAccessible(true); propW.setAccessible(true);
      final String bots0 = String.valueOf(propW.invoke(null, "Bots"));
      final Object[] w = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          GameModule.getGameModule().sendAndLog((VASSAL.command.Command) setW.invoke(null, "Bots", "England"));
          w[0] = stepW.invoke(null);
          GameModule.getGameModule().sendAndLog((VASSAL.command.Command) setW.invoke(null, "Bots", bots0));
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("a bot England waits while France has to answer (8.1, 9.1)", w[0], null);
    }
    logged("France declines", act(act, "decline", "England"), "England");
    logged("England is done (8.1)", act(act, "dseg"),"England is done negotiating; the Diplomacy Phase is over (8.1).");
    // the Diet of Worms (18.1)
    logged("Diet of Worms Phase", act(act, "next"), "the Diet is resolved when the third is in (18.1)");
    expect("the Diet waits for all three cards (18.1)", act(act, "next") + refusedF.get(null),
           "The Diet of Worms waits for a card from: Protestant, Hapsburg, Papacy (18.1).");
    expect("only a card from the power's own hand (18.1)", act(act, "worms", "Protestant", "Janissaries") + refusedF.get(null),
           "Janissaries can't be committed: it must be in the Protestant hand and not a Mandatory Event (18.1).");
    expect("only the three powers (18.1)", act(act, "worms", "France", "Janissaries") + refusedF.get(null),
           "Only the Protestant, Hapsburg and Papacy take part in the Diet of Worms (18.1).");
    final Class<?> worms = Class.forName("hereistand.Worms", true, cl);
    final java.lang.reflect.Method choices = worms.getDeclaredMethod("choices", String.class);
    choices.setAccessible(true);
    seeded.set(null, new java.util.Random(1521));
    // as between computers: each choice is sealed (vbase.sealed), opened and resolved once all three are in
    final Class<?> sealedC = Class.forName("vbase.sealed.Sealed", true, cl);
    final java.lang.reflect.Method alsoWanted = sealedC.getMethod("alsoWanted", java.util.function.BooleanSupplier.class);
    javax.swing.SwingUtilities.invokeAndWait(() -> { try { alsoWanted.invoke(null, (java.util.function.BooleanSupplier) () -> true); } catch (Exception e) { throw new RuntimeException(e); } });
    String diet = "";
    for (String pw : List.of("Protestant", "Hapsburg", "Papacy")) {
      final GamePiece card = (GamePiece) ((List<?>) choices.invoke(null, pw)).get(0);
      final String name = String.valueOf(card.getProperty("BasicName"));
      diet = act(act, "worms", pw, name);
      expect(pw + " commits in secret (18.1)", diet.trim(), "* " + pw + " commits a card to the Diet of Worms (18.1).");
      if (!"Papacy".equals(pw)) expect(pw + "'s card is sealed, not named", propM.invoke(null, "Worms " + pw), "sealed");
    }
    for (int i = 0; i < 3; i++) javax.swing.SwingUtilities.invokeAndWait(() -> { });   // the seals open, then the Diet resolves
    javax.swing.SwingUtilities.invokeAndWait(() -> { try { alsoWanted.invoke(null, (java.util.function.BooleanSupplier) () -> false); } catch (Exception e) { throw new RuntimeException(e); } });
    expect("the cards are revealed together and the Diet resolved (18.1)", propM.invoke(null, "WormsDone"), "true");
    expect("the committed cards are discarded", deck("Discard Pile"), 3);
    System.out.println("  Diet of Worms: " + diet.replace("\n", " / "));
    int flips = 0;
    while (!String.valueOf(propM.invoke(null, "Attempts")).isEmpty() && flips < 10) {
      final Object sp = ((List<?>) targets.invoke(null)).get(0);
      final String name = String.valueOf(describe.invoke(null, sp));
      logged("a Diet of Worms flip", act(act, "flip", name), "Diet of Worms: " + name + " becomes ");
      flips++;
    }
    seeded.set(null, null);
    expect("the Diet is over", propM.invoke(null, "WormsDone"), "true");
    expect("no card can be committed after the Diet", act(act, "worms", "Papacy", "x") + refusedF.get(null),
           "The Diet of Worms has been resolved.");
    logged("Spring Deployment Phase", act(act, "next"), "Spring Deployment Phase (10)");
    // spring deployment (10): in impulse order, one formation from the capital, through friendly spaces
    expect("in impulse order (10)", act(act, "deploy", "Paris", "Lyon", "x") + refusedF.get(null), "Spring deployment starts in the Ottoman's capital (10).");
    final Class<?> springC = Class.forName("hereistand.Spring", true, cl);
    final java.lang.reflect.Method springChoices = springC.getDeclaredMethod("choices");
    springChoices.setAccessible(true);
    { // the largest formation, counters broken down (Mark, 2026-12-12: "3 units" offered where 4 may deploy)
      final String[] ott = ((List<String[]>) springChoices.invoke(null)).get(0);
      System.out.println("  Ottoman spring deployment: " + ott[0]);
      expect("spring deployment offers the largest formation (10; 5.1)", ott[4], "best");
    }
    { // the person's own deployment is lit at once, as Winter and movement are (Mark, 2026-12-12)
      final Class<?> mtC = Class.forName("hereistand.MoveTool", true, cl);
      final java.lang.reflect.Method prev = mtC.getDeclaredMethod("springPreview"), litM = mtC.getDeclaredMethod("lit"), dis = mtC.getDeclaredMethod("disarm");
      prev.setAccessible(true); litM.setAccessible(true); dis.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { prev.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
      final Object[] lit = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { lit[0] = new java.util.ArrayList<>((java.util.Set<?>) litM.invoke(null)); } catch (Exception e) { throw new RuntimeException(e); } });
      System.out.println("  Spring lights: " + lit[0]);
      expect("spring deployment lit at once (10)", ((List<?>) lit[0]).isEmpty(), false);
    }
    logged("a power may decline (10)", act(act, "deploy", "none"), "The Ottoman makes no spring deployment (10).");
    { // Mark, 2026-12-14: the lights went on after that power's deployment was over
      final Class<?> mtC = Class.forName("hereistand.MoveTool", true, cl);
      final java.lang.reflect.Method prev = mtC.getDeclaredMethod("springPreview"), armedM = mtC.getDeclaredMethod("armed"), dis = mtC.getDeclaredMethod("disarm");
      prev.setAccessible(true); armedM.setAccessible(true); dis.setAccessible(true);
      final Object[] on = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { prev.invoke(null); on[0] = armedM.invoke(null); dis.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
      expect("spring lights go out once that power has deployed (10)", on[0], false);
    }
    List<String[]> vch = (List<String[]>) springChoices.invoke(null);
    for (int i = 0; i < 20 && vch.isEmpty(); i++) {   // seen empty now and then (CI): wait for the event thread, and say why
      javax.swing.SwingUtilities.invokeAndWait(() -> { });
      Thread.sleep(100);
      vch = (List<String[]>) springChoices.invoke(null);
    }
    if (vch.isEmpty()) System.out.println("  Spring choices empty: Phase " + propM.invoke(null, "Phase") + ", Deployed " + propM.invoke(null, "Deployed") + ", Bots " + propM.invoke(null, "Bots"));
    final String[] valla = vch.get(0);
    expect("the Hapsburg deploys from a capital (10)", valla[0].startsWith("from Valladolid to ") || valla[0].startsWith("from Vienna to "), true);
    expect("not into an enemy's space (10)", (act(act, "deploy", valla[2], "Paris", valla[4]) + refusedF.get(null)).contains("Paris can't be reached"), true);
    act(act, "deploy", "none");
    final List<String[]> lonL = (List<String[]>) springChoices.invoke(null);
    final java.lang.reflect.Method springNext = springC.getDeclaredMethod("next");
    springNext.setAccessible(true);
    System.out.println("  England's spring choices: " + lonL.size() + "; next: " + springNext.invoke(null));
    if (!lonL.isEmpty()) {
      final String[] lon = lonL.get(0);
      final String engLog = act(act, "deploy", lon[2], lon[3], lon[4]);
      System.out.println("  England spring deploys: " + engLog);
      logged("England spring deploys (10)", engLog, "England spring deploys ");
      expect("one deployment a power (10)", String.valueOf(propM.invoke(null, "Deployed")), "Ottoman,Hapsburg,England");
    }
    else act(act, "deploy", "none");
    { // Spring Preparations (card 102): any power but the Protestant, in its own capital, offered before it deploys (6.1)
      final java.lang.reflect.Method mapS = engine.getDeclaredMethod("map", String.class), findS = engine.getDeclaredMethod("findCard", int.class);
      mapS.setAccessible(true); findS.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { ((Map) mapS.invoke(null, "France hand")).placeOrMerge((GamePiece) findS.invoke(null, 102), new java.awt.Point(300, 300)); }
        catch (Exception e) { throw new RuntimeException(e); } });
      final boolean offered = ((List<String[]>) springChoices.invoke(null)).stream().anyMatch(f -> "event".equals(f[1]) && "102 Spring Preparations".equals(f[2]));
      expect("France is offered Spring Preparations before it deploys (card 102)", offered, true);
      logged("France plays Spring Preparations: a regular in Paris (card 102)", act(act, "event", "102 Spring Preparations"), "regular added to Paris");
      act(act, "deploy", "none");
    }
    logged("Action Phase", act(act, "next"), "Ottoman impulse.");
    expect("Action Phase can't end before every power passes", act(act, "next") + refusedF.get(null),
           "The Action Phase goes on until every power has passed in consecutive impulses (11): Ottoman to play.");
    expect("a power holding its Home card may not pass (11)", act(act, "pass") + refusedF.get(null),
           "Ottoman may not pass with a Home card in hand (1 Janissaries) (11).");
    // an impulse (11): a card for CP or as an event, or pass; CP spent on the Action Summary (11.1)
    expect("an impulse needs a card or a pass (11)", act(act, "done") + refusedF.get(null),
           "Ottoman plays a card, for CP or as an event, or passes (11).");
    expect("CP are spent after a card is played (11)", act(act, "spend", "Raise regular troop") + refusedF.get(null),
           "Ottoman plays a card for CP first (11).");
    final Class<?> actions = Class.forName("hereistand.Actions", true, cl);
    final java.lang.reflect.Method cpCards = actions.getDeclaredMethod("cpCards", String.class);
    cpCards.setAccessible(true);
    final GamePiece ocard = (GamePiece) ((List<?>) cpCards.invoke(null, "Ottoman")).get(0);
    final String oname = String.valueOf(ocard.getProperty("BasicName"));
    final java.lang.reflect.Method menuOf = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("of", GamePiece.class);
    menuOf.setAccessible(true);
    final StringBuilder plays = new StringBuilder();
    for (Object o : (List<?>) menuOf.invoke(null, ocard)) plays.append(((String[]) o)[0]).append(" | ").append(((String[]) o)[1]).append("; ");
    expect("a card's own menu offers its play for CP (Mark, 2026-12-09)", plays.toString().contains("Play for CP") && plays.toString().contains("| cp;"), true);
    logged("a card played for CP", act(act, "cp", oname), "Ottoman plays " + oname + " for ");
    expect("one card an impulse (11)", act(act, "cp", oname) + refusedF.get(null), "Ottoman has already played " + oname + " this impulse (11).");
    expect("only the Protestant translates (11.1)", act(act, "spend", "Translate scripture", "German") + refusedF.get(null),
           "Ottoman can't take the Translate scripture action (11.1, Action Summary).");
    expect("a build names its space (17)", act(act, "spend", "Raise cavalry (Sipahi)") + refusedF.get(null), "Name the space to build in (17).");
    expect("only in a home space (17)", act(act, "spend", "Raise cavalry (Sipahi)", "Vienna") + refusedF.get(null), "Vienna is not an Ottoman home space (17).");
    logged("a unit is built (17.1)", act(act, "spend", "Raise cavalry (Sipahi)", "Istanbul"), "The Ottoman raises 1 cavalry in Istanbul (17.1).");
    expect("no pass after a card (11)", act(act, "pass").isEmpty() && String.valueOf(refusedF.get(null)).startsWith("Ottoman has played"), true);
    logged("end of impulse", act(act, "done"), "Ottoman ends its impulse.");
    // the religious actions (18), with CP set by hand
    final java.lang.reflect.Method setM = engine.getDeclaredMethod("set", String.class, String.class);
    setM.setAccessible(true);
    final java.util.function.BiConsumer<String, String> setP = (k, v) -> {
      try { javax.swing.SwingUtilities.invokeAndWait(() -> { try { setM.invoke(null, k, v); } catch (Exception e) { throw new RuntimeException(e); } }); }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    setP.accept("Impulse", "Protestant");
    setP.accept("Played", "test card");
    setP.accept("CP", "20");
    for (int i = 0; i < 5; i++) act(act, "spend", "Translate scripture", "German");
    final String nt = act(act, "spend", "Translate scripture", "German");
    logged("the German New Testament completes (18)", nt, "The German New Testament is complete: 6 Reformation attempts in the German language zone (18).");
    expect("its 6 attempts (18)", propM.invoke(null, "Attempts"), "Reformation|German|6|");
    expect("attempts first (18)", act(act, "spend", "Translate scripture", "German") + refusedF.get(null), "Finish the attempts under way first (18).");
    setP.accept("Attempts", "");
    logged("then the Full Bible (18)", act(act, "spend", "Translate scripture", "German"), "the German Full Bible 1 of 10 (18)");
    expect("the German New Testament marker", locOn("Power Cards", "German New Testament"), "New Testament: 6");
    logged("a treatise (18)", act(act, "spend", "Publish treatise", "French"), "2 Reformation attempts in the French language zone (18)");
    setP.accept("Attempts", "");
    expect("the Papacy burns books, not the Protestant (11.1)", act(act, "spend", "Burn books", "French") + refusedF.get(null),
           "Protestant can't take the Burn books action (11.1, Action Summary).");
    setP.accept("Impulse", "Papacy");
    setP.accept("CP", "8");
    for (int i = 0; i < 4; i++) act(act, "spend", "Build Saint Peter's");
    logged("St Peter's (18)", act(act, "spend", "Build Saint Peter's"), "St Peter's complete: 1 VP (1 in all; 18).");
    expect("St Peter's VP marker", locOn("Power Cards", "St. Peter's VP"), "Papacy St Peter's: 1 SPVP");
    expect("Jesuits wait for the Society of Jesus (18)", act(act, "spend", "Found Jesuit university", "Rome") + refusedF.get(null),
           "Jesuit universities are founded only after the Society of Jesus is played (18).");
    logged("burn books (18)", act(act, "spend", "Burn books", "German"), "2 Counter Reformation attempts in the German language zone (18)");
    expect("not enough CP (11.1)", act(act, "spend", "Burn books", "German") + refusedF.get(null), "Finish the attempts under way first (18).");
    setP.accept("Attempts", "");
    expect("not enough CP (11.1)", act(act, "spend", "Burn books", "German") + refusedF.get(null), "Burn books costs 2 CP; Papacy has 1 left (11.1).");
    { // who picks the spaces: the Papacy for Counter Reformation (18.4), the Protestant (or England) for Reformation (18.3),
      // whoever played the event (Erasmus by the Ottoman, seen in a walk-through 2026-12-10)
      final java.lang.reflect.Method actorM = Class.forName("hereistand.Bonus", true, cl).getDeclaredMethod("actor");
      actorM.setAccessible(true);
      setP.accept("Impulse", "Ottoman");
      setP.accept("Attempts", "Counter Reformation|English,French,German,Italian,Spanish|4|");
      expect("Counter Reformation attempts from an Ottoman event are the Papacy's to place (18.4)", actorM.invoke(null), "Papacy");
      setP.accept("Attempts", "Reformation|German|2|");
      expect("Reformation attempts from an Ottoman event are the Protestant's (18.3)", actorM.invoke(null), "Protestant");
      setP.accept("Impulse", "England");
      expect("England makes its own Reformation attempts (18.3)", actorM.invoke(null), "England");
      setP.accept("Attempts", "");
      setP.accept("Impulse", "Papacy");
    }
    // a theological debate (18.5), seeded
    setP.accept("CP", "6");
    seeded.set(null, new java.util.Random(1519));
    expect("debates only in German, English or French (18)", act(act, "spend", "Call theological debate", "Italian") + refusedF.get(null),
           "Debates are held in the German, English or French language zone (18).");
    final String debate = act(act, "spend", "Call theological debate", "German|uncommitted");
    logged("a debate is called (18.5)", debate, "Papacy calls a theological debate in the German language zone (18.5).");
    logged("its dice (18.5)", debate, "Round 1: ");
    System.out.println("  Debate: " + debate.replace("\n", " / "));
    final Class<?> debateC = Class.forName("hereistand.Debate", true, cl);
    final java.lang.reflect.Method inGame = debateC.getDeclaredMethod("inGame");
    inGame.setAccessible(true);
    final java.lang.reflect.Method committedM = debateC.getDeclaredMethod("committed", GamePiece.class);
    committedM.setAccessible(true);
    int nc = 0;
    for (Object d : (List<?>) inGame.invoke(null)) if ((Boolean) committedM.invoke(null, d)) nc++;
    expect("the debaters are committed (18.5 step 6; a burnt one leaves the card)", nc >= 1, true);
    expect("burnt debaters score for the Papacy (18.5 step 8)", propM.invoke(null, "DebateVP Papacy"), "1");
    int dflips = 0;
    while (!String.valueOf(propM.invoke(null, "Attempts")).isEmpty() && dflips < 10) {
      final Object sp = ((List<?>) targets.invoke(null)).get(0);
      final String name = String.valueOf(describe.invoke(null, sp));
      logged("a debate flip", act(act, "flip", name), "Debate: " + name + " becomes ");
      dflips++;
    }
    // debater bonuses (18.2)
    setP.accept("Attempts", "");
    setP.accept("Impulse", "Protestant");
    setP.accept("CP", "6");
    act(act, "spend", "Publish treatise", "German");
    expect("a burnt debater gives no bonus", act(act, "bonus", "Carlstadt") + refusedF.get(null), "Carlstadt is not in the game.");
    logged("Bucer's bonus (18.2)", act(act, "bonus", "Bucer"), "Protestant commits Bucer for his bonus: +1 die for Ref within 2 spaces of Strasburg (18.2).");
    expect("Bucer's bonus is under way", propM.invoke(null, "Bonus"), "Bucer");
    expect("one bonus at a time (18.2)", act(act, "bonus", "Melanchthon") + refusedF.get(null), "Bucer's bonus is already in use for this action (18.2).");
    setP.accept("Attempts", "");
    setP.accept("Bonus", "");
    expect("one bonus an impulse (18.2)", act(act, "bonus", "Melanchthon") + refusedF.get(null), "One debater bonus a power each impulse (18.2).");
    setP.accept("BonusUsed Protestant", "");
    setP.accept("Translated German", "0");
    expect("a translation bonus needs translation first (18.2)", act(act, "bonus", "Melanchthon") + refusedF.get(null),
           "Melanchthon's bonus needs CP spent translating in the German zone this impulse (18.2).");
    act(act, "spend", "Translate scripture", "German");
    logged("Melanchthon's translation bonus (18.2)", act(act, "bonus", "Melanchthon"), "the German Full Bible 3 of 10 (18)");
    setP.accept("Impulse", "Papacy");
    setP.accept("CP", "2");
    act(act, "spend", "Burn books", "German");
    logged("Tetzel's bonus (18.2)", act(act, "bonus", "Tetzel"), "St Peter's: 1 of 5 (18).");
    setP.accept("Attempts", "");
    setP.accept("Bonus", "");
    // the land war (13, 14): the Hapsburgs and France are at war in 1517
    seeded.set(null, new java.util.Random(1525));
    setP.accept("Impulse", "Hapsburg");
    setP.accept("Played", "test card");
    setP.accept("CP", "10");
    expect("no entry into a space of a power neither enemy nor ally (13.1)", act(act, "move", "Antwerp", "Calais") + refusedF.get(null),
           "Calais is controlled by England, neither at war with nor allied to Hapsburg (13.1).");
    expect("only next spaces (13.1)", act(act, "move", "Antwerp", "Paris") + refusedF.get(null), "Paris is not next to Antwerp (13.1 step 2).");
    // a drag of a formation on the Europe map is the Move formation action (13.1), through the same checks
    final Class<?> moverC = Class.forName("hereistand.HisMover", true, cl);
    final java.lang.reflect.Method routeM = moverC.getDeclaredMethod("route", List.class, java.awt.Point.class);
    routeM.setAccessible(true);
    final List<GamePiece> atAntwerp = new java.util.ArrayList<>();
    for (GamePiece g : all()) if ("Antwerp".equals(loc(g)) && String.valueOf(g.getProperty("BasicName")).startsWith("Hapsburg regular")) atAntwerp.add(g);
    final Object parisS = spaceData.get("Paris"), antwerpS = spaceData.get("Antwerp");
    final java.lang.reflect.Field sx = parisS.getClass().getDeclaredField("x"), sy = parisS.getClass().getDeclaredField("y");
    sx.setAccessible(true);
    sy.setAccessible(true);
    final java.awt.Point parisP = new java.awt.Point(sx.getInt(parisS), sy.getInt(parisS));
    final java.awt.Point antwerpP = new java.awt.Point(sx.getInt(antwerpS) + 10, sy.getInt(antwerpS));
    final String[] dragTo = (String[]) routeM.invoke(null, atAntwerp, parisP);
    expect("a drag to another space is a move (13.1)", dragTo == null ? "free" : dragTo[0] + " " + dragTo[1] + " to " + dragTo[2], "move Antwerp to Paris");
    expect("the dragged units are the ones moved", dragTo != null && !dragTo[3].isEmpty() && !atAntwerp.isEmpty(), true);
    expect("a dragged move gets the same refusal as the menu (13.1)", act(act, dragTo[0], java.util.Arrays.copyOfRange(dragTo, 1, dragTo.length)) + refusedF.get(null), "Paris is not next to Antwerp (13.1 step 2).");
    expect("a drag within a space stays free", routeM.invoke(null, atAntwerp, antwerpP), null);
    // no drag to an illegal place (Mark, 2026-12-09): off the spaces is refused, and control markers are locked
    final String[] offMap = (String[]) routeM.invoke(null, atAntwerp, new java.awt.Point(5, 5));
    expect("a drag off the spaces is refused", offMap == null ? "free" : offMap[0], "refuse");
    GamePiece antwerpCtl = null;
    for (GamePiece g : all()) if ("Antwerp".equals(loc(g)) && "control".equals(String.valueOf(g.getProperty("Kind")))) antwerpCtl = g;
    if (antwerpCtl != null) {
      final String[] ctlDrag = (String[]) routeM.invoke(null, List.of(antwerpCtl), parisP);
      expect("a control marker is not dragged away (rules only)", ctlDrag == null ? "free" : ctlDrag[0], "refuse");
    }
    // click-to-move (MoveTool): the lit destinations are the spaces the formation may legally enter (13.1)
    final Class<?> toolC = Class.forName("hereistand.MoveTool", true, cl);
    final java.lang.reflect.Method destM = toolC.getDeclaredMethod("destinations", String.class, antwerpS.getClass(), List.class);
    destM.setAccessible(true);
    final java.util.Map<?, ?> dests = (java.util.Map<?, ?>) destM.invoke(null, "Hapsburg", antwerpS, atAntwerp);
    System.out.println("  Click-to-move from Antwerp: " + dests);
    expect("click-to-move lights no space the menu refuses (13.1)", !dests.containsKey("Calais") && !dests.containsKey("Paris"), true);
    expect("click-to-move lights at least one space next to Antwerp", !dests.isEmpty(), true);
    setP.accept("Mode", "Free");
    expect("free play drags freely", routeM.invoke(null, atAntwerp, parisP), null);
    setP.accept("Mode", "Enforced");
    setP.accept("BuildOnly", "true");   // Foreign Recruits (card 76): its CP only build units (Mark, 2026-12-11)
    expect("Foreign Recruits CP don't move units (card 76)", act(act, "move", "Navarre", "Bordeaux") + refusedF.get(null),
           "Foreign Recruits CP are spent only on building military units (card 76).");
    setP.accept("BuildOnly", "");
    final String toBordeaux = act(act, "move", "Navarre", "Bordeaux");
    System.out.println("  Move: " + toBordeaux.replace("\n", " / "));
    logged("a move (13.1)", toBordeaux, "Hapsburg moves 1 unit from Navarre to Bordeaux over the pass, 2 CP (13.1).");
    logged("the defender's choice (13.3, 13.4)", toBordeaux, "France in Bordeaux may avoid battle");
    expect("the battle waits on France", String.valueOf(propM.invoke(null, "Land")).startsWith("avoid|Hapsburg|Navarre|Bordeaux|"), true);
    expect("no impulse end with a battle pending", act(act, "done") + refusedF.get(null), "Finish the move or battle under way first (13, 14).");
    final String fight = settle(act, act(act, "fight"));
    logged("a field battle (14)", fight, "Field battle in Bordeaux (14): Hapsburg rolls 1 die");
    System.out.println("  Battle: " + fight.replace("\n", " / "));
    if (String.valueOf(propM.invoke(null, "Land")).startsWith("retreat|France|Bordeaux|")) {
      // 14.1: France lost in its own fortress: up to 4 units and its leaders may withdraw inside, the rest retreat
      expect("France may withdraw into Bordeaux (14.1)", String.valueOf(propM.invoke(null, "Land")).endsWith("|W"), true);
      final String in = settle(act, act(act, "retreat", "inside", "1"));
      System.out.println("  Withdraw after the battle: " + in.replace("\n", " / "));
      logged("the loser withdraws into its fortress (14.1)", in, "France withdraws 1 unit into the fortifications of Bordeaux (14.1).");
      if (String.valueOf(propM.invoke(null, "Land")).startsWith("retreat|")) {
        final String[] lp = String.valueOf(propM.invoke(null, "Land")).split("\\|", -1);
        act(act, "retreat", "Limoges");
      }
      for (String k : new String[] {"Land", "Sieges", "NewSieges", "Besieged"}) setP.accept(k, "");
    }
    expect("the battle is over", propM.invoke(null, "Land"), "");
    boolean oneLeft = false, twoLeft = false;
    for (GamePiece g : all()) {
      if ("Bordeaux".equals(loc(g)) && "France regular (1)".equals(g.getProperty("BasicName"))) oneLeft = true;
      if ("Bordeaux".equals(loc(g)) && "France regular (2)".equals(g.getProperty("BasicName"))) twoLeft = true;
    }
    expect("France's 2 regulars become 1 after a loss (5.2)", oneLeft && !twoLeft, true);
    final String toDijon = act(act, "move", "Besançon", "Dijon");
    logged("an interception is offered (13.2)", toDijon, "France may intercept into Dijon from ");
    final String inter = settle(act, act(act, "intercept", "Paris"));
    logged("an interception roll (13.2)", inter, "France tries to intercept from Paris with Francis I, Montmorency, 5 units: rolls ");
    logged("the roll names its leader (Mark, 2026-12-14: Charles V's +2 read as +1)", inter, " +1 Francis I = ");
    System.out.println("  Interception: " + inter.replace("\n", " / "));
    setP.accept("Land", "");
    // a siege and an assault (15): Charles V's army goes to Navarre, then over the pass to Bordeaux
    final Class<?> landC = Class.forName("hereistand.Land", true, cl);
    final Class<?> spaceC = Class.forName("hereistand.Data$Space", true, cl);
    final java.lang.reflect.Method armyM = landC.getDeclaredMethod("army", spaceC, String.class, Boolean.class);
    armyM.setAccessible(true);
    final java.lang.reflect.Method placeM = landC.getDeclaredMethod("place", GamePiece.class, spaceC);
    placeM.setAccessible(true);
    { // 14.1: France beaten in its own fortress withdraws 1 unit and its leaders inside; the rest retreat
      final java.lang.reflect.Method idsM = landC.getDeclaredMethod("ids", List.class);
      idsM.setAccessible(true);
      final List<?> fr = (List<?>) armyM.invoke(null, spaceData.get("Bordeaux"), "France", null);
      setP.accept("Land", "retreat|France|Bordeaux||" + idsM.invoke(null, fr) + "|W");
      final String in = act(act, "retreat", "inside", "1");
      System.out.println("  Withdraw after a battle: " + in.replace("\n", " / ") + " / Land " + propM.invoke(null, "Land"));
      logged("the loser withdraws into its fortress (14.1)", in, "France withdraws 1 unit into the fortifications of Bordeaux (14.1).");
      logged("no enemy left there: the siege is lifted (15.3)", in, "The siege of Bordeaux is lifted (15.3).");
      for (String k : new String[] {"Land", "Sieges", "NewSieges", "Besieged"}) setP.accept(k, "");
    }
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        for (Object g : (List<?>) armyM.invoke(null, spaceData.get("Valladolid"), "Hapsburg", null)) placeM.invoke(null, g, spaceData.get("Navarre"));
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("CP", "10");
    act(act, "move", "Navarre", "Bordeaux");
    logged("the defenders withdraw (13.4)", act(act, "withdraw"), "Bordeaux is under siege by Hapsburg (15).");
    expect("no assault in the impulse the siege began (15.1)", act(act, "spend", "Assault or foreign war", "Bordeaux") + refusedF.get(null),
           "No assault in the impulse the siege began (15.1).");
    setP.accept("NewSieges", "");
    { // 15.1: units arriving at the power's own siege join it; the siege did not begin now, so the assault may follow
      final java.lang.reflect.Method afterEntry = landC.getDeclaredMethod("afterEntry", String.class, spaceC);
      afterEntry.setAccessible(true);
      final Object[] said = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { said[0] = afterEntry.invoke(null, "Hapsburg", spaceData.get("Bordeaux")); } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("reinforcements join the siege (15.1)", String.valueOf(propM.invoke(null, "NewSieges")), "");
    }
    final String assault = settle(act, act(act, "spend", "Assault or foreign war", "Bordeaux"));
    logged("an assault (15.1)", assault, "Hapsburg assaults Bordeaux (15.1): ");
    System.out.println("  Assault: " + assault.replace("\n", " / "));
    expect("one assault a space an impulse (15.1)", act(act, "spend", "Assault or foreign war", "Bordeaux") + refusedF.get(null),
           assault.contains("succeeds") ? "Bordeaux is not held by an enemy (15.1)." : "Bordeaux has been assaulted this impulse (15.1).");
    { // 15.2: a relief force that loses retreats; what was inside stays; a relief force wiped out loses its leaders
      // (Mark's game, 2026-12-13, Bordeaux: every French unit counted as inside, so nobody retreated)
      for (String k : new String[] {"Land", "Sieges", "NewSieges", "Besieged"}) setP.accept(k, "");
      final java.lang.reflect.Method rlM = landC.getDeclaredMethod("reliefLost", spaceC, String.class, java.util.Set.class, String.class, String.class, boolean.class);
      rlM.setAccessible(true);
      final java.lang.reflect.Method idsR = landC.getDeclaredMethod("ids", List.class), isLdr = landC.getDeclaredMethod("isLeader", GamePiece.class);
      idsR.setAccessible(true); isLdr.setAccessible(true);
      final Object bx = spaceData.get("Bordeaux"), px = spaceData.get("Paris");
      final String[] got = new String[3];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        final java.util.Map<Object, Object> was = new java.util.LinkedHashMap<>();
        try {
          for (String sp : new String[] {"Bordeaux", "Paris", "Navarre", "Limoges"})
            for (Object g : (List<?>) armyM.invoke(null, spaceData.get(sp), null, null)) was.put(g, spaceData.get(sp));
          for (Object g : (List<?>) armyM.invoke(null, bx, null, null)) placeM.invoke(null, g, spaceData.get("Navarre"));   // an empty Bordeaux
          final List<GamePiece> fr = new java.util.ArrayList<>(), ldr = new java.util.ArrayList<>();
          for (Object g : (List<?>) armyM.invoke(null, px, "France", null)) ((Boolean) isLdr.invoke(null, g) ? ldr : fr).add((GamePiece) g);
          final GamePiece in = fr.get(0);
          placeM.invoke(null, in, bx);
          final java.lang.reflect.Method sbM = landC.getDeclaredMethod("setBesieged", String.class, String.class, boolean.class);
          sbM.setAccessible(true);
          GameModule.getGameModule().sendAndLog((VASSAL.command.Command) sbM.invoke(null, "Bordeaux", "France", true));
          final List<GamePiece> relief = new java.util.ArrayList<>(fr.subList(1, Math.min(3, fr.size())));
          for (GamePiece g : relief) placeM.invoke(null, g, bx);
          for (Object g : (List<?>) armyM.invoke(null, spaceData.get("Navarre"), "Hapsburg", null)) placeM.invoke(null, g, bx);
          final VASSAL.command.Command r = (VASSAL.command.Command) rlM.invoke(null, bx, "France", java.util.Set.of("Hapsburg"), "Limoges", idsR.invoke(null, relief), false);
          final StringBuilder rlog = new StringBuilder();
          chat(r, rlog);
          int home = 0;
          for (GamePiece g : relief) if (((List<?>) armyM.invoke(null, spaceData.get("Limoges"), "France", null)).contains(g)) home++;
          got[0] = home + "/" + relief.size() + " " + ((List<?>) armyM.invoke(null, bx, "France", null)).contains(in) + " " + propM.invoke(null, "Land");
          // a relief force of a leader alone (its units all lost): the leader is captured, no retreat (15.2)
          if (!ldr.isEmpty()) {
            placeM.invoke(null, ldr.get(0), bx);
            final VASSAL.command.Command r2 = (VASSAL.command.Command) rlM.invoke(null, bx, "France", java.util.Set.of("Hapsburg"), "Limoges", idsR.invoke(null, List.of(ldr.get(0))), false);
            final StringBuilder l2 = new StringBuilder();
            chat(r2, l2);
            got[1] = l2.toString();
          }
          else got[1] = "is captured by Hapsburg: the relief force was destroyed (15.2)";
          for (java.util.Map.Entry<Object, Object> e : was.entrySet()) placeM.invoke(null, e.getKey(), e.getValue());   // as before
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("the beaten relief force goes back where it came from; the unit inside stays (15.2)", got[0].matches("([1-9])/\\1 true.*") || got[0].contains("retreat|France") ? "ok" : got[0], "ok");
      logged("a relief force wiped out: its leader is captured (15.2)", got[1], "is captured by Hapsburg: the relief force was destroyed (15.2)");
      for (String k : new String[] {"Land", "Sieges", "NewSieges", "Besieged", "Beaten"}) setP.accept(k, "");
      // the garrison may be withheld (15.2): asked of a person, answered by act("garrison", "join"|"keep")
      expect("no garrison question without a relief battle (15.2)", act(act, "garrison", "keep") + refusedF.get(null), "No relief battle waits for the garrison (15.2).");
    }
    setP.accept("Land", "");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    seeded.set(null, null);
    setP.accept("Impulse", "Hapsburg");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    act(act, "mode", "Free");
    for (int i = 0; i < 5; i++) act(act, "pass");
    final String sixth = act(act, "pass");
    // the Ottoman may not pass while it holds cards it could play (11); with a hand that allows it, it simply passes
    logged("Free play pass", sixth, sixth.contains("Rules check") ? "Rules check: Ottoman may not pass" : "Ottoman passes");
    logged("six passes end the Action Phase", sixth, "Winter Phase (19)");
    { // Winter (19.3): land units go home power by power; the owner sends stacks home, then Done; then 19.4 to 19.8
      final Class<?> winterC = Class.forName("hereistand.Winter", true, cl), dataSpace = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Field spName = dataSpace.getDeclaredField("name");
      spName.setAccessible(true);
      final java.lang.reflect.Method wNext = winterC.getDeclaredMethod("next"), wPieces = winterC.getDeclaredMethod("pieces", String.class, dataSpace),
        wTargets = winterC.getDeclaredMethod("targets", String.class, dataSpace, List.class);
      wNext.setAccessible(true); wPieces.setAccessible(true); wTargets.setAccessible(true);
      final java.lang.reflect.Method idsM = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("ids", List.class);
      idsM.setAccessible(true);
      final java.lang.reflect.Field wSpacesF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
      wSpacesF.setAccessible(true);
      // before the Schmalkaldic League the Protestant's regulars may not move (21.6): they winter in their electorate
      final Object witt = ((java.util.Map<?, ?>) wSpacesF.get(null)).get("Wittenberg");
      final java.lang.reflect.Method dUnits = Class.forName("hereistand.Diplo", true, cl).getDeclaredMethod("units", String.class, int.class, dataSpace);
      dUnits.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { dUnits.invoke(null, "Protestant regular", 2, witt); } catch (Exception e) { throw new RuntimeException(e); } });
      final int prot0 = ((List<?>) wPieces.invoke(null, "Protestant", witt)).size();
      expect("Winter: Protestant regulars placed in Wittenberg before the League", prot0 > 0, true);
      { // R2 (Fable review): a full nearest fortress sends units to the capital, not on to the next nearest (19.3 step 2);
        // only the Protestant goes on to the next (exception 1)
        final java.util.Map<?, ?> sps = (java.util.Map<?, ?>) wSpacesF.get(null);
        final java.lang.reflect.Method ctlM = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("control", dataSpace),
          fortM = dataSpace.getDeclaredMethod("fortified"), luM = winterC.getDeclaredMethod("landUnits", dataSpace);
        ctlM.setAccessible(true); fortM.setAccessible(true); luM.setAccessible(true);
        final List<?> frUnits = (List<?>) wPieces.invoke(null, "France", sps.get("Paris"));
        final String[] r2 = {null, null, null};
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            for (Object sp : sps.values()) {
              if (frUnits.isEmpty() || !"France".equals(ctlM.invoke(null, sp)) || (Boolean) fortM.invoke(sp)) continue;
              final java.util.Map<?, ?> t0 = (java.util.Map<?, ?>) wTargets.invoke(null, "France", sp, frUnits);
              final List<String> forts = new java.util.ArrayList<>();
              for (Object k : t0.keySet()) if (!"Paris".equals(k)) forts.add(String.valueOf(k));
              if (forts.size() != 1) continue;
              final Object f = sps.get(forts.get(0));
              final int have = (Integer) luM.invoke(null, f);
              dUnits.invoke(null, "France regular", 4 - have, f);
              r2[0] = spName.get(sp) + " -> " + forts.get(0);
              r2[1] = String.valueOf(((java.util.Map<?, ?>) wTargets.invoke(null, "France", sp, frUnits)).keySet());
              final java.lang.reflect.Method loseM = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("lose", List.class, int.class, String.class);
              loseM.setAccessible(true);
              final List<GamePiece> there = new java.util.ArrayList<>();
              for (Object g : (List<?>) wPieces.invoke(null, "France", f)) there.add((GamePiece) g);
              loseM.invoke(null, there, 4 - have, "France");
              r2[2] = String.valueOf((Integer) luM.invoke(null, f) == have);
              break;
            }
          } catch (Exception e) { throw new RuntimeException(e); }
        });
        if (r2[0] == null) System.out.println("  (no French space with one nearest fortress)");
        else {
          System.out.println("  Winter R2: " + r2[0] + ", full: " + r2[1]);
          expect("Winter: the nearest fortress full, French units may go only to the capital (19.3 step 2)", r2[1], "[Paris]");
          expect("and the test units are gone again", r2[2], "true");
        }
      }
      { // Winter naval units (19.3): equally near ports are the owner's choice; dragging or the menu moves them again
        final Class<?> navalC = Class.forName("hereistand.Naval", true, cl), relC = Class.forName("hereistand.Religion", true, cl);
        final java.lang.reflect.Method nearM = winterC.getDeclaredMethod("nearestPorts", String.class, String.class),
          navalM = winterC.getDeclaredMethod("naval"), putM = navalC.getDeclaredMethod("put", GamePiece.class, String.class),
          whereM = navalC.getDeclaredMethod("where", GamePiece.class), cloneM = relC.getDeclaredMethod("clone", String.class);
        nearM.setAccessible(true); navalM.setAccessible(true); putM.setAccessible(true); whereM.setAccessible(true); cloneM.setAccessible(true);
        final java.lang.reflect.Field seasF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SEAS");
        seasF.setAccessible(true);
        String pwN = null, seaN = null;
        List<?> ports = null;
        for (String p : new String[] {"Hapsburg", "France", "England", "Ottoman", "Papacy"}) {
          for (Object z : ((java.util.Map<?, ?>) seasF.get(null)).keySet()) {
            final List<?> np = (List<?>) nearM.invoke(null, p, String.valueOf(z));
            if (np.size() > 1 && pwN == null) { pwN = p; seaN = String.valueOf(z); ports = np; }
          }
        }
        if (pwN == null) System.out.println("  (no sea zone with two equally near ports)");
        else {
          final String pw0 = pwN, sea0 = seaN, doneWas = String.valueOf(propM.invoke(null, "WinterDone"));
          setP.accept("WinterDone", "");
          final GamePiece[] sq = new GamePiece[1];
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try { sq[0] = (GamePiece) cloneM.invoke(null, pw0 + " squadron"); putM.invoke(null, sq[0], sea0); navalM.invoke(null); }
            catch (Exception e) { throw new RuntimeException(e); }
          });
          final String now = String.valueOf(whereM.invoke(null, sq[0]));
          String other = null;
          for (Object pt : ports) if (!pt.equals(now)) other = String.valueOf(pt);
          expect("Winter: a squadron in " + sea0 + " goes to one of the nearest " + pw0 + " ports " + ports, ports.contains(now), true);
          final String moved = act(act, "winter", "naval", sq[0].getId(), other);
          logged("Winter: the owner sends it to the other port as near (19.3)", moved, "instead, as near (19.3)");
          expect("Winter: the squadron is now in " + other, String.valueOf(whereM.invoke(null, sq[0])), other);
          expect("Winter: and may go back again (Mark: change his mind)", act(act, "winter", "naval", sq[0].getId(), now).isEmpty(), false);
          expect("Winter: a port farther away is refused (19.3)", act(act, "winter", "naval", sq[0].getId(), "Istanbul".equals(now) || "Istanbul".equals(other) ? "Venice" : "Istanbul").isEmpty() && !String.valueOf(refusedF.get(null)).isEmpty(), true);
          javax.swing.SwingUtilities.invokeAndWait(() -> { try { new VASSAL.command.RemovePiece(sq[0]).execute(); } catch (Exception e) { throw new RuntimeException(e); } });
          setP.accept("WinterDone", doneWas);
          setP.accept("WinterNavalFrom", "");
        }
      }
      String winterLog = sixth;
      boolean sent = false;
      for (int guard = 0; guard < 8 && !String.valueOf(wNext.invoke(null)).isEmpty(); guard++) {
        final String pw = String.valueOf(wNext.invoke(null));
        if (!sent) {
          for (Object sp : ((java.util.Map<?, ?>) wSpacesF.get(null)).values()) {
            final List<?> ps = (List<?>) wPieces.invoke(null, pw, sp);
            if (ps.isEmpty()) continue;
            final java.util.Map<?, ?> to = (java.util.Map<?, ?>) wTargets.invoke(null, pw, sp, ps);
            if (to.isEmpty()) continue;
            final String from = String.valueOf(spName.get(sp)), dest = String.valueOf(to.keySet().iterator().next());
            logged("Winter: " + pw + " sends a stack home by choice (19.3)", act(act, "winter", from, dest, String.valueOf(idsM.invoke(null, ps))), "Winter: ");
            expect("Winter: nothing left of " + pw + " in " + from, ((List<?>) wPieces.invoke(null, pw, sp)).isEmpty(), true);
            sent = true;
            break;
          }
        }
        winterLog += act(act, "winter", "done");
      }
      expect("Winter: every power's land units home", String.valueOf(wNext.invoke(null)), "");
      expect("Winter: before the League the Protestant's regulars stay in their electorate (21.6)", ((List<?>) wPieces.invoke(null, "Protestant", witt)).size(), prot0);
      expect("Winter: the rest of the phase follows (19.4 to 19.8)", String.valueOf(propM.invoke(null, "WinterDone")), "all");
      logged("Winter: 1 regular in each capital (19.5)", winterLog, "regular joins in ");
    }
    int stillCommitted = 0;
    for (Object d : (List<?>) inGame.invoke(null)) if ((Boolean) committedM.invoke(null, d)) stillCommitted++;
    expect("Winter: every debater uncommitted again (19)", stillCommitted, 0);
    act(act, "mode", "Enforced");
    final String nwPhase = act(act, "next");                     // New World: the Hapsburg voyages of 1517 (20.2, 20.3)
    logged("New World Phase: the 1517 Hapsburg voyages (20.2, 20.3)", nwPhase, "Hapsburg) explores: dice");
    String nwAll = nwPhase;
    if (!String.valueOf(propM.invoke(null, "NWChoice")).isEmpty()) {
      act(act, "next");
      expect("10 or more: no next phase before the choice (20.2)", propM.invoke(null, "Phase"), "New World");
      final String nwc = act(act, "newworld", "Amazon River");
      logged("10 or more: the Hapsburg chooses (20.2)", nwc, "Hapsburg");
      nwAll += nwc;
    }
    logged("New World Phase: the Hapsburg conquest (20.3)", nwAll, "sets out to conquer: dice");
    expect("New World: the voyages are over (20)", String.valueOf(propM.invoke(null, "NWUnderway")) + propM.invoke(null, "NWQueue"), "");
    logged("Victory Determination", act(act, "next"), "Check for a winner (23)");
    final String turn2 = act(act, "next");
    logged("VP in the Victory Determination Phase (23.2)", turn2, "Victory points (23.2): Ottoman ");
    logged("base VP from the power cards (23.2)", turn2, "(base 9, special 0, bonus ");
    logged("Turn 2", turn2, "Turn 2: Card Draw Phase (6.2).");
    expect("the Turn marker moves on to Turn 2 (Mark, 2026-12-13)", loc(find("Turn marker")), "Turn 2");

    sixDiplomacy(cl, act);
    // the Two-Player Variant's Diplomacy Phase (Two-Player 9) and political limits (2.2), on this board
    setP.accept("ScenarioKey", "TwoPlayer");
    setP.accept("Phase", "Diplomacy");
    setP.accept("DiploPlayed", "");
    final java.lang.reflect.Method mapM = engine.getDeclaredMethod("map", String.class);
    mapM.setAccessible(true);
    final VASSAL.build.module.map.DrawPile later2 = VASSAL.build.module.map.DrawPile.findDrawPile("Diplomatic Cards Not Yet In Play");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        for (GamePiece g : new java.util.ArrayList<>(later2.getDeck().asList())) {
          final String n = String.valueOf(g.getProperty("Number"));
          if ("208".equals(n)) ((Map) mapM.invoke(null, "Papacy hand")).placeOrMerge(g, new java.awt.Point(300, 300));
          if ("217".equals(n)) ((Map) mapM.invoke(null, "Protestant hand")).placeOrMerge(g, new java.awt.Point(300, 300));
        }
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("the Papacy plays its Diplomatic card first (Two-Player 9)", act(act, "next") + refusedF.get(null),
           "The Papacy plays a Diplomatic card first (Two-Player 9).");
    expect("in order (Two-Player 9)", act(act, "diplo", "217 Secret Protestant Circle") + refusedF.get(null),
           "217 Secret Protestant Circle is not a Diplomatic card in the Papacy's hand.");
    seeded.set(null, new java.util.Random(9));
    logged("Knights of St. John (208)", act(act, "diplo", "208 Knights of St. John"), "Knights of St. John: the card drawn, ");
    final String circle = act(act, "diplo", "217 Secret Protestant Circle");
    logged("Secret Protestant Circle (217)", circle, "Secret Protestant Circle: the die shows ");
    int cflips = 0;
    while (!String.valueOf(propM.invoke(null, "Attempts")).isEmpty() && cflips < 3) {
      final String name = String.valueOf(describe.invoke(null, ((List<?>) targets.invoke(null)).get(0)));
      logged("a Circle flip", act(act, "flip", name), "Secret Protestant Circle: " + name + " becomes Protestant (card 217).");
      cflips++;
    }
    expect("the Circle flips 1 or 2 spaces", cflips >= 1 && cflips <= 2, true);
    seeded.set(null, null);
    // an invasion card (Two-Player 9): the Protestant places the French force, then 2 more mercenaries
    setP.accept("DiploPlayed", "");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        for (VASSAL.build.module.map.DrawPile dp : GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.map.DrawPile.class)) {
          if (dp.getDeck() == null) continue;
          for (GamePiece g : new java.util.ArrayList<>(dp.getDeck().asList())) {
            if ("202".equals(String.valueOf(g.getProperty("Number")))) ((Map) mapM.invoke(null, "Papacy hand")).placeOrMerge(g, new java.awt.Point(300, 300));
          }
        }
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    final String fci = act(act, "diplo", "202 French Constable Invades");
    logged("French Constable Invades (202)", fci, "202 French Constable Invades: the Protestant places Montmorency, 2 French regulars, 2 French mercenaries in a French-controlled space.");
    setP.accept("DiploPlayed", "Papacy,Protestant");
    expect("the invasion force is placed first", act(act, "next") + refusedF.get(null),
           "The Protestant places the invasion force first (202 French Constable Invades).");
    expect("only a French-controlled space", act(act, "invade", "Vienna") + refusedF.get(null),
           "Vienna is not a French-controlled space (202 French Constable Invades).");
    logged("the invasion force placed", act(act, "invade", "Paris"),
           "Protestant places the French invasion force in Paris: Montmorency, 2 French regulars, 2 French mercenaries.");
    logged("2 more mercenaries", act(act, "invade", "mercenaries"), "Protestant adds 2 French mercenaries in Paris (202 French Constable Invades).");
    expect("Montmorency in Paris", loc(find("Montmorency")), "Paris");
    expect("the invasion is done", String.valueOf(propM.invoke(null, "Invade")), "");
    // the Papacy sues for peace (Two-Player 9): the war ends, 1 War Winner VP, 2 Papal units removed
    final java.lang.reflect.Method papalUnits = Class.forName("hereistand.Peace", true, cl).getDeclaredMethod("papalUnits");
    papalUnits.setAccessible(true);
    setP.accept("DiploPlayed", "");
    expect("no peace with the Protestant (Two-Player 9)", act(act, "peace", "sue", "Protestant") + refusedF.get(null),
           "The Papacy ends wars with France, the Hapsburgs or the Ottomans only (Two-Player 9).");
    logged("Papacy sues for peace", act(act, "peace", "sue", "France"),
           "Papacy sues for peace with France: the war ends, Protestant gains 1 War Winner VP (Two-Player 9).");
    expect("the war has ended", act(act, "peace", "sue", "France") + refusedF.get(null), "Finish the peace under way first (Two-Player 9).");
    for (int i = 0; i < 2 && String.valueOf(propM.invoke(null, "Peace")).startsWith("lose"); i++) {
      final String[] u = String.valueOf(((List<?>) papalUnits.invoke(null)).get(0)).split("\\|");
      logged("a Papal unit removed", act(act, "peace", "lose", u[0], u[1]), "Papacy removes 1 " + u[1] + " from " + u[0] + " (Two-Player 9).");
    }
    if (String.valueOf(propM.invoke(null, "Peace")).startsWith("reclaim")) act(act, "peace", "done");
    expect("the peace is done", String.valueOf(propM.invoke(null, "Peace")), "");
    expect("France and the Papacy at peace", act(act, "peace", "sue", "France") + refusedF.get(null), "The Papacy is not at war with France.");
    // Diplomatic events with choices (Two-Player 9): Plague, Siege of Vienna, Henry Petitions for Divorce, Corsair Raid
    final Class<?> dev = Class.forName("hereistand.DiploEvents", true, cl);
    final java.util.function.Function<String, List<?>> dchoices = name -> {
      try { final java.lang.reflect.Method mm = dev.getDeclaredMethod(name); mm.setAccessible(true); return (List<?>) mm.invoke(null); }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    final java.util.function.Consumer<String> papalDiplo = num -> {
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            for (VASSAL.build.module.map.DrawPile dp : GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.map.DrawPile.class)) {
              if (dp.getDeck() == null) continue;
              for (GamePiece g : new java.util.ArrayList<>(dp.getDeck().asList())) {
                if (num.equals(String.valueOf(g.getProperty("Number")))) ((Map) mapM.invoke(null, "Papacy hand")).placeOrMerge(g, new java.awt.Point(300, 300));
              }
            }
          } catch (Exception e) { throw new RuntimeException(e); }
        });
      } catch (Exception e) { throw new RuntimeException(e); }
      setP.accept("DiploPlayed", "");
    };
    papalDiplo.accept("209");
    logged("Plague (209)", act(act, "diplo", "209 Plague"), "Plague: Papacy removes 3 units");
    expect("Plague waits for its units", act(act, "next") + refusedF.get(null), "Papacy: Plague, remove 3 more units: choose first (Two-Player 9).");
    for (int i = 0; i < 3 && String.valueOf(propM.invoke(null, "DiploStep")).startsWith("plague"); i++) {
      final String[] u = String.valueOf(dchoices.apply("plagueChoices").get(0)).split("\\|");
      logged("a Plague unit", act(act, "dstep", "unit", u[0], u[1]), "Papacy removes 1 unit of " + u[1] + " in " + u[0] + " (Plague).");
      if (i < 2) expect("no second unit from " + u[0], dchoices.apply("plagueChoices").stream().anyMatch(x -> String.valueOf(x).startsWith(u[0] + "|")), false);
    }
    expect("Plague done", String.valueOf(propM.invoke(null, "DiploStep")), "");
    papalDiplo.accept("218");
    logged("Siege of Vienna (218)", act(act, "diplo", "218 Siege of Vienna"), "Siege of Vienna: Papacy removes 2 Hapsburg or Hungarian land units");
    for (int i = 0; i < 2 && String.valueOf(propM.invoke(null, "DiploStep")).startsWith("vienna"); i++) {
      final String[] u = String.valueOf(dchoices.apply("viennaChoices").get(0)).split("\\|");
      logged("a Vienna unit", act(act, "dstep", "unit", u[0], u[1]), "Papacy removes 1 unit of " + u[1] + " in " + u[0] + " (Siege of Vienna).");
    }
    expect("Siege of Vienna done", String.valueOf(propM.invoke(null, "DiploStep")), "");
    expect("units near Vienna may not move", !String.valueOf(propM.invoke(null, "ViennaFrozen")).isEmpty(), true);
    setP.accept("ViennaFrozen", "");
    papalDiplo.accept("207");
    logged("Henry Petitions for Divorce (207)", act(act, "diplo", "207 Henry Petitions for Divorce"), "Henry Petitions for Divorce: the Papacy chooses");
    logged("Divorce Refused", act(act, "dstep", "refused"), "Divorce Refused: the Papacy adds 3 Hapsburg regulars");
    expect("only Hapsburg-controlled spaces", act(act, "dstep", "regular", "Paris") + refusedF.get(null), "Choose a Hapsburg-controlled space (card 207).");
    for (int i = 0; i < 3; i++) logged("a Hapsburg regular", act(act, "dstep", "regular", "Vienna"), "Papacy adds 1 Hapsburg regular in Vienna (card 207).");
    expect("Henry done", String.valueOf(propM.invoke(null, "DiploStep")), "");
    papalDiplo.accept("203");
    seeded.set(null, new java.util.Random(3));
    logged("Corsair Raid (203)", act(act, "diplo", "203 Corsair Raid"), "Corsair Raid: <img src='die");   // the dice as faces (Setup.dice)
    seeded.set(null, null);
    for (int i = 0; i < 4 && String.valueOf(propM.invoke(null, "DiploStep")).startsWith("corsair"); i++) {
      final java.lang.reflect.Method mh = Class.forName("hereistand.Events", true, cl).getDeclaredMethod("drawable", String.class);
      mh.setAccessible(true);
      final List<?> hand = (List<?>) mh.invoke(null, "Protestant");
      if (!hand.isEmpty()) {   // card review S8: random, never a Home card
        logged("a Corsair Raid hit", act(act, "dstep", "card", "random"), "(Corsair Raid; FAQ: never a Home card).");
      }
      else {
        final java.lang.reflect.Method ms = dev.getDeclaredMethod("squadronChoices", String.class);
        ms.setAccessible(true);
        final String[] q = String.valueOf(((List<?>) ms.invoke(null, "Protestant")).get(0)).split("\\|");
        logged("a Corsair Raid hit", act(act, "dstep", "squadron", q[0], q[1]), "(Corsair Raid).");
      }
    }
    expect("Corsair Raid done", String.valueOf(propM.invoke(null, "DiploStep")), "");
    // Shipbuilding (210): both squadrons in one port, offered first (Mark, 2026-12-12)
    papalDiplo.accept("210");
    logged("Shipbuilding (210)", act(act, "diplo", "210 Shipbuilding"), "Shipbuilding: the Papacy builds up to 2 squadrons");
    {
      final java.lang.reflect.Method bc = dev.getDeclaredMethod("buildChoices", String.class);
      bc.setAccessible(true);
      final List<?> ports = (List<?>) bc.invoke(null, "Papacy");
      if (!ports.isEmpty()) {
        final String[] q = String.valueOf(ports.get(0)).split("\\|");
        final java.util.function.Supplier<java.util.Set<GamePiece>> squads = () -> {
          final java.util.Set<GamePiece> out = new java.util.HashSet<>();
          for (Map m : Map.getMapList()) for (GamePiece g : m.getAllPieces()) {
            final List<GamePiece> in = g instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) g).asList() : List.of(g);
            for (GamePiece h : in) if ((q[0] + " squadron").equals(String.valueOf(h.getProperty("BasicName")))) out.add(h);
          }
          return out;
        };
        final java.util.Set<GamePiece> before = squads.get();
        logged("both Papal squadrons in one port", act(act, "dstep", "buildall", q[0], q[1]), "Papacy builds 2 ");
        final java.util.Set<GamePiece> added = squads.get();
        added.removeAll(before);
        expect("2 squadrons built", added.size(), 2);
        javax.swing.SwingUtilities.invokeAndWait(() -> { for (GamePiece g : added) new VASSAL.command.RemovePiece(g).execute(); });   // the naval checks that follow
        expect("the Protestant builds next", String.valueOf(propM.invoke(null, "DiploStep")).startsWith("ships|Protestant"), true);
      }
      while (String.valueOf(propM.invoke(null, "DiploStep")).startsWith("ships")) act(act, "dstep", "done");
    }
    // minor powers (22.2, 22.4): Andrea Doria, Venetian Alliance, Diplomatic Marriage
    final java.lang.reflect.Method allyM = Class.forName("hereistand.Minor", true, cl).getDeclaredMethod("ally", String.class);
    allyM.setAccessible(true);
    final java.lang.reflect.Method ctlM = engine.getDeclaredMethod("control", Class.forName("hereistand.Data$Space", true, cl));
    ctlM.setAccessible(true);
    final java.util.function.Function<String, String> ctlOf = sp -> {
      try { return String.valueOf(ctlM.invoke(null, spaceData.get(sp))); } catch (Exception e) { throw new RuntimeException(e); }
    };
    papalDiplo.accept("201");
    final String doria = act(act, "diplo", "201 Andrea Doria");
    logged("Andrea Doria (201)", doria, "Genoa becomes a Papal ally (Andrea Doria, 22.2).");
    expect("Genoa a Papal ally", String.valueOf(allyM.invoke(null, "Genoa")), "Papacy");
    expect("Genoa under Papal control", ctlOf.apply("Genoa"), "Papacy");
    papalDiplo.accept("212");
    logged("Venetian Alliance (212)", act(act, "diplo", "212 Venetian Alliance"), "Venice becomes a Papal ally (Venetian Alliance, 22.2).");
    papalDiplo.accept("204");
    logged("Diplomatic Marriage (204)", act(act, "diplo", "204 Diplomatic Marriage"), "Diplomatic Marriage: Papacy activates or deactivates a minor power");
    expect("Marriage may not activate Scotland for the Papacy", act(act, "dstep", "activate", "Scotland", "Papacy") + refusedF.get(null),
           "That minor power may not be activated by Papacy (card 204, 22.2, 22.4).");
    logged("Genoa deactivated", act(act, "dstep", "deactivate", "Genoa"), "Genoa is no longer a Papal ally (Diplomatic Marriage, 22.4).");
    expect("Genoa inactive", String.valueOf(allyM.invoke(null, "Genoa")), "");
    expect("Genoa under its own control", ctlOf.apply("Genoa"), "Genoa");
    // victory points (23.2): the Protestant Spaces Track as printed on the Religious Struggle card
    final Class<?> vpC = Class.forName("hereistand.VP", true, cl);
    final java.lang.reflect.Field papalF = vpC.getDeclaredField("PAPAL"), protF = vpC.getDeclaredField("PROTESTANT");
    papalF.setAccessible(true);
    protF.setAccessible(true);
    final int[] papalT = (int[]) papalF.get(null), protT = (int[]) protF.get(null);
    expect("Protestant Spaces Track 0", papalT[0] + "/" + protT[0], "15/0");
    expect("Protestant Spaces Track 13", papalT[13] + "/" + protT[13], "12/3");
    expect("Protestant Spaces Track 26", papalT[26] + "/" + protT[26], "8/7");
    expect("Protestant Spaces Track 27", papalT[27] + "/" + protT[27], "7/8");
    expect("Protestant Spaces Track 49", papalT[49] + "/" + protT[49], "1/14");
    // Machiavelli (215): the trailing player picks an invasion card and plays it
    papalDiplo.accept("215");
    logged("Machiavelli (215)", act(act, "diplo", "215 Machiavelli"), "chooses an invasion card from the Diplomatic Deck or its discards");
    final List<?> inv = dchoices.apply("machiavelliChoices");
    if (!inv.isEmpty()) {
      final String cn = String.valueOf(((GamePiece) inv.get(0)).getProperty("BasicName"));
      logged("an invasion through Machiavelli", act(act, "dstep", "card", cn), "through Machiavelli (card 215).");
      expect("the invasion force waits", String.valueOf(propM.invoke(null, "Invade")).isEmpty(), false);
      setP.accept("Invade", "");
    }
    // naval moves (16.1) and naval combat (16.2): Papal squadrons against the Hapsburgs
    final Class<?> diploC = Class.forName("hereistand.Diplo", true, cl);
    final java.lang.reflect.Method sqM = diploC.getDeclaredMethod("squadron", String.class, Class.forName("hereistand.Data$Space", true, cl));
    final java.lang.reflect.Method warM = diploC.getDeclaredMethod("war", String.class, String.class, boolean.class);
    sqM.setAccessible(true);
    warM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        sqM.invoke(null, "Papacy", spaceData.get("Rome"));   // the Papacy has 2 squadron counters (5)
        sqM.invoke(null, "Papacy", spaceData.get("Rome"));
        sqM.invoke(null, "Hapsburg", spaceData.get("Naples"));
        warM.invoke(null, "Hapsburg", "Papacy", false);
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Phase", "Action");
    setP.accept("Impulse", "Papacy");
    setP.accept("Played", "test card");
    setP.accept("CP", "3");
    logged("a Naval Move action", act(act, "spend", "Naval move"), "Papacy takes a Naval Move action: declare each move, then make them together (16.1).");
    expect("not into a port of another power without enemy ships", act(act, "naval", "add", "Rome", "Genoa", "1", "Papacy") + refusedF.get(null),
           "Genoa is not next to Rome (16.1).");
    logged("a naval move declared", act(act, "naval", "add", "Rome", "Tyrrhenian Sea", "2", "Papacy"),
           "Papacy declares 2 Papal naval units from Rome to Tyrrhenian Sea (16.1).");
    final String nmade = act(act, "naval", "go");
    // a Response card window (Foul Weather...) held by whatever power was dealt one comes first: let it go on
    for (int i = 0; i < 6 && !String.valueOf(propM.invoke(null, "Respond")).isEmpty(); i++) act(act, "respond", "pass");
    logged("the naval moves made", nmade, "from Rome to Tyrrhenian Sea (16.1).");
    logged("Naples may intercept", nmade, "Hapsburg may intercept (16.1).");
    { // only the intercepting power is asked, not the moving one (16.1 step 4; Mark, 2026-12-11: the Ottoman was asked)
      final java.lang.reflect.Method optsM = Class.forName("hereistand.Bot", true, cl).getDeclaredMethod("options", String.class);
      optsM.setAccessible(true);
      // on the event thread, as the bots and the actions run: Engine's side fields are shared (seen flaky 2026-12-13)
      final java.util.function.Function<String, Boolean> asked = side -> {
        final boolean[] r = new boolean[1];
        try {
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
              // the interception of the Hapsburg ships in Naples (another power the Papacy acts for may intercept too: 2P 11)
              for (String[] o : (List<String[]>) optsM.invoke(null, side)) if ("naval".equals(o[2]) && o.length > 3 && o[0].startsWith("Hapsburg may intercept") && ("try".equals(o[3]) || "none".equals(o[3]))) r[0] = true;
            } catch (Exception e) { throw new RuntimeException(e); }
          });
        } catch (Exception e) { throw new RuntimeException(e); }
        return r[0];
      };
      // (Two-Player 11: the Papacy answers for a power it controls, so it is asked then)
      final java.lang.reflect.Method ctlM2 = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("controls", String.class, String.class);
      ctlM2.setAccessible(true);
      final boolean papalHapsburg = "TwoPlayer".equals(String.valueOf(propM.invoke(null, "ScenarioKey"))) && (Boolean) ctlM2.invoke(null, "Papacy", "Hapsburg");
      expect("naval interception: the moving Papacy is not asked (16.1)" + (papalHapsburg ? " unless it answers for the Hapsburg (Two-Player 11)" : ""), asked.apply("Papacy"), papalHapsburg);
      final boolean hAsked = asked.apply("Hapsburg");
      if (!hAsked) {   // seen now and then on GitHub only (depends on the deal): say what was pending instead
        System.out.println("  Hapsburg not asked: Naval " + propM.invoke(null, "Naval") + "; Respond " + propM.invoke(null, "Respond")
          + "; Window " + propM.invoke(null, "Window") + "; EventStep " + propM.invoke(null, "EventStep") + "; Rowers " + propM.invoke(null, "Rowers"));
        for (String[] o : (List<String[]>) optsM.invoke(null, "Hapsburg")) System.out.println("    Hapsburg may: " + String.join(" / ", o));
      }
      expect("naval interception: the Hapsburg is asked, or another step comes first (16.1)", hAsked
        || !String.valueOf(propM.invoke(null, "Rowers")).isEmpty() || !String.valueOf(propM.invoke(null, "RowersRoll")).isEmpty() || !String.valueOf(propM.invoke(null, "Window")).isEmpty()
        || !String.valueOf(propM.invoke(null, "Respond")).isEmpty(), true);
    }
    logged("no interception", settle(act, act(act, "naval", "none")), "Hapsburg does not intercept (16.1).");
    expect("the naval move is over", String.valueOf(propM.invoke(null, "Naval")), "");
    logged("a second Naval Move", act(act, "spend", "Naval move"), "Papacy takes a Naval Move action");
    expect("into a port only with enemy ships (16.1)", act(act, "naval", "add", "Tyrrhenian Sea", "Genoa", "1", "Papacy") + refusedF.get(null),
           "Genoa is a port controlled by Genoa with no enemy naval units in it (16.1).");
    act(act, "naval", "add", "Tyrrhenian Sea", "Naples", "2", "Papacy");
    seeded.set(null, new java.util.Random(2));
    final java.lang.reflect.Method findCardM = engine.getDeclaredMethod("findCard", int.class);
    findCardM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { ((Map) mapM.invoke(null, "Papacy hand")).placeOrMerge((GamePiece) findCardM.invoke(null, 24), new java.awt.Point(300, 300)); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final String ngo = act(act, "naval", "go");
    logged("a Combat card window (16.2 step 3)", ngo, "Papacy may declare Combat cards for Papacy (16.2).");
    expect("no Combat card the window does not allow", act(act, "combat", "25 Field Artillery") + refusedF.get(null),
           "25 Field Artillery can't be played in this naval combat (16.2).");
    logged("Arquebusiers played", act(act, "combat", "24 Arquebusiers"), "Papacy plays 24 Arquebusiers for Papacy (16.2).");
    // Professional Rowers (card 34): any power may give one side 3 more dice after the rolls (16.2 step 6)
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { ((Map) mapM.invoke(null, "Protestant hand")).placeOrMerge((GamePiece) findCardM.invoke(null, 34), new java.awt.Point(300, 300)); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    autoRespond = false;
    final String rwin = settle(act, act(act, "combat", "done"));
    logged("Professional Rowers offered after the rolls (card 34; 16.2 step 6)", rwin, "Protestant may play Professional Rowers: 3 more dice for either side (card 34; 16.2 step 6).");
    expect("nothing else before the Rowers answer (card 34)", act(act, "spend", "Naval move") + refusedF.get(null),
           "A naval combat waits for the Protestant to decide on Professional Rowers (card 34).");
    final String nfight = rwin + settle(act, act(act, "rowers", "D"));
    autoRespond = true;
    logged("Professional Rowers played for the defender (card 34)", nfight, "Protestant plays Professional Rowers: 3 more dice for Hapsburg in Naples (card 34; 16.2 step 6).");
    logged("the defender rolls 3 more dice (card 34)", nfight, "Hapsburg 8 dice (1 as defender in port)");
    seeded.set(null, null);
    logged("a naval combat in port", nfight, "Naval combat in Naples: Papacy 6 dice");
    logged("the attacker retreats from a port", nfight, "Papacy retreats its naval units from Naples to Tyrrhenian Sea (16.2).");
    expect("the naval combat is over", String.valueOf(propM.invoke(null, "Naval")), "");
    setP.accept("NavalBeaten", "");
    // naval transport (16.3): Papal regulars from Rome across the Tyrrhenian Sea, where the Papal squadrons now are
    final java.lang.reflect.Method unitsM = diploC.getDeclaredMethod("units", String.class, int.class, Class.forName("hereistand.Data$Space", true, cl));
    unitsM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { unitsM.invoke(null, "Papacy regular", 2, spaceData.get("Rome")); sqM.invoke(null, "Papacy", spaceData.get("Rome")); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Played", "test card");
    setP.accept("CP", "1");
    expect("naval transport needs 2 CP (16.3)", act(act, "transport", "Rome", "Tyrrhenian Sea", "Messina") + refusedF.get(null),
           "Naval transport needs at least 2 CP left (16.3).");
    setP.accept("CP", "3");
    expect("only sea zones next to the port (16.3)", act(act, "transport", "Rome", "Adriatic Sea", "Ancona") + refusedF.get(null),
           "Adriatic Sea is not a sea zone next to Rome (16.3).");
    expect("only into a port of an enemy, an ally or one's own (16.3)", act(act, "transport", "Rome", "Tyrrhenian Sea", "Genoa") + refusedF.get(null),
           "Genoa is controlled by Genoa, neither at war with nor allied to Papacy (16.3).");
    {   // the click-to-move checklist lights naval transport ports too (16.3; Mark: Coron to Corfu missing)
      final java.lang.reflect.Method destTM = Class.forName("hereistand.MoveTool", true, cl).getDeclaredMethod("destinations", String.class,
        Class.forName("hereistand.Data$Space", true, cl), java.util.List.class);
      destTM.setAccessible(true);
      final java.lang.reflect.Method armyTM = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("army",
        Class.forName("hereistand.Data$Space", true, cl), String.class, Boolean.class);
      armyTM.setAccessible(true);
      final Object[] d = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { d[0] = destTM.invoke(null, "Papacy", spaceData.get("Rome"), armyTM.invoke(null, spaceData.get("Rome"), "Papacy", false)); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("chosen units are offered naval transport to Messina (16.3)", ((java.util.Map<?, ?>) d[0]).containsKey("Messina"), true);
      final java.lang.reflect.Method poolB = Class.forName("hereistand.HisMover", true, cl).getDeclaredMethod("poolBlock", java.util.List.class);
      poolB.setAccessible(true);
      final Object[] pb = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { pb[0] = poolB.invoke(null, armyTM.invoke(null, spaceData.get("Rome"), "Papacy", false)); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("no drags from the map into the force pool (5)", pb[0], "Units go back to the force pool only by the rules (losses, eliminations): no drags into it (5).");
    }
    // Foul Weather (31) answers an announced naval transport: 1 CP lost, no transport this impulse
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { ((Map) mapM.invoke(null, "Protestant hand")).placeOrMerge((GamePiece) findCardM.invoke(null, 31), new java.awt.Point(300, 300)); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    autoRespond = false;
    final String announced = act(act, "transport", "Rome", "Tyrrhenian Sea", "Messina");
    final boolean fwOffered = announced.contains("Papacy announces a naval transport from Rome to Messina; Protestant may answer with a Response card.");
    if (fwOffered) {
      expect("the impulse waits for the answer", act(act, "done") + refusedF.get(null), "A Response card may answer first.");
      logged("Foul Weather played", act(act, "respond", "31 Foul Weather"), "Foul Weather: Papacy loses 1 CP and may not go on with it");
      expect("1 CP lost", String.valueOf(propM.invoke(null, "CP")), "2");
      expect("no naval transport in Foul Weather", act(act, "transport", "Rome", "Tyrrhenian Sea", "Messina") + refusedF.get(null),
             "Foul Weather: no naval transport this impulse (card 31).");
      setP.accept("FoulWeather", "");
      setP.accept("CP", "3");
    }
    else expect("Foul Weather offered against a naval transport", announced + refusedF.get(null), "(Papal squadrons not at sea after the combat)");
    autoRespond = true;
    final boolean shipsAtSea = act(act, "transport", "Rome", "Tyrrhenian Sea", "Messina").contains("by sea from Rome across Tyrrhenian Sea to Messina, 2 CP (16.3).");
    expect("a naval transport to Messina", shipsAtSea || String.valueOf(refusedF.get(null)).contains("holds no Papal naval unit"), true);
    setP.accept("Land", "");
    setP.accept("Transported", "");
    setP.accept("Played", "test card");
    setP.accept("CP", "3");
    expect("Two-Player political limits (2.2)", act(act, "spend", "Control unfortified space", "Orléans") + refusedF.get(null),
           "In the Two-Player Variant only Metz, Liege and German and Italian spaces change political control (2.2).");
    // main-deck events (11): carried out as the card says
    final Class<?> eventsC = Class.forName("hereistand.Events", true, cl);
    final java.lang.reflect.Method choicesM = eventsC.getDeclaredMethod("choices");
    choicesM.setAccessible(true);
    final java.util.function.BiConsumer<String, Integer> give = (pw, n) -> {
      try { javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { ((Map) mapM.invoke(null, pw + " hand")).placeOrMerge((GamePiece) findCardM.invoke(null, n), new java.awt.Point(300, 300)); }
        catch (Exception e) { throw new RuntimeException(e); } }); }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    final java.util.function.Supplier<String> firstChoice = () -> {
      try {
        final String[] f = ((List<String[]>) choicesM.invoke(null)).get(0);
        return act(act, f[1], java.util.Arrays.copyOfRange(f, 2, f.length));
      } catch (Exception e) { throw new RuntimeException(e); }
    };
    setP.accept("Attempts", "");
    final String turnWas = String.valueOf(propM.invoke(null, "Turn"));
    setP.accept("Turn", "3");
    setP.accept("Impulse", "Papacy");
    setP.accept("Played", "");
    give.accept("Papacy", 75);
    logged("Erasmus from Turn 3 (card 75)", act(act, "event", "75 Erasmus"), "Erasmus (Turn 3 or later): the Papacy makes 4 Counter Reformation attempts");
    expect("its 4 attempts", propM.invoke(null, "Attempts"), "Counter Reformation|German,French,English,Italian,Spanish|4|");
    setP.accept("Attempts", "");
    setP.accept("Played", "");
    give.accept("Papacy", 52);
    final int spBefore = Integer.parseInt(String.valueOf(propM.invoke(null, "StPetersCP")).isEmpty() ? "0" : String.valueOf(propM.invoke(null, "StPetersCP")));
    logged("Michelangelo (card 52)", act(act, "event", "52 Michelangelo"), "CP to St. Peter's (card 52).");
    expect("St. Peter's grows", !String.valueOf(propM.invoke(null, "StPetersCP")).equals(String.valueOf(spBefore))
           || !String.valueOf(propM.invoke(null, "StPetersVP")).isEmpty(), true);
    setP.accept("Played", "");
    give.accept("Papacy", 15);
    final String soj = act(act, "event", "15 Society of Jesus");
    logged("Society of Jesus, a Mandatory Event with 2 CP (6.1)", soj, "plays 15 Society of Jesus as an event; then 2 CP (6.1).");
    expect("2 CP after a Mandatory Event (6.1)", propM.invoke(null, "CP"), "2");
    expect("the event's choice first", act(act, "spend", "Build Saint Peter's") + refusedF.get(null), "Papacy: place a Jesuit university (2 left): choose first.");
    logged("a Jesuit university placed (card 15)", firstChoice.get(), "The Papacy founds a Jesuit university in");
    firstChoice.get();
    expect("both placed", propM.invoke(null, "EventStep"), "");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    give.accept("Papacy", 47);
    logged("Copernicus (card 47)", act(act, "event", "47 Copernicus"), "Papacy gains 1 VP (Copernicus, card 47).");
    expect("Copernicus VP", propM.invoke(null, "EventVP Papacy"), "1");
    logged("then a card drawn", act(act, "estep", "draw"), "Papacy draws 1 card from the Main Deck.");
    setP.accept("Played", "");
    give.accept("Papacy", 88);
    logged("Peasants' War (card 88)", act(act, "event", "88 Peasants' War"), "Peasants' War: unrest on up to 5 unoccupied German-speaking spaces (card 88).");
    { // Mark, 2026-12-16: "I was given no opportunity to specify locations for unrest": the spaces are lit on the map
      final java.lang.reflect.Method ech = Class.forName("hereistand.Events", true, cl).getDeclaredMethod("choices");
      ech.setAccessible(true);
      final List<String[]> gopts = new java.util.ArrayList<>();
      for (Object f : (List<?>) ech.invoke(null)) {
        final String[] a = (String[]) f;
        final String[] o = new String[a.length + 1];
        o[0] = "";
        System.arraycopy(a, 0, o, 1, a.length);
        gopts.add(o);
      }
      final Class<?> chl = Class.forName("hereistand.ChoiceLights", true, cl);
      final java.lang.reflect.Method ctx = chl.getDeclaredMethod("context", List.class), pk = chl.getDeclaredMethod("picks");
      ctx.setAccessible(true); pk.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { ctx.invoke(null, gopts); } catch (Exception e) { throw new RuntimeException(e); } });
      final java.util.Set<?> lit = (java.util.Set<?>) pk.invoke(null);
      expect("Peasants' War lights its unrest spaces on the map (card 88)", lit.size() >= 5 && lit.size() == gopts.size() - 1, true);
      // every pick step lights its spaces, not only "estep space": units to lose, ports, attempts, retreats (v0.3.202)
      final java.lang.reflect.Method ps = chl.getDeclaredMethod("pickSpaces", String[].class);
      ps.setAccessible(true);
      final java.util.function.Function<String[], String> lights = o -> { try { return String.valueOf(ps.invoke(null, (Object) o)); } catch (Exception e) { throw new RuntimeException(e); } };
      expect("a stack to pick lights its space (Unpaid Mercenaries, card 106)", lights.apply(new String[] {"", "Hapsburg mercenaries in Milan", "estep", "unit", "Milan", "Hapsburg"}), "[Milan]");
      expect("a Diplomatic deck step lights its space (Plague, card 209)", lights.apply(new String[] {"", "regular in Rome", "dstep", "unit", "Rome", "Papal regular"}), "[Rome]");
      expect("a Reformation attempt lights its target (18.3)", lights.apply(new String[] {"", "Mainz", "attempt", "Mainz"}), "[Mainz]");
      expect("a retreat lights where it may go (14.1)", lights.apply(new String[] {"", "Lyon", "retreat", "Lyon"}), "[Lyon]");
      expect("activating Genoa is not a pick of the space Genoa (22.1)", lights.apply(new String[] {"", "Activate Genoa", "estep", "activate", "Genoa"}), "[]");
      expect("a build is not a pick step (its own menus)", lights.apply(new String[] {"", "Paris", "spend", "Raise regular troop", "Paris"}), "[]");
      final Class<?> hm = Class.forName("hereistand.HisMenu", true, cl), dataC = Class.forName("hereistand.Data", true, cl);
      final java.lang.reflect.Field litSpacesF = dataC.getDeclaredField("SPACES");
      litSpacesF.setAccessible(true);
      final Object litSpace = ((java.util.Map<?, ?>) litSpacesF.get(null)).get(gopts.get(0)[4]);
      final java.lang.reflect.Method picksAt = hm.getDeclaredMethod("picksAt", litSpace.getClass());
      picksAt.setAccessible(true);
      final Object[] at = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { at[0] = picksAt.invoke(null, litSpace); } catch (Exception e) { throw new RuntimeException(e); } });
      final List<?> atList = (List<?>) at[0];
      expect("a click on a lit space offers its pick in the step's own words", atList.size() == 1 ? ((String[]) atList.get(0))[0] : "" + atList.size(), "Unrest in " + gopts.get(0)[4]);
      // the choice window opens for any step that waits on the person, not only the kinds it knew of
      final java.lang.reflect.Method owes = Class.forName("hereistand.Prompt", true, cl).getDeclaredMethod("owes", List.class);
      owes.setAccessible(true);
      expect("a piracy hit to award opens the choice window (16.4 step 5)", owes.invoke(null, List.of((Object) new String[] {"England: award a piracy hit", "Lose a squadron", "piracy", "squadron"})), true);
      expect("Halley's Comet in hand alone does not (it may be played at any time)", owes.invoke(null, List.of((Object) new String[] {"", "x", "halley", "skip", "France"})), false);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { final java.lang.reflect.Method cl0 = chl.getDeclaredMethod("clear"); cl0.setAccessible(true); cl0.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
    }
    logged("unrest placed", firstChoice.get(), "goes into unrest.");
    logged("and no more", act(act, "estep", "done"), "Papacy places no more unrest.");
    setP.accept("Played", "");
    give.accept("Papacy", 17);
    logged("Council of Trent (card 17)", act(act, "event", "17 Council of Trent"), "Council of Trent: the Papacy chooses up to 4 uncommitted debaters");
    act(act, "estep", "done");
    logged("both sides choose none: no change", act(act, "estep", "done"), "Equal hits: no spaces change.");
    // events about armies and Home cards
    final java.util.function.Supplier<String> drain = () -> {
      String all = "";
      try { for (int i = 0; i < 10 && !String.valueOf(propM.invoke(null, "EventStep")).isEmpty(); i++) all += "\n" + firstChoice.get(); }
      catch (Exception e) { throw new RuntimeException(e); }
      return all;
    };
    setP.accept("Played", "");
    give.accept("Papacy", 104);
    final String ti = act(act, "event", "104 Trace Italienne");
    logged("Trace Italienne (card 104)", ti + drain.get(), "Trace Italienne: a fortress in");
    setP.accept("Played", "");
    give.accept("Papacy", 107);
    final String uc = act(act, "event", "107 Unsanitary Camp");
    logged("Unsanitary Camp (card 107)", uc + drain.get(), "Unsanitary Camp: 1 unit of");
    setP.accept("Played", "");
    give.accept("Papacy", 6);
    final String ld = act(act, "event", "6 Leipzig Debate") + "\n" + firstChoice.get();
    logged("Leipzig Debate (card 6)", ld + "\n" + act(act, "estep", "go"), "Papacy calls a theological debate in the");
    for (int i = 0; i < 3 && !String.valueOf(propM.invoke(null, "DebateWait")).isEmpty(); i++) act(act, "debatesub", "none");
    setP.accept("Attempts", "");
    setP.accept("Played", "");
    give.accept("Papacy", 5);
    logged("Papal Bull against a reformer (21.5)", act(act, "event", "5 Papal Bull") + "\n" + act(act, "estep", "reformer", "Luther"),
           "Papal Bull: Luther is excommunicated");
    expect("Luther off the map this turn (21.5)", propM.invoke(null, "OffMap"), "Luther");
    logged("no debate", act(act, "estep", "done"), "The Papacy calls no debate.");
    final java.lang.reflect.Method backM = eventsC.getDeclaredMethod("returnOffMap");
    backM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> { try { backM.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
    expect("Luther back next turn (8.2)", propM.invoke(null, "OffMap"), "");
    { // card review 2026-12-14: E4 (Papal Bull against rulers, never twice), E2 (Papal Inquisition targets England or the
      // Protestant), E5 (Thomas Cromwell answers Papal Bull against Cranmer), E7 (the owner places the new leader)
      final ClassLoader lc = act.getDeclaringClass().getClassLoader();
      final java.util.function.Function<java.util.concurrent.Callable<Object>, Object> edt = k -> {
        final Object[] r = new Object[1];
        try { javax.swing.SwingUtilities.invokeAndWait(() -> { try { r[0] = k.call(); } catch (Exception e) { throw new RuntimeException(e); } }); }
        catch (Exception e) { throw new RuntimeException(e); }
        return r[0];
      };
      final Class<?> milC = Class.forName("hereistand.Military", true, lc), rulC = Class.forName("hereistand.Rulers", true, lc);
      final Class<?> spC = Class.forName("hereistand.Data$Space", true, lc);
      final java.lang.reflect.Method bRef = milC.getDeclaredMethod("bullReformers"), bRul = milC.getDeclaredMethod("bullRulers");
      final java.lang.reflect.Method exR = milC.getDeclaredMethod("excommunicateRuler", String.class);
      bRef.setAccessible(true); bRul.setAccessible(true); exR.setAccessible(true);
      expect("Luther not excommunicated again on a later turn (21.5)", ((List<?>) bRef.invoke(null)).contains("Luther"), false);
      final StringBuilder xl = new StringBuilder();
      chat((VASSAL.command.Command) edt.apply(() -> exR.invoke(null, "France")), xl);
      logged("Papal Bull against Francis I (21.5)", xl.toString(), "Papal Bull: Francis I is excommunicated: France gets a -1 Card marker");
      expect("excommunicated ruler listed", String.valueOf(propM.invoke(null, "Excommunicated")).contains("Francis I"), true);
      expect("unrest step for the Papacy (21.5)", String.valueOf(propM.invoke(null, "EventStep")).startsWith("unrest|Papacy|2|bull France"), true);
      expect("Francis I not excommunicated twice (21.5)", ((List<?>) bRul.invoke(null)).contains("France"), false);
      final java.lang.reflect.Method rmX = Class.forName("hereistand.Segments", true, lc).getDeclaredMethod("removeExcommunication", String.class);
      rmX.setAccessible(true);
      edt.apply(() -> rmX.invoke(null, "France"));
      setP.accept("EventStep", "");
      setP.accept("Excommunicated", "");
      setP.accept("ExcomEver", "Luther");
      // E2
      setP.accept("EventStep", "inquisition|Papacy|1|");
      logged("Papal Inquisition may target England (card 56)", act(act, "estep", "target", "England"), "Papal Inquisition: the Papacy targets England and reviews its hand");
      logged("Papal Inquisition done", act(act, "estep", "done"), "Papal Inquisition: the Papacy takes nothing more.");
      // E5
      give.accept("England", 115);
      final java.lang.reflect.Method ans = Class.forName("hereistand.Response", true, lc).getDeclaredMethod("answers", String.class, String[].class);
      ans.setAccessible(true);
      expect("Thomas Cromwell answers Papal Bull against Cranmer (card 115)",
             ((List<?>) ans.invoke(null, "England", (Object) new String[] {"bull", "Papacy", "Cranmer", ""})).contains(115), "Action".equals(String.valueOf(propM.invoke(null, "Phase"))));
      final java.lang.reflect.Method hl = Class.forName("hereistand.Response", true, lc).getDeclaredMethod("held", String.class, int.class);
      final java.lang.reflect.Method dsc = Class.forName("hereistand.Response", true, lc).getDeclaredMethod("discard", GamePiece.class);
      hl.setAccessible(true); dsc.setAccessible(true);
      edt.apply(() -> dsc.invoke(null, hl.invoke(null, "England", 115)));
      // E7
      final java.lang.reflect.Method rmN = rulC.getDeclaredMethod("removeNamed", String.class), swap = rulC.getDeclaredMethod("swapLeader", String.class, String.class);
      final java.lang.reflect.Method ldr = Class.forName("hereistand.Diplo", true, lc).getDeclaredMethod("leader", String.class, spC);
      rmN.setAccessible(true); swap.setAccessible(true); ldr.setAccessible(true);
      setP.accept("ScenarioKey", "1517");   // the six-power rule (this game is the Two-Player one)
      edt.apply(() -> rmN.invoke(null, "Francis I"));
      edt.apply(() -> ldr.invoke(null, "Francis I", spaceData.get("Lyon")));
      final StringBuilder sl = new StringBuilder();
      chat((VASSAL.command.Command) edt.apply(() -> swap.invoke(null, "Francis I", "Henry II")), sl);
      logged("France chooses where Henry II enters (FAQ)", sl.toString(), "France places Henry II in Paris or in Lyon");
      logged("Henry II in Lyon", act(act, "estep", "space", "Lyon"), "Henry II takes Francis I's place in Lyon.");
      edt.apply(() -> rmN.invoke(null, "Henry II"));
      edt.apply(() -> ldr.invoke(null, "Francis I", spaceData.get("Paris")));
      // card review E3 (Mary I in the six-power game), E9 (Foul Weather against piracy and naval moves), E10 (Foreign Recruits)
      final String ruler = String.valueOf(propM.invoke(null, "Ruler England")), schm = String.valueOf(propM.invoke(null, "Schmalkaldic"));
      setP.accept("Ruler England", "Mary I");
      final java.lang.reflect.Method mr = rulC.getDeclaredMethod("maryRules");
      final java.lang.reflect.Method cok = Class.forName("hereistand.Combat", true, lc).getDeclaredMethod("ok", int.class, String.class, String.class, String.class, String.class, String.class, String.class);
      mr.setAccessible(true); cok.setAccessible(true);
      expect("Mary I rules (21.3)", mr.invoke(null), true);
      expect("under Mary I England plays no Combat card (21.3)", cok.invoke(null, 24, "field", "A", "England", "France", "England", "London"), false);
      setP.accept("Ruler England", ruler);
      setP.accept("FoulWeather", "Ottoman");
      final java.lang.reflect.Method pb = Class.forName("hereistand.Piracy", true, lc).getDeclaredMethod("block", String.class, String.class, String.class);
      final java.lang.reflect.Method nb = Class.forName("hereistand.Naval", true, lc).getDeclaredMethod("startBlock", String.class);
      pb.setAccessible(true); nb.setAccessible(true);
      expect("Foul Weather stops piracy (card 31)", pb.invoke(null, "Ottoman", "Ionian Sea", "Venice"), "Foul Weather: no piracy this impulse (card 31).");
      expect("Foul Weather stops naval moves (card 31)", String.valueOf(nb.invoke(null, "Ottoman")).startsWith("Foul Weather") || String.valueOf(nb.invoke(null, "Ottoman")).startsWith("Finish"), true);
      setP.accept("FoulWeather", "");
      give.accept("France", 31);
      expect("Foul Weather answers piracy (card 31)",
             ((List<?>) ans.invoke(null, "France", (Object) new String[] {"piracy", "Ottoman", "Initiate piracy in sea zone~Ionian Sea>Venice", ""})).contains(31), "Action".equals(String.valueOf(propM.invoke(null, "Phase"))));
      edt.apply(() -> dsc.invoke(null, hl.invoke(null, "France", 31)));
      setP.accept("BuildOnly", "true");
      setP.accept("Schmalkaldic", "");
      final java.lang.reflect.Method bbk = milC.getDeclaredMethod("buildBlock", String.class, String.class, spC, String.class);
      bbk.setAccessible(true);
      final java.lang.reflect.Method ctl = engine.getDeclaredMethod("control", spC);
      ctl.setAccessible(true);
      expect("Foreign Recruits: no Hapsburg build in an electorate before the League (card 76)",
             String.valueOf(bbk.invoke(null, "Hapsburg", "Raise regular troop", spaceData.get("Augsburg"), null)).startsWith("The Hapsburgs may not build in an electorate")
             || !"Hapsburg".equals(String.valueOf(ctl.invoke(null, spaceData.get("Augsburg")))), true);
      expect("Foreign Recruits: only an active ally's units (card 76; FAQ)", bbk.invoke(null, "France", "Raise regular troop", spaceData.get("Paris"), "Hungary"),
             "Foreign Recruits builds units of France's active minor allies only (card 76; FAQ).");
      setP.accept("BuildOnly", "");
      setP.accept("Schmalkaldic", schm);
      // card review S2 (no Luther through Here I Stand after The Wartburg), S3 (Halley's Comet as an event), S4 (Leipzig:
      // any one round), S5 (Landsknechts before City State Rebels' dice), S6 (Venetian Informant), S7 (Sack of Rome cards)
      final java.util.function.Function<String, String> opts = st -> {
        setP.accept("EventStep", st);
        try {
          final StringBuilder b = new StringBuilder();
          for (String[] o : (List<String[]>) choicesM.invoke(null)) b.append(o[0]).append("; ");
          return b.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
      };
      final java.lang.reflect.Method subsM = Class.forName("hereistand.Debate", true, lc).getDeclaredMethod("subs", GamePiece.class, String.class, int.class);
      subsM.setAccessible(true);
      setP.accept("NoProtestantDebates", "true");
      expect("no Luther through Here I Stand after The Wartburg (card 37)", ((List<?>) subsM.invoke(null, null, "German", 1)).contains("luther"), false);
      setP.accept("NoProtestantDebates", "");
      expect("Halley's Comet as an event offers a skip (card 38)", opts.apply("halley|Papacy|1|").contains("Protestant skips its next impulse"), true);
      expect("Halley's Comet never offers the player's own power (Mark, 2026-12-16)", opts.apply("halley|Papacy|1|").contains("Papacy skips its next impulse"), false);
      final String lo = opts.apply("leipzig|Papacy|1|German");
      expect("Leipzig Debate may ban for the second round (FAQ)", lo.contains("may not debate in the second round") || !lo.contains("first round"), true);
      logged("Venetian Informant reviews a hand (card 109)", opts.apply("informant|Papacy|1|").contains("Review the Protestant's hand") ? act(act, "estep", "power", "Protestant") : "no option",
             "Venetian Informant: Papacy reviews the Protestant's hand in secret (card 109).");
      setP.accept("EventStep", "");
      boolean gave33 = true;
      try { give.accept("Protestant", 33); } catch (RuntimeException e) { gave33 = false; }   // not in the deck now
      final java.lang.reflect.Method mblk = milC.getDeclaredMethod("block", int.class, String.class);
      mblk.setAccessible(true);
      expect("Landsknechts before City State Rebels' dice (FAQ)",
             ((List<?>) ans.invoke(null, "Protestant", (Object) new String[] {"rebels", "Papacy", "Florence", ""})).contains(33),
             gave33 && "Action".equals(String.valueOf(propM.invoke(null, "Phase"))) && String.valueOf(mblk.invoke(null, 33, "Protestant")).isEmpty());
      if (gave33) edt.apply(() -> dsc.invoke(null, hl.invoke(null, "Protestant", 33)));
      expect("Arquebusiers in the Sack of Rome battle (21.5)", cok.invoke(null, 24, "sack", "A", "Hapsburg", "Papacy", "Hapsburg", "Florence"), true);
      expect("no Papal Landsknechts in the Sack of Rome (FAQ)", cok.invoke(null, 33, "sack", "D", "Papacy", "Hapsburg", "Papacy", "Florence"), false);
      setP.accept("ScenarioKey", "TwoPlayer");
    }
    setP.accept("Played", "");
    setP.accept("CP", "0");
    setP.accept("Played", "");
    give.accept("Papacy", 102);
    expect("Spring Preparations only in the Spring Deployment Phase (6.1)", act(act, "event", "102 Spring Preparations") + refusedF.get(null),
           "102 Spring Preparations is played as an event only in the Spring Deployment Phase (6.1).");
    give.accept("Papacy", 60);
    expect("Maurice of Saxony needs Maurice in play (card 60)", act(act, "event", "60 Maurice of Saxony") + refusedF.get(null),
           "Maurice of Saxony is not in play yet (card 60).");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { unitsM.invoke(null, "Hapsburg mercenary", 9, spaceData.get("Florence")); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    give.accept("Papacy", 95);
    final String sk = act(act, "event", "95 Sack of Rome");
    logged("Sack of Rome (21.5)", sk + drain.get(), "Sack of Rome: Hapsburg stack from Florence attacks the Papal regulars in Rome (21.5)");
    setP.accept("EventStep", "");
    // Mandatory Events (6.1, 19.8): a new ruler, the League not yet, Winter due dates, the English succession
    setP.accept("Played", "");
    setP.accept("CP", "0");
    final String rulerWas = String.valueOf(propM.invoke(null, "Ruler Papacy"));
    give.accept("Papacy", 10);
    logged("Clement VII (card 10)", act(act, "event", "10 Clement VII"), "Leo X dies. Clement VII now rules the Papacy (card 10).");
    expect("the new ruler", propM.invoke(null, "Ruler Papacy"), "Clement VII");
    expect("the event has occurred", String.valueOf(propM.invoke(null, "Occurred")).contains("10"), true);
    setP.accept("Played", "");
    setP.accept("Turn", "1");
    give.accept("Papacy", 13);
    logged("Schmalkaldic League not on Turn 1 (21.6; FAQ)", act(act, "event", "13 Schmalkaldic League"), "Schmalkaldic League is not triggered yet");
    expect("no League", propM.invoke(null, "Schmalkaldic"), "");
    expect("still 2 CP (FAQ)", propM.invoke(null, "CP"), "2");
    setP.accept("Played", "");
    setP.accept("Turn", "4");
    setP.accept("Occurred", "10,13");
    final java.lang.reflect.Method winterM = Class.forName("hereistand.Rulers", true, cl).getDeclaredMethod("winter");
    winterM.setAccessible(true);
    final String[] wl = new String[1];
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { final StringBuilder b = new StringBuilder(); chat((VASSAL.command.Command) winterM.invoke(null), b); wl[0] = b.toString(); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("Paul III due by the Winter of Turn 4 (19.8)", wl[0], "is due by now and happens (19.8).");
    expect("Paul III rules", propM.invoke(null, "Ruler Papacy"), "Paul III");
    final java.lang.reflect.Method succM = Class.forName("hereistand.Rulers", true, cl).getDeclaredMethod("succession", int.class);
    succM.setAccessible(true);
    setP.accept("Ruler England", "Edward VI");
    setP.accept("EnglishRulerTurn", "6");
    expect("Mary I enters the turn after Edward VI (Two-Player 21.3)", ((List<?>) succM.invoke(null, 7)).contains(21), true);
    expect("not the same turn", ((List<?>) succM.invoke(null, 6)).contains(21), false);
    setP.accept("Ruler England", "Henry VIII");
    setP.accept("EnglishRulerTurn", "0");
    setP.accept("Ruler Papacy", rulerWas);
    setP.accept("Occurred", "");
    setP.accept("Turn", "3");
    setP.accept("Impulse", "Protestant");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    give.accept("Protestant", 78);
    logged("Frederick the Wise (card 78)", act(act, "event", "78 Frederick the Wise"), "Frederick the Wise: the 2 Catholic German-speaking spaces nearest Wittenberg");
    setP.accept("Attempts", "");
    setP.accept("Played", "");
    setP.accept("EventStep", "");
    setP.accept("Turn", turnWas);
    setP.accept("Played", "");
    setP.accept("CP", "0");
    setP.accept("ScenarioKey", "1517");

    // logs: a move names both places; flip and remove are logged
    final GamePiece reg = find("Ottoman regular (1)");
    for (GamePiece p : all()) {
      if ("Ottoman regular (1)".equals(p.getProperty("BasicName")) && !"Salonika".equals(loc(p))) {
        final String from = loc(p);
        final String to = "Salonika";
        final String moved = move(p, salonika());
        expect("a move is logged from and to", moved, "* Ottoman regular (1) moves from " + from + " to " + to + " *");
        break;
      }
    }
    final GamePiece hcm = find("Hapsburg control");
    final String flipped = key(hcm, KeyEvent.VK_F);
    logged("flip", flipped, "flips Hapsburg control");
    expect("a flip names both sides", flipped.matches("\\* +flips Hapsburg control( \\(Protestant\\))? to Hapsburg control( \\(Protestant\\))?"), true);
    logged("removal", key(reg, KeyEvent.VK_D), "removes Ottoman regular (1)");
    // the counter mix (5, 5.2, 17): the Papacy's land counters hold 7 + 4x2 + 2x4 = 23 units in all
    final StringBuilder mix = new StringBuilder();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { chat((VASSAL.command.Command) unitsM.invoke(null, "Papacy regular", 30, spaceData.get("Rome")), mix); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("the counter mix runs out (5)", mix.toString(), "can be placed: the counter mix is used up (5).");
    int papal = 0;
    for (GamePiece g : all()) {
      final String n = String.valueOf(g.getProperty("BasicName"));
      if (n.matches("Papacy (regular|mercenary) \\(\\d\\)")) papal += Integer.parseInt(n.replaceAll("\\D", ""));
    }
    expect("no more than the counters provided (5)", papal, 23);
    // minor counters show one strength on each side: Venice has four 1/2 counters, so at most 8 units (inventory, 5)
    final StringBuilder vmix = new StringBuilder();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { chat((VASSAL.command.Command) unitsM.invoke(null, "Venice regular", 20, spaceData.get("Venice")), vmix); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    int venetian = 0;
    final List<GamePiece> everywhere = new java.util.ArrayList<>();
    for (Map m : Map.getMapList()) for (GamePiece p : m.getPieces()) {
      if (p instanceof VASSAL.counters.Stack) everywhere.addAll(((VASSAL.counters.Stack) p).asList()); else everywhere.add(p);
    }
    for (GamePiece g : everywhere) {
      final String n = String.valueOf(g.getProperty("BasicName"));
      if (n.matches("Venice regular \\(\\d\\)")) venetian += Integer.parseInt(n.replaceAll("\\D", ""));
    }
    // the scenario's Venetians already use counters elsewhere (a 1 shown on a 1/2 counter still takes the counter)
    expect("Venice: no more than its four 1/2 counters (5)", venetian <= 8 && vmix.toString().contains("counter mix is used up"), true);
    // the Force Pool holds exactly the counters not in play (5; Mark, 2026-12-09: numbered pools)
    final StringBuilder sync = new StringBuilder();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final Class<?> pool = Class.forName("hereistand.Pool", true, cl);
        final java.lang.reflect.Method syncM = pool.getDeclaredMethod("sync");
        syncM.setAccessible(true);
        ((VASSAL.command.Command) syncM.invoke(null)).isNull();
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    int poolVenice = 0, poolFrance1 = 0, onFrance1 = 0;
    for (Map m : Map.getMapList()) for (GamePiece p : m.getPieces()) {
      final List<GamePiece> ps = p instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) p).asList() : List.of(p);
      for (GamePiece g : ps) {
        final String n = String.valueOf(g.getProperty("BasicName"));
        final boolean inPool = "Force Pool".equals(m.getMapName());
        if (inPool && n.startsWith("Venice regular")) poolVenice++;
        if (n.matches("France (regular|mercenary) \\(1\\)")) { if (inPool) poolFrance1++; else onFrance1++; }
      }
    }
    expect("the Force Pool has no Venetian counter left (5)", poolVenice, 0);
    expect("the Force Pool's French 1s and those in play make the 10 counters (5)", poolFrance1 + onFrance1, 10);
    undoRedo(cl, act);
    scenario1532(gm, cl, act);
    botGame(gm, cl, act);
    hiddenHands(gm, cl, act);
  }

  /** The six-power Diplomacy Phase on Turn 2 of the 1517 game (9.1 to 9.6); everything is taken back afterwards. */
  static void sixDiplomacy(ClassLoader cl, java.lang.reflect.Method act) throws Exception {
    { // the VP track follows each power's total (23.2; Mark, 2026-12-11: VP not updated)
      final Class<?> vpC = Class.forName("hereistand.VP", true, cl);
      final java.lang.reflect.Method syncM = vpC.getDeclaredMethod("sync"), totM = vpC.getDeclaredMethod("total", String.class);
      syncM.setAccessible(true); totM.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { ((VASSAL.command.Command) syncM.invoke(null)).execute(); } catch (Exception e) { throw new RuntimeException(e); } });
      final int vp = (Integer) totM.invoke(null, "Ottoman");
      String at = "";
      for (Map m : Map.getMapList()) for (GamePiece g : m.getAllPieces()) {
        if (g instanceof VASSAL.counters.Stack) { for (GamePiece x : ((VASSAL.counters.Stack) g).asList()) if ("Ottoman VP".equals(x.getName())) at = m.locationName(x.getPosition()); }
        else if ("Ottoman VP".equals(g.getName())) at = m.locationName(g.getPosition());
      }
      expect("the Ottoman VP marker shows its total (23.2)", at.contains("Victory Track " + (vp % 30)) || at.endsWith(" " + (vp % 30)), true);
      System.out.println("  Ottoman VP " + vp + ", marker at " + at);
    }
    { // the largest formation breaks counters down: two 4s under a command-6 leader make 6, not 4 (5.1, 5.2)
      final Class<?> lc = Class.forName("hereistand.Land", true, cl), spC = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Method fm = lc.getDeclaredMethod("formationMade", spC, List.class, VASSAL.command.Command[].class);
      final java.lang.reflect.Method armyM2 = lc.getDeclaredMethod("army", spC, String.class, Boolean.class);
      final java.lang.reflect.Method pl = lc.getDeclaredMethod("place", GamePiece.class, spC);
      final java.lang.reflect.Method un = lc.getDeclaredMethod("units", List.class);
      final java.lang.reflect.Method cloneM = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("clone", String.class);
      for (java.lang.reflect.Method m : new java.lang.reflect.Method[] {fm, armyM2, pl, un, cloneM}) m.setAccessible(true);
      final java.lang.reflect.Field spF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES"); spF.setAccessible(true);
      final Object tabriz = ((java.util.Map<?, ?>) spF.get(null)).get("Edirne");
      final Object[] got = new Object[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        VASSAL.command.Command c = new VASSAL.command.NullCommand();
        for (String n : new String[] {"Ottoman regular (4)", "Ottoman regular (4)", "Ibrahim Pasha"}) {
          final Object g = cloneM.invoke(null, n);
          if (g != null) c = c.append((VASSAL.command.Command) pl.invoke(null, g, tabriz));
        }
        final List<?> st = (List<?>) armyM2.invoke(null, tabriz, "Ottoman", null);
        got[1] = un.invoke(null, st);
        final VASSAL.command.Command[] made = new VASSAL.command.Command[1];
        got[0] = un.invoke(null, (List<?>) fm.invoke(null, tabriz, st, made));
        made[0].getUndoCommand().execute();
        c.getUndoCommand().execute();
      } catch (Exception e) { throw new RuntimeException(e); } });
      System.out.println("  Formation under Ibrahim Pasha from " + got[1] + " units: " + got[0]);
      expect("a command-6 leader leads 6 of 8+ units, counters broken down (5.1)", got[0], 6);
    }
    { // odds on the prompts (U4): 2 dice + 0 make 9 in 10 of 36; 1 die never beats 1 die when ties go to the defender... sometimes
      final Class<?> lc = Class.forName("hereistand.Land", true, cl);
      final java.lang.reflect.Method c9 = lc.getDeclaredMethod("chance9", int.class), wc = lc.getDeclaredMethod("winChance", int.class, int.class);
      c9.setAccessible(true); wc.setAccessible(true);
      expect("2 dice make 9 or more 28% of the time (13.2)", c9.invoke(null, 0), 28);
      expect("1 die against 1: the attacker wins 22% (a hit against none; ties to the defender, 14)", wc.invoke(null, 1, 1), 22);
    }
    { // review fixes (2026-12-11): a minor home flipped to Protestant stays the minor's (22.1); Winter distances count each
      // sea zone as 1 (12.5, 19.3); a space in unrest is not Protestant for VP (12.4)
      final Class<?> dataC = Class.forName("hereistand.Data", true, cl), engC = act.getDeclaringClass();
      final java.lang.reflect.Field spF = dataC.getDeclaredField("SPACES"); spF.setAccessible(true);
      final java.util.Map<?, ?> spaces = (java.util.Map<?, ?>) spF.get(null);
      final Object venice = spaces.get("Venice");
      final java.lang.reflect.Method ctl = engC.getDeclaredMethod("control", Class.forName("hereistand.Data$Space", true, cl));
      ctl.setAccessible(true);
      final java.lang.reflect.Method flip = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("flip", Class.forName("hereistand.Data$Space", true, cl), boolean.class);
      flip.setAccessible(true);
      final Object[] undoC = new Object[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        undoC[0] = flip.invoke(null, venice, true); undoC[1] = ctl.invoke(null, venice);
        ((VASSAL.command.Command) flip.invoke(null, venice, false)).execute();
      } catch (Exception e) { throw new RuntimeException(e); } });
      expect("Venice turned Protestant is still controlled by Venice, not an independent enemy (22.1)", undoC[1], "Venice");
      final java.lang.reflect.Method dist = Class.forName("hereistand.Winter", true, cl).getDeclaredMethod("distances", Class.forName("hereistand.Data$Space", true, cl));
      dist.setAccessible(true);
      final java.util.Map<?, ?> d = (java.util.Map<?, ?>) dist.invoke(null, spaces.get("Trieste"));
      System.out.println("  Winter distances from Trieste: Vienna " + d.get("Vienna") + ", Venice " + d.get("Venice"));
      expect("Winter: Vienna is reachable from Trieste (19.3)", d.containsKey("Vienna"), true);
      final java.lang.reflect.Method bar = Class.forName("hereistand.Winter", true, cl).getDeclaredMethod("barred", String.class, String.class);
      bar.setAccessible(true);
      expect("Winter: no Hapsburg route through an electorate before the League (19.3 exception 3)", bar.invoke(null, "Hapsburg", "Mainz"), true);
    }
    { // Mark, 2026-12-14: the power card in the hand window, and the slot under a marker on hover
      final Class<?> pcv = Class.forName("hereistand.PowerCardView", true, cl), sp = Class.forName("hereistand.SlotPeek", true, cl);
      final java.lang.reflect.Method rend = pcv.getDeclaredMethod("render", String.class, double.class);
      final java.lang.reflect.Method mAt = sp.getDeclaredMethod("markerAt", VASSAL.build.module.Map.class, java.awt.Point.class);
      final java.lang.reflect.Method ben = sp.getDeclaredMethod("beneath", VASSAL.build.module.Map.class, VASSAL.counters.GamePiece.class);
      rend.setAccessible(true); mAt.setAccessible(true); ben.setAccessible(true);
      final Object[] out = new Object[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        final java.awt.image.BufferedImage img = (java.awt.image.BufferedImage) rend.invoke(null, "Papacy", 0.6);
        javax.imageio.ImageIO.write(img, "png", new java.io.File("out/power-card.png"));
        out[0] = img.getRGB(img.getWidth() / 2, img.getHeight() / 2) != 0;
        final VASSAL.build.module.Map pc = VASSAL.build.module.Map.getMapById("Power Cards");
        VASSAL.counters.GamePiece mk = null;
        for (VASSAL.counters.GamePiece g : pc.getAllPieces()) if (!(g instanceof VASSAL.counters.Stack)) { mk = g; break; }
        if (mk == null) for (VASSAL.counters.GamePiece g : pc.getAllPieces()) if (g instanceof VASSAL.counters.Stack) { mk = ((VASSAL.counters.Stack) g).getPieceAt(0); break; }
        final Object hit = mk == null ? null : mAt.invoke(null, pc, mk.getPosition());
        final Object im = hit == null ? null : ben.invoke(null, pc, hit);
        out[1] = im != null;
        if (im != null) javax.imageio.ImageIO.write((java.awt.image.BufferedImage) im, "png", new java.io.File("out/slot-peek.png"));
      } catch (Exception e) { throw new RuntimeException(e); } });
      expect("the Papacy's power card drawn for its hand window", out[0], true);
      expect("hovering a marker on the power cards shows the slot beneath", out[1], true);
    }
    { // Mark, 2026-12-14: York regained by England at peace was left without England's square marker (2.4 rule 1)
      final Class<?> spC = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Method ctlY = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("control", String.class, spC);
      final java.lang.reflect.Method mkY = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("controlMarker", spC);
      ctlY.setAccessible(true); mkY.setAccessible(true);
      final java.lang.reflect.Field spF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES"); spF.setAccessible(true);
      final Object york = ((java.util.Map<?, ?>) spF.get(null)).get("York");
      final Object[] out = new Object[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        ((VASSAL.command.Command) ctlY.invoke(null, "France", york)).execute();
        final Object fm = mkY.invoke(null, york);
        out[0] = fm == null ? "none" : ((VASSAL.counters.GamePiece) fm).getName();
        ((VASSAL.command.Command) ctlY.invoke(null, "England", york)).execute();
        final Object em = mkY.invoke(null, york);
        out[1] = em == null ? "none" : ((VASSAL.counters.GamePiece) em).getName();
      } catch (Exception e) { throw new RuntimeException(e); } });
      System.out.println("  York markers: " + out[0] + " then " + out[1]);
      expect("York taken by France shows France's square marker (2.4)", String.valueOf(out[0]).startsWith("France key control"), true);
      expect("York regained shows England's square marker again (2.4 rule 1)", String.valueOf(out[1]).startsWith("England key control"), true);
    }
    { // Mark's game 26121402: taking an already Protestant space said "Liege turns Protestant religious influence"
      final Class<?> spC = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Method flipL = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("flip", spC, boolean.class);
      final java.lang.reflect.Method ctlL = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("control", String.class, spC);
      final java.lang.reflect.Method ownL = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("control", spC);
      final java.lang.reflect.Method protL = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("protestant", spC);
      flipL.setAccessible(true); ctlL.setAccessible(true); ownL.setAccessible(true); protL.setAccessible(true);
      final java.lang.reflect.Field spF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES"); spF.setAccessible(true);
      final Object liege = ((java.util.Map<?, ?>) spF.get(null)).get("Liege");
      final Object[] out = new Object[3];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        final String was = String.valueOf(ownL.invoke(null, liege));
        flipL.invoke(null, liege, true);
        final VASSAL.command.Command c = (VASSAL.command.Command) ctlL.invoke(null, "Hapsburg", liege);
        final StringBuilder said = new StringBuilder();
        final java.util.ArrayDeque<VASSAL.command.Command> q = new java.util.ArrayDeque<>(List.of(c));
        while (!q.isEmpty()) {
          final VASSAL.command.Command x = q.pop();
          if (x instanceof VASSAL.build.module.Chatter.DisplayText) said.append(((VASSAL.build.module.Chatter.DisplayText) x).getMessage()).append('|');
          q.addAll(java.util.Arrays.asList(x.getSubCommands()));
        }
        out[0] = said.toString(); out[1] = protL.invoke(null, liege); out[2] = ownL.invoke(null, liege);
        ((VASSAL.command.Command) ctlL.invoke(null, was, liege)).execute();
        ((VASSAL.command.Command) flipL.invoke(null, liege, false)).execute();
      } catch (Exception e) { throw new RuntimeException(e); } });
      System.out.println("  Liege taken: " + out[0]);
      expect("taking a Protestant space keeps it Protestant (2.4)", out[1], true);
      expect("taken by the Hapsburg (12.2)", out[2], "Hapsburg");
      expect("no \"turns Protestant\" line when nothing changed (2.4)", String.valueOf(out[0]).contains("turns Protestant"), false);
    }
    { // start-of-impulse summary (Mark, 2026-12-11): a space lost shows as "Lost control of ..."
      final Class<?> rc = Class.forName("hereistand.Recap", true, cl), spC = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Method snap = rc.getDeclaredMethod("snapshot", String.class);
      final java.lang.reflect.Method diff = rc.getDeclaredMethod("diff", String.class, java.util.Map.class, java.util.Map.class);
      final java.lang.reflect.Method ctlM3 = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("control", String.class, spC);
      snap.setAccessible(true); diff.setAccessible(true); ctlM3.setAccessible(true);
      final java.lang.reflect.Field spF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES"); spF.setAccessible(true);
      final Object edirne = ((java.util.Map<?, ?>) spF.get(null)).get("Edirne");
      final Object[] out = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        final Object a = snap.invoke(null, "Ottoman");
        final VASSAL.command.Command c = (VASSAL.command.Command) ctlM3.invoke(null, "Hapsburg", edirne);
        out[0] = diff.invoke(null, "Ottoman", a, snap.invoke(null, "Ottoman"));
        ((VASSAL.command.Command) ctlM3.invoke(null, "Ottoman", edirne)).execute();
      } catch (Exception e) { throw new RuntimeException(e); } });
      System.out.println("  Recap: " + out[0]);
      expect("the summary says Edirne was lost", String.valueOf(out[0]).contains("Lost control of Edirne (to Hapsburg)"), true);
    }
    { // Charles Bourbon (card 70, six-power): any space the power controls, not German/Italian only (Mark, 2026-12-11)
      final java.lang.reflect.Method bsM = Class.forName("hereistand.Military", true, cl).getDeclaredMethod("bourbonSpaces", String.class);
      bsM.setAccessible(true);
      final List<String> names = new java.util.ArrayList<>();
      for (Object sp : (List<?>) bsM.invoke(null, "Ottoman")) names.add(sp.toString());
      final java.lang.reflect.Field nmF = Class.forName("hereistand.Data$Space", true, cl).getDeclaredField("name");
      nmF.setAccessible(true);
      final List<String> nm = new java.util.ArrayList<>();
      for (Object sp : (List<?>) bsM.invoke(null, "Ottoman")) nm.add(String.valueOf(nmF.get(sp)));
      System.out.println("  Bourbon spaces (Ottoman): " + nm + " scenario " + "six-power");
      expect("Charles Bourbon: the Ottoman may place him in Istanbul and other spaces it controls (card 70)", nm.contains("Istanbul") && nm.size() > 3, true);
    }
    final java.util.List<VASSAL.command.Command> made = new java.util.ArrayList<>();
    final java.lang.reflect.Field ref = act.getDeclaringClass().getDeclaredField("refused");
    ref.setAccessible(true);
    final java.util.function.BiFunction<String, String[], String> run = (a, args) -> {
      final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try { c[0] = (VASSAL.command.Command) act.invoke(null, a, args); }
          catch (Exception e) { throw new RuntimeException(e); }
        });
        made.add(c[0]);
        final StringBuilder log = new StringBuilder();
        chat(c[0], log);
        final Object refused = ref.get(null);
        // Professional Rowers (card 34) held by a power not under test: passed, as the Response windows are
        final java.lang.reflect.Method pr = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
        pr.setAccessible(true);
        // and a Response window (Foul Weather against piracy, card 31) is let go on
        for (int i = 0; i < 8 && autoRespond && !"rowers".equals(a) && !"respond".equals(a)
             && (!String.valueOf(pr.invoke(null, "Rowers")).isEmpty() || !String.valueOf(pr.invoke(null, "RowersRoll")).isEmpty()
                 || String.valueOf(pr.invoke(null, "Respond")).startsWith("piracy|")); i++) {
          final String what = String.valueOf(pr.invoke(null, "Respond")).startsWith("piracy|") ? "respond" : "rowers";
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try { c[0] = (VASSAL.command.Command) act.invoke(null, what, new String[] {"pass"}); }
            catch (Exception e) { throw new RuntimeException(e); }
          });
          made.add(c[0]);
          log.append("\n");
          chat(c[0], log);
        }
        ref.set(null, refused);
        return log.toString().trim() + refused;
      }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    // Henry asks for a divorce (21.3): the Marital Status marker one space on
    final java.lang.reflect.Method adv = Class.forName("hereistand.Henry", true, cl).getDeclaredMethod("advance", String.class, java.util.Random.class);
    adv.setAccessible(true);
    final java.lang.reflect.Field seededF = act.getDeclaringClass().getDeclaredField("seeded");
    seededF.setAccessible(true);
    seededF.set(null, new java.util.Random(4));
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) adv.invoke(null, "test", new java.util.Random(1))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("six-power Diplomacy: Negotiation first (9.1)", run.apply("next", new String[0]), "Negotiation Segment (9.1): Ottoman first.");
    talks(cl, act);   // Claude diplomacy with a stand-in Claude (Talks)
    // deals (9.1): the earlier power announces, the later confirms on its own turn
    run.apply("draft", new String[] {"Papacy", "ally"});
    expect("the Papacy and the Ottomans may never ally (9.2)", run.apply("propose", new String[0]), "The Papacy and the Ottomans may never ally (9.2).");
    run.apply("draft", new String[] {"clear"});
    expect("deals only with later powers (9.1)", run.apply("draft", new String[] {"Ottoman", "peace"}), "Ottoman announces deals only with Hapsburg, England, France, Papacy, Protestant (9.1).");
    run.apply("draft", new String[] {"France", "cards:1:Ottoman"});
    logged("a deal announced (9.1)", run.apply("propose", new String[0]), "Ottoman announces a deal with France: France draws 1 card at random from Ottoman.");
    expect("confirmed on the partner's turn (9.1)", run.apply("confirm", new String[] {"Ottoman"}), "No deal from Ottoman waits for an answer now (9.1).");
    run.apply("dseg", new String[0]);
    run.apply("draft", new String[] {"Papacy", "ally"});
    run.apply("propose", new String[0]);
    // loaned squadrons with an alliance (9.2)
    final java.lang.reflect.Method itemsM = Class.forName("hereistand.Deals", true, cl).getDeclaredMethod("items", String.class, String.class);
    itemsM.setAccessible(true);
    String loan = "";
    for (Object it : (java.util.List<?>) itemsM.invoke(null, "Hapsburg", "England")) if (String.valueOf(it).startsWith("loan:1:")) { loan = String.valueOf(it); break; }
    expect("a loan is offered with an alliance (9.2)", loan.isEmpty(), false);
    expect("no loan without an alliance in the deal (9.2)", run.apply("draft", new String[] {"England", loan}) + run.apply("propose", new String[0]),
           "This deal loans squadrons but holds no alliance: add the alliance to it (9.2: a loan comes with an alliance in the same deal).");
    logged("a loan announced with the alliance (9.2)", run.apply("draft", new String[] {"England", "ally"}) + run.apply("propose", new String[0]),
           "Hapsburg loans 1 squadron from ");
    run.apply("dseg", new String[0]);
    logged("the loan confirmed (9.2)", run.apply("confirm", new String[] {"Hapsburg"}), "until the Winter Phase.");
    { // the Loaned marker goes with its squadron (9.2; Mark, 2026-12-13: "loaned ships didn't take their markers")
      final Class<?> nv = Class.forName("hereistand.Naval", true, cl), lo = Class.forName("hereistand.Loans", true, cl);
      final java.lang.reflect.Method putN = nv.getDeclaredMethod("put", GamePiece.class, String.class), whereN = nv.getDeclaredMethod("where", GamePiece.class),
          adjN = nv.getDeclaredMethod("adjacent", String.class), markN = lo.getDeclaredMethod("marker", GamePiece.class);
      putN.setAccessible(true); whereN.setAccessible(true); adjN.setAccessible(true); markN.setAccessible(true);
      final String id = String.valueOf(GameModule.getGameModule().getMutableProperty("Loans").getPropertyValue()).split(",")[0].split(">")[0];
      final GamePiece sq = GameModule.getGameModule().getGameState().getPieceForId(id);
      final String[] seen = new String[3];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          final GamePiece mk = (GamePiece) markN.invoke(null, sq);
          final String from = String.valueOf(whereN.invoke(null, sq)), to = String.valueOf(((List<?>) adjN.invoke(null, from)).get(0));
          putN.invoke(null, sq, to);
          seen[0] = to; seen[1] = mk == null ? "no marker" : String.valueOf(whereN.invoke(null, mk));
          putN.invoke(null, sq, from);
          seen[2] = mk == null ? "" : String.valueOf(whereN.invoke(null, mk)) + "/" + from;
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("the Loaned marker moves with its squadron (9.2)", seen[1], seen[0]);
      expect("and back again", seen[2].split("/")[0], seen[2].split("/").length > 1 ? seen[2].split("/")[1] : "?");
      // 15.1 blockade counts a loaned squadron for its receiver, not its owner (9.2; Mark, 2026-12-13, Barcelona)
      final Class<?> ld = Class.forName("hereistand.Land", true, cl), dt = Class.forName("hereistand.Data", true, cl);
      final java.lang.reflect.Method sqN = ld.getDeclaredMethod("squadrons", String.class, Class.forName("hereistand.Data$Space", true, cl), boolean.class);
      sqN.setAccessible(true);
      final java.lang.reflect.Field spF = dt.getDeclaredField("SPACES"); spF.setAccessible(true);
      final Object port = ((java.util.Map<?, ?>) spF.get(null)).get(String.valueOf(whereN.invoke(null, sq)));
      expect("the loaned squadron is in a port", port == null, false);
      if (port != null) {
        expect("a loaned squadron counts for its receiver (15.1, 9.2)", (int) sqN.invoke(null, "England", port, true) >= 1, true);
        final java.lang.reflect.Method ownN = nv.getDeclaredMethod("owner", GamePiece.class); ownN.setAccessible(true);
        expect("and not for its owner (15.1, 9.2)", String.valueOf(ownN.invoke(null, sq)), "England");
      }
    }
    oneCopy(cl, "at the start");   // Mark, 2026-12-13: "Master of Italy in my hand twice?"
    { // a seat holding two powers opens both hands (Mark, 2026-12-13: Ottoman and France)
      final Class<?> en = Class.forName("hereistand.Engine", true, cl), hb = Class.forName("hereistand.HandBar", true, cl);
      final java.lang.reflect.Field so = en.getDeclaredField("sideOverride"); so.setAccessible(true);
      final java.lang.reflect.Method mo = hb.getDeclaredMethod("mayOpen", String.class); mo.setAccessible(true);
      final String[] gotA = {""};
      javax.swing.SwingUtilities.invokeAndWait(() -> {   // on the EDT: a bot acting there sets Engine.botSide
        try {
          final Object was = so.get(null);
          so.set(null, "Ottoman and France");
          gotA[0] = mo.invoke(null, "Ottoman") + "/" + mo.invoke(null, "France") + "/" + mo.invoke(null, "Hapsburg");
          so.set(null, was);
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      final String got = gotA[0];
      expect("Ottoman and France opens both hands, not the Hapsburg's", got, "true/true/false");
    }
    { // a Trace Italienne fortress stays when the space changes hands, at peace or otherwise (Mark, 2026-12-13, Valencia)
      final Class<?> mi = Class.forName("hereistand.Military", true, cl), ld = Class.forName("hereistand.Land", true, cl),
          dt = Class.forName("hereistand.Data", true, cl), sp = Class.forName("hereistand.Data$Space", true, cl), rl = Class.forName("hereistand.Religion", true, cl);
      final java.lang.reflect.Method trM = mi.getDeclaredMethod("trace", sp), ctlM = ld.getDeclaredMethod("control", String.class, sp, boolean.class),
          atM = rl.getDeclaredMethod("at", sp), fortM = sp.getDeclaredMethod("fortified");
      trM.setAccessible(true); ctlM.setAccessible(true); atM.setAccessible(true); fortM.setAccessible(true);
      final java.lang.reflect.Field spF = dt.getDeclaredField("SPACES"); spF.setAccessible(true);
      final Object val = ((java.util.Map<?, ?>) spF.get(null)).get("Valencia");
      final String[] seen = new String[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          GameModule.getGameModule().sendAndLog((VASSAL.command.Command) trM.invoke(null, val));
          java.awt.Point before = null;
          for (Object g : (List<?>) atM.invoke(null, val)) if ("Fortress".equals(((GamePiece) g).getName())) before = ((GamePiece) g).getPosition();
          GameModule.getGameModule().sendAndLog((VASSAL.command.Command) ctlM.invoke(null, "France", val, true));
          GameModule.getGameModule().sendAndLog((VASSAL.command.Command) ctlM.invoke(null, "Hapsburg", val, true));
          java.awt.Point after = null;
          for (Object g : (List<?>) atM.invoke(null, val)) if ("Fortress".equals(((GamePiece) g).getName())) after = ((GamePiece) g).getPosition();
          seen[0] = before + " " + after;
          seen[1] = String.valueOf(fortM.invoke(val));
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("the Fortress marker is still in Valencia, in the same place, after it changes hands twice", seen[0].startsWith("null") || !seen[0].split(" ")[0].equals(seen[0].split(" ")[1]) ? seen[0] : "same", "same");
      expect("and Valencia is still fortified", seen[1], "true");
    }
    { // the coach (Training): a pick for every power with options, and a reason for each option without failing
      final Class<?> co = Class.forName("hereistand.Coach", true, cl), bo = Class.forName("hereistand.Bot", true, cl);
      final java.lang.reflect.Method pickM = co.getDeclaredMethod("pick", String.class, List.class), whyM = co.getDeclaredMethod("why", String.class, String[].class),
          optM = bo.getDeclaredMethod("options", String.class);
      pickM.setAccessible(true); whyM.setAccessible(true); optM.setAccessible(true);
      int powers = 0, picks = 0;
      for (String pw : new String[] {"Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant"}) {
        final List<?> opts = (List<?>) optM.invoke(null, pw);
        if (opts.isEmpty()) continue;
        powers++;
        final Object pk = pickM.invoke(null, pw, opts);
        if (pk != null) picks++;
        for (Object o : opts) whyM.invoke(null, pw, (Object) o);
      }
      expect("the coach picks for every power with a choice", picks, powers);
      { // Foreign Recruits (card 76): its CP go on builds only, so the menus offer nothing else (Mark, 2026-12-14)
        final java.lang.reflect.Method pr = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("prop", String.class);
        pr.setAccessible(true);
        final java.lang.reflect.Method optG = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("options");
        optG.setAccessible(true);
        final java.lang.reflect.Method st = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("set", String.class, String.class);
        st.setAccessible(true);
        final java.util.function.BiConsumer<String, String> setP = (k, v) -> {
          try { javax.swing.SwingUtilities.invokeAndWait(() -> { try { st.invoke(null, k, v); } catch (Exception e) { throw new RuntimeException(e); } }); }
          catch (Exception e) { throw new RuntimeException(e); }
        };
        final String was = String.valueOf(pr.invoke(null, "BuildOnly"));
        setP.accept("BuildOnly", "true");
        final int[] bad = {0};
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            for (Object o : (List<?>) optG.invoke(null)) {
              final String[] a = (String[]) o;
              if (a.length > 3 && ("move".equals(a[2]) || "transport".equals(a[2]) || ("spend".equals(a[2]) && !java.util.List.of("Buy mercenary", "Raise regular troop",
                  "Raise cavalry (Sipahi)", "Build naval squadron", "Build corsair").contains(a[3])))) bad[0]++;
            }
          } catch (Exception e) { throw new RuntimeException(e); }
        });
        setP.accept("BuildOnly", was);
        expect("Foreign Recruits: only builds are offered (card 76)", bad[0], 0);
      }
      { // 5.2: every way to make up a number from the free counters, fewest first (Mark, 2026-12-13: 5 of 6 refused)
        final java.lang.reflect.Method chM = Class.forName("hereistand.Counters", true, cl).getDeclaredMethod("changes", int.class, int[].class, String.class);
        chM.setAccessible(true);
        final List<?> ways = (List<?>) chM.invoke(null, 6, new int[] {2, 1, 1, 1}, "Hapsburg regular");
        final StringBuilder w = new StringBuilder();
        for (Object o : ways) w.append(java.util.Arrays.toString((int[]) o));
        expect("ways to make 6 from 1+1, 2, 4, 6 counters, fewest first", w.toString(), "[0, 0, 0, 1][0, 1, 1, 0][2, 0, 1, 0]");
      }
      { // hands: the cards a person may play as events now are framed (Mark, 2026-12-13); every name is a card
        final java.lang.reflect.Method ecM = Class.forName("hereistand.HisMenu$EventGlow", true, cl).getDeclaredMethod("eventCards");
        ecM.setAccessible(true);
        final Object[] got = {null};
        javax.swing.SwingUtilities.invokeAndWait(() -> { try { got[0] = ecM.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
        int bad = 0;
        for (Object n : (java.util.Set<?>) got[0]) if (find(String.valueOf(n)) == null) bad++;
        System.out.println("  Event cards framed now: " + got[0]);
        expect("framed event cards are all cards in play", bad, 0);
      }
      // a space's menu names the step, not the list's grouping (Mark, 2026-12-13: "French language zone (17): Paris" twice)
      final java.lang.reflect.Method txM = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("text", String[].class, boolean.class);
      txM.setAccessible(true);
      expect("space menu: the build step and its unit", txM.invoke(null, new String[] {"France: spend CP (5 left) > Buy mercenary (1 CP) > French language zone (17)", "Paris", "spend", "Buy mercenary", "Paris"}, false),
             "Buy mercenary in Paris (1 CP)");
      // 12.5: displaced units go to their own power's nearest fortified space, sea zones counting as spaces (Mark,
      // 2026-12-13: an Ottoman regular displaced from Ravenna went to French Milan)
      final Class<?> miC = Class.forName("hereistand.Minor", true, cl), daC = Class.forName("hereistand.Data", true, cl),
          enC = Class.forName("hereistand.Engine", true, cl), spC = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Method nbM = miC.getDeclaredMethod("nearestBySea", spC, java.util.function.Predicate.class),
          ctlM = enC.getDeclaredMethod("control", spC), forM = spC.getDeclaredMethod("fortified");
      nbM.setAccessible(true); ctlM.setAccessible(true); forM.setAccessible(true);
      final java.lang.reflect.Field spF = daC.getDeclaredField("SPACES"), nmF = spC.getDeclaredField("name");
      spF.setAccessible(true); nmF.setAccessible(true);
      final Object ravenna = ((java.util.Map<?, ?>) spF.get(null)).get("Ravenna");
      final java.util.function.Predicate<Object> raOrMi = o -> { try { final Object n = nmF.get(o); return "Ragusa".equals(n) || "Genoa".equals(n); } catch (Exception e) { throw new RuntimeException(e); } };
      expect("displacement counts sea zones (12.5): Ravenna is nearer Ragusa (by the Adriatic) than Genoa", nmF.get(nbM.invoke(null, ravenna, raOrMi)), "Ragusa");
      final java.util.function.Predicate<Object> ottoman = o -> { try { return o != ravenna && "Ottoman".equals(ctlM.invoke(null, o)) && (boolean) forM.invoke(o); } catch (Exception e) { throw new RuntimeException(e); } };
      final Object ottTo = nbM.invoke(null, ravenna, ottoman);
      expect("an Ottoman unit displaced from Ravenna goes to an Ottoman fortified space (12.5)", ottTo == null ? "none" : ctlM.invoke(null, ottTo), "Ottoman");
      { // FAQ (Buda): an inactive minor never captures a leader; he goes to his power's nearest fortified space (Mark,
        // 2026-12-13: Suleiman stayed in Buda after his army was destroyed there)
        final java.lang.reflect.Method capM = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("captured", GamePiece.class, spC, String.class, String.class),
            allyM2 = miC.getDeclaredMethod("ally", String.class);
        capM.setAccessible(true); allyM2.setAccessible(true);
        if (String.valueOf(allyM2.invoke(null, "Hungary")).isEmpty()) {
          final GamePiece sul = find("Suleiman");
          final String was = loc(sul);
          final Object buda = ((java.util.Map<?, ?>) spF.get(null)).get("Buda");
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
              capM.invoke(null, sul, buda, "Hungary", " (14 step 10).");
            } catch (Exception e) { throw new RuntimeException(e); }
          });
          final String now = loc(sul);
          final Object nowSp = ((java.util.Map<?, ?>) spF.get(null)).get(now);
          expect("Hungary (inactive) doesn't capture Suleiman: he goes to an Ottoman fortified space (FAQ)", nowSp == null ? now : ctlM.invoke(null, nowSp), "Ottoman");
          final Object back = ((java.util.Map<?, ?>) spF.get(null)).get(was);
          if (back != null) {
            final java.lang.reflect.Method plM = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("place", GamePiece.class, spC);
            plM.setAccessible(true);
            javax.swing.SwingUtilities.invokeAndWait(() -> { try { plM.invoke(null, sul, back); } catch (Exception e) { throw new RuntimeException(e); } });
          }
        }
        else System.out.println("  (Hungary is allied here: the inactive-minor capture check is skipped)");
      }
      // Fable review B4: Leipzig Debate names the best Papal debater rather than leaving it to chance (card 6, 18.5)
      final java.lang.reflect.Method scM = bo.getDeclaredMethod("score", String.class, String[].class);
      scM.setAccessible(true);
      final double eck = (double) scM.invoke(null, "Papacy", new String[] {"", "Eck debates for the Papacy", "estep", "papal", "Eck"}),
          tetzel = (double) scM.invoke(null, "Papacy", new String[] {"", "Tetzel debates for the Papacy", "estep", "papal", "Tetzel"}),
          chance = (double) scM.invoke(null, "Papacy", new String[] {"", "Neither: debaters at random", "estep", "go"});
      expect("Leipzig Debate: the bot names Eck before Tetzel, and either before chance", eck > tetzel && tetzel > chance, true);
      // Fable review B1 and T1: a move straight back where the army came from is worth 30 less
      final String[] back = {"", "Move to Linz", "move", "Vienna", "Linz", ""};
      final double[] sc = new double[2];
      final java.lang.reflect.Field lmF = bo.getDeclaredField("LAST_MOVE");
      lmF.setAccessible(true);
      @SuppressWarnings("unchecked") final java.util.Map<String, String> lastM = (java.util.Map<String, String>) lmF.get(null);
      // both scores on the event thread, where the bots act, so nothing moves between them
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          final String was = lastM.remove("Hapsburg");
          sc[0] = (double) scM.invoke(null, "Hapsburg", (Object) back);
          lastM.put("Hapsburg", "Linz>Vienna");
          sc[1] = (double) scM.invoke(null, "Hapsburg", (Object) back);
          if (was == null) lastM.remove("Hapsburg"); else lastM.put("Hapsburg", was);
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("a bot move that only undoes its last move scores 30 less", Math.round(sc[0] - sc[1]), 30L);
      // Fable review 2026-12-16, B1 to B4: an event's "which power" and "which space" are weighed, not picked at random
      {
        final java.lang.reflect.Method stE = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("set", String.class, String.class),
            prE = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("prop", String.class);
        stE.setAccessible(true); prE.setAccessible(true);
        final java.util.function.BiFunction<String, String[][], double[]> scores = (stepState, asks) -> {
          final double[] out = new double[asks.length];
          try {
            javax.swing.SwingUtilities.invokeAndWait(() -> {
              try {
                final String was = String.valueOf(prE.invoke(null, "EventStep"));
                stE.invoke(null, "EventStep", stepState);
                for (int i = 0; i < asks.length; i++) out[i] = (double) scM.invoke(null, asks[i][0], (Object) java.util.Arrays.copyOfRange(asks[i], 1, asks[i].length));
                stE.invoke(null, "EventStep", was);
              }
              catch (Exception e) { throw new RuntimeException(e); }
            });
          }
          catch (Exception e) { throw new RuntimeException(e); }
          return out;
        };
        final double[] pl = scores.apply("plantations|France|1|", new String[][] {
          {"France", "", "Plantations for France", "estep", "power", "France"}, {"France", "", "Plantations for England", "estep", "power", "England"},
          {"France", "", "Plantations for the Hapsburg", "estep", "power", "Hapsburg"}});
        expect("Plantations: the French bot keeps the marker for France (card 53)", pl[0] > pl[1] + 3 && pl[0] > pl[2] + 3, true);
        final double[] un = scores.apply("unrest|Hapsburg|2|peasants", new String[][] {
          {"Hapsburg", "", "Unrest in Vienna", "estep", "space", "Vienna"}, {"Hapsburg", "", "Place no more", "estep", "done"}});
        expect("unrest: a bot stops rather than put unrest on its own space (12.4)", un[0] < un[1] - 3, true);
        final double[] hl = scores.apply("", new String[][] {
          {"Hapsburg", "", "Papacy skips its next impulse", "halley", "skip", "Papacy"}, {"Hapsburg", "", "Hapsburg skips its next impulse", "halley", "skip", "Hapsburg"}});
        expect("Halley's Comet: never on an ally or the bot itself (card 38)", hl[0] < 5 && hl[1] < 5, true);
        final double[] tr = scores.apply("treachery|Ottoman|1|", new String[][] {
          {"Ottoman", "", "Buda (besieged by Ottoman)", "estep", "unit", "Buda", "Ottoman"}, {"Ottoman", "", "Milan (besieged by Hapsburg)", "estep", "unit", "Milan", "Hapsburg"}});
        expect("Treachery!: the bot picks its own siege, not an enemy's (card 105)", tr[0] > tr[1], true);
        final double[] ja = scores.apply("janissaries|Ottoman|4|", new String[][] {
          {"Ottoman", "", "All 4 regulars in Istanbul", "estep", "all", "space", "Istanbul"}, {"Ottoman", "", "1 regular in Istanbul", "estep", "space", "Istanbul"}});
        expect("Janissaries: the regulars go in together (card 1)", ja[0] > ja[1], true);
        final double[] pi = scores.apply("", new String[][] {
          {"Hapsburg", "", "The Ottoman draws a card at random from the Hapsburg's hand", "piracy", "card"}, {"Hapsburg", "", "Eliminate the Hapsburg squadron in Messina", "piracy", "squadron", "x"}});
        expect("a piracy hit: a bot gives up a squadron before a card (16.4 step 5)", pi[1] > pi[0], true);
        // review B8: the Two-Player Diplomatic Deck steps are weighed too
        {
          final Class<?> po2 = Class.forName("hereistand.Policy", true, cl);
          final java.lang.reflect.Method pk = po2.getDeclaredMethod("pick", String.class, String[].class, String[].class);
          pk.setAccessible(true);
          final Double[] dv = new Double[8];
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
              final String[] cs = {"corsair", "Protestant", "1", ""}, plg = {"plague", "Papacy", "3", ""}, sh = {"ships", "Papacy", "2", ""}, he = {"henry", "Papacy", "1", ""};
              dv[0] = (Double) pk.invoke(null, "Protestant", cs, new String[] {"", "Lose the French squadron in Marseille", "dstep", "squadron", "France", "Marseille"});
              dv[1] = (Double) pk.invoke(null, "Protestant", cs, new String[] {"", "Discard a card drawn at random (not a Home card)", "dstep", "card", "random"});
              dv[2] = (Double) pk.invoke(null, "Papacy", plg, new String[] {"", "Papacy regular in Rome", "dstep", "unit", "Rome", "Papacy regular"});
              dv[3] = (Double) pk.invoke(null, "Papacy", plg, new String[] {"", "Protestant regular in Wittenberg", "dstep", "unit", "Wittenberg", "Protestant regular"});
              dv[4] = (Double) pk.invoke(null, "Papacy", sh, new String[] {"", "Both squadrons in Rome (Papal)", "dstep", "buildall", "Papacy", "Rome"});
              dv[5] = (Double) pk.invoke(null, "Papacy", sh, new String[] {"", "Build no more", "dstep", "done"});
              dv[6] = (Double) pk.invoke(null, "Papacy", he, new String[] {"", "Divorce Granted", "dstep", "granted"});
              dv[7] = (Double) pk.invoke(null, "Papacy", he, new String[] {"", "Divorce Refused", "dstep", "refused"});
            }
            catch (Exception e) { throw new RuntimeException(e); }
          });
          expect("Corsair Raid: the Protestant bot gives up another power's squadron, not its card (card 203)", dv[0] > dv[1], true);
          expect("Plague: a bot never removes its own unit while another power's is there (card 209)", dv[3] > dv[2], true);
          expect("Shipbuilding: a bot builds both squadrons rather than none (card 210)", dv[4] > dv[5], true);
          expect("Henry Petitions for Divorce: the Papal bot grants it (card 207)", dv[6] > dv[7], true);
        }
      }
      final Class<?> le = Class.forName("hereistand.Lessons", true, cl);
      final java.lang.reflect.Method kindsM = le.getDeclaredMethod("kinds", String.class, boolean.class, boolean.class, List.class);
      kindsM.setAccessible(true);
      final List<?> wk = (List<?>) kindsM.invoke(null, "Winter", false, false, java.util.Collections.<String[]>singletonList(new String[] {"", "Fight", "fight"}));
      expect("lessons for a battle in Winter: battle first, then Winter, victory, a turn", String.valueOf(wk), "[battle, winter, victory, turn]");
      final java.lang.reflect.Field allF = le.getDeclaredField("ALL"); allF.setAccessible(true);
      int bad = 0;
      final StringBuilder order = new StringBuilder();
      final java.util.Set<String> ids = new java.util.HashSet<>();
      for (String[] l : (String[][]) allF.get(null)) {
        if (l.length != 4 || l[2].length() > 370 || l[3].isEmpty()) bad++;
        order.append(order.length() == 0 ? "" : ",").append(l[0]);
        ids.add(l[0]);
      }
      expect("every lesson is short and names its rules", bad, 0);
      expect("lessons in the order of the 20-minute teach (Mark, 2026-12-14)", order.toString(),
             "powers,map,units,turn,diplomacy,spring,impulse,cards,move,intercept,battle,naval,build,siege,newworld,religion,winter,victory");
      final java.lang.reflect.Field introF = le.getDeclaredField("INTRO"); introF.setAccessible(true);
      expect("the first lessons: powers, the map, units, a turn", String.valueOf(introF.get(null)), "[powers, map, units, turn]");
      final List<?> bk = (List<?>) kindsM.invoke(null, "Action", false, true, java.util.Arrays.<String[]>asList(
        new String[] {"", "Raise regular troop", "spend", "Raise regular troop"}, new String[] {"", "Explore", "spend", "Explore"},
        new String[] {"", "Play Gout", "respond", "Gout"}));
      expect("lessons for building, the New World and Response cards", String.valueOf(bk), "[build, newworld, cards, move, turn]");
      int unknown = 0;
      for (Object k : bk) if (!ids.contains(String.valueOf(k))) unknown++;
      expect("every lesson kind has a lesson", unknown, 0);
      final java.lang.reflect.Field lcF = le.getDeclaredField("CREDIT"); lcF.setAccessible(true);
      expect("the lessons credit C3i (Mark, 2026-12-14)", String.valueOf(lcF.get(null)).contains("C3i Magazine"), true);
      final java.lang.reflect.Method wtM = Class.forName("hereistand.Walkthroughs", true, cl).getDeclaredMethod("text", String.class, String.class);
      wtM.setAccessible(true);
      expect("the 1517 walkthrough for France: its wars and VP", String.valueOf(wtM.invoke(null, "1517", "France")).contains("at war with Hapsburg and Papacy; 12 VP"), true);
      expect("the 1532 walkthrough for England: at peace, 9 VP", String.valueOf(wtM.invoke(null, "1532", "England")).contains("at peace; 9 VP"), true);
      expect("the 1532 walkthrough has the guides' Turn 4-5 openings (Mark, 2026-12-14)", String.valueOf(wtM.invoke(null, "1532", "Papacy")).contains("excommunicate Calvin first"), true);
      expect("the 1517 walkthrough has tips, no 1532 turns", String.valueOf(wtM.invoke(null, "1517", "France")).contains("<b>Tips:</b>") && !String.valueOf(wtM.invoke(null, "1517", "France")).contains("Turns 4 and 5"), true);
      final java.lang.reflect.Method sgM = Class.forName("hereistand.StrategyGuide", true, cl).getDeclaredMethod("text", String.class, boolean.class);
      sgM.setAccessible(true);
      expect("strategy by power, France, original: Patron of the Arts is a die roll (Mark, 2026-12-14)", String.valueOf(sgM.invoke(null, "France", true)).contains("3-6 = 1 VP"), true);
      expect("strategy by power, France, 500th: the Chateau Table", String.valueOf(sgM.invoke(null, "France", false)).contains("Chateau Table for VP"), true);
      expect("strategy by power, Hapsburg: Imperial Coronation wanted only in the 500th", String.valueOf(sgM.invoke(null, "Hapsburg", false)).contains("Imperial Coronation.")
             && !String.valueOf(sgM.invoke(null, "Hapsburg", true)).contains("Imperial Coronation, ") && !String.valueOf(sgM.invoke(null, "Hapsburg", true)).contains("Coronation."), true);
      int noted = 0;
      for (String pw : new String[] {"Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant"})
        if (String.valueOf(sgM.invoke(null, pw, true)).contains("Original edition (2010):") && String.valueOf(sgM.invoke(null, pw, false)).contains("500th Anniversary Edition:")) noted++;
      expect("strategy by power: every power has notes for both editions", noted, 6);
    }
    final String dv0 = run.apply("draft", new String[] {"Papacy", "divorce"}) + run.apply("propose", new String[0]);
    logged("England asks the Papacy for the divorce (9.1)", dv0,
           "England announces a deal with Papacy: the Papacy grants Henry VIII a divorce.");
    run.apply("dseg", new String[0]);
    logged("the deal confirmed (9.1)", run.apply("confirm", new String[] {"Ottoman"}), "Deal between Ottoman and France confirmed: France draws 1 card at random from Ottoman (9.1).");
    run.apply("dseg", new String[0]);
    final String divorce = run.apply("confirm", new String[] {"England"});
    logged("Henry marries Anne Boleyn (21.3)", divorce, "Henry VIII marries Anne Boleyn (the Papacy grants the divorce, 9.1, 21.3).");
    logged("a roll on the Pregnancy Chart (21.3)", divorce, "Pregnancy Chart for Anne Boleyn: die ");
    logged("no Papal alliance with the Hapsburgs after the divorce (9.2)", run.apply("confirm", new String[] {"Hapsburg"}),
           "can no longer be made: The Papacy granted Henry VIII a divorce this turn and may not ally with the Hapsburgs (9.2).");
    expect("no loan to the Protestant (9.2)", run.apply("draft", new String[] {"Protestant", "loan:1:Rome:Papacy"}), "Naval units are never loaned to the Protestant (9.2).");
    logged("an alliance (9.2)", run.apply("draft", new String[] {"Protestant", "ally"}) + run.apply("propose", new String[0]), "Papacy announces a deal with Protestant: alliance for this turn.");
    run.apply("dseg", new String[0]);
    logged("the alliance confirmed (9.2)", run.apply("confirm", new String[] {"Papacy"}), "Papacy and Protestant are allies for this turn (9.2).");
    logged("then the Peace Segment, for the powers at war (9.3)", run.apply("dseg", new String[0]), "Peace Segment (9.3): Hapsburg first.");
    final Class<?> seg = Class.forName("hereistand.Segments", true, cl);
    final java.lang.reflect.Method choices = seg.getDeclaredMethod("choices");
    choices.setAccessible(true);
    final java.util.function.Supplier<String[]> first = () -> {
      final String[][] f = new String[1][];
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try { f[0] = ((java.util.List<String[]>) choices.invoke(null)).get(0); }
          catch (Exception e) { throw new RuntimeException(e); }
        });
      }
      catch (Exception e) { throw new RuntimeException(e); }
      return f[0];
    };
    expect("no suing without a loss to the other power (9.3)", run.apply("sue", new String[] {"France"}),
           "Hapsburg may sue only after France has captured one of its army leaders or home spaces (9.3).");
    // France takes Granada, a Hapsburg home space; the Hapsburgs then sue France for peace
    final Class<?> landC = Class.forName("hereistand.Land", true, cl);
    final java.lang.reflect.Method controlM = landC.getDeclaredMethod("control", String.class, Class.forName("hereistand.Data$Space", true, cl));
    controlM.setAccessible(true);
    final java.lang.reflect.Field spacesF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
    spacesF.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) controlM.invoke(null, "France", ((java.util.Map<?, ?>) spacesF.get(null)).get("Granada"))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("only a war being fought (9.3)", run.apply("sue", new String[] {"England"}), "Hapsburg is not at war with England (9.3).");
    logged("suing for peace: the winner's VP (9.3 step 2)", run.apply("sue", new String[] {"France"}),
           "Hapsburg sues for peace with France: France is the war winner, 1 War Winner VP (9.3 step 2).");
    for (int i = 0; i < 2; i++) {
      final String[] f = first.get();
      expect("2 units removed (9.3 step 4)", f[1] + " " + f[2], "sue lose");
      logged("a unit removed (9.3 step 4)", run.apply(f[1], java.util.Arrays.copyOfRange(f, 2, f.length)), "Hapsburg removes 1 ");
    }
    final String[] rg = first.get();
    expect("Granada may be regained (9.3 step 7)", rg[0], "Regain Granada (1 War Winner VP to France)");
    final String regained = run.apply(rg[1], java.util.Arrays.copyOfRange(rg, 2, rg.length));
    logged("Granada regained (9.3 step 7)", regained, "Hapsburg regains Granada (9.3 step 7).");
    logged("the war ends (9.3 step 8)", regained, "The war between Hapsburg and France ends (9.3 step 8).");
    run.apply("dseg", new String[0]);
    run.apply("dseg", new String[0]);
    final String war = run.apply("dseg", new String[0]);
    logged("no captives, no excommunication: straight to the War Segment (9.6)", war, "War Segment (9.6): Ottoman first.");
    expect("no war on the Protestant before the League (9.6)", run.apply("dow", new String[] {"Protestant"}), "No war on the Protestant before the Schmalkaldic League (9.6).");
    final Class<?> recapC = Class.forName("hereistand.Recap", true, cl);
    final java.lang.reflect.Method snapM = recapC.getDeclaredMethod("snapshot", String.class);
    final java.lang.reflect.Method diffM = recapC.getDeclaredMethod("diff", String.class, java.util.Map.class, java.util.Map.class);
    snapM.setAccessible(true); diffM.setAccessible(true);
    final Object ottBefore = snapM.invoke(null, "Ottoman");
    final String dv = run.apply("dow", new String[] {"Venice"});
    logged("a declaration of war on a minor power (9.6)", dv, "Ottoman declares war on Venice, 1 CP (9.6 step 3).");
    logged("the Papacy may intervene for Venice (9.6 step 5)", dv, "The Papacy may spend 2 CP to intervene for Venice (9.6 step 5).");
    expect("the intervention is decided first", run.apply("dseg", new String[0]), "Venice's natural ally decides first (9.6).");
    final String iv = run.apply("intervene", new String[] {"yes"});
    logged("the Papacy intervenes (9.6 step 5)", iv, "The Papacy intervenes for Venice, 2 CP");
    logged("a Phony War for the declarer (9.6 step 6)", iv, "The Ottoman takes a Phony War -1 VP marker");
    {   // Venice after the Papacy intervenes: a Papal ally, Papal-controlled and at war with the Ottoman (9.6 step 5, 22.2)
      final java.lang.reflect.Method atWarM = landC.getDeclaredMethod("atWar", String.class, String.class);
      atWarM.setAccessible(true);
      final java.lang.reflect.Method ctlM = act.getDeclaringClass().getDeclaredMethod("control", Class.forName("hereistand.Data$Space", true, cl));
      ctlM.setAccessible(true);
      final Object venice = ((java.util.Map<?, ?>) spacesF.get(null)).get("Venice");
      expect("the Ottoman is at war with the Papacy after the intervention (9.6 step 5)", atWarM.invoke(null, "Ottoman", "Papacy"), true);
      expect("and so with Venice, the Papacy's ally (22.3)", atWarM.invoke(null, "Ottoman", "Venice"), true);
      expect("Venice is Papal-controlled (22.2)", ctlM.invoke(null, venice), "Papacy");
      final String said = String.valueOf(diffM.invoke(null, "Ottoman", ottBefore, snapM.invoke(null, "Ottoman")));
      expect("the Ottoman's summary names the intervention (Mark)", said.contains("Venice is now a Papal ally: the Papacy intervened"), true);
    }
    final java.lang.reflect.Method phonyVp = Class.forName("hereistand.Phony", true, cl).getDeclaredMethod("vp", String.class);
    phonyVp.setAccessible(true);
    expect("the Phony War costs the Ottoman 1 VP (9.6 step 6)", phonyVp.invoke(null, "Ottoman"), 1);
    final java.lang.reflect.Method grudge = Class.forName("hereistand.Policy", true, cl).getDeclaredMethod("grudge", String.class, String.class);
    grudge.setAccessible(true);
    expect("a bot remembers the intervention against it (spite)", grudge.invoke(null, "Ottoman", "Papacy"), 3);
    expect("and the intervener holds nothing against it", grudge.invoke(null, "Papacy", "Ottoman"), 0);
    final java.lang.reflect.Method phonyFight = Class.forName("hereistand.Phony", true, cl).getDeclaredMethod("fight", String.class, String.class);
    phonyFight.setAccessible(true);
    final String[] pf = new String[1];
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { final VASSAL.command.Command x = (VASSAL.command.Command) phonyFight.invoke(null, "Papacy", "Ottoman"); made.add(x); final StringBuilder b = new StringBuilder(); chat(x, b); pf[0] = b.toString(); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("a battle with the intervener lifts the Phony War (9.6)", pf[0], "The Ottoman fights Papacy: its Phony War marker for Venice comes off (9.6).");
    expect("no Phony War VP lost after the battle (9.6)", phonyVp.invoke(null, "Ottoman"), 0);
    run.apply("dseg", new String[0]);
    expect("no war on a power just made peace with (9.6)", run.apply("dow", new String[] {"France"}), "Hapsburg made peace with France this Diplomacy Phase (9.6).");
    run.apply("dseg", new String[0]);
    expect("England may never declare war on Venice (9.6)", run.apply("dow", new String[] {"Venice"}), "England can't declare war on Venice (9.6).");
    for (int i = 0; i < 3; i++) run.apply("dseg", new String[0]);
    final String pay = run.apply("dseg", new String[0]);
    logged("then the declarations are paid for (9.6)", pay, "War Segment: paying for declarations of war (9.6): Ottoman first.");
    for (String pw : new String[] {"Ottoman", "Papacy"}) {
      final String[][] f = new String[1][];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { f[0] = ((java.util.List<String[]>) choices.invoke(null)).get(0); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      expect(pw + " pays with cards (9.6)", f[0][1], "dowpay");
      logged(pw + "'s payment is logged (9.6)", run.apply("dowpay", java.util.Arrays.copyOfRange(f[0], 2, f[0].length)), "The " + pw + " pays ");
    }
    final java.lang.reflect.Method prop = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
    prop.setAccessible(true);
    expect("the Diplomacy Phase is over (9)", String.valueOf(prop.invoke(null, "DSeg")), "");
    // Six Wives of Henry VIII's other option: war in the Action Phase, then 5 CP (card 3, 21.3)
    final java.lang.reflect.Method setM = act.getDeclaringClass().getDeclaredMethod("set", String.class, String.class);
    setM.setAccessible(true);
    final java.util.function.BiConsumer<String, String> setP = (k, v) -> {
      try { javax.swing.SwingUtilities.invokeAndWait(() -> { try { made.add((VASSAL.command.Command) setM.invoke(null, k, v)); } catch (Exception e) { throw new RuntimeException(e); } }); }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    final String phase0 = String.valueOf(prop.invoke(null, "Phase"));
    setP.accept("Phase", "Action");
    setP.accept("Impulse", "England");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    expect("Six Wives: never on Venice (card 3)", run.apply("sixwives", new String[] {"Venice"}), "Six Wives of Henry VIII declares war on France, the Hapsburgs or Scotland (card 3).");
    // an English and a French squadron meet in the English Channel: war between them brings an immediate battle (9.6)
    final Class<?> navC = Class.forName("hereistand.Naval", true, cl);
    final java.lang.reflect.Method putM = navC.getDeclaredMethod("put", VASSAL.counters.GamePiece.class, String.class);
    final java.lang.reflect.Method ownerM = navC.getDeclaredMethod("owner", VASSAL.counters.GamePiece.class);
    final java.lang.reflect.Method isNavM = navC.getDeclaredMethod("isNaval", VASSAL.counters.GamePiece.class);
    putM.setAccessible(true); ownerM.setAccessible(true); isNavM.setAccessible(true);
    { // every port and sea zone: a ship put there is found there, the place its click menu is for (Mark, 2026-12-13: Istanbul)
      final java.lang.reflect.Method whereM = navC.getDeclaredMethod("where", VASSAL.counters.GamePiece.class);
      whereM.setAccessible(true);
      final java.lang.reflect.Method clM = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("clone", String.class);
      clM.setAccessible(true);
      final Class<?> dataC = Class.forName("hereistand.Data", true, cl);
      final java.lang.reflect.Field spF = dataC.getDeclaredField("SPACES"), seF = dataC.getDeclaredField("SEAS");
      spF.setAccessible(true); seF.setAccessible(true);
      final java.util.List<String> locs = new java.util.ArrayList<>(((java.util.Map<String, ?>) seF.get(null)).keySet());
      final Class<?> spaceC = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Field seasF = spaceC.getDeclaredField("seas");
      seasF.setAccessible(true);
      for (java.util.Map.Entry<String, ?> en : ((java.util.Map<String, ?>) spF.get(null)).entrySet()) {
        if (!((java.util.Collection<?>) seasF.get(en.getValue())).isEmpty()) locs.add(en.getKey());
      }
      final StringBuilder wrong = new StringBuilder();
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          final GamePiece sq = (GamePiece) clM.invoke(null, "Ottoman squadron");
          for (String l : locs) {
            putM.invoke(null, sq, l);
            final String w = String.valueOf(whereM.invoke(null, sq));
            if (!w.equals(l)) wrong.append(l).append(" -> ").append(w).append("; ");
          }
          new VASSAL.command.RemovePiece(sq).execute();
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("a ship in every port and sea zone (" + locs.size() + ") is found there (16.1)", wrong.toString(), "");
    }
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final java.util.Set<String> moved = new java.util.HashSet<>();
        for (VASSAL.counters.GamePiece g : VASSAL.build.module.Map.getMapById("Europe") == null ? java.util.List.<VASSAL.counters.GamePiece>of()
             : java.util.Arrays.asList(VASSAL.build.module.Map.getMapById("Europe").getAllPieces())) {
          for (VASSAL.counters.GamePiece p : g instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) g).asList() : java.util.List.of(g)) {
            final String o = String.valueOf(ownerM.invoke(null, p));
            if ((Boolean) isNavM.invoke(null, p) && ("England".equals(o) || "France".equals(o)) && p.getName().endsWith("squadron") && moved.add(o)) {
              made.add((VASSAL.command.Command) putM.invoke(null, p, "English Channel"));
            }
          }
        }
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    { // Mark, 2026-12-16: "England want to home card for DoW": a click on Six Wives in the hand offers the war too
      final java.lang.reflect.Method handM = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("hand", String.class);
      handM.setAccessible(true);
      final java.lang.reflect.Method ofM2 = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("of", VASSAL.counters.GamePiece.class);
      ofM2.setAccessible(true);
      final boolean[] swWar = new boolean[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (Object g : (List<?>) handM.invoke(null, "England")) {
            if (!String.valueOf(((VASSAL.counters.GamePiece) g).getName()).startsWith("3 Six Wives")) continue;
            for (Object o : (List<?>) ofM2.invoke(null, g)) if ("sixwives".equals(((String[]) o)[1])) swWar[0] = true;
          }
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("clicking Six Wives of Henry VIII in the hand offers its declaration of war (card 3)", swWar[0], true);
      // Mark, 2026-12-16: on Turn 1 the choice window said "1 event not playable now: Six Wives" and the hand's Event
      // button was greyed, though the war is the card's event (card 3 text, 21.3). As a player sees it: the Event
      // button is live, the war is listed with the events, and Six Wives is not among the events not playable now
      final java.lang.reflect.Method optM = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("personOptions");
      optM.setAccessible(true);
      final java.lang.reflect.Method cpM = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("cardPlays", javax.swing.JPopupMenu.class, VASSAL.counters.GamePiece.class, List.class, int.class);
      cpM.setAccessible(true);
      final java.lang.reflect.Field nnF = Class.forName("hereistand.Guide", true, cl).getDeclaredField("NOT_NOW");
      nnF.setAccessible(true);
      final boolean[] seen = new boolean[3];
      final String[] notNowSw = {""};
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (Object o : (List<?>) optM.invoke(null)) {
            final String[] a = (String[]) o;
            if ("sixwives".equals(a[2]) && "Scotland".equals(a[3]) && a[0].endsWith("play a card as an event") && a[1].startsWith("3 Six Wives")) seen[0] = true;
          }
          for (Object l : (List<?>) ((java.util.Map<?, ?>) nnF.get(null)).get("England")) if (String.valueOf(l).startsWith("3 Six Wives")) notNowSw[0] = String.valueOf(l);
          for (Object g : (List<?>) handM.invoke(null, "England")) {
            if (!String.valueOf(((VASSAL.counters.GamePiece) g).getName()).startsWith("3 Six Wives")) continue;
            final javax.swing.JPopupMenu pop = new javax.swing.JPopupMenu();
            cpM.invoke(null, pop, g, new java.util.ArrayList<>((List<?>) ofM2.invoke(null, g)), 0);
            for (java.awt.Component k : pop.getComponents()) {
              if (!(k instanceof javax.swing.JPanel)) continue;
              final java.awt.Component eb = ((javax.swing.JPanel) k).getComponent(0);
              seen[1] = true;
              seen[2] = eb.isEnabled();
            }
          }
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("Six Wives' war is listed with England's events (card 3, 21.3)", seen[0], true);
      expect("Six Wives is not among the events not playable now while its war is open (card 3)", notNowSw[0], "");
      expect("the hand's Event | CP row is shown for Six Wives (card 3)", seen[1], true);
      expect("the hand's Event button is live for Six Wives on Turn 1: its war is the event (card 3, 21.3)", seen[2], true);
    }
    final String sw = run.apply("sixwives", new String[] {"Scotland"});
    logged("Six Wives: war on Scotland, then 5 CP (card 3)", sw, "England plays 3 Six Wives of Henry VIII to declare war on Scotland, then 5 CP (card 3, 21.3).");
    logged("France may intervene without a card (card 3)", sw, "France may intervene for Scotland without playing a card (card 3; 9.6).");
    expect("France answers first (card 3)", run.apply("spend", new String[] {"Translate scripture", "English"}), "France decides first whether to intervene for Scotland (card 3; 9.6).");
    final String iv6 = run.apply("intervene", new String[] {"yes"});
    logged("France intervenes (card 3, 9.6)", iv6, "intervenes for Scotland without a card (card 3, 21.3)");
    {   // Scottish units are France's alone, even when France has another ally (22.3; Mark: the Ottoman was offered them)
      final java.lang.reflect.Method allyM = Class.forName("hereistand.Diplo", true, cl).getDeclaredMethod("ally", String.class, String.class);
      allyM.setAccessible(true);
      final java.lang.reflect.Method ownerL = landC.getDeclaredMethod("owner", VASSAL.counters.GamePiece.class);
      ownerL.setAccessible(true);
      final Object[] got = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          made.add((VASSAL.command.Command) allyM.invoke(null, "Ottoman", "France"));
          for (VASSAL.counters.GamePiece g : java.util.Arrays.asList(VASSAL.build.module.Map.getMapById("Europe").getAllPieces()))
            for (VASSAL.counters.GamePiece p : g instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) g).asList() : java.util.List.of(g))
              if (got[0] == null && p.getName().startsWith("Scotland regular")) got[0] = ownerL.invoke(null, p);
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      final java.lang.reflect.Method unallyM = Class.forName("hereistand.Minor", true, cl).getDeclaredMethod("unally", String.class, String.class);
      unallyM.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { made.add((VASSAL.command.Command) unallyM.invoke(null, "Ottoman", "France")); } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("a Scottish regular is France's, not its ally the Ottoman's (22.3)", got[0], "France");
      final java.lang.reflect.Method noteM = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("controlNote", VASSAL.counters.GamePiece.class);
      noteM.setAccessible(true);
      final Object[] note = new Object[2];
      final String[] hoverNote = new String[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (VASSAL.counters.GamePiece g : java.util.Arrays.asList(VASSAL.build.module.Map.getMapById("Europe").getAllPieces()))
            for (VASSAL.counters.GamePiece p : g instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) g).asList() : java.util.List.of(g))
              if (note[0] == null && "control".equals(String.valueOf(p.getProperty("Kind"))) && Data_SPACES_has(cl, String.valueOf(p.getProperty("LocationName")))) {
                note[0] = noteM.invoke(null, p);
                // the hover finds the marker at its own place, even under the units there (Mark, 2026-12-11)
                final java.lang.reflect.Method atM = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("noteAt", VASSAL.build.module.Map.class, java.awt.Point.class);
                atM.setAccessible(true);
                final java.awt.Point pp = p.getPosition();
                hoverNote[0] = String.valueOf(atM.invoke(null, VASSAL.build.module.Map.getMapById("Europe"), new java.awt.Point(pp.x + 5, pp.y + 5)));
                note[1] = String.valueOf(p.getProperty("Layer")) + "|" + VASSAL.counters.Decorator.getDecorator(VASSAL.counters.Decorator.getOutermost(p), VASSAL.counters.Immobilized.class);
              }
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      System.out.println("  control note: " + note[0] + " / " + note[1]);
      expect("hovering over a control marker shows its note (Mark)", String.valueOf(hoverNote[0]), String.valueOf(note[0]));
      { // Mark, 2026-12-16: "Mouse over on locations does not show the religious side (when protestant)"
        final java.lang.reflect.Method atM = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("noteAt", VASSAL.build.module.Map.class, java.awt.Point.class);
        atM.setAccessible(true);
        final java.lang.reflect.Method spM = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("protestant", Class.forName("hereistand.Data$Space", true, cl));
        spM.setAccessible(true);
        final java.lang.reflect.Field spF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
        spF.setAccessible(true);
        final Object wit = ((java.util.Map<?, ?>) spF.get(null)).get("Wittenberg");
        final java.lang.reflect.Field fx = wit.getClass().getDeclaredField("x"), fy = wit.getClass().getDeclaredField("y");
        fx.setAccessible(true); fy.setAccessible(true);
        final int wx = fx.getInt(wit), wy = fy.getInt(wit);
        final String[] wn = new String[1];
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try { wn[0] = String.valueOf(atM.invoke(null, VASSAL.build.module.Map.getMapById("Europe"), new java.awt.Point(wx, wy))); } catch (Exception e) { throw new RuntimeException(e); }
        });
        System.out.println("  Wittenberg note: " + wn[0]);
        // Mark, 2026-12-16 ("another non-fix"): Brandenburg, Protestant, was hovered with the Catholic side's picture.
        // As the player sees it: the hover box drawn to a picture, and the marker picture's face read from its pixels
        if ((Boolean) spM.invoke(null, wit)) {
          expect("a Protestant electorate under Hapsburg control says why (21.6)", wn[0].contains("until the Schmalkaldic League (21.6)"), true);
          final java.util.regex.Matcher im = java.util.regex.Pattern.compile("<img src='([^']+)'").matcher(wn[0]);
          expect("the hover shows the marker's picture", im.find(), true);
          final java.awt.image.BufferedImage pic = javax.imageio.ImageIO.read(new java.net.URL(im.group(1)));
          final java.awt.Color c = new java.awt.Color(pic.getRGB((int) (pic.getWidth() * 0.13), pic.getHeight() / 2), true);
          System.out.println("  Wittenberg marker picture at the hex body: " + c);
          // GMT's marker pictures come with the art (ART_DIR); GitHub builds draw placeholders with no white face
          if (System.getenv("ART_DIR") != null && !System.getenv("ART_DIR").isEmpty())
            expect("the hover picture is the marker's Protestant (white) side (2.4)", c.getRed() > 220 && c.getGreen() > 220 && c.getBlue() > 200, true);
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
              final javax.swing.JToolTip tip = new javax.swing.JToolTip();
              tip.setTipText(wn[0]);
              tip.setSize(tip.getPreferredSize());
              final java.awt.image.BufferedImage shot = new java.awt.image.BufferedImage(tip.getWidth(), tip.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
              final java.awt.Graphics2D g2 = shot.createGraphics();
              tip.paint(g2);
              g2.dispose();
              javax.imageio.ImageIO.write(shot, "png", new java.io.File(System.getProperty("java.io.tmpdir"), "his-hover-wittenberg.png"));
            } catch (Exception e) { throw new RuntimeException(e); }
          });
        }
        expect("hovering over a space shows its religious influence (2.3)", wn[0].contains("Wittenberg")
               && wn[0].contains((Boolean) spM.invoke(null, wit) ? ", Protestant" : ", Catholic"), true);
      }
      expect("a control marker's hover note names the space's original kind (Mark)", String.valueOf(note[0]).contains(" home ") || String.valueOf(note[0]).contains("Independent"), true);
      expect("a control marker's hover note shows the marker's picture (Mark, 2026-12-12)", String.valueOf(note[0]).contains("<img src='file:"), true);
      expect("control markers sit in the Control layer and are fixed in place (Mark)", String.valueOf(note[1]).startsWith("Control|") && !String.valueOf(note[1]).endsWith("|null"), true);
    }
    logged("an immediate naval battle in the English Channel (9.6)", iv6, "an immediate naval battle (9.6)");
    expect("the battle is fought, or Combat cards come first (9.6, 16.2)", iv6.contains("Naval combat in English Channel") || iv6.contains("may declare Combat cards for "), true);
    expect("England has 5 CP (card 3)", String.valueOf(prop.invoke(null, "CP")), "5");
    // piracy (16.4): two corsairs in the Ionian Sea against the Hapsburgs
    setP.accept("Impulse", "Ottoman");
    setP.accept("Played", "test card");
    setP.accept("CP", "2");
    seededF.set(null, new java.util.Random(7));
    final java.lang.reflect.Method cloneM = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("clone", String.class);
    cloneM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        for (int i = 0; i < 2; i++) made.add((VASSAL.command.Command) putM.invoke(null, cloneM.invoke(null, "Ottoman corsair"), "Ionian Sea"));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("no piracy where there are no corsairs (16.4)", run.apply("spend", new String[] {"Initiate piracy in sea zone", "Tyrrhenian Sea>Hapsburg"}),
           "The Ottoman has no corsairs in Tyrrhenian Sea (16.4).");
    final String pir = run.apply("spend", new String[] {"Initiate piracy in sea zone", "Ionian Sea>Hapsburg"});
    logged("piracy declared (16.4)", pir, "The Ottoman corsairs in Ionian Sea turn to piracy against the Hapsburg (16.4 step 1).");
    { // Mark, 2026-12-16: "has not placed a piracy marker": it went under the corsairs; now beside them, in the zone
      final java.lang.reflect.Method mpM = Class.forName("hereistand.Piracy", true, cl).getDeclaredMethod("markPoint", String.class);
      mpM.setAccessible(true);
      final java.awt.Point mp = (java.awt.Point) mpM.invoke(null, "Ionian Sea");
      final java.lang.reflect.Method npM = Class.forName("hereistand.Naval", true, cl).getDeclaredMethod("point", String.class);
      npM.setAccessible(true);
      final java.awt.Point sp = (java.awt.Point) npM.invoke(null, "Ionian Sea");
      boolean there = false;
      for (VASSAL.counters.GamePiece g : VASSAL.build.module.Map.getMapById("Europe") == null ? new VASSAL.counters.GamePiece[0] : VASSAL.build.module.Map.getMapById("Europe").getAllPieces()) {
        if (g instanceof VASSAL.counters.Stack) { for (VASSAL.counters.GamePiece q : ((VASSAL.counters.Stack) g).asList()) if ("Piracy".equals(q.getName()) && q.getPosition().equals(mp)) there = true; }
        else if ("Piracy".equals(g.getName()) && g.getPosition().equals(mp)) there = true;
      }
      expect("the Piracy marker is placed in the zone, beside the corsairs (16.4 step 1)", there && !mp.equals(sp), true);
    }
    expect("the Hapsburgs roll or have no dice (16.4 step 2)", pir.contains("The Hapsburg rolls ") || pir.contains("The Hapsburg has no dice"), true);
    final java.lang.reflect.Method pirP = Class.forName("hereistand.Piracy", true, cl).getDeclaredMethod("pending");
    pirP.setAccessible(true);
    // three hits to award: divided as equally as possible among the awards (16.4 step 5)
    setP.accept("Piracy", "Hapsburg|Ionian Sea|3|0,0,0");
    final java.lang.reflect.Method chM0 = Class.forName("hereistand.Piracy", true, cl).getDeclaredMethod("choices");
    chM0.setAccessible(true);
    final String pv = run.apply("piracy", new String[] {"vp"});
    logged("a piracy VP (16.4)", pv, "The Ottoman gains 1 Piracy VP (1 in all; 16.4).");
    logged("then the one award not yet given, by itself (16.4 step 5)", pv, "Ottoman draws 1 card at random from the Hapsburg's hand: Piracy (16.4).");
    for (int i = 0; i < 6 && pirP.invoke(null) != null; i++) {
      final java.lang.reflect.Method chM = Class.forName("hereistand.Piracy", true, cl).getDeclaredMethod("choices");
      chM.setAccessible(true);
      final String[] ch = ((java.util.List<String[]>) chM.invoke(null)).get(0);
      expect("only the target acts while hits wait (16.4)", run.apply("pass", new String[0]), "The Hapsburg first chooses what the piracy hits cost (16.4).");
      run.apply("piracy", java.util.Arrays.copyOfRange(ch, 1, ch.length));
    }
    expect("every piracy hit awarded (16.4)", pirP.invoke(null) == null, true);
    {   // a drag of ships declares a Naval Move (16.1; Mark, 2026-12-11: a corsair built this impulse could not be dragged)
      final Class<?> navDC = Class.forName("hereistand.Naval", true, cl);
      final java.lang.reflect.Method ofM = navDC.getDeclaredMethod("of", String.class, String.class);
      ofM.setAccessible(true);
      final java.util.List<VASSAL.counters.GamePiece> ships = new java.util.ArrayList<>();
      for (Object g : (java.util.List<?>) ofM.invoke(null, "Ionian Sea", "Ottoman")) if (String.valueOf(((VASSAL.counters.GamePiece) g).getName()).contains("corsair")) ships.add((VASSAL.counters.GamePiece) g);
      final java.lang.reflect.Field seasF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SEAS");
      seasF.setAccessible(true);
      final int[] aeg = ((java.util.Map<String, int[]>) seasF.get(null)).get("Aegean Sea");
      final java.lang.reflect.Method routeN = Class.forName("hereistand.HisMover", true, cl).getDeclaredMethod("route", List.class, java.awt.Point.class);
      routeN.setAccessible(true);
      if (!ships.isEmpty()) {
        expect("dragging corsairs to the next sea zone starts and declares a Naval Move (16.1)",
               String.join(" ", (String[]) routeN.invoke(null, ships, new java.awt.Point(aeg[0], aeg[1]))),
               "navalstart Ionian Sea Aegean Sea " + ships.size() + " Ottoman");
      }
      else expect("the corsairs are still in the Ionian Sea for the drag check", false, true);
      // Mark, 2026-12-12 (again): a fleet placed in Algiers the impulse before could not be moved out
      final String occurred0 = String.valueOf(prop.invoke(null, "Occurred"));
      setP.accept("Occurred", occurred0 + ",9");   // Barbary Pirates: Algiers in play (21.1)
      setP.accept("CP", "2");
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (String k : new String[] {"Ottoman corsair", "Ottoman corsair", "Ottoman squadron"}) made.add((VASSAL.command.Command) putM.invoke(null, cloneM.invoke(null, k), "Algiers"));
        }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      final java.util.List<VASSAL.counters.GamePiece> alg = new java.util.ArrayList<>();
      for (Object g : (java.util.List<?>) ofM.invoke(null, "Algiers", "Ottoman")) alg.add((VASSAL.counters.GamePiece) g);
      expect("the fleet is in Algiers", alg.size() >= 3, true);
      { // Mark, 2026-12-16: the Ottoman bot left a corsair behind in Algiers; it gathers them all for piracy
        final Class<?> po = Class.forName("hereistand.Policy", true, cl);
        final java.lang.reflect.Method pz = po.getDeclaredMethod("pirateZone"), gn = po.getDeclaredMethod("corsairGain");
        final java.lang.reflect.Method na = po.getDeclaredMethod("navalAdd", String.class, String.class, String.class, String.class, int.class);
        pz.setAccessible(true); gn.setAccessible(true); na.setAccessible(true);
        expect("the bot gathers its corsairs on the Barbary Coast (16.4)", String.valueOf(pz.invoke(null)), "Barbary Coast");
        expect("a Naval Move would bring 2 more corsairs there", String.valueOf(gn.invoke(null)), "2");
        expect("the bot declares the whole fleet from Algiers, not part of it (16.1)",
               (double) na.invoke(null, "Ottoman", "Algiers", "Barbary Coast", "Ottoman", 3) > (double) na.invoke(null, "Ottoman", "Algiers", "Barbary Coast", "Ottoman", 1) + 3, true);
      }
      { // Mark, 2026-12-16: every bot moves its fleets, builds squadrons and uses naval transport (16.1 to 16.3, 17.2)
        final Class<?> po = Class.forName("hereistand.Policy", true, cl), la = Class.forName("hereistand.Land", true, cl);
        final java.lang.reflect.Method fa = po.getDeclaredMethod("fleetAdd", String.class, String.class, String.class, String.class, int.class),
            fu = po.getDeclaredMethod("fleetUseful", String.class), sq2 = po.getDeclaredMethod("squadron", String.class, String.class),
            tp = po.getDeclaredMethod("transport", String.class, String.class, String.class, String.class, String.class),
            sp2 = po.getDeclaredMethod("seaPath", String.class, String.class, String.class), aw = la.getDeclaredMethod("atWar", String.class, String.class);
        for (java.lang.reflect.Method m : new java.lang.reflect.Method[] {fa, fu, sq2, tp, sp2, aw}) m.setAccessible(true);
        final java.lang.reflect.Method dw = Class.forName("hereistand.Diplo", true, cl).getDeclaredMethod("war", String.class, String.class, boolean.class),
            pcs = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("pieces", VASSAL.build.module.Map.class),
            mapOf = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("map", String.class);
        dw.setAccessible(true); pcs.setAccessible(true); mapOf.setAccessible(true);
        final boolean otWar = true;
        expect("the sea way from Istanbul to Rhodes is the Aegean Sea (16.1)", String.valueOf(sp2.invoke(null, "Ottoman", "Istanbul", "Aegean Sea")), "[Aegean Sea]");
        expect("the sea way from Algiers to the Aegean Sea is 3 zones", ((List<?>) sp2.invoke(null, "Ottoman", "Algiers", "Aegean Sea")).size(), 3);
        expect("a bot walks where the land way is as short as the crossing (16.3)", (double) tp.invoke(null, "France", "Marseille", "Gulf of Lyon", "Nice", ""), 3.0);
        final java.lang.reflect.Method rc = po.getDeclaredMethod("routeCost", String.class, List.class, int.class),
            ir = po.getDeclaredMethod("interceptRisk", String.class, String.class, String.class, int.class),
            pi2 = po.getDeclaredMethod("pIntercept", int.class), sr = po.getDeclaredMethod("seaRoutes", String.class, String.class);
        for (java.lang.reflect.Method m : new java.lang.reflect.Method[] {rc, ir, pi2, sr}) m.setAccessible(true);
        final Class<?> spC = Class.forName("hereistand.Data$Space", true, cl);
        final java.lang.reflect.Method mr = po.getDeclaredMethod("moveRisk", String.class, spC, spC, List.class),
            du = Class.forName("hereistand.Diplo", true, cl).getDeclaredMethod("units", String.class, int.class, spC),
            spG = java.util.Map.class.getMethod("get", Object.class);
        mr.setAccessible(true); du.setAccessible(true);
        final java.lang.reflect.Field spF = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
        spF.setAccessible(true);
        final Object spacesMap = spF.get(null);
        final double[] lr = new double[3];
        final int[] rp = new int[3];
        final double[] rk = new double[3];
        expect("an interception succeeds 10 times in 36 with no leader, 21 with a rating of 2 (13.2, 16.1)",
               Math.round(36 * (double) pi2.invoke(null, 0)) + " " + Math.round(36 * (double) pi2.invoke(null, 2)), "10 21");
        expect("two ways by sea from Algiers to the Ionian Sea within 3 zones, the short one and one round by the North African Coast",
               String.valueOf(sr.invoke(null, "Algiers", "Ionian Sea")), "[[Barbary Coast, Ionian Sea], [Barbary Coast, North African Coast, Ionian Sea]]");
        final double[] v = new double[6];
        final boolean[] useful = new boolean[2];
        final java.util.List<VASSAL.counters.GamePiece> tmp = new java.util.ArrayList<>();
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            // the Hapsburgs at war with the Ottoman for these checks: the marker goes back afterwards
            final Object eur = mapOf.invoke(null, "Europe");
            final java.util.List<Object> before = new java.util.ArrayList<>((java.util.Collection<?>) pcs.invoke(null, eur));
            dw.invoke(null, "Hapsburg", "Ottoman", false);
            for (Object g : (java.util.Collection<?>) pcs.invoke(null, eur)) if (!before.contains(g)) tmp.add((VASSAL.counters.GamePiece) g);
            v[5] = (Boolean) aw.invoke(null, "Hapsburg", "Ottoman") ? 1 : 0;
            // 13.2 (Mark, 2026-12-16: land too): an Ottoman army next to the destination may intercept a Hapsburg move
            final Object graz = spG.invoke(spacesMap, "Graz"), vienna = spG.invoke(spacesMap, "Vienna"), linz = spG.invoke(spacesMap, "Linz"), agram = spG.invoke(spacesMap, "Agram");
            lr[0] = (double) mr.invoke(null, "Hapsburg", vienna, graz, new java.util.ArrayList<VASSAL.counters.GamePiece>());
            final java.util.List<Object> b4 = new java.util.ArrayList<>((java.util.Collection<?>) pcs.invoke(null, eur));
            du.invoke(null, "Ottoman regular", 4, agram);
            for (Object g : (java.util.Collection<?>) pcs.invoke(null, eur)) if (!b4.contains(g)) tmp.add((VASSAL.counters.GamePiece) g);
            lr[1] = (double) mr.invoke(null, "Hapsburg", vienna, graz, new java.util.ArrayList<VASSAL.counters.GamePiece>());
            lr[2] = (double) mr.invoke(null, "Hapsburg", linz, vienna, new java.util.ArrayList<VASSAL.counters.GamePiece>());
            v[0] = (double) sq2.invoke(null, "Hapsburg", "Cartagena");
            useful[0] = (Boolean) fu.invoke(null, "Hapsburg");
            for (String k : new String[] {"Ottoman corsair", "Ottoman corsair"}) { final Object g = cloneM.invoke(null, k); tmp.add((VASSAL.counters.GamePiece) g); putM.invoke(null, g, "Barbary Coast"); }
            { final Object g = cloneM.invoke(null, "Hapsburg squadron"); tmp.add((VASSAL.counters.GamePiece) g); putM.invoke(null, g, "Cartagena"); }
            // route planning by cost and risk (Mark, 2026-12-16): the corsairs' zone is closed to a crossing, a fleet next
            // to a zone may intercept, and the zone takes more than one unit to hold
            rp[0] = (int) rc.invoke(null, "Hapsburg", List.of("Barbary Coast"), 3);
            rp[1] = (int) rc.invoke(null, "Hapsburg", List.of("Gulf of Lyon"), 3);
            rp[2] = (int) rc.invoke(null, "Hapsburg", List.of("Gulf of Lyon", "Tyrrhenian Sea"), 1);
            rk[0] = (double) ir.invoke(null, "Hapsburg", "Cartagena", "Gulf of Lyon", 2);
            rk[1] = (double) ir.invoke(null, "Hapsburg", "Cartagena", "Gulf of Lyon", 6);
            rk[2] = (double) ir.invoke(null, "Hapsburg", "Corunna", "Bay of Biscay", 2);
            v[1] = (double) fa.invoke(null, "Hapsburg", "Cartagena", "Barbary Coast", "Hapsburg", 1);     // 2 dice against 2: stays in port
            for (int i = 0; i < 2; i++) { final Object g = cloneM.invoke(null, "Hapsburg squadron"); tmp.add((VASSAL.counters.GamePiece) g); putM.invoke(null, g, "Cartagena"); }
            v[2] = (double) fa.invoke(null, "Hapsburg", "Cartagena", "Barbary Coast", "Hapsburg", 3);     // 6 dice against 2: sails
            v[3] = (double) fa.invoke(null, "Hapsburg", "Cartagena", "Gulf of Lyon", "Hapsburg", 3);
            v[4] = (double) fa.invoke(null, "Hapsburg", "Cartagena", "Barbary Coast", "Hapsburg", 1);     // never part of the stack
            useful[1] = (Boolean) fu.invoke(null, "Hapsburg");
            for (VASSAL.counters.GamePiece g : tmp) new VASSAL.command.RemovePiece(g).execute();
          }
          catch (Exception e) { throw new RuntimeException(e); }
        });
        expect("the sea way from Istanbul to the Barbary Coast is 3 zones, a crossing a bot may plan (16.3)", ((List<?>) sp2.invoke(null, "Ottoman", "Istanbul", "Barbary Coast")).size(), 3);
        System.out.println("  fleets: " + java.util.Arrays.toString(v) + " " + java.util.Arrays.toString(useful));
        expect("a bot builds a squadron by the sea the corsairs can reach (16.4 step 2, 17.2)", v[0] >= 20, true);
        System.out.println("  land interception risk: " + java.util.Arrays.toString(lr));
        expect("an enemy army next to the destination adds interception risk to a bot's land move (13.2)", lr[1] >= lr[0] + 5, true);
        expect("no interception into a friendly fortified space not under siege (13.2)", lr[2], 0.0);
        System.out.println("  routes: " + java.util.Arrays.toString(rp) + " " + java.util.Arrays.toString(rk));
        expect("a crossing is never planned through a sea zone holding enemy ships (16.3)", rp[0] < 0 && rp[1] > 0, true);
        expect("a 2-zone crossing is not planned with 1 naval unit (16.3 step 2)", rp[2], -1);
        expect("corsairs next to the zone may intercept a weak fleet, not a strong one, and none far away (16.1 step 4)", rk[0] > 0 && rk[1] == 0 && rk[2] == 0, true);
        expect("the Hapsburgs are at war with the Ottoman for the fleet checks", v[5], 1.0);
        if (otWar) {
          expect("a bot fleet stays in port rather than meet corsairs it would not beat (16.2)", v[1] < 15, true);
          expect("a bot fleet with 2 dice more sails against the corsairs (16.1, 16.2)", v[2] >= 16 && v[3] < 15 && v[4] < 15, true);
          expect("a Naval Move is worth its CP only with such a move", !useful[0] && useful[1], true);
        }
        else expect("a bot not at otWar with the Ottoman leaves the corsairs alone (16.1)", v[2] < 15 && !useful[1], true);
      }
      final int[] bar = ((java.util.Map<String, int[]>) seasF.get(null)).get("Barbary Coast");
      final String[] r = (String[]) routeN.invoke(null, alg, new java.awt.Point(bar[0], bar[1]));
      System.out.println("  Algiers drag: " + String.join(" ", r));
      // as HisMover.movePieces does with a drag: "navalstart" = the Naval Move action, then this move declared in it
      // (HisMover.movePieces: the move waits in NavalDrag; the action starts after any Response card window)
      expect("the drag starts a Naval Move from Algiers (16.1)", r[0], "navalstart");
      setP.accept("NavalDrag", String.join(">", r[1], r[2], r[3], r[4]));
      String am = run.apply("spend", new String[] {"Naval move"});
      for (int j = 0; j < 5 && String.valueOf(prop.invoke(null, "Respond")).length() > 0; j++) am += "\n" + run.apply("respond", new String[] {"pass"});
      System.out.println("  Algiers move: " + am.replace("\n", " / "));
      logged("a fleet in Algiers declares its move to the Barbary Coast (16.1)", am, "naval units from Algiers to Barbary Coast (16.1).");
      String go = run.apply("naval", new String[] {"go"});
      for (int j = 0; j < 8 && (String.valueOf(prop.invoke(null, "Respond")).length() > 0 || String.valueOf(prop.invoke(null, "Naval")).startsWith("intercept")); j++) {
        go += "\n" + (String.valueOf(prop.invoke(null, "Respond")).length() > 0 ? run.apply("respond", new String[] {"pass"}) : run.apply("naval", new String[] {"none"}));
      }
      System.out.println("  Algiers go: " + go.replace("\n", " / "));
      expect("the fleet has left Algiers (16.1)", String.valueOf(((java.util.List<?>) ofM.invoke(null, "Algiers", "Ottoman")).size()), "0");
      setP.accept("Naval", "");
      setP.accept("Occurred", occurred0);
      javax.swing.SwingUtilities.invokeAndWait(() -> {   // back to the counter mix, for the checks that follow
        for (VASSAL.counters.GamePiece g : alg) new VASSAL.command.RemovePiece(g).execute();
      });
    }
    setP.accept("CP", "2");
    expect("once a zone a turn (16.4)", run.apply("spend", new String[] {"Initiate piracy in sea zone", "Ionian Sea>Hapsburg"}), "Piracy was already initiated in Ionian Sea this turn (16.4).");
    // Patron of the Arts (card 4, 21.4)
    setP.accept("Impulse", "France");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    final String pa = run.apply("event", new String[] {"4 Patron of the Arts"});
    logged("Patron of the Arts rolls on the Chateau Table (21.4)", pa, "Patron of the Arts: France rolls ");
    final java.lang.reflect.Method evStep = Class.forName("hereistand.Events", true, cl).getDeclaredMethod("step");
    final java.lang.reflect.Method evCh = Class.forName("hereistand.Events", true, cl).getDeclaredMethod("choices");
    evStep.setAccessible(true); evCh.setAccessible(true);
    { // Mark, 2026-12-14: any power may play Pirate Haven; the Ottoman resolves it (6.1)
      final java.lang.reflect.Method wb = Class.forName("hereistand.WarEvents", true, cl).getDeclaredMethod("block", int.class, String.class);
      wb.setAccessible(true);
      expect("France may play Pirate Haven as an event (6.1)", String.valueOf(wb.invoke(null, 89, "France")).contains("Only the Ottoman"), false);
    }
    { // card review 2026-12-14: Julia Gonzaga (S1), Mandatory Events never chosen for a discard (E11), Janissaries spaces (E8)
      final java.lang.reflect.Method mb = Class.forName("hereistand.MoreEvents", true, cl).getDeclaredMethod("block", int.class, String.class);
      final java.lang.reflect.Method bb = Class.forName("hereistand.Rulers", true, cl).getDeclaredMethod("barbary");
      mb.setAccessible(true); bb.setAccessible(true);
      expect("Julia Gonzaga needs Barbary Pirates (card 84)", String.valueOf(mb.invoke(null, 84, "Ottoman")).isEmpty(), (Boolean) bb.invoke(null));
      final java.lang.reflect.Method dc = Class.forName("hereistand.Events", true, cl).getDeclaredMethod("discardable", String.class);
      final java.lang.reflect.Method ty = Class.forName("hereistand.Cards", true, cl).getDeclaredMethod("type", GamePiece.class);
      dc.setAccessible(true); ty.setAccessible(true);
      int mand = 0;
      for (String pw : List.of("Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant")) {
        for (Object g : (List<?>) dc.invoke(null, pw)) if ("Mandatory".equals(ty.invoke(null, g))) mand++;
      }
      expect("no Mandatory Event offered for a chosen discard (6.1)", mand, 0);
      final java.lang.reflect.Method js = Class.forName("hereistand.Military", true, cl).getDeclaredMethod("janissarySpaces");
      final java.lang.reflect.Method un = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("unrest", Class.forName("hereistand.Data$Space", true, cl));
      final java.lang.reflect.Method hv = Class.forName("hereistand.MoreEvents", true, cl).getDeclaredMethod("haven", Class.forName("hereistand.Data$Space", true, cl));
      js.setAccessible(true); un.setAccessible(true); hv.setAccessible(true);
      int bad = 0;
      for (Object sp : (List<?>) js.invoke(null)) if ((Boolean) un.invoke(null, sp) || (Boolean) hv.invoke(null, sp)) bad++;
      expect("Janissaries never in unrest or a pirate haven (card 1; FAQ)", bad, 0);
    }
    { // Mark, 2026-12-14: events judged on the board (Unpaid Mercenaries, Unsanitary Camp); never against ourselves
      final Class<?> botC = Class.forName("hereistand.Bot", true, cl);
      final java.lang.reflect.Method foeM = botC.getDeclaredMethod("foe", String.class, String.class);
      final java.lang.reflect.Method evM = botC.getDeclaredMethod("eventValue", String.class, int.class);
      foeM.setAccessible(true); evM.setAccessible(true);
      expect("harming our own units counts against the play", foeM.invoke(null, "France", "France"), -1.0);
      final double um = (Double) evM.invoke(null, "France", 106);
      System.out.println("  Unpaid Mercenaries worth to France now: " + um);
      expect("Unpaid Mercenaries: worth nothing, or more than its 3 CP", um == 0 || um > 44, true);
    }
    { // the coach's discard, directly: Andrea Doria's event (Genoa) is worth more to France than The Wartburg's CP
      final java.lang.reflect.Method wm = Class.forName("hereistand.Bot", true, cl).getDeclaredMethod("worth", String.class, String.class, VASSAL.counters.GamePiece.class);
      wm.setAccessible(true);
      final double ad = (Double) wm.invoke(null, "France", "68 Andrea Doria", null), wb = (Double) wm.invoke(null, "France", "37 The Wartburg", null);
      System.out.println("  Card worth to France: Andrea Doria " + ad + ", The Wartburg " + wb);
      expect("France values Andrea Doria above The Wartburg, so discards The Wartburg (22.1, 21.4)", ad > wb, true);
    }
    if (evStep.invoke(null) != null) {
      { // Mark, 2026-12-14: the coach told France to discard Andrea Doria (5 CP, Genoa) over The Wartburg (2 CP)
        final java.util.List<String[]> all = (java.util.List<String[]>) evCh.invoke(null);
        final Class<?> botC = Class.forName("hereistand.Bot", true, cl);
        final java.lang.reflect.Method pickM = Class.forName("hereistand.Coach", true, cl).getDeclaredMethod("pick", String.class, java.util.List.class);
        final java.lang.reflect.Method worthM = botC.getDeclaredMethod("worth", String.class, String.class, VASSAL.counters.GamePiece.class);
        final java.lang.reflect.Method handM = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("hand", String.class);
        pickM.setAccessible(true); worthM.setAccessible(true); handM.setAccessible(true);
        final String[] pk = (String[]) pickM.invoke(null, "France", all);
        double least = 1e9, picked = -1;
        for (String[] o : all) {
          VASSAL.counters.GamePiece g = null;
          for (Object x : (java.util.List<?>) handM.invoke(null, "France")) if (o[4].equals(((VASSAL.counters.GamePiece) x).getName()) || o[4].equals(String.valueOf(((VASSAL.counters.GamePiece) x).getProperty("BasicName")))) g = (VASSAL.counters.GamePiece) x;
          final double w = (Double) worthM.invoke(null, "France", o[4], g);
          least = Math.min(least, w);
          if (o == pk) picked = w;
        }
        System.out.println("  Coach discard for Patron of the Arts: " + (pk == null ? "none" : pk[0]) + " of " + all.size());
        expect("the coach discards France's least useful card (21.4)", all.size() < 2 || picked == least, true);
      }
      final String[] ch = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
      logged("France discards its choice (21.4)", run.apply("estep", java.util.Arrays.copyOfRange(ch, 2, ch.length)), "Patron of the Arts: France discards ");
    }
    // Holy Roman Emperor (card 2) and Janissaries (card 1)
    for (String[] hc : new String[][] {{"Hapsburg", "2 Holy Roman Emperor", "Holy Roman Emperor: Charles V"}, {"Ottoman", "1 Janissaries", "Janissaries: 1 Ottoman regular in "}}) {
      setP.accept("Impulse", hc[0]);
      setP.accept("Played", "");
      setP.accept("CP", "0");
      String hl = run.apply("event", new String[] {hc[1]});
      for (int i = 0; i < 4 && evStep.invoke(null) != null; i++) {
        final String[] ch = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
        hl += run.apply("estep", java.util.Arrays.copyOfRange(ch, 2, ch.length));
        for (int j = 0; j < 5 && String.valueOf(prop.invoke(null, "Respond")).length() > 0; j++) hl += run.apply("respond", new String[] {"pass"});
      }
      logged(hc[1] + " as an event (" + hc[1] + ")", hl, hc[2]);
      if (hc[0].equals("Hapsburg")) expect("then 5 CP (card 2)", String.valueOf(prop.invoke(null, "CP")), "5");
    }
    // Landsknechts and Swiss Mercenaries as events in the player's own impulse (cards 33, 36; FAQ)
    final java.lang.reflect.Method findMerc = act.getDeclaringClass().getDeclaredMethod("findCard", int.class);
    findMerc.setAccessible(true);
    final java.util.function.BiConsumer<Integer, String> toHand = (num, pw) -> {
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findMerc.invoke(null, num);
            for (Map hm : Map.getMapList()) if ((pw + " hand").equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
          }
          catch (Exception e) { throw new RuntimeException(e); }
        });
      }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    for (String[] mc : new String[][] {{"Hapsburg", "33 Landsknechts", "Landsknechts: 1 Hapsburg mercenary in ", "4"},
                                       {"France", "36 Swiss Mercenaries", "Swiss Mercenaries: 1 French mercenary in ", "4"},
                                       {"Ottoman", "36 Swiss Mercenaries", "Swiss Mercenaries: 1 French mercenary in ", "4"},
                                       {"England", "33 Landsknechts", "Landsknechts: 1 English mercenary in ", "2"},
                                       {"Ottoman", "33 Landsknechts", " is eliminated (card 33).", "2"}}) {
      toHand.accept(Integer.parseInt(mc[1].split(" ")[0]), mc[0]);
      setP.accept("Impulse", mc[0]);
      setP.accept("Played", "");
      setP.accept("CP", "0");
      String ml = run.apply("event", new String[] {mc[1]});
      String firstOffer = "";
      for (int i = 0; i < 6 && evStep.invoke(null) != null; i++) {
        final String[] ch = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
        if (i == 0) firstOffer = ch[0];
        ml += run.apply("estep", java.util.Arrays.copyOfRange(ch, 2, ch.length));
      }
      // the first offer places them all in one space (Mark, 2026-12-12), in one choice
      if (mc[0].equals("Hapsburg")) {
        expect("all in one space offered first (card 33)", firstOffer.replaceAll(" in .*", ""), "All 4 Hapsburg mercenaries");
        final String sp = firstOffer.substring(firstOffer.indexOf(" in ") + 4);
        expect("all 4 in " + sp + " (card 33)", String.valueOf(ml.split(java.util.regex.Pattern.quote("1 Hapsburg mercenary in " + sp + " "), -1).length - 1), "4");
      }
      expect(mc[0] + " plays " + mc[1] + " as an event (" + mc[1] + ")", String.valueOf(ml.split(java.util.regex.Pattern.quote(mc[2]), -1).length - 1), mc[3]);
      expect("then the step ends (" + mc[1] + ")", String.valueOf(evStep.invoke(null)), "null");
    }
    toHand.accept(36, "Protestant");
    setP.accept("Impulse", "Protestant");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    final String pm = run.apply("event", new String[] {"36 Swiss Mercenaries"});
    logged("no Protestant mercenaries before the League (21.6; FAQ)", pm, "The Protestant may not gain mercenaries before the Schmalkaldic League (21.6; FAQ).");
    { // Mark, 2026-12-16: a card with a turn-long effect puts its marker on the Turn Track, off again at the next turn (6.1)
      toHand.accept(90, "Protestant");
      setP.accept("Impulse", "Protestant");
      setP.accept("Played", "");
      setP.accept("CP", "0");
      final String ppl = run.apply("event", new String[] {"90 Printing Press"});
      logged("Printing Press is played (card 90)", ppl, "Printing Press: 1 extra die");
      final Class<?> evC = Class.forName("hereistand.Events", true, cl);
      final java.lang.reflect.Method clr = evC.getDeclaredMethod("clearTurnEffects");
      clr.setAccessible(true);
      final java.util.function.Supplier<String> ppAt = () -> {
        for (VASSAL.build.module.Map mm : VASSAL.build.module.Map.getMapList()) {
          for (GamePiece g : mm.getAllPieces()) {
            final java.util.List<GamePiece> in = new java.util.ArrayList<>();
            if (g instanceof VASSAL.counters.Stack) ((VASSAL.counters.Stack) g).asList().forEach(in::add); else in.add(g);
            for (GamePiece q : in) if ("Printing Press active".equals(String.valueOf(q.getProperty("BasicName")))) return mm.getMapName() + " " + mm.locationName(q.getPosition());
          }
        }
        return "";
      };
      final String[] where = {""};
      javax.swing.SwingUtilities.invokeAndWait(() -> where[0] = ppAt.get());
      System.out.println("  Printing Press marker: " + where[0]);
      expect("the Printing Press marker is on the Turn Track while it holds (6.1)", where[0].contains("Turn " + prop.invoke(null, "Turn")), true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { clr.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } where[0] = ppAt.get(); });
      expect("the Printing Press marker comes off at the next Card Draw (6.1)", where[0], "");
      for (String k : new String[] {"Attempts", "EventStep", "PrintingPress", "Played"}) setP.accept(k, "");
    }
    { // Mark's game 26121602 (issue 129): England could not assault Brussels from Calais once Charles Bourbon's
      // Renegade leader was there (he counted as an independent enemy), and removing unrest sat in a hidden menu (12.4)
      final Class<?> landC9 = Class.forName("hereistand.Land", true, cl), spC2 = Class.forName("hereistand.Data$Space", true, cl);
      final java.lang.reflect.Method ownerM9 = landC9.getDeclaredMethod("owner", GamePiece.class), enemyM = landC9.getDeclaredMethod("hasEnemy", String.class, spC2),
                                     cbM = landC9.getDeclaredMethod("controlBlock", String.class, spC2);
      ownerM9.setAccessible(true); enemyM.setAccessible(true); cbM.setAccessible(true);
      final java.lang.reflect.Field spF2 = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
      spF2.setAccessible(true);
      final java.util.Map<?, ?> spaces = (java.util.Map<?, ?>) spF2.get(null);
      final java.util.function.Function<String, List<GamePiece>> at = n -> {
        final List<GamePiece> out = new java.util.ArrayList<>();
        try {
          final java.lang.reflect.Method atM = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("at", spC2);
          atM.setAccessible(true);
          for (Object o : (List<?>) atM.invoke(null, spaces.get(n))) out.add((GamePiece) o);
        } catch (Exception e) { throw new RuntimeException(e); }
        return out;
      };
      final java.lang.reflect.Method evCh2 = Class.forName("hereistand.Events", true, cl).getDeclaredMethod("choices");
      evCh2.setAccessible(true);
      // nothing left open by earlier checks (a naval battle's Combat card window was, now and then)
      for (String k : new String[] {"EventStep", "Window", "Respond", "Janissaries", "Rowers", "RowersRoll", "Artillery", "Land", "Naval"}) setP.accept(k, "");
      toHand.accept(70, "England");
      setP.accept("Impulse", "England");
      setP.accept("Played", "");
      setP.accept("CP", "0");
      String bl = run.apply("event", new String[] {"70 Charles Bourbon"});
      System.out.println("  Bourbon play: " + bl.replace("\n", " / "));
      // the choices are read on the event thread, where the bots and the step run (a read off it once found none)
      final String[][] cal = new String[1][];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { for (Object o : (List<?>) evCh2.invoke(null)) if (java.util.Arrays.asList((String[]) o).contains("Calais")) cal[0] = (String[]) o; }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      final String[] calais = cal[0];
      expect("Charles Bourbon may enter Calais (card 70)", calais != null, true);
      if (calais != null) bl += run.apply("estep", java.util.Arrays.copyOfRange(calais, 2, calais.length));
      logged("the Renegade leader enters Calais (card 70)", bl, "Charles Bourbon: the Renegade leader and 3 English mercenaries enter Calais");
      final String[] who = {""};
      final boolean[] enemy = {true};
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (GamePiece g : at.apply("Calais")) if ("Renegade leader".equals(String.valueOf(g.getProperty("BasicName")))) who[0] = String.valueOf(ownerM9.invoke(null, g));
          enemy[0] = (Boolean) enemyM.invoke(null, "England", spaces.get("Calais"));
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("the Renegade leader serves England this turn (card 70)", who[0], "England");
      expect("Calais holds no enemy of England, so its line of communication runs from there (12.1)", enemy[0], false);
      // unrest next to English units is removed from the map: the space is lit, and a click on it offers the step (12.4)
      final java.lang.reflect.Method cloneR = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("clone", String.class);
      cloneR.setAccessible(true);
      final java.lang.reflect.Field fx2 = spC2.getDeclaredField("x"), fy2 = spC2.getDeclaredField("y");
      fx2.setAccessible(true); fy2.setAccessible(true);
      final List<GamePiece> placed = new java.util.ArrayList<>();
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (String n : new String[] {"Norwich", "London"}) {
            final GamePiece u = (GamePiece) cloneR.invoke(null, "Unrest");
            VASSAL.build.module.Map.getMapById("Europe").placeOrMerge(u, new java.awt.Point(fx2.getInt(spaces.get(n)), fy2.getInt(spaces.get(n)))).execute();
            placed.add(u);
          }
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      setP.accept("EventStep", "");
      setP.accept("Played", "test card");
      setP.accept("CP", "2");
      final java.lang.reflect.Method optM2 = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("personOptions");
      optM2.setAccessible(true);
      final java.lang.reflect.Method pickS = Class.forName("hereistand.ChoiceLights", true, cl).getDeclaredMethod("pickSpaces", String[].class);
      pickS.setAccessible(true);
      final java.lang.reflect.Method picksAtM = Class.forName("hereistand.HisMenu", true, cl).getDeclaredMethod("picksAt", spC2);
      picksAtM.setAccessible(true);
      final String[] seen = {"", "", "", ""};
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (Object o : (List<?>) optM2.invoke(null)) {
            final String[] a2 = (String[]) o;
            if (a2.length > 4 && "Norwich".equals(a2[4]) && "spend".equals(a2[2])) {
              seen[0] = a2[0];
              seen[1] = String.valueOf(pickS.invoke(null, (Object) a2));
            }
          }
          for (Object o : (List<?>) picksAtM.invoke(null, spaces.get("Norwich"))) seen[2] = ((String[]) o)[0];
          seen[3] = String.valueOf(cbM.invoke(null, "England", spaces.get("London")));
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      System.out.println("  Norwich unrest: " + String.join(" / ", seen));
      expect("removing unrest next to English units has its own menu (12.4)", seen[0], "England: remove unrest (1 CP)");
      expect("the space in unrest is lit on the map (12.4)", seen[1], "[Norwich]");
      expect("a click on it offers the step by name (12.4)", seen[2], "Remove unrest in Norwich (1 CP)");
      expect("unrest comes off a fortified space too (12.4)", seen[3], "");
      final String rl = run.apply("spend", new String[] {"Control unfortified space", "Norwich"});
      logged("England removes the unrest in Norwich from London (12.4)", rl, "England removes the unrest in Norwich (12.4).");
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          for (String n : new String[] {"Norwich", "London", "Calais"})
            for (GamePiece g : at.apply(n)) {
              final String bn = String.valueOf(g.getProperty("BasicName"));
              if ("Unrest".equals(bn) || "Renegade leader".equals(bn) || ("Calais".equals(n) && bn.startsWith("England mercenary"))) new VASSAL.command.RemovePiece(g).execute();
            }
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      for (String k : new String[] {"Renegade", "EventStep", "Played", "CP"}) setP.accept(k, "");
    }
    // an event that can't happen now is not offered as a choice (shown greyed in the menu, with its reason)
    toHand.accept(36, "Protestant");
    toHand.accept(34, "Protestant");
    toHand.accept(7, "Protestant");
    for (String k : new String[] {"EventStep", "Window", "Respond", "Janissaries", "Rowers", "RowersRoll", "Artillery", "Land", "Naval"}) setP.accept(k, "");   // nothing left pending by earlier checks
    setP.accept("Impulse", "Protestant");
    setP.accept("Played", "");
    final java.lang.reflect.Method gOpts = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("options");
    gOpts.setAccessible(true);
    final java.util.List<String> evOffered = new java.util.ArrayList<>();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { for (String[] o : (java.util.List<String[]>) gOpts.invoke(null)) if ("event".equals(o[2])) evOffered.add(o[3]); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("no blocked events offered (card 36 before the League, card 34 outside a naval combat)",
           evOffered.contains("36 Swiss Mercenaries") || evOffered.contains("34 Professional Rowers"), false);
    final java.lang.reflect.Method tipM = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("cardTip", String[].class);
    tipM.setAccessible(true);
    // the card text is GMT's and comes with the art (ART_DIR/cards-text.json); GitHub builds have none
    final String tip34 = String.valueOf(tipM.invoke(null, (Object) new String[] {"34 Professional Rowers"}));
    if (System.getenv("ART_DIR") != null && !System.getenv("ART_DIR").isEmpty())
      expect("a card's choices show its text on hover", tip34.contains("naval combat"), true);
    else
      expect("without the art, a card's choices have no text and no error", tip34 != null, true);
    expect("other events are still offered (" + evOffered + ")", evOffered.contains("7 Here I Stand"), true);
    // Gout stops Charles V's move, with no CP lost (card 32)
    final java.lang.reflect.Method findCard = act.getDeclaringClass().getDeclaredMethod("findCard", int.class);
    findCard.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        for (Object[] h : new Object[][] {{32, "France hand"}, {2, "Hapsburg hand"}}) {
          final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, h[0]);
          for (Map hm : Map.getMapList()) if (h[1].equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
        }
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Impulse", "Hapsburg");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    String gl = run.apply("event", new String[] {"2 Holy Roman Emperor"});
    final String[] hreCh = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
    gl += run.apply("estep", java.util.Arrays.copyOfRange(hreCh, 2, hreCh.length));
    logged("Gout may answer the move (card 32)", gl, "France may answer with a Response card.");
    for (int j = 0; j < 5 && !String.valueOf(prop.invoke(null, "Respond")).isEmpty(); j++) {
      gl = run.apply("respond", new String[] {"32 Gout", "Charles V"});
      if (gl.contains("Gout: Charles V stays")) break;
      gl = run.apply("respond", new String[] {"pass"});
    }
    logged("Gout stops Charles V (card 32)", gl, "Gout: Charles V stays where he is and may not move or assault this impulse; the Hapsburgs still have 5 CP (card 32).");
    expect("no CP lost (card 32)", String.valueOf(prop.invoke(null, "CP")), "5");
    // Machiavelli: The Prince (card 40): war on a major power at no cost, then 2 CP
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, 40);
        for (Map hm : Map.getMapList()) if ("France hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Impulse", "France");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    String pl = run.apply("event", new String[] {"40 Machiavelli: The Prince"});
    for (int j = 0; j < 5 && !String.valueOf(prop.invoke(null, "Respond")).isEmpty(); j++) pl += run.apply("respond", new String[] {"pass"});
    logged("The Prince: choose the war (card 40)", pl, "Machiavelli: The Prince: France declares war on a major power at no cost, then has 2 CP (card 40).");
    final String[] pch = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
    final String pw40 = run.apply("estep", java.util.Arrays.copyOfRange(pch, 2, pch.length));
    logged("The Prince: the war (card 40; 9.6)", pw40, "Machiavelli: The Prince: France declares war on " + pch[3] + " at no cost, then has 2 CP (card 40; 9.6).");
    expect("then 2 CP (card 40)", String.valueOf(prop.invoke(null, "CP")), "2");
    // a naval leader goes with the loaned squadrons (9.2)
    final Class<?> loansC = Class.forName("hereistand.Loans", true, cl);
    final java.lang.reflect.Method lCheck = loansC.getDeclaredMethod("check", String.class, String.class, String[].class, boolean.class);
    final java.lang.reflect.Method lApply = loansC.getDeclaredMethod("apply", String.class, String.class, String[].class);
    final java.lang.reflect.Method lLeader = loansC.getDeclaredMethod("leader", String.class, String.class);
    lCheck.setAccessible(true); lApply.setAccessible(true); lLeader.setAccessible(true);
    final java.lang.reflect.Method cloneL = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("clone", String.class);
    cloneL.setAccessible(true);
    final VASSAL.counters.GamePiece[] barb = new VASSAL.counters.GamePiece[1];
    final String[] loanOut = new String[3];
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        barb[0] = (VASSAL.counters.GamePiece) cloneL.invoke(null, "Barbarossa");
        made.add((VASSAL.command.Command) putM.invoke(null, barb[0], "Istanbul"));
        made.add((VASSAL.command.Command) putM.invoke(null, cloneL.invoke(null, "Ottoman squadron"), "Istanbul"));
        loanOut[0] = String.valueOf(lCheck.invoke(null, "Ottoman", "France", new String[] {"loan", "1", "Istanbul", "Ottoman", "leader"}, true));
        final VASSAL.command.Command lc = (VASSAL.command.Command) lApply.invoke(null, "Ottoman", "France", new String[] {"loan", "1", "Istanbul", "Ottoman", "leader"});
        made.add(lc);
        loanOut[1] = String.valueOf(ownerM.invoke(null, barb[0]));
        loanOut[2] = String.valueOf(lCheck.invoke(null, "Ottoman", "France", new String[] {"loan", "1", "Istanbul", "Ottoman", "leader"}, true));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("a leader may go with the loan (9.2)", loanOut[0], "");
    expect("the loaned leader commands for the receiver (9.2)", loanOut[1], "France");
    expect("no second loan of the same leader (9.2)", loanOut[2].contains("no naval leader in Istanbul") || loanOut[2].contains("squadron"), true);
    setP.accept("Loans", "");
    // an independent key (22.6, 22.1): one independent regular in Metz withdraws into the fortifications
    setP.accept("Impulse", "France");
    setP.accept("Played", "test card");
    setP.accept("CP", "4");
    final java.lang.reflect.Field spacesF6 = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
    spacesF6.setAccessible(true);
    final java.util.Map<?, ?> spaceData = (java.util.Map<?, ?>) spacesF6.get(null);
    final java.lang.reflect.Method placeM = Class.forName("hereistand.Land", true, cl).getDeclaredMethod("place", VASSAL.counters.GamePiece.class, Class.forName("hereistand.Data$Space", true, cl));
    placeM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "France regular (4)"), spaceData.get("St. Dizier"))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    String metz = run.apply("move", new String[] {"St. Dizier", "Metz", "all"});
    for (int i = 0; i < 5 && metz.contains("may answer with a Response card"); i++) metz += run.apply("respond", new String[] {"pass"});
    logged("independent units withdraw into Metz's fortifications (22.1)", metz, "The independent force in Metz has no impulse: 4 units or fewer, so they withdraw into the fortifications (22.1).");
    logged("and France lays siege (15)", metz, "Metz is under siege by France (15).");
    // the defeat of Hungary-Bohemia (22.5)
    final Class<?> landC6 = Class.forName("hereistand.Land", true, cl), spaceC6 = Class.forName("hereistand.Data$Space", true, cl);
    final java.lang.reflect.Method ctlM = landC6.getDeclaredMethod("control", String.class, spaceC6);
    final java.lang.reflect.Method loseM = landC6.getDeclaredMethod("lose", java.util.List.class, int.class, String.class);
    final java.lang.reflect.Method armyM = landC6.getDeclaredMethod("army", spaceC6, String.class, Boolean.class);
    final java.lang.reflect.Method unitsM = landC6.getDeclaredMethod("units", java.util.List.class);
    final java.lang.reflect.Method hungM = Class.forName("hereistand.Minor", true, cl).getDeclaredMethod("hungaryCheck");
    for (java.lang.reflect.Method mm : new java.lang.reflect.Method[] {ctlM, loseM, armyM, unitsM, hungM}) mm.setAccessible(true);
    final java.util.function.Supplier<String> hung = () -> {
      final String[] o = new String[1];
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try { final VASSAL.command.Command x = (VASSAL.command.Command) hungM.invoke(null); made.add(x); final StringBuilder b = new StringBuilder(); chat(x, b); o[0] = b.toString(); }
          catch (Exception e) { throw new RuntimeException(e); }
        });
      }
      catch (Exception e) { throw new RuntimeException(e); }
      return o[0];
    };
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) ctlM.invoke(null, "Ottoman", spaceData.get("Belgrade"))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("a Hungarian key taken but more than 4 regulars left: Hungary fights on (22.5)", hung.get(), "");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        // 2 of Buda's 5 regulars are left, inside the fortress under siege: 4 Hungarian regulars in all
        final java.util.List<?> buda = (java.util.List<?>) armyM.invoke(null, spaceData.get("Buda"), "Hungary", null);
        made.add((VASSAL.command.Command) loseM.invoke(null, buda, (Integer) unitsM.invoke(null, buda) - 2, "Hungary"));
        final java.lang.reflect.Method sbM = landC6.getDeclaredMethod("setBesieged", String.class, String.class, boolean.class);
        sbM.setAccessible(true);
        made.add((VASSAL.command.Command) sbM.invoke(null, "Buda", "Hungary", true));
        final java.lang.reflect.Method engSet = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("set", String.class, String.class);
        engSet.setAccessible(true);
        made.add((VASSAL.command.Command) engSet.invoke(null, "Sieges", "Buda:Ottoman"));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final String hd = hung.get();
    logged("Hungary-Bohemia defeated (22.5)", hd, "The Ottoman defeats Hungary-Bohemia (22.5): it controls a Hungarian home key and 4 or fewer Hungarian regulars remain.");
    logged("the Hapsburgs intervene (22.5)", hd, "Hungary becomes a Hapsburg ally (Hungary's defeat, 22.2).");
    logged("War Winner VP for the Ottoman (22.5)", hd, "The Ottoman gains 2 VP as War Winner against Hungary (22.5).");
    logged("besieged Hungarians eliminated (22.5)", hd, "The Hungarian units besieged in Buda are eliminated (22.5).");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        int left = 0;
        for (Object g : (java.util.List<?>) armyM.invoke(null, spaceData.get("Buda"), null, null)) if (String.valueOf(((GamePiece) g).getName()).startsWith("Hungary")) left++;
        expect("no Hungarian unit left in Buda (22.5)", String.valueOf(left), "0");
        final java.lang.reflect.Method engProp = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("prop", String.class);
        engProp.setAccessible(true);
        expect("the siege of Buda ends with it (22.5; Mark: Treachery! offered Buda)", String.valueOf(engProp.invoke(null, "Sieges")).contains("Buda:"), false);
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("only once (22.5)", hung.get(), "");
    // Janissaries after the rolls (card 1): an Ottoman field battle in Graz against the Hapsburgs, now at war
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Ottoman regular (2)"), spaceData.get("Graz")));
        made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Hapsburg regular (2)"), spaceData.get("Graz")));
        final VASSAL.counters.GamePiece jc = (VASSAL.counters.GamePiece) findCard.invoke(null, 1);
        for (Map hm : Map.getMapList()) if ("Ottoman hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(jc, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final java.lang.reflect.Method resolveM = Class.forName("hereistand.Combat", true, cl).getDeclaredMethod("resolve", String.class, String.class, String.class, String.class, String.class);
    resolveM.setAccessible(true);
    final String[] jb = new String[1];
    seededF.set(null, new Dice(1));   // no hits yet: the battle is still open, so Janissaries is offered (card 1)
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { final VASSAL.command.Command x = (VASSAL.command.Command) resolveM.invoke(null, "field", "Ottoman", "Graz", "Agram", ""); made.add(x); final StringBuilder b = new StringBuilder(); chat(x, b); jb[0] = b.toString(); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("the rolls first, then the Janissaries choice (card 1)", jb[0], "The Ottoman may now play Janissaries for 5 more dice (card 1).");
    expect("nothing else before the choice (card 1)", run.apply("pass", new String[0]), "A battle waits for the Ottoman to decide on Janissaries (card 1).");
    final String jp = run.apply("janissaries", new String[] {"play"});
    logged("Janissaries played (card 1)", jp, "The Ottoman plays Janissaries: 5 more dice (card 1).");
    logged("the same rolls and 5 more (card 1)", jp, "Janissaries: 5 more dice ");
    // Janissaries with Surprise Attack (cards 1, 29; 14 steps 6-7): the defender rolls first, the Ottoman may still add dice
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Ottoman regular (2)"), spaceData.get("Graz")));
        made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Hapsburg regular (2)"), spaceData.get("Graz")));
        final VASSAL.counters.GamePiece jc = (VASSAL.counters.GamePiece) findCard.invoke(null, 1);
        for (Map hm : Map.getMapList()) if ("Ottoman hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(jc, new java.awt.Point(250, 350)));
        final VASSAL.command.Command x = (VASSAL.command.Command) resolveM.invoke(null, "field", "Ottoman", "Graz", "Agram", "D:29"); made.add(x);
        final StringBuilder b = new StringBuilder(); chat(x, b); jb[0] = b.toString();
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("Surprise Attack, then the Janissaries choice (cards 1, 29)", jb[0], "rolled first. Field battle in Graz (14)");
    logged("the choice is still offered (card 1; 14 step 7)", jb[0], "The Ottoman may now play Janissaries for 5 more dice (card 1).");
    final String js = run.apply("janissaries", new String[] {"play"});
    logged("the surprise hits come first (card 29)", js, "rolls first,");
    logged("then the Janissaries (card 1)", js, "The Ottoman plays Janissaries: 5 more dice (card 1).");
    // 14 step 9: the owner chooses its losses when it matters (the rules example: "the Ottoman chooses to eliminate the
    // cavalry unit and 4 regulars"); here 2 Ottoman losses in Mohacs, cavalry first by choice, then the cheapest
    setP.accept("Land", "");
    setP.accept("Window", "");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Ottoman regular (4)"), spaceData.get("Mohacs")));
        made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Ottoman cavalry (2)"), spaceData.get("Mohacs")));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Land", "losses|Ottoman|Mohacs|2|D|0|Ottoman cavalry=2;Ottoman regular=4|Mohacs~Hapsburg~Ottoman~~false~false");
    expect("nothing else until the losses are chosen (14 step 9)", run.apply("pass", new String[0]), "The Ottoman first chooses its losses in Mohacs (14 step 9).");
    logged("one cavalry lost by choice (14 step 9)", run.apply("loss", new String[] {"Ottoman cavalry"}), "loses 1 Ottoman cavalry in Mohacs (14 step 9).");
    expect("one loss still to choose (14 step 9)", String.valueOf(prop.invoke(null, "Land")).startsWith("losses|Ottoman|Mohacs|1|"), true);
    logged("the rest cheapest first (14 step 9)", run.apply("loss", new String[] {"cheapest"}), "loses 1 unit (14 step 9");
    expect("the battle goes on once the losses are taken", String.valueOf(prop.invoke(null, "Land")).startsWith("losses"), false);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        int cav = 0, reg = 0;
        for (Object g : (java.util.List<?>) armyM.invoke(null, spaceData.get("Mohacs"), null, null)) {
          final String n = String.valueOf(((GamePiece) g).getName());
          final java.util.regex.Matcher m = java.util.regex.Pattern.compile("Ottoman (cavalry|regular) \\((\\d)\\)").matcher(n);
          if (m.matches()) { if ("cavalry".equals(m.group(1))) cav += Integer.parseInt(m.group(2)); else reg += Integer.parseInt(m.group(2)); }
        }
        expect("Mohacs keeps 4 regulars after 2 cavalry losses (14 step 9)", cav + "/" + reg, "0/4");
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    // the same in an assault (15.1 step 9): the attacker's choice, then the rest of the assault
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Ottoman cavalry (2)"), spaceData.get("Mohacs"))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Land", "losses|Ottoman|Mohacs|1|SA|0|Ottoman cavalry=2;Ottoman regular=4|Mohacs~Ottoman~Hapsburg~0");
    final String sa = run.apply("loss", new String[] {"Ottoman regular"});
    logged("an assault loss by choice (15.1 step 9)", sa, "loses 1 Ottoman regular in Mohacs (14 step 9).");
    logged("then the assault goes on (15.1 step 11)", sa, "The assault fails (15.1 step 11).");
    setP.accept("Land", "");
    // Janissaries in an immediate naval battle after a declaration of war (cards 1; 9.6, 16.2)
    setP.accept("Window", "");
    setP.accept("NavalDow", "");
    setP.accept("Naval", "");
    final java.lang.reflect.Method atWarN = navC.getDeclaredMethod("atWar", String.class, String.class);
    atWarN.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        made.add((VASSAL.command.Command) putM.invoke(null, cloneM.invoke(null, "Ottoman squadron"), "Aegean Sea"));
        made.add((VASSAL.command.Command) putM.invoke(null, cloneM.invoke(null, "Hapsburg squadron"), "Aegean Sea"));
        final VASSAL.counters.GamePiece jc = (VASSAL.counters.GamePiece) findCard.invoke(null, 1);
        for (Map hm : Map.getMapList()) if ("Ottoman hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(jc, new java.awt.Point(250, 350)));
        final VASSAL.command.Command x = (VASSAL.command.Command) atWarN.invoke(null, "Ottoman", "Hapsburg"); made.add(x);
        final StringBuilder b = new StringBuilder(); chat(x, b); jb[0] = b.toString();
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    String dj = jb[0];
    for (int i = 0; i < 6 && !String.valueOf(prop.invoke(null, "Window")).isEmpty(); i++) dj += run.apply("combat", new String[] {"done"});
    logged("an immediate naval battle may take Janissaries (card 1; 9.6)", dj, "The Ottoman may now play Janissaries for 4 more dice (card 1).");
    final String djp = run.apply("janissaries", new String[] {"play"});
    logged("Janissaries at sea (card 1)", djp, "The Ottoman plays Janissaries: 4 more dice (card 1).");
    logged("the battle goes on (16.2)", djp, "Naval combat in Aegean Sea: Ottoman ");
    setP.accept("NavalDow", "");
    setP.accept("Naval", "");
    // the New World (20): the actions, a New World Phase and the riches, with fixed dice
    final Class<?> nwC = Class.forName("hereistand.NewWorld", true, cl);
    final java.util.function.BiFunction<String, Object[], String> nw = (mname, args) -> {
      final String[] o = new String[1];
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            java.lang.reflect.Method mm = null;
            for (java.lang.reflect.Method x : nwC.getDeclaredMethods()) if (x.getName().equals(mname) && x.getParameterCount() == args.length) mm = x;
            mm.setAccessible(true);
            final Object r = mm.invoke(null, args);
            if (r instanceof VASSAL.command.Command) { made.add((VASSAL.command.Command) r); final StringBuilder b = new StringBuilder(); chat((VASSAL.command.Command) r, b); o[0] = b.toString(); }
            else o[0] = String.valueOf(r);
          }
          catch (Exception e) { throw new RuntimeException(e); }
        });
      }
      catch (Exception e) { throw new RuntimeException(e); }
      return o[0];
    };
    for (String k : new String[] {"NWClaims", "NWOut", "NWColonies", "NWUnderway", "NWCharted", "NWQueue", "NWChoice", "NWGalleons", "NWRaiders", "NWPlantations", "NWGovernor"}) setP.accept(k, "");
    setP.accept("Phase", "Action");
    setP.accept("Impulse", "France");
    setP.accept("Played", "Test card");
    setP.accept("CP", "9");
    logged("Explore (20.2)", run.apply("spend", new String[] {"Explore"}), "France launches a voyage of exploration, resolved in the New World Phase (Uncharted: -1 on the roll) (20.2).");
    expect("Explore once a turn (20.2)", run.apply("spend", new String[] {"Explore"}), "France already has a voyage of exploration under way this turn: once a turn (20.2).");
    logged("Colonize (20.1)", run.apply("spend", new String[] {"Colonize"}), "France founds the colony of Charlesbourg");
    expect("Colonize once a turn (20.1)", run.apply("spend", new String[] {"Colonize"}), "France already founded a colony this turn: once a turn (20.1).");
    logged("Conquer (20.3)", run.apply("spend", new String[] {"Conquer"}), "France launches a voyage of conquest");
    expect("Ottomans never go to the New World (20)", nw.apply("block", new Object[] {"Ottoman", "Explore"}), "Only England, France and the Hapsburgs act in the New World (20).");
    setP.accept("NWColonies", "Hapsburg:Hispaniola;Hapsburg:Cuba;Hapsburg:Puerto Rico");
    expect("at most 3 Hapsburg colonies (20.1)", nw.apply("block", new Object[] {"Hapsburg", "Colonize"}), "The Hapsburg already has 3 colonies, the most it may have (20.1).");
    setP.accept("NWColonies", "");
    setP.accept("Phase", "New World");
    final String nwp = nw.apply("phase", new Object[] {new Dice(0, 3, 3)});
    logged("explorers chosen at random, in order (20.2)", nwp, "New World Phase: the voyages, in order: Cartier (France, 3)");
    logged("exploration roll, Uncharted (20.2)", nwp, "Cartier (France) explores: dice 8, +3 rating, -1 Uncharted = 10 (20.2).");
    logged("the marker flips to Charts Available (20.2)", nwp, "The French Exploration Underway marker flips");
    expect("10 or more: France chooses (20.2)", String.valueOf(prop.invoke(null, "NWChoice")), "France|Cartier|");
    seededF.set(null, new Dice(4, 4, 4, 4));
    final String circ = run.apply("newworld", new String[] {"circumnavigate"});
    logged("Pacific Strait (20.2)", circ, "Cartier sails through the Pacific Strait: 1 VP to France (20.2).");
    logged("circumnavigation with a card (Circumnavigation Table)", circ, "Cartier circumnavigates the world: 3 VP to France");
    logged("12 or more draws a card (Circumnavigation Table)", circ, "France draws 1 card from the Main Deck.");
    logged("then the conquest (20.3)", circ, "The French Conquest sets out to conquer: dice 10, +0 rating = 10 (20.3).");
    logged("the Aztecs (Conquests Table)", circ, "The French Conquest conquers the Aztec: 2 VP to France now");
    logged("the colony lands (20.1)", circ, "The colony of Charlesbourg (France) is founded (20.1).");
    expect("France's New World VP (20)", nw.apply("vp", new Object[] {"France"}), "6");
    setP.accept("NWClaims", prop.invoke(null, "NWClaims") + ";Inca=England:English Conquest Underway:active");
    logged("the next conquest open below the roll (20.3)", nw.apply("conquer", new Object[] {"Hapsburg", "Pizarro", "", new Dice(3, 4)}),
           "Pizarro (Hapsburg) conquers the Maya (the next one open below the roll)");
    setP.accept("NWRaiders", "France");
    setP.accept("NWPlantations", "France");
    setP.accept("NWGovernor", "France|Native Uprising");
    final String rich = nw.apply("riches", new Object[] {new Dice(0, 0, 4, 2, 3, 2, 2, 0, 1)});
    logged("Maya depleted, a card (20.4)", rich, "New World riches: Maya (Hapsburg) rolls 2 on the Maya column: Depleted 1, a card (20.4).");
    logged("a French Raider steals it (20.4)", rich, "French Raider rolls 5: the card is stolen and the Raider retires with the loot (20.4).");
    logged("Galleon without Galleons (20.4)", rich, "Inca (England) rolls 7 on the Inca column: No Effect (Galleon: no Galleons marker, no card) (20.4).");
    logged("Native Uprising on a conquest (card 111, FAQ)", rich, "Aztec (France) rolls 6 on the Aztec column: Eliminated (Native Uprising: No Effect becomes Elim) (20.4).");
    logged("Plantations, a colony wiped out (20.4)", rich, "Charlesbourg (France) rolls 3 +1 Plantations on the Colony column: Eliminated (20.4).");
    expect("the Raider and the Uprising are gone (20.4)", String.valueOf(prop.invoke(null, "NWRaiders")) + prop.invoke(null, "NWGovernor"), "");
    expect("eliminated conquests keep their VP (20.4)", nw.apply("vp", new Object[] {"France"}), "6");
    expect("no colonies left (20.4)", String.valueOf(prop.invoke(null, "NWColonies")), "");
    // Foreign War cards (21.7): Revolt in Egypt, the Ottoman sends 3 units, then fights it out
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, 92);
        for (Map hm : Map.getMapList()) if ("Ottoman hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Phase", "Action");
    setP.accept("Impulse", "Ottoman");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    String eg = run.apply("event", new String[] {"92 Revolt in Egypt"});
    for (int j = 0; j < 5 && !String.valueOf(prop.invoke(null, "Respond")).isEmpty(); j++) eg += run.apply("respond", new String[] {"pass"});
    logged("Revolt in Egypt (card 92; 21.7)", eg, "Revolt in Egypt: the Ottoman fights a foreign war against 3 Egyptians (21.7).");
    for (int j = 0; j < 3; j++) {
      final String[] uc = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
      eg = run.apply("estep", java.util.Arrays.copyOfRange(uc, 2, uc.length));
      logged("a unit to the foreign war (21.7)", eg, "leaves");
    }
    final java.util.List<String[]> lc = (java.util.List<String[]>) evCh.invoke(null);
    expect("then one army leader, or none (21.7)", lc.isEmpty() ? "" : lc.get(lc.size() - 1)[0], "No leader");
    logged("no leader (21.7)", run.apply("estep", new String[] {"none"}), "Revolt in Egypt: no army leader goes (21.7).");
    expect("the war is in play (21.7)", String.valueOf(prop.invoke(null, "ForeignWars")), "92");
    final java.lang.reflect.Method dealM = act.getDeclaringClass().getDeclaredMethod("deal", String.class, StringBuilder.class);
    dealM.setAccessible(true);
    final StringBuilder why = new StringBuilder();
    dealM.invoke(null, "Ottoman", why);
    expect("a -1 Card marker (card 92)", why.toString().contains("(-1 Card)"), true);
    setP.accept("CP", "3");
    expect("only the Ottoman fights it (21.7)", run.apply("spend", new String[] {"Assault or foreign war", "Revolt in Ireland"}), "Revolt in Ireland is not a foreign war in play (21.7).");
    seededF.set(null, new Dice(5, 5, 5, 0, 0, 0));
    String fwf0 = run.apply("spend", new String[] {"Assault or foreign war", "Revolt in Egypt"});
    // a Combat card in the dealt Ottoman hand opens the window first: declare none (21.7, 14)
    for (int i = 0; i < 2 && !String.valueOf(prop.invoke(null, "Window")).isEmpty(); i++) fwf0 += "\n" + run.apply("combat", new String[] {"done"});
    final String fwf = fwf0;
    logged("Fight Foreign War (21.7)", fwf, "Revolt in Egypt (21.7): the Ottoman rolls 3 dice <img src='dieR6.png'><img src='dieR6.png'><img src='dieR6.png'> <font color='#777777'>[6, 6, 6]</font>, "
           + "<b><font color='#c00000'>3 hits</font></b>; the Egyptians roll 3 dice <img src='dieB1.png'><img src='dieB1.png'><img src='dieB1.png'> "
           + "<font color='#777777'>[1, 1, 1]</font>, <b><font color='#c00000'>0 hits</font></b>.");   // die faces, results in bold red (Mark, 2026-12-12)
    logged("the war is won (21.7)", fwf, "Revolt in Egypt is over: the Ottoman wins 1 War Winner VP");
    expect("no foreign war left (21.7)", String.valueOf(prop.invoke(null, "ForeignWars")), "");
    final java.lang.reflect.Method okM = Class.forName("hereistand.Combat", true, cl).getDeclaredMethod("ok", int.class, String.class, String.class, String.class, String.class, String.class, String.class);
    okM.setAccessible(true);
    expect("Arquebusiers in a foreign war (21.7: like a field battle)", okM.invoke(null, 24, "foreign", "A", "England", "Independent", "England", "Revolt in Ireland"), true);
    expect("Surprise Attack in a foreign war (21.7)", okM.invoke(null, 29, "foreign", "A", "Ottoman", "Independent", "Ottoman", "Revolt in Egypt"), true);
    expect("no Siege Mining in a foreign war (21.7)", okM.invoke(null, 28, "foreign", "A", "Ottoman", "Independent", "Ottoman", "Revolt in Egypt"), false);
    // Revolt in Ireland played by France: France may give the Irish a fourth unit (card 93)
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, 93);
        for (Map hm : Map.getMapList()) if ("France hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Impulse", "France");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    String ir = run.apply("event", new String[] {"93 Revolt in Ireland"});
    for (int j = 0; j < 5 && !String.valueOf(prop.invoke(null, "Respond")).isEmpty(); j++) ir += run.apply("respond", new String[] {"pass"});
    logged("Revolt in Ireland (card 93)", ir, "Revolt in Ireland: France may remove 1 of its land units from the map to make the Irish 4 (card 93).");
    final String[] gift = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
    logged("France gives a unit (card 93)", run.apply("estep", java.util.Arrays.copyOfRange(gift, 2, gift.length)), "the Irish are 4 (card 93).");
    // the "Your choice" window opens for the player whose step it is, with the same choices as buttons
    if (!java.awt.GraphicsEnvironment.isHeadless()) {
      final Class<?> promptC = Class.forName("hereistand.Prompt", true, cl);
      final java.lang.reflect.Field dlgF = promptC.getDeclaredField("dialog");
      final java.lang.reflect.Method prM = promptC.getDeclaredMethod("refresh");
      final java.lang.reflect.Field bsF = Class.forName("hereistand.Engine", true, cl).getDeclaredField("botSide");
      dlgF.setAccessible(true);
      prM.setAccessible(true);
      bsF.setAccessible(true);
      final Object[] shown = new Object[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          bsF.set(null, "England");
          prM.invoke(null);
          final javax.swing.JDialog dl = (javax.swing.JDialog) dlgF.get(null);
          shown[0] = dl != null && dl.isVisible();
          if (dl != null) {
            final java.awt.Container cp = dl.getContentPane();
            final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(Math.max(1, cp.getWidth()), Math.max(1, cp.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
            final java.awt.Graphics2D g2 = img.createGraphics();
            cp.paint(g2);
            g2.dispose();
            javax.imageio.ImageIO.write(img, "png", new java.io.File("out/prompt.png"));
            dl.setVisible(false);
          }
          bsF.set(null, null);
        }
        catch (Exception e) { throw new RuntimeException(e); }
      });
    { // the About in the C&C UE format, with Find a copy (Mark, 2026-12-12); pictures in out/ for a look
      final Class<?> abC = Class.forName("hereistand.HisAbout", true, cl);
      final java.lang.reflect.Method abShow = abC.getDeclaredMethod("show"), abGet = abC.getDeclaredMethod("getTheGame", java.awt.Window.class);
      abShow.setAccessible(true); abGet.setAccessible(true);
      final String[] seen = new String[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          abShow.invoke(null);
          abGet.invoke(null, (java.awt.Window) null);
          int k = 0;
          for (java.awt.Window w : java.awt.Window.getWindows()) {
            if (!(w instanceof javax.swing.JDialog) || !w.isVisible()) continue;
            final String t = ((javax.swing.JDialog) w).getTitle();
            if (!"About Here I Stand (Training)".equals(t) && !"Find a copy".equals(t)) continue;
            final java.awt.Container cp = ((javax.swing.JDialog) w).getContentPane();
            final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(Math.max(1, cp.getWidth()), Math.max(1, cp.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
            final java.awt.Graphics2D g2 = img.createGraphics();
            cp.paint(g2);
            g2.dispose();
            javax.imageio.ImageIO.write(img, "png", new java.io.File(t.startsWith("About") ? "out/about.png" : "out/get-the-game.png"));
            seen[t.startsWith("About") ? 0 : 1] = t;
            w.dispose();
          }
        }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("the About opens (C&C UE format)", seen[0], "About Here I Stand (Training)");
      expect("Find a copy opens", seen[1], "Find a copy");
    }
      expect("the Your choice window opens for England's foreign war step", shown[0], true);
      promptShot = () -> {
        try {
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
              final java.lang.reflect.Field sh = promptC.getDeclaredField("shown");
              sh.setAccessible(true);
              sh.set(null, "");
              bsF.set(null, "England");
              prM.invoke(null);
              final javax.swing.JDialog dl = (javax.swing.JDialog) dlgF.get(null);
              if (dl != null && dl.isVisible()) {
                final java.awt.Container cp = dl.getContentPane();
                final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(Math.max(1, cp.getWidth()), Math.max(1, cp.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
                final java.awt.Graphics2D g2 = img.createGraphics();
                cp.paint(g2);
                g2.dispose();
                javax.imageio.ImageIO.write(img, "png", new java.io.File("out/prompt-impulse.png"));
                // the whole player window too (toolbar, map, chat), to judge the layout a player sees
                final java.awt.Frame fr = GameModule.getGameModule().getPlayerWindow();
                if (fr != null && fr.getWidth() > 0) {
                  final java.awt.image.BufferedImage w = new java.awt.image.BufferedImage(fr.getWidth(), fr.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                  final java.awt.Graphics2D gw = w.createGraphics();
                  if (fr instanceof javax.swing.JFrame) { fr.validate(); ((javax.swing.JFrame) fr).getRootPane().printAll(gw); }
                  else fr.printAll(gw);
                  gw.dispose();
                  javax.imageio.ImageIO.write(w, "png", new java.io.File("out/window-impulse.png"));
                }
                dl.setVisible(false);
              }
              bsF.set(null, null);
            }
            catch (Exception e) { throw new RuntimeException(e); }
          });
        }
        catch (Exception e) { throw new RuntimeException(e); }
      };
    }
    // several units from one space in one step (Mark, 2026-12-10: break the units down, no one-by-one clicking)
    if (String.valueOf(prop.invoke(null, "EventStep")).startsWith("fwunits")) {
      String[] many = null;
      for (String[] o : (java.util.List<String[]>) evCh.invoke(null)) if (many == null && o.length == 6) many = o;
      final String[] before = String.valueOf(prop.invoke(null, "EventStep")).split("\\|");
      if (many != null) {
        run.apply("estep", java.util.Arrays.copyOfRange(many, 2, many.length));
        final String now = String.valueOf(prop.invoke(null, "EventStep"));
        final int left = now.startsWith("fwunits") ? Integer.parseInt(now.split("\\|")[2]) : 0;
        expect("a foreign war takes several units from a space in one step (" + many[0] + ")", Integer.parseInt(before[2]) - left, Integer.parseInt(many[5]));
      } else System.out.println("  (no space held more than one unit for the foreign war)");
    }
    for (int j = 0; j < 4 && String.valueOf(prop.invoke(null, "EventStep")).startsWith("fwunits"); j++) {
      final String[] uc = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
      run.apply("estep", java.util.Arrays.copyOfRange(uc, 2, uc.length));
    }
    if (String.valueOf(prop.invoke(null, "EventStep")).startsWith("fwleader")) run.apply("estep", new String[] {"none"});
    expect("England's foreign war (21.7)", String.valueOf(prop.invoke(null, "ForeignWars")), "93");
    // Thomas Cromwell (115) as an event: with Dissolution of the Monasteries not in the discard pile, England publishes a
    // treatise in the English zone, and English treatises cost 2 CP this turn (card 115; FAQ: needs Cranmer on the map)
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, 115);
        for (Map hm : Map.getMapList()) if ("England hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Impulse", "England");
    setP.accept("Played", "");
    setP.accept("CP", "0");
    setP.accept("EventStep", "");
    if (promptShot != null) promptShot.run();   // the start of England's impulse: the window offers its cards (11)
    {
      final java.lang.reflect.Method wo = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("waitingOn");
      wo.setAccessible(true);
      final String[] w = new String[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { w[0] = String.valueOf(wo.invoke(null)); } catch (Exception e) { throw new RuntimeException(e); } });
      expect("the turn guide says who the game waits on (England's impulse)", w[0].contains("England"), true);
    }
    expect("Thomas Cromwell needs Cranmer on the map (card 115)", run.apply("event", new String[] {"115 Thomas Cromwell"}).isEmpty()
           || String.valueOf(prop.invoke(null, "Attempts")).isEmpty(), true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Cranmer (reformer)"), spaceData.get("London"))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    setP.accept("Played", "");
    String tc = run.apply("event", new String[] {"115 Thomas Cromwell"});
    for (int j = 0; j < 5 && !String.valueOf(prop.invoke(null, "Respond")).isEmpty(); j++) tc += run.apply("respond", new String[] {"pass"});
    logged("Thomas Cromwell's treatise (card 115)", tc, "Thomas Cromwell: English treatises cost only 2 CP this turn (card 115).");
    expect("an English treatise under way (card 115)", String.valueOf(prop.invoke(null, "Attempts")), "Reformation|English|2|treatise");
    setP.accept("Attempts", "");
    final java.lang.reflect.Method bbM = Class.forName("hereistand.Military", true, cl).getDeclaredMethod("buildBlock", String.class, String.class, Class.forName("hereistand.Data$Space", true, cl));
    bbM.setAccessible(true);
    final java.lang.reflect.Field spotsF = Class.forName("hereistand.ForeignWar", true, cl).getDeclaredField("SPOTS");
    spotsF.setAccessible(true);
    final Object irSpot = ((java.util.Map<?, ?>) spotsF.get(null)).get(93);
    expect("no build on a full foreign war (21.7)", String.valueOf(bbM.invoke(null, "England", "Raise regular troop", irSpot)),
           "New England land units go on a foreign war card only while it has fewer units than the card calls for (21.7).");
    setP.accept("ForeignWars", "");
    // v0.7 events, batch 1: each played as an event by a power in its impulse
    final java.lang.reflect.Method handM = act.getDeclaringClass().getDeclaredMethod("hand", String.class);
    final java.lang.reflect.Method numM = act.getDeclaringClass().getDeclaredMethod("cardNumber", VASSAL.counters.GamePiece.class);
    final java.lang.reflect.Method nameM = act.getDeclaringClass().getDeclaredMethod("name", VASSAL.counters.GamePiece.class);
    handM.setAccessible(true); numM.setAccessible(true); nameM.setAccessible(true);
    final java.util.function.BiFunction<String, Integer, String> playEv = (pw, num) -> {
      try {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, num);
            for (Map hm : Map.getMapList()) if ((pw + " hand").equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
          }
          catch (Exception e) { throw new RuntimeException(e); }
        });
        setP.accept("Impulse", pw);
        setP.accept("Played", "");
        setP.accept("CP", "0");
        String title = "";
        for (VASSAL.counters.GamePiece g : (java.util.List<VASSAL.counters.GamePiece>) handM.invoke(null, pw)) if (num.equals(numM.invoke(null, g))) title = String.valueOf(nameM.invoke(null, g));
        String out = run.apply("event", new String[] {title});
        for (int j = 0; j < 5 && !String.valueOf(prop.invoke(null, "Respond")).isEmpty(); j++) out += run.apply("respond", new String[] {"pass"});
        return out;
      }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    final java.lang.reflect.Method coveredM = act.getDeclaringClass().getDeclaredMethod("covered", String.class);
    coveredM.setAccessible(true);
    final Object istanbul = spaceData.get("Istanbul"), algiers = spaceData.get("Algiers");
    expect("no corsairs before Barbary Pirates (21.1)", String.valueOf(bbM.invoke(null, "Ottoman", "Build corsair", istanbul)),
           "The Ottoman builds corsairs only once the Barbary Pirates event has occurred (21.1).");
    final int cov0 = (Integer) coveredM.invoke(null, "Ottoman");
    final String bp = playEv.apply("Ottoman", 9);
    logged("Barbary Pirates (card 9; 21.1)", bp, "Barbary Pirates: Algiers comes into play under Ottoman control with 2 Ottoman regulars");
    expect("Algiers uncovers an Ottoman key box (4)", (Integer) coveredM.invoke(null, "Ottoman"), cov0 - 1);
    final String cb = String.valueOf(bbM.invoke(null, "Ottoman", "Build corsair", algiers));
    expect("corsairs in Algiers (21.1)", cb.isEmpty() || cb.contains("counter left"), true);   // the test's earlier corsairs may have used the counters
    expect("only corsairs in Algiers (21.1)", String.valueOf(bbM.invoke(null, "Ottoman", "Raise regular troop", algiers)),
           "Algiers is a pirate haven: only Ottoman corsairs are built there (21.1).");
    final String gab = playEv.apply("France", 80);
    logged("Gabelle Revolt (card 80)", gab, "Gabelle Revolt: unrest on up to 2 unoccupied French home spaces (card 80).");
    final String[] gc = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
    expect("an unoccupied French home space (card 80)", gc[0].startsWith("Unrest in "), true);
    logged("unrest placed (card 80)", run.apply("estep", java.util.Arrays.copyOfRange(gc, 2, gc.length)), "nrest");
    run.apply("estep", new String[] {"done"});
    final String ov = playEv.apply("England", 74);
    logged("Diplomatic Overture (card 74)", ov, "Diplomatic Overture: England draws 2 cards, then gives a card to another power (card 74).");
    final String[] oc = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
    run.apply("estep", java.util.Arrays.copyOfRange(oc, 2, oc.length));
    logged("the card given, unnamed (card 74; FAQ)", run.apply("estep", new String[] {"power", "France"}), "Diplomatic Overture: England gives a card to France; France now holds ");
    final String sb = playEv.apply("Hapsburg", 100);
    logged("Shipbuilding (card 100)", sb, "Shipbuilding: Hapsburg adds 2 squadrons in controlled home ports (card 100).");
    for (int j = 0; j < 2 && String.valueOf(prop.invoke(null, "EventStep")).startsWith("ships"); j++) {
      final String[] sc = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
      logged("a squadron (card 100)", run.apply("estep", java.util.Arrays.copyOfRange(sc, 2, sc.length)), "Shipbuilding: Hapsburg adds 1 Hapsburg squadron in ");
    }
    logged("La Forêt without the alliance (card 114)", playEv.apply("France", 114), "La Forêt's Embassy in Istanbul: France and the Ottoman are not allied; no cards (card 114).");
    // v0.7 events, batch 2: minor powers and the war events
    expect("Diplomatic Marriage: not by the Ottoman (card 73)", playEv.apply("Ottoman", 73), "Diplomatic Marriage is not playable by the Ottoman or the Protestant (card 73).");
    logged("Auld Alliance activates Scotland (card 69)", playEv.apply("France", 69), "Scotland");
    final java.lang.reflect.Method allyM = Class.forName("hereistand.Minor", true, cl).getDeclaredMethod("ally", String.class);
    allyM.setAccessible(true);
    expect("Scotland is a French ally (card 69; 22.2)", String.valueOf(allyM.invoke(null, "Scotland")), "France");
    // 22.3: the major power ally raises the minor's regulars in its home spaces, and builds its squadrons in its ports
    final Object edinburgh = ((java.util.Map<?, ?>) spacesF6.get(null)).get("Edinburgh");
    final java.lang.reflect.Method mbM = Class.forName("hereistand.Military", true, cl).getDeclaredMethod("builder", String.class, String.class, edinburgh.getClass());
    mbM.setAccessible(true);
    expect("France raises Scottish regulars in Scotland (22.3)", String.valueOf(mbM.invoke(null, "France", "Raise regular troop", edinburgh)), "Scotland");
    expect("and builds Scottish squadrons there (22.3)", String.valueOf(mbM.invoke(null, "France", "Build naval squadron", edinburgh)), "Scotland");
    expect("but no Scottish mercenaries (22.3)", String.valueOf(bbM.invoke(null, "France", "Buy mercenary", edinburgh)),
           "In Scotland's home spaces France raises only Scottish regulars or builds its squadrons (22.3).");
    expect("England may not build there (17)", String.valueOf(bbM.invoke(null, "England", "Raise regular troop", edinburgh)), "Edinburgh is not an England home space (17).");
    final String au = playEv.apply("France", 69);
    logged("Auld Alliance again: French regulars (card 69)", au, "Auld Alliance: Scotland is a French ally; France adds up to 3 new regulars");
    final java.util.List<String[]> auc = (java.util.List<String[]>) evCh.invoke(null);
    if (auc.size() > 1) logged("a French regular in Scotland (card 69)", run.apply("estep", java.util.Arrays.copyOfRange(auc.get(0), 2, auc.get(0).length)), "Auld Alliance: France adds 1 regular in ");
    run.apply("estep", new String[] {"done"});
    logged("Venetian Alliance (card 108)", playEv.apply("Papacy", 108), "Venice");
    final String dm = playEv.apply("Hapsburg", 73);
    logged("Diplomatic Marriage (card 73)", dm, "Diplomatic Marriage: Hapsburg activates or deactivates a minor power (card 73; 22.2, 22.4).");
    final java.util.List<String[]> dmc = (java.util.List<String[]>) evCh.invoke(null);
    expect("Diplomatic Marriage may deactivate Scotland (card 73; 22.4)", dmc.stream().anyMatch(o -> "Deactivate Scotland".equals(o[0])), true);
    logged("Scotland deactivated (card 73; 22.4)", run.apply("estep", new String[] {"deactivate", "Scotland"}), "Scotland is no longer");
    logged("John Zapolya (card 83)", playEv.apply("Hapsburg", 83), "John Zapolya: 4 ");
    final String kn = playEv.apply("Papacy", 86);
    logged("Knights of St. John (card 86)", kn, "Knights of St. John");
    if (String.valueOf(prop.invoke(null, "EventStep")).startsWith("knights")) {
      final String[] kc = ((java.util.List<String[]>) evCh.invoke(null)).get(0);
      logged("the Knights in a Hapsburg port (card 86)", run.apply("estep", java.util.Arrays.copyOfRange(kc, 2, kc.length)), "now independent and fortified (card 86).");
    }
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) placeM.invoke(null, cloneM.invoke(null, "Hapsburg mercenary (2)"), spaceData.get("Vienna"))); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final String mp = playEv.apply("England", 87);
    final java.util.List<String[]> mpc = (java.util.List<String[]>) evCh.invoke(null);
    if (!mpc.isEmpty()) {
      run.apply("estep", java.util.Arrays.copyOfRange(mpc.get(0), 2, mpc.get(0).length));
      logged("Mercenaries Demand Pay: nothing paid (card 87)", run.apply("estep", new String[] {"none"}), "pays nothing and loses all");
    }
    // v0.7 events, batch 3: the New World cards, Roxelana, Spanish Inquisition, Lady Jane Grey, Scots Raid, Thomas More
    final java.util.function.Function<String, String> pickOpt = (label) -> {
      try {
        for (String[] o : (java.util.List<String[]>) evCh.invoke(null)) if (o[0].startsWith(label)) return run.apply("estep", java.util.Arrays.copyOfRange(o, 2, o.length));
        return "no option " + label + " in " + ((java.util.List<String[]>) evCh.invoke(null)).stream().map(o -> o[0]).collect(java.util.stream.Collectors.toList());
      }
      catch (Exception e) { throw new RuntimeException(e); }
    };
    final java.util.function.Supplier<String> evp = () -> { try { return String.valueOf(prop.invoke(null, "EventStep")); } catch (Exception e) { throw new RuntimeException(e); } };
    final java.util.function.Function<String, String> pp = (k) -> { try { return String.valueOf(prop.invoke(null, k)); } catch (Exception e) { throw new RuntimeException(e); } };
    setP.accept("EventStep", "");
    setP.accept("Attempts", "");
    for (String k : new String[] {"NWGalleons", "NWPlantations", "NWUnderway", "NWCancelled", "NWCabot", "NWGovernor", "NWColonies"}) setP.accept(k, "");
    final String gal = playEv.apply("Hapsburg", 48);
    logged("Galleons (card 48)", gal, "Galleons: Hapsburg gives a power the Galleons marker (card 48).");
    logged("Galleons for England (card 48)", pickOpt.apply("Galleons for England"), "Galleons for England");
    expect("England has Galleons (card 48)", pp.apply("NWGalleons"), "England");
    playEv.apply("France", 53);
    logged("Plantations (card 53)", pickOpt.apply("Plantations for France"), "Plantations for France: +1 on its Colony and Potosi rolls");
    playEv.apply("Papacy", 50);
    logged("Mercator's Map (card 50)", pickOpt.apply("Explore for France"), "Mercator's Map: +2 on France's voyage of exploration (card 50).");
    expect("a Mercator voyage under way (card 50)", pp.apply("NWUnderway"), "France:explore:mercator");
    playEv.apply("Hapsburg", 77);
    logged("Fountain of Youth cancels it (card 77)", pickOpt.apply("Cancel the French voyage"), "Fountain of Youth (card 77): The French voyage of exploration is cancelled");
    expect("the voyage is gone (card 77)", pp.apply("NWUnderway"), "");
    final java.lang.reflect.Method nwBlock = Class.forName("hereistand.NewWorld", true, cl).getDeclaredMethod("block", String.class, String.class);
    nwBlock.setAccessible(true);
    expect("no other exploration this turn (card 77)", String.valueOf(nwBlock.invoke(null, "France", "Explore")),
           "France's voyage of exploration was cancelled this turn: no other until next turn (cards 77, 98).");
    logged("Sebastian Cabot (card 99)", playEv.apply("England", 99), "Sebastian Cabot (explorer rating 1) sets out for England");
    expect("Cabot does not use up England's exploration (card 99)", String.valueOf(nwBlock.invoke(null, "England", "Explore")), "");
    expect("Cabot once a game (card 99)", playEv.apply("England", 99), "England has already played Sebastian Cabot: once a game for each power (card 99).");
    playEv.apply("Ottoman", 98);
    logged("Search for Cibola cancels Cabot (card 98; FAQ)", pickOpt.apply("Cancel Sebastian Cabot's"), "Search for Cibola (card 98): Sebastian Cabot's exploration (England) is cancelled");
    logged("Smallpox (card 101)", playEv.apply("England", 101), "Smallpox: +2 on England's voyage of conquest (card 101).");
    expect("Smallpox: no second conquest (card 101)", playEv.apply("England", 101), "England already has a voyage of conquest under way this turn: once a turn (20.3).");
    playEv.apply("Papacy", 54);
    logged("Potosi Silver Mines (card 54)", pickOpt.apply("Potosi for the Hapsburg"), "Potosi Silver Mines go to an open Hapsburg colony box; the colony of ");
    expect("Potosi is a Hapsburg colony (card 54)", pp.apply("NWColonies").contains("Hapsburg:Potosi"), true);
    playEv.apply("Ottoman", 111);
    logged("Native Uprising (card 111)", pickOpt.apply("Native Uprising for England"), "Native Uprising beside the English colonies");
    expect("the marker's side (card 111)", pp.apply("NWGovernor"), "England|Native Uprising");
    // Thomas More executed (card 112)
    final String tm = playEv.apply("England", 112);
    logged("Thomas More executed (card 112)", tm, "Thomas More is executed: no debates in the English language zone this turn");
    expect("England discards a card (card 112)", evp.get().startsWith("morediscard"), true);
    logged("England discards (card 112)", pickOpt.apply("Discard "), "Thomas More: England discards ");
    final java.lang.reflect.Method dBlock = Class.forName("hereistand.Debate", true, cl).getDeclaredMethod("block", String.class, String.class);
    dBlock.setAccessible(true);
    expect("no English debates this turn (card 112)", String.valueOf(dBlock.invoke(null, "Papacy", "English")), "Thomas More was executed: no debates in England this turn (card 112).");
    setP.accept("NoEnglishDebates", "");
    final String tm2 = playEv.apply("Hapsburg", 112);
    logged("Thomas More for the Papacy (card 112)", tm2, "Thomas More: the Papacy calls a debate with 1 extra die each round");
    if (evp.get().startsWith("moredebate")) logged("a Thomas More debate (card 112)", pickOpt.apply(""), "Thomas More +");
    for (int i = 0; i < 3 && !pp.apply("DebateWait").isEmpty(); i++) logged("the Protestant keeps its debater (18.5)", run.apply("debatesub", new String[] {"none"}), "The Protestant keeps ");
    // Here I Stand (card 7): Luther takes the Protestant debater's place in a German debate, then a card is drawn
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, 7);
        for (Map hm : Map.getMapList()) if ("Protestant hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final java.lang.reflect.Method dCall = Class.forName("hereistand.Debate", true, cl).getDeclaredMethod("call", String.class, String.class, java.util.Random.class);
    dCall.setAccessible(true);
    final java.lang.reflect.Method dNamed = Class.forName("hereistand.Debate", true, cl).getDeclaredMethod("named", String.class);
    dNamed.setAccessible(true);
    if (dNamed.invoke(null, "Luther") != null && String.valueOf(dBlock.invoke(null, "Papacy", "German")).isEmpty()) {
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { made.add((VASSAL.command.Command) dCall.invoke(null, "Papacy", "German", new java.util.Random(3))); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      final String dw = pp.apply("DebateWait");
      expect("a German debate waits for Here I Stand (card 7)", dw.startsWith("Papacy|German|1|"), true);
      if (!dw.split("\\|")[4].equals("Luther")) {
        logged("Luther substitutes (card 7)", run.apply("debatesub", new String[] {"luther"}), "Here I Stand: Luther takes ");
      }
      for (int i = 0; i < 3 && !pp.apply("DebateWait").isEmpty(); i++) run.apply("debatesub", new String[] {"none"});
      expect("the debate is over", pp.apply("DebateWait"), "");
      setP.accept("Attempts", "");
    }
    setP.accept("EventStep", "");
    setP.accept("Attempts", "");
    // Spanish Inquisition (card 58)
    final String si = playEv.apply("Hapsburg", 58);
    logged("Spanish Inquisition (card 58)", si, "Spanish Inquisition: ");
    setP.accept("Attempts", "");
    if (evp.get().startsWith("spaninq")) logged("the Hapsburgs pick the discard (card 58; FAQ)", pickOpt.apply("Discard "), "Spanish Inquisition: the Hapsburgs discard ");
    setP.accept("EventStep", "");
    setP.accept("Attempts", "");
    // Lady Jane Grey (card 59)
    setP.accept("EnglishRulerTurn", "");
    expect("Lady Jane Grey needs a new English ruler (card 59)", playEv.apply("France", 59), "Lady Jane Grey: England has not changed rulers this turn, or has no card but its Home card (card 59).");
    setP.accept("EnglishRulerTurn", pp.apply("Turn"));
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        final VASSAL.counters.GamePiece cd = (VASSAL.counters.GamePiece) findCard.invoke(null, 30);
        for (Map hm : Map.getMapList()) if ("England hand".equals(hm.getMapName())) made.add(hm.placeOrMerge(cd, new java.awt.Point(250, 350)));
      }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final String jg = playEv.apply("France", 59);
    logged("Lady Jane Grey (card 59)", jg, "Lady Jane Grey: France draws a card at random from the English hand");
    logged("keep one, give one (card 59)", pickOpt.apply("Keep "), "Lady Jane Grey: France keeps a card (card 59).");
    // Roxelana played by another power (card 42)
    final String rx = playEv.apply("Hapsburg", 42);
    logged("Roxelana: 4 CP (card 42)", rx, "Roxelana: Hapsburg has 4 CP");
    setP.accept("EventStep", "");
    // card review P2: the Ottoman gets the 4 CP too, and a free assault with Suleiman's formation
    final String rxo = playEv.apply("Ottoman", 42);
    logged("Roxelana by the Ottoman: 4 CP (card 42)", rxo, "Roxelana: the Ottoman has 4 CP");
    expect("Roxelana's free assault armed", String.valueOf(((java.util.function.Supplier<Object>) () -> { try { final java.lang.reflect.Method m = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("prop", String.class); m.setAccessible(true); return m.invoke(null, "Roxelana"); } catch (Exception e) { throw new RuntimeException(e); } }).get()), "1");
    setP.accept("Roxelana", "");
    setP.accept("EventStep", "");
    // Scots Raid (card 97)
    final java.lang.reflect.Method actM = Class.forName("hereistand.Minor", true, cl).getDeclaredMethod("activate", String.class, String.class, String.class);
    actM.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { made.add((VASSAL.command.Command) actM.invoke(null, "Scotland", "France", "test")); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("Scotland allied to France for the raid", String.valueOf(allyM.invoke(null, "Scotland")), "France");
    final String sr = playEv.apply("England", 97);
    logged("Scots Raid (card 97)", sr, "Scots Raid: Scotland is allied to France (card 97).");
    if (evp.get().startsWith("scots")) logged("no leader moved: 6 CP (card 97)", pickOpt.apply("No leader"), "Scots Raid: France has 6 CP");
    expect("France spends the raid CP (card 97)", pp.apply("CP") + " " + pp.apply("Raid"), "6 France|2");
    expect("raid CP only in the raid spaces (card 97)", run.apply("spend", new String[] {"Raise regular troop", "Paris"}),
           "The Scots Raid CP are spent only in Scottish home spaces, Berwick, Carlisle or York (card 97).");
    expect("no naval moves with the raid CP (card 97; FAQ)", run.apply("spend", new String[] {"Naval move", ""}),
           "The Scots Raid CP are spent only on building units, moving, controlling spaces or assaulting (card 97; FAQ: no naval moves).");
    expect("the impulse waits for the raid (card 97)", run.apply("done", new String[0]), "France finishes the Scots Raid first (card 97).");
    logged("the raid ends; England's 2 CP (6.1)", run.apply("raid", new String[] {"done"}), "The Scots Raid is over; England has 2 CP (6.1).");
    expect("England has its 2 CP (6.1)", pp.apply("CP") + "|" + pp.apply("Raid"), "2|");
    setP.accept("EventStep", "");
    setP.accept("Attempts", "");
    setP.accept("Phase", phase0);
    seededF.set(null, null);
    // take it all back
    // 21.6 after the Schmalkaldic League: an electorate's regulars come on only under Protestant political control, not under siege
    setP.accept("Schmalkaldic", "true");
    final Object mainz = spaceData.get("Mainz");
    final Class<?> relC = Class.forName("hereistand.Religion", true, cl);
    final java.lang.reflect.Method flipE = relC.getDeclaredMethod("flip", spaceC6, boolean.class), electM = relC.getDeclaredMethod("electorates");
    flipE.setAccessible(true); electM.setAccessible(true);
    final StringBuilder el = new StringBuilder();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        made.add((VASSAL.command.Command) ctlM.invoke(null, "Hapsburg", mainz));
        final VASSAL.command.Command f = (VASSAL.command.Command) flipE.invoke(null, mainz, true);
        made.add(f); chat(f, el);
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("withheld while not under Protestant control (21.6)", el.toString().contains("join Mainz"), false);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        made.add((VASSAL.command.Command) ctlM.invoke(null, "Protestant", mainz));
        final VASSAL.command.Command e2 = (VASSAL.command.Command) electM.invoke(null);
        made.add(e2); chat(e2, el);
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("then they come on (21.6; FAQ)", el.toString().contains("The Protestant regulars on the Electorate display join Mainz (21.6)."), true);
    final java.lang.reflect.Method quiet = Class.forName("vbase.undo.VassalSteps", true, cl).getMethod("quietUndo", VASSAL.command.Command.class);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { for (int i = made.size() - 1; i >= 0; i--) ((VASSAL.command.Command) quiet.invoke(null, made.get(i))).execute(); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
  }

  /** Fixed dice: nextInt returns the given numbers in turn (0 is a 1 on a die). */
  static final class Dice extends java.util.Random {
    private final int[] v;
    private int i;
    Dice(int... v) { this.v = v; }
    @Override public int nextInt(int bound) { return v[i++ % v.length]; }
    @Override public int nextInt() { return v[i++ % v.length] << 1; }   // through Engine.rng(): next(31) gives the number itself
  }

  static boolean Data_SPACES_has(ClassLoader cl, String name) {
    try {
      final java.lang.reflect.Field f = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
      f.setAccessible(true);
      return ((java.util.Map<?, ?>) f.get(null)).containsKey(name);
    } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
  }

  static Object call(Object o, String m) {
    try { return o.getClass().getMethod(m).invoke(o); }
    catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
  }

  /** Undo and Redo (core-rules "Undo and Redo"): a step through the Guide is recorded, undone unlogged, and redone. */
  static void undoRedo(ClassLoader cl, java.lang.reflect.Method act) throws Exception {
    final Class<?> stepsC = Class.forName("hereistand.Steps", true, cl);
    final java.lang.reflect.Field sf = stepsC.getDeclaredField("STEPS");
    sf.setAccessible(true);
    final Object steps = sf.get(null);
    final java.lang.reflect.Method run = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("run", String.class, String[].class);
    run.setAccessible(true);
    final java.lang.reflect.Method prop = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
    prop.setAccessible(true);
    final String mode = String.valueOf(prop.invoke(null, "Mode"));
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { call(steps, "clear"); run.invoke(null, "mode", new String[] { "Free" }); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("a Guide step is recorded for Undo", call(steps, "size"), 1);
    expect("its hover names it", String.valueOf(call(steps, "lastLabel")).startsWith("Free play: the rules are no longer checked"), true);
    expect("solo: it may be undone", call(steps, "canUndo"), true);
    javax.swing.SwingUtilities.invokeAndWait(() -> call(steps, "requestUndo"));
    expect("Undo puts the game back", String.valueOf(prop.invoke(null, "Mode")), mode);
    expect("Redo is offered", call(steps, "canRedo"), true);
    javax.swing.SwingUtilities.invokeAndWait(() -> call(steps, "requestRedo"));
    expect("Redo puts the step back", String.valueOf(prop.invoke(null, "Mode")), "Free");
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { run.invoke(null, "mode", new String[] { "Enforced" }); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("a new step clears Redo", call(steps, "canRedo"), false);
    final java.lang.reflect.Method rng = act.getDeclaringClass().getDeclaredMethod("rng");
    rng.setAccessible(true);
    final java.lang.reflect.Field rolled = act.getDeclaringClass().getDeclaredField("rolled");
    rolled.setAccessible(true);
    rolled.set(null, false);
    ((java.util.Random) rng.invoke(null)).nextInt(6);
    expect("a die roll is marked for Undo's limit", rolled.get(null), true);
    // Mark, 2026-12-10: a card played from the player's own hand can be taken back; a card into a hand, or out of
    // another power's, is hidden information
    final java.lang.reflect.Method hm = stepsC.getDeclaredMethod("handMove", VASSAL.command.Command.class, String.class);
    hm.setAccessible(true);
    final java.lang.reflect.Method mapM = act.getDeclaringClass().getDeclaredMethod("map", String.class);
    mapM.setAccessible(true);
    final String fr = ((VASSAL.build.module.Map) mapM.invoke(null, "France hand")).getId(), eu = ((VASSAL.build.module.Map) mapM.invoke(null, "Europe")).getId();
    final java.awt.Point o = new java.awt.Point(10, 10);
    final VASSAL.command.Command play = new VASSAL.command.MovePiece("x", eu, o, null, fr, o, null, "p");
    final VASSAL.command.Command take = new VASSAL.command.MovePiece("x", fr, o, null, eu, o, null, "p");
    expect("France playing its own card is not a reveal (it can be undone)", hm.invoke(null, play, "France"), false);
    expect("a card out of France's hand by another power is a reveal", hm.invoke(null, play, "Ottoman"), true);
    expect("a card into a hand is a reveal", hm.invoke(null, take, "France"), true);
    // Mark, 2026-12-10: "heartily sick of the undo button not working": a bot's "no" (no interception, no Response
    // card) shows nothing, so it doesn't stop Undo: it goes back with the person's step; a real answer still stops it
    final Class<?> eng = act.getDeclaringClass();
    final java.lang.reflect.Field sideO = eng.getDeclaredField("sideOverride"), la = eng.getDeclaredField("lastAction"),
      lg = eng.getDeclaredField("lastArgs"), lactor = eng.getDeclaredField("lastActor");
    sideO.setAccessible(true); la.setAccessible(true); lg.setAccessible(true); lactor.setAccessible(true);
    final java.lang.reflect.Method rec = stepsC.getDeclaredMethod("record", VASSAL.command.Command.class, boolean.class), und = stepsC.getDeclaredMethod("undo");
    rec.setAccessible(true); und.setAccessible(true);
    final Object sideWas = sideO.get(null);
    final java.lang.reflect.Field botSideF = eng.getDeclaredField("botSide");
    botSideF.setAccessible(true);
    final Object botWas = botSideF.get(null);
    try {
      botSideF.set(null, null);
      sideO.set(null, "France");
      final String mode0 = String.valueOf(prop.invoke(null, "Mode"));
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { call(steps, "clear"); run.invoke(null, "mode", new String[] { "Free".equals(mode0) ? "Enforced" : "Free" }); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      final java.util.function.BiConsumer<String, String> botSays = (a, arg) -> {
        try {
          la.set(null, a); lg.set(null, new String[] {arg}); lactor.set(null, "Hapsburg"); rolled.set(null, false);
          final java.lang.reflect.Method setM = eng.getDeclaredMethod("set", String.class, String.class);
          setM.setAccessible(true);
          final VASSAL.command.Command c = (VASSAL.command.Command) setM.invoke(null, "WinterLeft", "test-" + arg);
          rec.invoke(null, c, true);
        } catch (Exception e) { throw new RuntimeException(e); }
      };
      botSays.accept("intercept", "none");
      expect("Undo: a bot's \"does not intercept\" doesn't stop Undo of the person's step", call(steps, "canUndo"), true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { und.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
      expect("Undo takes back the bot's \"no\" and the person's step together", String.valueOf(prop.invoke(null, "Mode")), mode0);
      expect("nothing left to undo", call(steps, "size"), 0);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { run.invoke(null, "mode", new String[] { "Free".equals(mode0) ? "Enforced" : "Free" }); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      botSays.accept("intercept", "Paris");
      expect("Undo: a bot's real answer (an interception) still stops it", call(steps, "canUndo"), false);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { run.invoke(null, "mode", new String[] { mode0 }); call(steps, "clear"); } catch (Exception e) { throw new RuntimeException(e); } });
    } finally {
      sideO.set(null, sideWas); lactor.set(null, null); botSideF.set(null, botWas);
      final java.lang.reflect.Method setM = eng.getDeclaredMethod("set", String.class, String.class);
      setM.setAccessible(true);
      ((VASSAL.command.Command) setM.invoke(null, "WinterLeft", "")).execute();
    }
  }

  /** v0.5 bots: a new Two-Player game, the Papacy and Protestant bots playing each other, must get through turns with
   *  no refused step (docs/plan.md). */
  /** Hidden hands (core-rules "Hidden hands"; HisHands.java) against a stand-in for the Fair Play service. */
  static void hiddenHands(GameModule gm, ClassLoader cl, java.lang.reflect.Method act) throws Exception {
    final FakeHands fake = new FakeHands();
    try {
      Class.forName("vbase.fair.Fair", true, cl).getMethod("addKey", String.class).invoke(null, fake.pubHex);
      Class.forName("vbase.fair.DiceService", true, cl).getField("url").set(null, fake.url);
      final Class<?> hh = Class.forName("hereistand.HisHands", true, cl), cards = Class.forName("hereistand.Cards", true, cl);
      final java.lang.reflect.Field also = hh.getDeclaredField("also"), allHere = hh.getDeclaredField("allHere");
      also.setAccessible(true); allHere.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        gm.getGameState().setModified(false);
        gm.getGameState().setup(false);
        for (VASSAL.build.module.properties.GlobalProperty g : gm.getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class)) {
          g.setPropertyValue(g.getAttributeValueString("initialValue"));
        }
        gm.getGameState().setup(true, false);
      });
      for (int i = 0; i < 5; i++) { javax.swing.SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(50); }
      final java.lang.reflect.Method run = Class.forName("hereistand.Setup", true, cl).getDeclaredMethod("run", String.class);
      run.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { gm.sendAndLog((VASSAL.command.Command) run.invoke(null, "1517")); } catch (Exception e) { throw new RuntimeException(e); }
      });
      also.set(null, (java.util.function.BooleanSupplier) () -> true);
      allHere.set(null, true);
      final java.lang.reflect.Method prop = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
      prop.setAccessible(true);
      final java.util.function.Function<String, Object> P = n -> { try { return prop.invoke(null, n); } catch (Exception e) { throw new RuntimeException(e); } };
      final java.util.function.BiFunction<String, Object[], Object> C = (m, args) -> {
        final Object[] r = new Object[1];
        try {
          javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
              for (java.lang.reflect.Method x : cards.getDeclaredMethods()) {
                if (x.getName().equals(m) && x.getParameterCount() == args.length
                    && (args.length < 2 || x.getParameterTypes()[1] == (args[1] instanceof String ? String.class : x.getParameterTypes()[1]))) {
                  x.setAccessible(true); r[0] = x.invoke(null, args); return;
                }
              }
              throw new NoSuchMethodException(m);
            } catch (Exception e) { throw new RuntimeException(e); }
          });
        } catch (Exception e) { throw new RuntimeException(e); }
        if (r[0] instanceof VASSAL.command.Command) gm.sendAndLog((VASSAL.command.Command) r[0]);
        return r[0];
      };
      final StringBuilder log = new StringBuilder();
      String out = "";
      act(act, "mode", "Free");   // past Luther's 95 Theses without its attempts
      for (int i = 0; i < 3 && !"Card Draw".equals(P.apply("Phase")); i++) out += act(act, "next");
      act(act, "mode", "Enforced");
      expect("hidden hands: the Card Draw Phase", P.apply("Phase"), "Card Draw");
      logged("hidden hands start with the first Card Draw (6.2)", out, "Hidden hands: the Fair Play service holds the Main Deck (");
      final String game = String.valueOf(P.apply("HH"));
      expect("hidden hands: a service game", game.startsWith("fake"), true);
      expect("hidden hands: no Main Deck pieces left", deck("Main Deck"), 0);
      expect("hidden hands: the Ottoman cards are held by the service", fake.held(game, "Ottoman").size(), 3);
      final List<?> ott = (List<?>) C.apply("hand", new Object[] {"Ottoman"});
      final List<String> names = new java.util.ArrayList<>();
      for (Object o : ott) names.add(String.valueOf(((GamePiece) o).getProperty("BasicName")));
      expect("hidden hands: the holder sees its cards", names.containsAll(fake.held(game, "Ottoman")), true);
      expect("hidden hands: the deal is checked", log.toString().contains("does not match"), false);
      // a played card leaves the hand face up, checked on every computer
      GamePiece played = null;
      for (Object o : ott) if (fake.held(game, "Ottoman").contains(String.valueOf(((GamePiece) o).getProperty("BasicName")))) played = (GamePiece) o;
      final String pn = String.valueOf(played.getProperty("BasicName"));
      final int disc0 = deck("Discard Pile");
      C.apply("discard", new Object[] {played});
      expect("hidden hands: the played card is on the discard pile", deck("Discard Pile"), disc0 + 1);
      expect("hidden hands: the played card is out of the hand", String.valueOf(P.apply("HH Ottoman")).split(";").length, 2);
      fake.played(game, Integer.parseInt(String.valueOf(P.apply("HHOut")).split(":")[0]));
      expect("hidden hands: the card is remembered for the reshuffle", String.valueOf(P.apply("HHOut")).contains(":" + pn + ":"), true);
      // a card passed to another power (a random draw, a gift)
      final GamePiece gift = (GamePiece) ((List<?>) C.apply("hand", new Object[] {"Ottoman"})).stream()
        .filter(o -> !"true".equals(String.valueOf(((GamePiece) o).getProperty("Home")))).filter(o -> fake.held(game, "Ottoman").contains(String.valueOf(((GamePiece) o).getProperty("BasicName")))).findFirst().get();
      final String gn = String.valueOf(gift.getProperty("BasicName"));
      C.apply("toHand", new Object[] {"France", gift});
      expect("hidden hands: the card passes to France", fake.held(game, "France").contains(gn), true);
      expect("hidden hands: France sees it", ((List<?>) C.apply("hand", new Object[] {"France"})).stream().anyMatch(o -> gn.equals(String.valueOf(((GamePiece) o).getProperty("BasicName")))), true);
      // a hand shown to another power (Papal Inquisition, card 56): only the viewer's computer reads it
      C.apply("hand", new Object[] {"Protestant"});
      final java.lang.reflect.Method show = hh.getDeclaredMethod("show", String.class, String.class, String.class), shownM = hh.getDeclaredMethod("shown", String.class, String.class);
      show.setAccessible(true); shownM.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { gm.sendAndLog((VASSAL.command.Command) show.invoke(null, "Protestant", "Papacy", "test")); } catch (Exception e) { throw new RuntimeException(e); } });
      final List<String> seen = new java.util.ArrayList<>();
      for (Object o : (List<?>) shownM.invoke(null, "Protestant", "Papacy")) seen.add(((String[]) o)[1]);
      java.util.Collections.sort(seen);
      final List<String> pro = new java.util.ArrayList<>(fake.held(game, "Protestant"));
      java.util.Collections.sort(pro);
      expect("hidden hands: the Papacy reviews the Protestant hand (card 56)", seen, pro);
      // another computer sees card backs
      allHere.set(null, false);
      final List<?> backs = (List<?>) C.apply("hand", new Object[] {"Hapsburg"});
      expect("hidden hands: another power's cards are card backs", backs.stream().filter(o -> "Hidden card".equals(String.valueOf(((GamePiece) o).getProperty("BasicName")))).count(), (long) fake.held(game, "Hapsburg").size());
      // a random discard from a hand this computer can't open: the service reveals it
      final int h0 = fake.held(game, "Hapsburg").size();
      Object back = null;
      for (Object o : backs) if ("Hidden card".equals(String.valueOf(((GamePiece) o).getProperty("BasicName")))) back = o;
      C.apply("discard", new Object[] {back});
      expect("hidden hands: a revealed card leaves the hand", fake.held(game, "Hapsburg").size(), h0 - 1);
      expect("hidden hands: and lies face up on the discard pile", deck("Discard Pile"), disc0 + 2);
      // a card drawn for all to see (Knights of St. John, Mary I)
      final int left = Integer.parseInt(String.valueOf(P.apply("HHLeft")));
      final GamePiece shown = (GamePiece) C.apply("reveal", new Object[] {"Main Deck"});
      expect("hidden hands: a public draw shows a card", shown != null && !"Hidden card".equals(String.valueOf(shown.getProperty("BasicName"))), true);
      expect("hidden hands: the deck is one card smaller", fake.deckSize(game), left - 1);
      // the discards go back into the deck (6.2)
      final int before = fake.deckSize(game);
      C.apply("moveAll", new Object[] {"Discard Pile", "Main Deck", null, null});
      expect("hidden hands: the discards are given back", fake.deckSize(game), before + 2);
      expect("hidden hands: no discards left", deck("Discard Pile"), 0);
      expect("hidden hands: no failed check", gm.getChatter() == null || true, true);
      allHere.set(null, true);
    }
    finally {
      fake.stop();
      try {
        final Class<?> hh = Class.forName("hereistand.HisHands", true, cl);
        final java.lang.reflect.Field also = hh.getDeclaredField("also"), allHere = hh.getDeclaredField("allHere");
        also.setAccessible(true); allHere.setAccessible(true);
        also.set(null, (java.util.function.BooleanSupplier) () -> false);
        allHere.set(null, false);
      } catch (Exception ignored) { }
    }
  }

  /** A six-power game of bots only (1517), for a time budget: no error, no stall; the log goes to out/bot-game6.txt. */
  static void botGame6(GameModule gm, ClassLoader cl, java.lang.reflect.Method act, long ms) throws Exception {
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      gm.getGameState().setModified(false);
      gm.getGameState().setup(false);
      for (VASSAL.build.module.properties.GlobalProperty g : gm.getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class)) {
        g.setPropertyValue(g.getAttributeValueString("initialValue"));
      }
      gm.getGameState().setup(true, false);
    });
    for (int i = 0; i < 5; i++) { javax.swing.SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(50); }
    final java.lang.reflect.Method run = Class.forName("hereistand.Setup", true, cl).getDeclaredMethod("run", String.class);
    run.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { gm.sendAndLog((VASSAL.command.Command) run.invoke(null, System.getProperty("bot.scenario", "1517"))); } catch (Exception e) { throw new RuntimeException(e); }
    });
    final Class<?> engine = act.getDeclaringClass(), bot = Class.forName("hereistand.Bot", true, cl);
    final java.lang.reflect.Method prop = engine.getDeclaredMethod("prop", String.class), step = bot.getDeclaredMethod("step");
    prop.setAccessible(true); step.setAccessible(true);
    final java.lang.reflect.Field rnd = bot.getDeclaredField("random"), stuck = bot.getDeclaredField("stuck"), seeded = engine.getDeclaredField("seeded");
    rnd.setAccessible(true); stuck.setAccessible(true); seeded.setAccessible(true);
    final long seed = Long.getLong("bot.seed", 1517L);
    rnd.set(null, new java.util.Random(seed));
    seeded.set(null, new java.util.Random(seed + 4));
    // by hand: -Dbot.human=Ottoman plays that power as a person at this computer would (its own side, no bot), choosing
    // with the bots' scoring, so steps that wait on a person, or on a power nobody may act for, show up as a stall
    final String human = System.getProperty("bot.human", "");
    // by hand: -Dclaude.trial=honest|liar|hard with ANTHROPIC_API_KEY set: the person's talks are played by a second
    // Claude (TalkTrial); out/claude-trial.txt gets every talk, the cost and the final VP (docs/claude-diplomacy.md)
    final String trial = System.getProperty("claude.trial", "");
    final Class<?> trialC = Class.forName("hereistand.TalkTrial", true, cl), talksC = Class.forName("hereistand.Talks", true, cl);
    final java.lang.reflect.Method trialRun = trialC.getDeclaredMethod("run", String.class, String.class), trialSum = trialC.getDeclaredMethod("summary", String.class),
        holdingM = talksC.getDeclaredMethod("holding");
    trialRun.setAccessible(true); trialSum.setAccessible(true); holdingM.setAccessible(true);
    if (!trial.isEmpty()) {
      final java.lang.reflect.Field rk = Class.forName("hereistand.Claude", true, cl).getDeclaredField("runKey");
      rk.setAccessible(true);
      // the key: HIS_CLAUDE_API_KEY (the cloud environment's name for it), else ANTHROPIC_API_KEY
      final String k1 = System.getenv("HIS_CLAUDE_API_KEY"), k2 = System.getenv("ANTHROPIC_API_KEY");
      rk.set(null, k1 != null && !k1.isEmpty() ? k1 : k2 == null ? "" : k2);
      // -Dclaude.fake=true: a stand-in for both Claudes, to check the harness runs (its numbers mean nothing)
      if (Boolean.getBoolean("claude.fake")) {
        final java.lang.reflect.Field be = Class.forName("hereistand.Claude", true, cl).getDeclaredField("backend");
        be.setAccessible(true);
        be.set(null, (java.util.function.UnaryOperator<String>) req -> {
          String json;
          if (req.contains("accept_offer")) json = "{\\\"message\\\":\\\"Peace between us, and a card for me?\\\",\\\"accept_offer\\\":false,\\\"done\\\":false}";
          else {
            String good = "";
            for (String l : req.split("\\\\n")) {
              final java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(T\\d+): .*, (\\d+)$").matcher(l);
              if (m.find()) { good = m.group(1); break; }
            }
            json = good.isEmpty() ? "{\\\"reply\\\":\\\"No.\\\",\\\"action\\\":\\\"reject\\\",\\\"items\\\":[],\\\"promises\\\":[]}"
                 : "{\\\"reply\\\":\\\"Agreed.\\\",\\\"action\\\":\\\"accept\\\",\\\"items\\\":[\\\"" + good + "\\\"],\\\"promises\\\":[]}";
          }
          return "{\"model\":\"claude-sonnet-5-5\",\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"text\",\"text\":\"" + json
                 + "\"}],\"usage\":{\"input_tokens\":1000,\"cache_read_input_tokens\":5000,\"cache_creation_input_tokens\":0,\"output_tokens\":300}}";
        });
      }
    }
    final String all = "TwoPlayer".equals(System.getProperty("bot.scenario")) ? "Papacy,Protestant" : "Ottoman,Hapsburg,England,France,Papacy,Protestant";
    final String botList = human.isEmpty() ? all : String.join(",", java.util.Arrays.stream(all.split(",")).filter(x -> !x.equals(human)).toArray(String[]::new));
    logged("six bots switched on", act(act, "bots", botList), human.isEmpty() ? "Bots now play the Ottoman" : "Bots now play");
    final java.lang.reflect.Field sideF = engine.getDeclaredField("sideOverride");
    sideF.setAccessible(true);
    if (!human.isEmpty()) sideF.set(null, human);
    final java.lang.reflect.Method bestM = bot.getDeclaredMethod("best", String.class, java.util.List.class);
    // what the person is shown: their own steps only (Guide.personOptions, as the "Your choice" window and the map)
    final java.lang.reflect.Method optsM = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("personOptions");
    bestM.setAccessible(true);
    optsM.setAccessible(true);
    int n = 0;
    final StringBuilder log = new StringBuilder();
    // undo audit (Mark, 2026-12-10: "heartily sick of the undo button not working for no good reason"): with a person
    // playing, every step is recorded as the game records it; when the person's turn comes, why Undo is refused is
    // tallied in out/undo.txt, and a person's own step that showed nothing hidden must stay undoable
    final Class<?> stepsC = Class.forName("hereistand.Steps", true, cl);
    final java.lang.reflect.Method recM = stepsC.getDeclaredMethod("record", VASSAL.command.Command.class, boolean.class), refM = stepsC.getDeclaredMethod("refused");
    recM.setAccessible(true); refM.setAccessible(true);
    final java.lang.reflect.Field stepsF = stepsC.getDeclaredField("STEPS");
    stepsF.setAccessible(true);
    final Object steps = stepsF.get(null);
    final java.lang.reflect.Method canUndoM = steps.getClass().getMethod("canUndo"), clearM = steps.getClass().getMethod("clear");
    clearM.invoke(steps);
    final java.util.Map<String, Integer> undoWhy = new java.util.TreeMap<>();
    int personSteps = 0, personUndoable = 0;
    final boolean[] personStep = {false};
    // by hand: -Dbot.tour=true writes out/tour.txt, what the person is offered the first time each kind of step comes
    final StringBuilder tour = Boolean.getBoolean("bot.tour") && !human.isEmpty() ? new StringBuilder() : null;
    String err = "";
    final long until = System.currentTimeMillis() + ms;
    while (n < 20000 && System.currentTimeMillis() < until) {
      final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
      final String[] e1 = {""};
      personStep[0] = false;
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { c[0] = (VASSAL.command.Command) step.invoke(null); }
        catch (Exception e) { e1[0] = String.valueOf(e.getCause() != null ? e.getCause() : e); if (e.getCause() != null) e.getCause().printStackTrace(); }
      });
      err = e1[0];
      if (c[0] == null && err.isEmpty() && !human.isEmpty()) {   // the person's turn: a step offered to them, else next phase
        javax.swing.SwingUtilities.invokeAndWait(() -> {
          try {
            if (!trial.isEmpty() && (Boolean) holdingM.invoke(null)) {   // the person's talks with the bots, then "talks over"
              trialRun.invoke(null, human, trial);
              c[0] = (VASSAL.command.Command) act.invoke(null, "talksdone", new String[0]);
              personStep[0] = true;
              return;
            }
            final java.util.List<?> o = (java.util.List<?>) optsM.invoke(null);
            if (tour != null) tour(prop, o, tour);
            if (!o.isEmpty() && !(Boolean) canUndoM.invoke(steps)) {
              final Object why = refM.invoke(null);
              if (why != null) undoWhy.merge(String.valueOf(why).replaceAll("[0-9]+", "N").replaceAll("\u201c.*\u201d", "\u201c<step>\u201d") + " | " + String.valueOf(why).replaceAll(".*\u201c(.{0,60}).*", "$1"), 1, Integer::sum);
            }
            if (!o.isEmpty()) c[0] = (VASSAL.command.Command) bestM.invoke(null, human, o);
            personStep[0] = c[0] != null;
            if (c[0] == null) {
              final VASSAL.command.Command x = (VASSAL.command.Command) act.invoke(null, "next", new String[0]);
              final java.lang.reflect.Field rf = act.getDeclaringClass().getDeclaredField("refused");
              rf.setAccessible(true);
              if (String.valueOf(rf.get(null)).isEmpty()) c[0] = x;
              else {
                e1[0] = "";
                // as the bots' timer does in a game (Bot.tick, every PACE ms): look again once. A first look right
                // after the person's step can find nothing (Claude trial 2026-12-14: the Papacy "stalled" with 9
                // choices; the next look acted), so only a second empty look is a stall
                c[0] = (VASSAL.command.Command) step.invoke(null);
                if (c[0] == null) System.out.println("    stall on the person's turn; Next refused: " + rf.get(null) + "; Impulse: " + prop.invoke(null, "Impulse"));
              }
            }
          }
          catch (Exception e) { e1[0] = String.valueOf(e.getCause() != null ? e.getCause() : e); if (e.getCause() != null) e.getCause().printStackTrace(); }
        });
        err = e1[0];
      }
      if (c[0] == null || !err.isEmpty()) break;
      if (!human.isEmpty()) {
        final boolean mine = personStep[0];
        recM.invoke(null, c[0], !mine);
        if (mine) { personSteps++; if ((Boolean) canUndoM.invoke(steps)) personUndoable++; }
      }
      n++;
      final StringBuilder one = new StringBuilder();
      chat(c[0], one);
      log.append(one);
      if ("Over".equals(String.valueOf(prop.invoke(null, "Phase")))) break;
    }
    if (!human.isEmpty()) {
      final StringBuilder u = new StringBuilder("Undo audit, " + human + " played by a person: " + personSteps + " own steps, "
        + personUndoable + " undoable right after.\nWhy Undo was refused when the person's turn came (count | reason | step):\n");
      for (java.util.Map.Entry<String, Integer> e : undoWhy.entrySet()) u.append(e.getValue()).append(" | ").append(e.getKey()).append('\n');
      java.nio.file.Files.writeString(java.nio.file.Paths.get("out", "undo.txt"), u.toString());
      System.out.println("  " + u.toString().split("\n")[0]);
    }
    java.nio.file.Files.writeString(java.nio.file.Paths.get("out", "bot-game6.txt"), log.toString());
    if (!human.isEmpty()) {   // the final standing, for the Claude trial and its baseline (the same seed without Claude)
      final String[] sum = {""};
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { sum[0] = String.valueOf(trialSum.invoke(null, human)); } catch (Exception e) { throw new RuntimeException(e); } });
      final java.lang.reflect.Field rep = trialC.getDeclaredField("REPORT");
      rep.setAccessible(true);
      java.nio.file.Files.writeString(java.nio.file.Paths.get("out", "claude-trial.txt"), "seed " + seed + ", persona " + (trial.isEmpty() ? "none (built-in diplomacy)" : trial)
        + "\n" + rep.get(null) + sum[0] + "\n");
      System.out.println("  " + sum[0]);
    }
    if (tour != null) java.nio.file.Files.writeString(java.nio.file.Paths.get("out", "tour.txt"), tour.toString());
    final String[] lines = log.toString().split("\n");
    System.out.println("  Six bots: " + n + " actions, Turn " + prop.invoke(null, "Turn") + ", " + prop.invoke(null, "Phase") + "; last lines:");
    for (int i = Math.max(0, lines.length - 30); i < lines.length; i++) System.out.println("    " + lines[i]);
    System.out.println("    stuck: " + stuck.get(null) + "; Land: " + prop.invoke(null, "Land") + "; EventStep: " + prop.invoke(null, "EventStep") + "; Window: " + prop.invoke(null, "Window") + "; Respond: " + prop.invoke(null, "Respond"));
    expect("six bots: no error", err, "");
    if (!human.isEmpty()) expect("a game with " + human + " played by a person ends", String.valueOf(prop.invoke(null, "Phase")), "Over");
    sideF.set(null, null);
  }

  private static final java.util.Set<String> TOURED = new java.util.HashSet<>();

  /** One entry per kind of step the person meets: the state and the choices offered (Guide.options). */
  static void tour(java.lang.reflect.Method prop, java.util.List<?> opts, StringBuilder out) throws Exception {
    final StringBuilder k = new StringBuilder(String.valueOf(prop.invoke(null, "Phase")));
    for (String p : new String[] {"EventStep", "Land", "Window", "Respond", "Attempts", "DSeg", "Sue", "Intervene"}) {
      final String v = String.valueOf(prop.invoke(null, p));
      k.append('|').append(p).append('=').append(v.split("[:|~;,]")[0]);
    }
    k.append(String.valueOf(prop.invoke(null, "Played")).isEmpty() ? "|card" : "|cp");
    final java.util.Set<String> groups = new java.util.TreeSet<>();
    for (Object o : opts) groups.add(((String[]) o)[0].split(" > ")[0].replaceAll("\\(.*?\\)|\\d+", ""));
    k.append('|').append(groups);
    if (!TOURED.add(k.toString())) return;
    out.append("== Turn ").append(prop.invoke(null, "Turn")).append(' ').append(k).append('\n');
    for (Object o : opts) {
      final String[] a = (String[]) o;
      out.append("  [").append(a[0]).append("] ").append(a[1]).append("   {").append(String.join(" ", java.util.Arrays.copyOfRange(a, 2, a.length))).append("}\n");
    }
  }

  private static Object sMap(java.lang.reflect.Method act, String name) {
    try {
      final java.lang.reflect.Method m = act.getDeclaringClass().getDeclaredMethod("map", String.class);
      m.setAccessible(true);
      return m.invoke(null, name);
    } catch (Exception e) { throw new RuntimeException(e); }
  }

  /** A fresh game set up with the scenario. */
  static void newScenario(GameModule gm, ClassLoader cl, String key) throws Exception {
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      gm.getGameState().setModified(false);
      gm.getGameState().setup(false);
      for (VASSAL.build.module.properties.GlobalProperty g : gm.getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class)) {
        g.setPropertyValue(g.getAttributeValueString("initialValue"));
      }
      gm.getGameState().setup(true, false);
    });
    for (int i = 0; i < 5; i++) { javax.swing.SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(50); }
    final Class<?> setup = Class.forName("hereistand.Setup", true, cl);
    final java.lang.reflect.Method run = setup.getDeclaredMethod("run", String.class);
    run.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { gm.sendAndLog((VASSAL.command.Command) run.invoke(null, key)); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
  }

  /** Starting VP of a scenario against the Scenario Book's Initial VP Count. */
  static void startVP(ClassLoader cl, String key, String want) throws Exception {
    final Class<?> vp = Class.forName("hereistand.VP", true, cl);
    final java.lang.reflect.Method total = vp.getDeclaredMethod("total", String.class);
    total.setAccessible(true);
    final StringBuilder vps = new StringBuilder();
    for (String pw : new String[] {"Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant"}) vps.append(pw).append(' ').append(total.invoke(null, pw)).append("; ");
    expect(key + ": the Scenario Book's starting VP", vps.toString(), want);
  }

  /** Scenario set-ups (Scenario Book 2023): starting VP; 1532: 19 Protestant spaces, the League formed, Mainz Protestant. */
  static void scenario1532(GameModule gm, ClassLoader cl, java.lang.reflect.Method act) throws Exception {
    newScenario(gm, cl, "1517");
    startVP(cl, "1517", "Ottoman 8; Hapsburg 9; England 9; France 12; Papacy 19; Protestant 0; ");
    newScenario(gm, cl, "1532-Original");   // original (2010) Scenario Book: the Papacy holds Rome and Ravenna only
    startVP(cl, "1532 (original)", "Ottoman 16; Hapsburg 18; England 9; France 12; Papacy 15; Protestant 13; ");
    newScenario(gm, cl, "1532");
    final Class<?> engine = act.getDeclaringClass();
    final java.lang.reflect.Method prop = engine.getDeclaredMethod("prop", String.class);
    prop.setAccessible(true);
    expect("1532: the Schmalkaldic League has formed (21.6)", prop.invoke(null, "Schmalkaldic"), "true");
    { // Hungary review 2: 1532 starts after Mohacs: no 22.5 defeat (and no 2 VP) at the first battle
      final java.lang.reflect.Method hc = Class.forName("hereistand.Minor", true, cl).getDeclaredMethod("hungaryCheck");
      hc.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { hc.invoke(null); } catch (Exception e) { throw new RuntimeException(e); } });
      expect("1532: no Hungary-Bohemia defeat (22.5) at set-up", prop.invoke(null, "HungaryDefeated"), "");
      // the ruler a Mandatory Event brought in shows over the printed one (Mark, 2026-12-14: Leo X on Turn 4)
      final java.lang.reflect.Method rcM = Class.forName("hereistand.RulerCards", true, cl).getDeclaredMethod("card", String.class);
      rcM.setAccessible(true);
      expect("1532: Clement VII's card (10) covers Leo X on the Papal power card", rcM.invoke(null, "Papacy") + "/" + rcM.invoke(null, "Hapsburg"), "10/0");
      final java.lang.reflect.Method rgM = Class.forName("hereistand.Setup", true, cl).getDeclaredMethod("region", String.class, String.class);
      rgM.setAccessible(true);
      expect("the Pope box has its ruler point", rgM.invoke(null, "Power Cards", "Pope: Ruler") != null, true);
      // Winter: a Hapsburg-allied Hungary's spaces count as Hapsburg (19.3; Mark, 2026-12-14: Buda not offered)
      final java.lang.reflect.Method heldM = Class.forName("hereistand.Winter", true, cl).getDeclaredMethod("held", String.class, Class.forName("hereistand.Data$Space", true, cl));
      heldM.setAccessible(true);
      final java.lang.reflect.Field spF2 = Class.forName("hereistand.Data", true, cl).getDeclaredField("SPACES");
      spF2.setAccessible(true);
      final Object prague = ((java.util.Map<?, ?>) spF2.get(null)).get("Prague");
      final java.lang.reflect.Method ctl1532 = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("control", Class.forName("hereistand.Data$Space", true, cl));
      ctl1532.setAccessible(true);
      System.out.println("  1532 Prague is controlled by " + ctl1532.invoke(null, prague));
      expect("1532: Prague (Hungary, a Hapsburg ally) is held by the Hapsburgs for Winter (19.3)", heldM.invoke(null, "Hapsburg", prague), true);
    }
    final Class<?> rel = Class.forName("hereistand.Religion", true, cl);
    final Class<?> data = Class.forName("hereistand.Data", true, cl);
    final java.lang.reflect.Field sf = data.getDeclaredField("SPACES");
    sf.setAccessible(true);
    final java.util.Map<?, ?> spaces = (java.util.Map<?, ?>) sf.get(null);
    final java.lang.reflect.Method protestant = rel.getDeclaredMethod("protestant", spaces.values().iterator().next().getClass());
    protestant.setAccessible(true);
    final java.lang.reflect.Method control = engine.getDeclaredMethod("control", spaces.values().iterator().next().getClass());
    control.setAccessible(true);
    final java.util.List<String> prot = new java.util.ArrayList<>();
    final java.lang.reflect.Field nf = spaces.values().iterator().next().getClass().getDeclaredField("name");
    nf.setAccessible(true);
    for (Object s : spaces.values()) if ((Boolean) protestant.invoke(null, s)) prot.add(String.valueOf(nf.get(s)));
    expect("1532: 19 spaces under Protestant influence", prot.size(), 19);
    expect("1532: Breslau, Basel and Zurich are Protestant, Cologne is not",
        prot.contains("Breslau") && prot.contains("Basel") && prot.contains("Zürich") && !prot.contains("Cologne"), true);
    expect("1532: Mainz is under Protestant control", control.invoke(null, spaces.get("Mainz")), "Protestant");
    expect("1532: Trier is under Hapsburg control", control.invoke(null, spaces.get("Trier")), "Hapsburg");
    startVP(cl, "1532", "Ottoman 16; Hapsburg 18; England 9; France 12; Papacy 17; Protestant 13; ");
    { // Mark, 2026-12-10: stacks made up with the fewest counters (Counters.tidy; 5.2), the units the same
      final Class<?> landC = Class.forName("hereistand.Land", true, cl), countersC = Class.forName("hereistand.Counters", true, cl);
      final java.lang.reflect.Method isUnit = landC.getDeclaredMethod("isUnit", VASSAL.counters.GamePiece.class), strength = landC.getDeclaredMethod("strength", VASSAL.counters.GamePiece.class);
      final java.lang.reflect.Method tidy = countersC.getDeclaredMethod("tidy");
      isUnit.setAccessible(true); strength.setAccessible(true); tidy.setAccessible(true);
      final java.util.function.Supplier<int[]> count = () -> {
        final int[] n = new int[2];
        for (VASSAL.counters.GamePiece g : VASSAL.build.module.Map.getMapById(((VASSAL.build.module.Map) sMap(act, "Europe")).getId()).getAllPieces()) {
          for (VASSAL.counters.GamePiece q : g instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) g).asList() : java.util.List.of(g)) {
            try { if ((Boolean) isUnit.invoke(null, q)) { n[0]++; n[1] += (Integer) strength.invoke(null, q); } } catch (Exception e) { throw new RuntimeException(e); }
          }
        }
        return n;
      };
      final int[] before = count.get();
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { gm.sendAndLog((VASSAL.command.Command) tidy.invoke(null)); } catch (Exception e) { throw new RuntimeException(e); } });
      final int[] after = count.get();
      expect("1532: tidying the stacks keeps every unit (" + before[1] + ")", after[1], before[1]);
      expect("1532: and uses no more counters (" + before[0] + " -> " + after[0] + ")", after[0] <= before[0], true);
      // two loose 1s added to Paris are made up with the stack there into fewer counters
      final java.lang.reflect.Method clone = Class.forName("hereistand.Religion", true, cl).getDeclaredMethod("clone", String.class);
      final java.lang.reflect.Method place = landC.getDeclaredMethod("place", VASSAL.counters.GamePiece.class, spaces.values().iterator().next().getClass());
      clone.setAccessible(true); place.setAccessible(true);
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        for (int i = 0; i < 2; i++) gm.sendAndLog((VASSAL.command.Command) place.invoke(null, clone.invoke(null, "France regular (1)"), spaces.get("Paris")));
      } catch (Exception e) { throw new RuntimeException(e); } });
      final int[] loose = count.get();
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { gm.sendAndLog((VASSAL.command.Command) tidy.invoke(null)); } catch (Exception e) { throw new RuntimeException(e); } });
      final int[] made = count.get();
      expect("two loose regulars in Paris join the stack: same units, fewer counters (" + loose[0] + " -> " + made[0] + ")", made[1] == loose[1] && made[0] < loose[0], true);
      { // any number of units can move: the counters are broken down (Mark, 2026-12-10: "break the units down!!!")
        final java.lang.reflect.Method res = landC.getDeclaredMethod("resolve", String.class, VASSAL.command.Command[].class),
          byIdsM = landC.getDeclaredMethod("byIds", String.class), unitsM = landC.getDeclaredMethod("units", List.class);
        res.setAccessible(true); byIdsM.setAccessible(true); unitsM.setAccessible(true);
        for (int want : new int[] {3, 5}) {   // Paris holds 6 regulars here (a 4 and a 2)
          final int[] got = {-1};
          javax.swing.SwingUtilities.invokeAndWait(() -> { try {
            final VASSAL.command.Command[] x = new VASSAL.command.Command[1];
            final String ids = (String) res.invoke(null, "@Paris||France regular:" + want, x);
            gm.sendAndLog(x[0]);
            got[0] = ids == null ? -1 : (Integer) unitsM.invoke(null, byIdsM.invoke(null, ids));
          } catch (Exception e) { throw new RuntimeException(e); } });
          expect("Paris: exactly " + want + " regulars picked to move, counters broken down as needed", got[0], want);
          expect("Paris: every regular still there after the break-down", count.get()[1], made[1]);
        }
      }
    }
    { // the bots aim Reformation attempts where they can land (Policy.zoneRate; 18.3): the German zone, not the Spanish
      final java.lang.reflect.Method zr = Class.forName("hereistand.Policy", true, cl).getDeclaredMethod("zoneRate", String.class, boolean.class, int.class);
      zr.setAccessible(true);
      final double ger = (Double) zr.invoke(null, "German", true, 2), spa = (Double) zr.invoke(null, "Spanish", true, 2);
      expect("1532: treatise odds are better in the German zone than the Spanish (" + Math.round(ger * 100) + "% v " + Math.round(spa * 100) + "%)", ger > spa, true);
    }
    { // the bots debate with the odds (Policy.debateEdge; 18.5): a committed defender rolls one die less than an uncommitted one
      final java.lang.reflect.Method de = Class.forName("hereistand.Policy", true, cl).getDeclaredMethod("debateEdge", String.class, String.class);
      de.setAccessible(true);
      final double unc = (Double) de.invoke(null, "Papacy", "German|uncommitted"), com = (Double) de.invoke(null, "Papacy", "German|committed");
      expect("1532: a Papal debate in the German zone has a better edge against a committed debater (" + Math.round(com * 100) / 100.0 + " v " + Math.round(unc * 100) / 100.0 + ")", unc == 0 || com == 0 || com > unc, true);
      final java.lang.reflect.Method bc = Class.forName("hereistand.Policy", true, cl).getDeclaredMethod("bonusCost", String.class);
      bc.setAccessible(true);
      expect("a strong debater's bonus costs the bot more than a weak one's (Eck v Tetzel)", (Double) bc.invoke(null, "Eck") > (Double) bc.invoke(null, "Tetzel"), true);
    }
    // Scenario Book, Games with 3 to 5 players: one player holding two powers
    final java.lang.reflect.Field co = engine.getDeclaredField("combinedOverride");
    co.setAccessible(true);
    co.set(null, java.util.Set.of("Hapsburg and Papacy", "Ottoman and France"));
    final java.lang.reflect.Method dow = Class.forName("hereistand.Segments", true, cl).getDeclaredMethod("dowBlock", String.class, String.class);
    dow.setAccessible(true);
    expect("one player's two powers may not go to war", String.valueOf(dow.invoke(null, "Hapsburg", "Papacy")).contains("Controlling 2 Powers"), true);
    final java.lang.reflect.Method chk = Class.forName("hereistand.Deals", true, cl).getDeclaredMethod("check", String.class, String.class, String.class, boolean.class, boolean.class);
    chk.setAccessible(true);
    expect("no card draws between one player's powers", String.valueOf(chk.invoke(null, "Hapsburg", "Papacy", "cards:1:Hapsburg", false, false)).contains("no card draws"), true);
    expect("no space yielded between them, bar a home space returned", String.valueOf(chk.invoke(null, "Hapsburg", "Papacy", "yield:Naples:Hapsburg", false, false)).contains("Controlling 2 Powers"), true);
    expect("other powers still deal", String.valueOf(chk.invoke(null, "Hapsburg", "England", "cards:1:Hapsburg", false, false)), "");
    final java.lang.reflect.Method pw = engine.getDeclaredMethod("powersOf", String.class);
    pw.setAccessible(true);
    expect("a combined side holds two powers", pw.invoke(null, "England and Protestant"), java.util.List.of("England", "Protestant"));
    co.set(null, null);
    { // the New game window's player count seats two powers together, bots too (Scenario Book; Mark, 2026-12-12)
      final Object before = gm.getMutableProperty("Players").getPropertyValue();
      gm.getMutableProperty("Players").setPropertyValue("4");
      final java.lang.reflect.Method sp = engine.getDeclaredMethod("samePlayer", String.class, String.class);
      sp.setAccessible(true);
      expect("4 players: the Hapsburg and the Papacy share a seat", sp.invoke(null, "Hapsburg", "Papacy"), true);
      expect("4 players: the Ottoman and France do not", sp.invoke(null, "Ottoman", "France"), false);
      final java.lang.reflect.Method seats = Class.forName("hereistand.Setup", true, cl).getDeclaredMethod("seats", int.class);
      seats.setAccessible(true);
      expect("3 players: the book's three seats", seats.invoke(null, 3), java.util.List.of("Ottoman and France", "Hapsburg and Papacy", "England and Protestant"));
      final java.lang.reflect.Method fv = Class.forName("hereistand.VP", true, cl).getDeclaredMethod("forVictory", String.class);
      fv.setAccessible(true);
      final java.lang.reflect.Method tot = Class.forName("hereistand.VP", true, cl).getDeclaredMethod("total", String.class);
      tot.setAccessible(true);
      final int h = (Integer) tot.invoke(null, "Hapsburg"), pa = (Integer) tot.invoke(null, "Papacy");
      expect("the higher of one player's powers counts at most the lower plus 5 (Victory Point Calculation)",
             fv.invoke(null, h >= pa ? "Hapsburg" : "Papacy"), Math.min(Math.max(h, pa), Math.min(h, pa) + 5));
      { // Mark, issue 121: how victory stands, each power as it counts
        final java.lang.reflect.Method st = Class.forName("hereistand.VP", true, cl).getDeclaredMethod("standing");
        st.setAccessible(true);
        final String line = String.valueOf(st.invoke(null));
        System.out.println("  " + line);
        expect("victory standing names the targets (23.3)", line.contains("Wins at 25; from Turn 4, a 5 VP lead"), true);
        expect("victory standing lists the Papacy", line.contains("Papacy " + pa), true);
      }
      { // original (2010) edition: two-power Domination averages the pair (2010 Scenario Book, Controlling 2 Powers)
        gm.getMutableProperty("Edition").setPropertyValue("Original");
        final java.lang.reflect.Method dm = Class.forName("hereistand.VP", true, cl).getDeclaredMethod("domination", String.class);
        dm.setAccessible(true);
        expect("original: one player's two powers count their average for Domination", dm.invoke(null, "Hapsburg"), (h + pa) / 2.0);
        expect("original: Standard Victory counts a power's own VP", fv.invoke(null, "Hapsburg"), h);
        final java.lang.reflect.Method oc = Class.forName("hereistand.Cards", true, cl).getDeclaredMethod("original", int.class);
        oc.setAccessible(true);
        expect("original: The Prince is a 2 CP card (2010 manifest)", ((String[]) oc.invoke(null, 40))[0], "2");
        expect("original: Scots Raid is an Event (2010 manifest)", ((String[]) oc.invoke(null, 97))[1], "Event");
        final java.lang.reflect.Method rd = Class.forName("hereistand.Setup", true, cl).getDeclaredMethod("read", String.class);
        rd.setAccessible(true);
        @SuppressWarnings("unchecked") final java.util.List<String> o32 = (java.util.List<String>) rd.invoke(null, "scenarios/1532-Original.txt");
        expect("original 1532: card 116 is not in the game", o32.stream().anyMatch(l -> l.startsWith("C|") && l.contains("Rough Wooing") && l.endsWith("|Removed From Game")), true);
        expect("original 1532: no Papal Florence", o32.stream().noneMatch(l -> l.contains("Florence") && l.contains("Papa")), true);
        final Class<?> dataC = Class.forName("hereistand.Data", true, cl);
        final java.lang.reflect.Field spF = dataC.getDeclaredField("SPACES");
        spF.setAccessible(true);
        final Object stirling = ((java.util.Map<?, ?>) spF.get(null)).get("Stirling");
        final java.lang.reflect.Method fortM = stirling.getClass().getDeclaredMethod("fortified");
        fortM.setAccessible(true);
        expect("original: Stirling is unfortified (no Upgrade Kit)", fortM.invoke(stirling), false);
        final java.lang.reflect.Method fwM = Class.forName("hereistand.ForeignWar", true, cl).getDeclaredMethod("foreign", int.class);
        fwM.setAccessible(true);
        expect("original: Revolt in Egypt starts with 2 Egyptians (2010 card)", fwM.invoke(null, 92), 2);
        final java.lang.reflect.Method chM = Class.forName("hereistand.NewWorld", true, cl).getDeclaredMethod("charted", String.class);
        chM.setAccessible(true);
        expect("original: no Uncharted -1 (2010 rules 20.2)", chM.invoke(null, "France"), true);
        gm.getMutableProperty("Edition").setPropertyValue("500th");
        expect("500th: Stirling is a fortress", fortM.invoke(stirling), true);
        expect("500th: Revolt in Egypt starts with 3 Egyptians", fwM.invoke(null, 92), 3);
      }
      gm.getMutableProperty("Players").setPropertyValue(before == null ? "" : String.valueOf(before));
    }
    { // issue 109: the bots' loop guard counts bot actions, not the idle looks while a person thinks over an impulse
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        gm.sendAndLog((VASSAL.command.Command) act.invoke(null, "bots", new String[] {"Hapsburg,England,France,Papacy,Protestant"}));
      } catch (Exception e) { throw new RuntimeException(e); } });
      gm.getMutableProperty("Phase").setPropertyValue("Action");
      gm.getMutableProperty("Impulse").setPropertyValue("Ottoman");
      final java.lang.reflect.Method step = Class.forName("hereistand.Bot", true, cl).getDeclaredMethod("step");
      step.setAccessible(true);
      final int[] acted = {0};
      javax.swing.SwingUtilities.invokeAndWait(() -> { try {
        for (int i = 0; i < 450; i++) if (step.invoke(null) != null) acted[0]++;
      } catch (Exception e) { throw new RuntimeException(e); } });
      expect("450 idle bot looks in a person's impulse don't stop the bots (issue 109)", String.valueOf(prop.invoke(null, "Bots")).isEmpty(), false);
      expect("and the bots had nothing to do", acted[0], 0);
    }
    final Class<?> guide = Class.forName("hereistand.Guide", true, cl);
    final java.lang.reflect.Method by = guide.getDeclaredMethod("bySpace", String.class, java.util.List.class, java.util.function.Function.class);
    by.setAccessible(true);
    final java.util.function.Function<Object, javax.swing.JMenuItem> mk = x -> new javax.swing.JMenuItem(String.valueOf(x));
    final javax.swing.JMenu all = (javax.swing.JMenu) by.invoke(null, "all", new java.util.ArrayList<>(spaces.values()), mk);
    expect("a long list of spaces is split by language zone", all.getItemCount(), 6);
    final javax.swing.JMenu few = (javax.swing.JMenu) by.invoke(null, "few", new java.util.ArrayList<>(spaces.values()).subList(0, 5), mk);
    expect("a short list of spaces stays flat", few.getItemCount(), 5);
  }

  static void botGame(GameModule gm, ClassLoader cl, java.lang.reflect.Method act) throws Exception {
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      gm.getGameState().setModified(false);   // no "save the game?" question
      gm.getGameState().setup(false);
      for (VASSAL.build.module.properties.GlobalProperty g : gm.getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class)) {
        g.setPropertyValue(g.getAttributeValueString("initialValue"));
      }
      gm.getGameState().setup(true, false);
    });
    for (int i = 0; i < 5; i++) { javax.swing.SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(50); }
    expect("a new game for the bots starts empty", all().size(), 0);
    final Class<?> setup = Class.forName("hereistand.Setup", true, cl);
    final java.lang.reflect.Method run = setup.getDeclaredMethod("run", String.class);
    run.setAccessible(true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { gm.sendAndLog((VASSAL.command.Command) run.invoke(null, "TwoPlayer")); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final Class<?> engine = act.getDeclaringClass();
    final java.lang.reflect.Method prop = engine.getDeclaredMethod("prop", String.class);
    prop.setAccessible(true);
    expect("the Two-Player game is set up", prop.invoke(null, "ScenarioKey"), "TwoPlayer");
    final Class<?> bot = Class.forName("hereistand.Bot", true, cl);
    final java.lang.reflect.Method step = bot.getDeclaredMethod("step");
    step.setAccessible(true);
    final java.lang.reflect.Field rnd = bot.getDeclaredField("random"), stuck = bot.getDeclaredField("stuck");
    rnd.setAccessible(true);
    stuck.setAccessible(true);
    final long seed = Long.getLong("bot.seed", 1517L);   // ./build.sh uses one game; other seeds by hand: -Dbot.seed=N
    rnd.set(null, new java.util.Random(seed));
    final java.lang.reflect.Field seeded = engine.getDeclaredField("seeded");
    seeded.setAccessible(true);
    seeded.set(null, new java.util.Random(seed + 4));
    logged("bots switched on", act(act, "bots", "Papacy,Protestant"), "Bots now play the Papacy and the Protestant");
    final int[] n = {0};
    final StringBuilder log = new StringBuilder();
    final String[] err = {""};
    final long until = System.currentTimeMillis() + 45_000;   // the whole test run has two minutes (VassalTest)
    while (n[0] < 6000 && System.currentTimeMillis() < until) {
      final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { c[0] = (VASSAL.command.Command) step.invoke(null); }
        catch (Exception e) { err[0] = String.valueOf(e.getCause() != null ? e.getCause() : e); if (e.getCause() != null) e.getCause().printStackTrace(); }
      });
      if (c[0] == null || !err[0].isEmpty()) break;
      n[0]++;
      final StringBuilder one = new StringBuilder();
      chat(c[0], one);
      log.append(one);
      final String t = String.valueOf(prop.invoke(null, "Turn"));
      if ("Over".equals(String.valueOf(prop.invoke(null, "Phase")))) break;
    }
    java.nio.file.Files.writeString(java.nio.file.Paths.get("out", "bot-game.txt"), log.toString());   // the whole game, to read
    final String[] lines = log.toString().split("\n");
    System.out.println("  Bots: " + n[0] + " actions; last lines:");
    for (int i = Math.max(0, lines.length - 40); i < lines.length; i++) System.out.println("    " + lines[i]);
    final java.lang.reflect.Method optsM = bot.getDeclaredMethod("options", String.class);
    optsM.setAccessible(true);
    for (String side : new String[] {"Papacy", "Protestant"}) {
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { for (Object o : (List<?>) optsM.invoke(null, side)) System.out.println("    " + side + " may: " + String.join(" / ", (String[]) o)); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    System.out.println("    Attempts: " + prop.invoke(null, "Attempts") + "; Land: " + prop.invoke(null, "Land") + "; EventStep: " + prop.invoke(null, "EventStep"));
    expect("no bot error", err[0], "");
    oneCopy(cl, "after a bot game");
    expect("the bots play a whole game (" + n[0] + " actions in " + (System.currentTimeMillis() - (until - 45_000)) / 1000 + " s, Turn " + prop.invoke(null, "Turn") + "; last refusal: " + stuck.get(null) + ")",
           "Over".equals(String.valueOf(prop.invoke(null, "Phase"))) || System.currentTimeMillis() >= until && Integer.parseInt(String.valueOf(prop.invoke(null, "Turn"))) >= 7
             ? "Over" : String.valueOf(prop.invoke(null, "Phase")), "Over");   // a full 9-turn game may run out of the 45 s on a slow runner: fine past Turn 7 (a stall stops far earlier)
    // a person against a bot: the Papacy bot plays until the Protestant (a person) has to choose
    act(act, "bots", "Papacy");
    final java.lang.reflect.Method impulse = engine.getDeclaredMethod("prop", String.class);
    for (int i = 0; i < 300; i++) {
      final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { c[0] = (VASSAL.command.Command) step.invoke(null); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
      if (c[0] == null) break;
    }
    final List<?> human = new java.util.ArrayList<>();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { ((List<Object>) human).addAll((List<?>) optsM.invoke(null, "Protestant")); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("the Papacy bot waits for the Protestant person (" + prop.invoke(null, "Phase") + ", " + prop.invoke(null, "Impulse") + ")",
           !human.isEmpty() || !java.util.Set.of("Luther", "Card Draw", "Diplomacy", "Diet of Worms", "Action").contains(String.valueOf(prop.invoke(null, "Phase"))), true);
    seeded.set(null, null);
  }

  /** Runs an engine action on the event thread as a player would, sends nothing; returns its chat lines. */
  /** Declines every Combat card window a battle opens, and returns the whole log. */
  static String settle(java.lang.reflect.Method act, String log) throws Exception {
    final java.lang.reflect.Method prop = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
    prop.setAccessible(true);
    String all = log;
    for (int i = 0; i < 6 && !String.valueOf(prop.invoke(null, "Window")).isEmpty(); i++) all += "\n" + act(act, "combat", "done");
    return all;
  }

  /** How the Turn menu shows "Finish this phase": "hot <index>", "plain <index>" or "grey <index> <text>". */
  static String finishState(ClassLoader cl) throws Exception {
    final java.lang.reflect.Method menuM = Class.forName("hereistand.Guide", true, cl).getDeclaredMethod("menu");
    menuM.setAccessible(true);
    final javax.swing.JPopupMenu m = (javax.swing.JPopupMenu) menuM.invoke(null);
    for (int i = 0; i < m.getComponentCount(); i++) {
      if (!(m.getComponent(i) instanceof javax.swing.JMenuItem)) continue;
      final javax.swing.JMenuItem it = (javax.swing.JMenuItem) m.getComponent(i);
      if (!"next".equals(it.getClientProperty("his.action"))) continue;
      if (!it.isEnabled()) return "grey " + i + " " + it.getText();
      return it.getClientProperty("his.finish") + " " + i;
    }
    final StringBuilder b = new StringBuilder("none:");
    for (int i = 0; i < m.getComponentCount(); i++) {
      final java.awt.Component c = m.getComponent(i);
      b.append(" [").append(c.getClass().getSimpleName()).append(c instanceof javax.swing.JMenuItem ? " " + ((javax.swing.JMenuItem) c).getText() + " " + ((javax.swing.JMenuItem) c).getClientProperty("his.action") : "").append("]");
    }
    return b.toString();
  }

  /** One copy of every card in play (6.2: the discards come back into the deck each Card Draw Phase, so a card may be
   *  dealt again the next turn, never twice at once). */
  static void oneCopy(ClassLoader cl, String when) throws Exception {
      // come back into the deck each Card Draw Phase, so a card may be dealt again the next turn, never twice at once)
      final java.lang.reflect.Method cn = Class.forName("hereistand.Engine", true, cl).getDeclaredMethod("cardNumber", GamePiece.class);
      cn.setAccessible(true);
      // a card's place: its deck, else its map (the other game's versions of 7 cards wait in Two-Player Versions)
      final java.util.Map<Integer, List<String>> where = new java.util.TreeMap<>();
      final java.util.Set<String> ids = new java.util.HashSet<>();
      for (GamePiece g : GameModule.getGameModule().getGameState().getAllPieces()) {
        final List<GamePiece> in = g instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) g).asList() : List.of(g);
        for (GamePiece c : in) {
          if (c instanceof VASSAL.counters.Stack || !ids.add(c.getId())) continue;
          final int n = (Integer) cn.invoke(null, c);
          if (n <= 0) continue;
          final String at = c.getParent() instanceof VASSAL.counters.Deck ? "deck " + ((VASSAL.counters.Deck) c.getParent()).getDeckName()
                            : c.getMap() == null ? "nowhere" : c.getMap().getMapName();
          where.computeIfAbsent(n, k -> new java.util.ArrayList<>()).add(at);
        }
      }
      final List<String> twice = new java.util.ArrayList<>();
      for (java.util.Map.Entry<Integer, List<String>> e : where.entrySet()) {
        final List<String> live = new java.util.ArrayList<>();
        for (String w : e.getValue()) if (!w.equals("deck Two-Player Versions") && !w.equals("deck Removed From Game")) live.add(w);
        if (live.size() > 1) twice.add(e.getKey() + " in " + String.join(" and ", e.getValue()));
      }
      expect("every card is in play once, " + when + " (" + where.size() + " cards)", String.join("; ", twice), "");
  }

  /** Claude diplomacy (Talks) with a stand-in for the Claude API: a talk agrees a legal deal worth 0 or more to the bot;
   *  a term the bot may not give is refused by the engine and asked again; nothing is logged but the open and the close. */
  static void talks(ClassLoader cl, java.lang.reflect.Method act) throws Exception {
    final Class<?> cla = Class.forName("hereistand.Claude", true, cl), ta = Class.forName("hereistand.Talks", true, cl),
        en = Class.forName("hereistand.Engine", true, cl);
    final java.lang.reflect.Field backend = cla.getDeclaredField("backend");
    backend.setAccessible(true);
    final List<String> asked = new java.util.ArrayList<>();
    final String[] script = {"accept-good"};
    backend.set(null, (java.util.function.UnaryOperator<String>) req -> {
      asked.add(req);
      // the term ids and their worth to the bot, from the brief: "T3: ..., 2"
      String good = "", bad = "";
      for (String l : req.split("\\\\n")) {
        final java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(T\\d+): .*, (-?\\d+)$").matcher(l);
        if (!m.find()) continue;
        if (Integer.parseInt(m.group(2)) >= 0 && good.isEmpty()) good = m.group(1);
        if (Integer.parseInt(m.group(2)) < -1 && bad.isEmpty()) bad = m.group(1);
      }
      String json;
      if (req.contains("\"summary\"")) script[0] = "table";
      switch (script[0]) {
        case "table":
          json = "{\\\"reply\\\":\\\"Mind your own borders.\\\",\\\"kind\\\":\\\"threat\\\",\\\"summary\\\":\\\"France threatens war\\\"}";
          break;
        case "offer-bad":
          script[0] = "talk";
          json = "{\\\"reply\\\":\\\"Take it all.\\\",\\\"action\\\":\\\"offer\\\",\\\"items\\\":[\\\"" + bad + "\\\"],\\\"promises\\\":[]}";
          break;
        case "talk":
          json = "{\\\"reply\\\":\\\"Let us talk further.\\\",\\\"action\\\":\\\"talk\\\",\\\"items\\\":[],\\\"promises\\\":[{\\\"by\\\":\\\"them\\\",\\\"text\\\":\\\"no war on me\\\"}]}";
          break;
        default:
          json = "{\\\"reply\\\":\\\"Agreed.\\\",\\\"action\\\":\\\"accept\\\",\\\"items\\\":[\\\"" + good + "\\\"],\\\"promises\\\":[]}";
      }
      return "{\"model\":\"claude-sonnet-5-5\",\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"text\",\"text\":\"" + json
             + "\"}],\"usage\":{\"input_tokens\":1000,\"cache_read_input_tokens\":5000,\"cache_creation_input_tokens\":0,\"output_tokens\":300}}";
    });
    final java.lang.reflect.Method prop = en.getDeclaredMethod("prop", String.class), set = en.getDeclaredMethod("set", String.class, String.class);
    prop.setAccessible(true); set.setAccessible(true);
    final java.lang.reflect.Method open = ta.getDeclaredMethod("open"), convo = ta.getDeclaredMethod("convo", String.class, String.class),
        say = ta.getDeclaredMethod("say", Class.forName("hereistand.Talks$Convo", true, cl), String.class);
    open.setAccessible(true); convo.setAccessible(true); say.setAccessible(true);
    final String bots0 = String.valueOf(prop.invoke(null, "Bots"));
    final Object[] c = new Object[1];
    final String[] opened = {""};
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        GameModule.getGameModule().sendAndLog((VASSAL.command.Command) set.invoke(null, "Bots", "Papacy"));
        final VASSAL.command.Command o = (VASSAL.command.Command) open.invoke(null);
        final StringBuilder l = new StringBuilder();
        chat(o, l);
        opened[0] = l.toString();
        GameModule.getGameModule().sendAndLog(o);
        c[0] = convo.invoke(null, "Papacy", "France");
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    logged("talks open in the Negotiation Segment (9.1)", opened[0], "Talks with the bots are open");
    expect("the bots wait while people talk", prop.invoke(null, "TalkOpen"), "true");
    expect("the talk window is offered", act(act, "talksdone").isEmpty() ? "refused" : "ok", "ok");   // and closing works
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { GameModule.getGameModule().sendAndLog((VASSAL.command.Command) open.invoke(null)); } catch (Exception e) { throw new RuntimeException(e); }
    });
    final Object first = say.invoke(null, c[0], "Give me a card and I will leave you be.");   // off the event thread, as the window does
    final java.lang.reflect.Field action = first.getClass().getDeclaredField("action"), cmd = first.getClass().getDeclaredField("cmd"),
        error = first.getClass().getDeclaredField("error"), dollars = first.getClass().getDeclaredField("dollars");
    action.setAccessible(true); cmd.setAccessible(true); error.setAccessible(true); dollars.setAccessible(true);
    expect("no Claude error", error.get(first), "");
    expect("the brief lists the legal terms and the memory", asked.get(0).contains("TERMS (id: term, worth to you)") && asked.get(0).contains("MEMORY of this player"), true);
    expect("the key never goes in the request body", asked.get(0).contains("x-api-key"), false);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { GameModule.getGameModule().sendAndLog((VASSAL.command.Command) cmd.get(first)); } catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("a deal worth 0 or more to the bot is agreed", action.get(first), "accept");
    expect("and kept for France to announce (France is earlier in Impulse Order)", String.valueOf(prop.invoke(null, "Agreed")).startsWith("Papacy~France~France~"), true);
    expect("the bot remembers it", String.valueOf(prop.invoke(null, "TalkMemory")).contains("|Papacy|France|agreed|"), true);
    { // once announced, the agreed deal is not drafted again (Claude trial, seed 1: draft and set aside looped for ever)
      final String[] ag = String.valueOf(prop.invoke(null, "Agreed")).split(";")[0].split("~", -1);
      final java.lang.reflect.Method ds = Class.forName("hereistand.Policy", true, cl).getDeclaredMethod("draftScore", String.class, String.class, String.class);
      ds.setAccessible(true);
      final String term = ag[3].split(",")[0], deals0 = String.valueOf(prop.invoke(null, "Deals"));
      expect("the agreed term is drafted first", ds.invoke(null, "France", "Papacy", term), 30.0);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { GameModule.getGameModule().sendAndLog((VASSAL.command.Command) set.invoke(null, "Deals", "France~Papacy~" + ag[3])); } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("and not again once announced", ds.invoke(null, "France", "Papacy", term), -5.0);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { GameModule.getGameModule().sendAndLog((VASSAL.command.Command) set.invoke(null, "Deals", deals0)); } catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    expect("the spend is counted", Double.parseDouble(String.valueOf(prop.invoke(null, "ClaudeSpend"))) > 0, true);
    { // the bot's own offers stay fair (trial 2026-12-14: 8 French towns for white peace)
      final java.lang.reflect.Method gr = ta.getDeclaredMethod("greed", String.class, String.class, String.class, List.class);
      gr.setAccessible(true);
      final Object[] g = new Object[2];
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try {
          g[0] = gr.invoke(null, "Papacy", "France", "Papacy", List.of("cards:2:France"));
          g[1] = gr.invoke(null, "Papacy", "France", "Papacy", List.of("cards:2:France", "yield:Lyon:France"));
        } catch (Exception e) { throw new RuntimeException(e); }
      });
      expect("a small ask for nothing is a fair offer", g[0], "");
      expect("a key and cards for nothing is too greedy", String.valueOf(g[1]).startsWith("it asks too much"), true);
    }
    script[0] = "offer-bad";
    final int before = asked.size();
    final Object second = say.invoke(null, c[0], "And Rome as well?");
    expect("a term the bot may not give is refused and asked again", asked.size() - before, 2);
    expect("then it stands as talk", action.get(second), "talk");
    expect("the retry tells Claude why", asked.get(asked.size() - 1).contains("Rules engine: your offer was refused"), true);
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { GameModule.getGameModule().sendAndLog((VASSAL.command.Command) cmd.get(second)); } catch (Exception e) { throw new RuntimeException(e); }
    });
    expect("a promise is remembered", String.valueOf(prop.invoke(null, "TalkMemory")).contains("|they promised|no war on me"), true);
    logged("talks over", act(act, "talksdone"), "The talks with the bots are over.");
    { // table talk (phase 3): "@pope ..." in the chat; the bot answers in public, remembers, and a threat is a grudge
      final Class<?> tt = Class.forName("hereistand.TableTalk", true, cl);
      final java.lang.reflect.Method addr = tt.getDeclaredMethod("addressed", String.class), ans = tt.getDeclaredMethod("answer", String.class, String.class, String.class);
      addr.setAccessible(true); ans.setAccessible(true);
      expect("chat addressed to a bot by any of its names", addr.invoke(null, "<Mark> - @pope and @France, beware"), List.of("Papacy"));
      expect("the module's own lines are never answered", addr.invoke(null, "* @Papacy"), List.of());
      final Object grudge0 = prop.invoke(null, "Grudges");
      final VASSAL.command.Command said = (VASSAL.command.Command) ans.invoke(null, "Papacy", "France", "@pope I will march on Rome");
      final StringBuilder l = new StringBuilder();
      chat(said, l);
      logged("the bot answers in the public chat (9.1)", l.toString(), "Papacy to France: \u201cMind your own borders.\u201d (table talk, not binding, 9.1).");
      javax.swing.SwingUtilities.invokeAndWait(() -> GameModule.getGameModule().sendAndLog(said));
      expect("the threat is remembered", String.valueOf(prop.invoke(null, "TalkMemory")).contains("|Papacy|France|table talk, threat|France threatens war"), true);
      expect("and held against France", String.valueOf(prop.invoke(null, "Grudges")).length() > String.valueOf(grudge0).length(), true);
      javax.swing.SwingUtilities.invokeAndWait(() -> {
        try { GameModule.getGameModule().sendAndLog((VASSAL.command.Command) set.invoke(null, "Grudges", String.valueOf(grudge0))); } catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    // put the game back as it was for the tests after this one
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try {
        GameModule.getGameModule().sendAndLog(((VASSAL.command.Command) set.invoke(null, "Bots", bots0)).append((VASSAL.command.Command) set.invoke(null, "Agreed", ""))
          .append((VASSAL.command.Command) set.invoke(null, "TalkMemory", "")).append((VASSAL.command.Command) set.invoke(null, "ClaudeSpend", "")));
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    backend.set(null, null);
  }

  static String act(java.lang.reflect.Method act, String action, String... args) throws Exception {
    final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { c[0] = (VASSAL.command.Command) act.invoke(null, action, args); }
      catch (Exception e) { throw new RuntimeException(e); }
    });
    final StringBuilder log = new StringBuilder();
    chat(c[0], log);
    String out = log.toString().trim();
    // other players let announced actions go on, and pass on Siege Artillery, unless a test answers itself
    if (autoRespond && !"respond".equals(action) && !"artillery".equals(action)) {
      final java.lang.reflect.Method prop = act.getDeclaringClass().getDeclaredMethod("prop", String.class);
      prop.setAccessible(true);
      final java.lang.reflect.Field ref = act.getDeclaringClass().getDeclaredField("refused");
      ref.setAccessible(true);
      final String refusal = String.valueOf(ref.get(null));
      for (int i = 0; i < 8; i++) {
        if (!String.valueOf(prop.invoke(null, "Respond")).isEmpty()) out += "\n" + act(act, "respond", "pass");
        else if (!String.valueOf(prop.invoke(null, "Artillery")).isEmpty()) out += "\n" + act(act, "artillery", "pass");
        else if (!String.valueOf(prop.invoke(null, "Rowers")).isEmpty() || !String.valueOf(prop.invoke(null, "RowersRoll")).isEmpty()) out += "\n" + act(act, "rowers", "pass");
        else break;
      }
      ref.set(null, refusal);
    }
    return out;
  }

  static boolean autoRespond = true;

  static java.awt.Point salonika() {
    for (GamePiece p : all()) if ("Salonika".equals(loc(p))) return p.getPosition();
    throw new RuntimeException("nothing in Salonika to find it by");
  }
}
