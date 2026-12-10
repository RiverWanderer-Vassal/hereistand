// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;

/**
 * The Vassal Plus icon (art/vassal-plus) for the helper's menu bar mark, at 22 and 44 pixels (1x and 2x Retina),
 * the menu bar's full height (Mark, 9 Dec 2026: "slightly larger", like the other menu bar icons), scaled from
 * art/vassal-plus/png/vassal-plus-1024.png, its empty margin trimmed, with a Lanczos filter. Kept in the class, not as a resource
 * file, so the helper's jar is the package's classes alone ({@link Install#CLASSES}) however a core copies it.
 */
final class Icon {
  private Icon() { }

  static final String P22 = ""
    + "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";

  static final String P44 = ""
    + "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";

  /** The icon at 22 (scale 1) or 44 (scale 2) pixels; null if it cannot be read. */
  static BufferedImage vassalPlus(int scale) {
    try {
      return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(scale >= 2 ? P44 : P22)));
    } catch (IOException | RuntimeException x) {
      return null;
    }
  }
}
