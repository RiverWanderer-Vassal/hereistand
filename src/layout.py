# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""Sizes, places and names shared by art.py and build.py (game file)."""

ABOUT_IMAGE = 'HIS_cover_500th.jpg'   # Mark's 500th box cover (2026-12-13), the start screen and About
MAP_IMAGE = 'HereIStandMap.jpg'           # 5100 x 3300, the 500th Anniversary map
POWER_CARDS_IMAGE = 'referencetotal.jpg'  # the six power cards on one sheet, 3825 x 1650
RELIGION_IMAGE = 'religious.jpg'          # the Religious Struggle card, 1100 x 1424
CARDS_TABLE = 'cards_table.png'           # drawn by art.py: the decks and discard piles
CARD_W, CARD_H = 378, 530

# the card table: (deck name, x, y) of each pile's centre, and its label
CARDS_TABLE_W, CARDS_TABLE_H = 2000, 1500
PILES = [
    ('Main Deck', 260, 400, 'Main deck (face down)'),
    ('Discard Pile', 700, 400, 'Discards (face up)'),
    ('Cards Not Yet In Play', 1140, 400, 'Cards that enter on a later turn (6.2)'),
    ('Removed From Game', 1580, 400, 'Removed from the game'),
    ('Diplomatic Deck', 260, 1100, 'Two-Player Diplomatic deck'),
    ('Diplomatic Discards', 700, 1100, 'Diplomatic discards'),
    ('Diplomatic Cards Not Yet In Play', 1140, 1100, 'Diplomatic cards: first turn after Schmalkaldic League'),
    ('Two-Player Versions', 1580, 1100, 'Two-Player versions of cards 5, 13, 60, 63, 70, 71, 95'),
]

# the Turn Track on the map: centre of each turn's number box
# the zone covers the numbered row too (the community module's starts below it)
TURN_TRACK = '3794,2965;4997,2965;4997,3207;3794,3207'
TURN_BOXES = [(f'Turn {i + 1}', x, 3005) for i, x in enumerate((3865, 3997, 4130, 4264, 4397, 4530, 4663, 4796, 4932))]
ICONS = {'icon_d6.png': 'die', 'icon_notes.png': 'notes', 'icon_turn.png': 'turn', 'icon_powercards.png': 'powercards',
         'icon_religion.png': 'religion', 'icon_pool.png': 'pool', 'icon_deck.png': 'deck', 'icon_pieces.png': 'pieces',
         'icon_charts.png': 'charts', 'icon_vp.png': 'vp'}
# a point in open water for each of the 14 sea zones (rule 2.5), near its label: the whole-map grid snaps a piece
# dropped in a sea to the nearest named place, so the log names the sea zone
SEA_POINTS = {
    'North Sea': (2190, 330), 'Baltic Sea': (3144, 210), 'Irish Sea': (1290, 765), 'English Channel': (1693, 1095),
    'Bay of Biscay': (1426, 1546), 'Atlantic Ocean': (1056, 2472), 'Gulf of Lyon': (2595, 2100),
    'Barbary Coast': (2455, 2624), 'Tyrrhenian Sea': (3258, 2320), 'Ionian Sea': (3796, 2634),
    'Aegean Sea': (4496, 2437), 'North African Coast': (3960, 2895), 'Adriatic Sea': (3600, 1980),
    'Black Sea': (4980, 1860),
}
