// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

/** Tools > Claude diplomacy…: the player's own key, model and cap, kept on this computer only (Claude). */
final class ClaudeSettings {
  private ClaudeSettings() { }

  static void install() {
    if (GameModule.getGameModule() == null || GameModule.getGameModule().isEditorOpen()) return;
    SwingUtilities.invokeLater(() -> vbase.ui.ToolsMenu.add(List.of(item())));
  }

  static JMenuItem item() {
    final JMenuItem it = new JMenuItem("Claude diplomacy…");
    it.setToolTipText("Talk with the bot powers in plain English, with your own Claude API key (optional).");
    it.addActionListener(e -> show());
    return it;
  }

  static void show() {
    final JCheckBox on = new JCheckBox("Bots negotiate with Claude", Claude.enabled());
    final JPasswordField key = new JPasswordField(Claude.key(), 28);
    final JComboBox<String> model = new JComboBox<>(Claude.MODELS.keySet().toArray(new String[0]));
    model.setSelectedItem(Claude.model());
    model.setRenderer(new javax.swing.DefaultListCellRenderer() {
      @Override public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> l, Object v, int i, boolean s, boolean f) {
        return super.getListCellRendererComponent(l, Claude.MODEL_NAMES.getOrDefault(String.valueOf(v), String.valueOf(v)), i, s, f);
      }
    });
    final JSpinner cap = new JSpinner(new SpinnerNumberModel(Claude.cap(), 0.5, 100.0, 0.5));
    final JPanel p = new JPanel(new GridBagLayout());
    final GridBagConstraints g = new GridBagConstraints();
    g.insets = new Insets(4, 4, 4, 4);
    g.anchor = GridBagConstraints.WEST;
    g.gridx = 0; g.gridy = 0; g.gridwidth = 2;
    p.add(new JLabel("<html><body style='width:380px'>In the Negotiation Segment you talk privately with each bot power;"
      + " it bargains in character, and the rules engine checks every deal. Your key pays for it (about $1.50 a game with"
      + " Sonnet). The key stays on this computer: never in a save, log or report. Your words to the bots go to Anthropic's"
      + " Claude API. Without a key the bots use their own diplomacy.</body></html>"), g);
    g.gridy++; p.add(on, g);
    g.gridwidth = 1;
    g.gridy++; p.add(new JLabel("Claude API key"), g); g.gridx = 1; p.add(key, g);
    g.gridx = 0; g.gridy++; p.add(new JLabel("Model"), g); g.gridx = 1; p.add(model, g);
    g.gridx = 0; g.gridy++; p.add(new JLabel("Most a game may spend ($)"), g); g.gridx = 1; p.add(cap, g);
    final int r = JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(), p, "Claude diplomacy",
      JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (r != JOptionPane.OK_OPTION) return;
    Claude.setKey(new String(key.getPassword()));
    Claude.setModel(String.valueOf(model.getSelectedItem()));
    Claude.setCap(((Number) cap.getValue()).doubleValue());
    Claude.setEnabled(on.isSelected());
    if (on.isSelected() && Claude.key().isEmpty()) {
      JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), "Add a Claude API key (from the Claude Console) to turn it on.");
    }
    Guide.refresh();
  }
}
