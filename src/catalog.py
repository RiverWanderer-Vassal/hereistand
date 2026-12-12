# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""Every playing piece of Here I Stand: name, pictures, owner and where it lives in the palette (game file).

Names follow the rule book and the counters (rule 5: leaders, land and naval units; 2.4 control markers;
18 debaters and reformers; 20 explorers and conquistadors). The pictures are the community module's (assets/).
The scenario set-ups (src/data/scenarios.json) name these pieces.
"""

MAJORS = ['Ottoman', 'Hapsburg', 'England', 'France', 'Papacy', 'Protestant']
MINORS = ['Genoa', 'Hungary', 'Scotland', 'Venice']
POWERS = MAJORS + MINORS + ['Independent']

# picture prefixes for each power's units
UNIT_PIC = {'Ottoman': 'Ottoman', 'Hapsburg': 'Hapsburg', 'England': 'England', 'France': 'French',
            'Papacy': 'Papacy', 'Protestant': 'Protestant', 'Genoa': 'Genoa', 'Hungary': 'Hungary',
            'Scotland': 'Scottish', 'Venice': 'Venice', 'Independent': 'Independent'}
SQUADRON_PIC = {'Ottoman': 'Ottoman_squadron', 'Hapsburg': 'Hapsburg_squadron', 'England': 'English_squadron',
                'France': 'French_squadron', 'Papacy': 'Papacy_squadron', 'Genoa': 'Genoa_squadron',
                'Scotland': 'Scottish_squadron', 'Venice': 'Venice_squadron'}
# denominations with a picture (5.2: "Not all denominations are available for every power")
REGULARS = {'Ottoman': [1, 2, 4, 6], 'Hapsburg': [1, 2, 4, 6], 'England': [1, 2, 4, 6], 'France': [1, 2, 4, 6],
            'Papacy': [1, 2, 4], 'Protestant': [1, 2, 4], 'Genoa': [1, 2], 'Hungary': [1, 2, 4],
            'Scotland': [1, 2], 'Venice': [1, 2], 'Independent': [1, 2]}
MERCS = {'Hapsburg': [1, 2, 4, 6], 'England': [1, 2, 4, 6], 'France': [1, 2, 4, 6], 'Papacy': [1, 2, 4],
         'Protestant': [1, 2, 4]}
CAVALRY = {'Ottoman': [1, 2, 4, 6]}

# leaders (5.1): picture, power, army or naval
LEADERS = [
    ('Suleiman', 'Suleiman', 'Ottoman', 'army'), ('Ibrahim Pasha', 'Ibrahim', 'Ottoman', 'army'),
    ('Barbarossa', 'Barbarossa', 'Ottoman', 'naval'), ('Dragut', 'Dragut', 'Ottoman', 'naval'),
    ('Charles V', 'Charles_V', 'Hapsburg', 'army'), ('Duke of Alva', 'Duke_of_Alva', 'Hapsburg', 'army'),
    ('Ferdinand', 'Ferdinand', 'Hapsburg', 'army'), ('Andrea Doria', 'Andrea_Doria', 'Genoa', 'naval'),
    ('Henry VIII', 'Henry_VIII', 'England', 'army'), ('Charles Brandon', 'Brandon', 'England', 'army'),
    ('Dudley', 'Dudley', 'England', 'army'),
    ('Francis I', 'Francis_I', 'France', 'army'), ('Montmorency', 'Montmorency', 'France', 'army'),
    ('Henry II', 'Henry_II', 'France', 'army'),
    ('John Frederick', 'John_Frederick', 'Protestant', 'army'), ('Philip of Hesse', 'Philip_Hesse', 'Protestant', 'army'),
    ('Maurice of Saxony (Protestant)', 'Maurice_Protestant', 'Protestant', 'army'),
    ('Maurice of Saxony (Hapsburg)', 'Maurice_Hapsburg', 'Hapsburg', 'army'),
    ('Renegade leader', 'Renegade', 'Independent', 'army'),
]
KNIGHTS = ('Knights of St. John', 'Knights_St_John')

# debaters (18.2; PAC-3): the back is the committed side
DEBATERS = {
    'Papacy': ['Aleander', 'Cajetan', 'Campeggio', 'Canisius', 'Caraffa', 'Contarini', 'Eck', 'Faber', 'Gardiner',
               'Loyola', 'Pole', 'Tetzel'],
    'Protestant': ['Bucer', 'Bullinger', 'Calvin', 'Carlstadt', 'Cop', 'Coverdale', 'Cranmer', 'Farel', 'Knox',
                   'Latimer', 'Luther', 'Melanchthon', 'Oekolampadius', 'Olivetan', 'Tyndale', 'Wishart', 'Zwingli'],
}
REFORMERS = ['Luther', 'Zwingli', 'Calvin', 'Cranmer']

# explorers and conquistadors (20.2, 20.3), colonies (20.1)
EXPLORERS = {
    'Hapsburg': ['Cabot_Hapsburg', 'Magellan', 'Orellana', 'De_Vaca', 'Leon', 'Narvaez'],
    'England': ['Cabot_English', 'Willoughby', 'Rut', 'Chancellor'],
    'France': ['Cabot_French', 'Cartier', 'Roberval', 'Verrazano'],
}
CONQUISTADORS = {'Hapsburg': ['Cordova', 'Coronado', 'DeSoto', 'Montejo', 'Pizarro', 'Cortez']}
COLONIES = {'Hapsburg': ['Hispaniola', 'Cuba', 'PuertoRico'], 'England': ['Roanoke', 'Jamestown'],
            'France': ['Charlesbourg', 'Montreal']}

WIVES = ['CatherineAragon', 'AnneBoleyn', 'JaneSeymour', 'AnneCleves', 'KathrynHoward', 'KatherineParr']

# markers: picture -> name (rule 2.4, 4, 9, 18-21 and the displays)
MARKERS = {
    'Turn': 'Turn marker', 'AtWar': 'At War', 'Allied': 'Allied', 'Unrest': 'Unrest', 'Excommunicated': 'Excommunicated',
    'Fortress': 'Fortress', 'Jesuit_Univ': 'Jesuit University', 'PirateHaven': 'Pirate Haven', 'Piracy': 'Piracy',
    '-1Card': '-1 Card', 'Renegade': 'Renegade', 'HenryMaritalStatus': "Henry's Marital Status",
    'ProtestantSpaces': 'Protestant Spaces', 'EnglishHomeSpaces': 'English Home Spaces',
    'PiracyVP': 'Piracy VP', 'ChateauxVP': 'Chateaux VP', 'StPetersCP': "St. Peter's CP", 'StPetersVP': "St. Peter's VP",
    'AugsburgConfession': 'Augsburg Confession active', 'PrintingPress': 'Printing Press active',
    'WartburgPlayed': 'Wartburg played', 'ThomasMore': 'Thomas More', 'Copernicus': 'Copernicus 2 VP',
    'Copernicus1VP': 'Copernicus 1 VP', 'Edward': 'Edward VI', 'Elizabeth': 'Elizabeth I', 'Servetus': 'Servetus',
    'Gonzaga': 'Julia Gonzaga', 'MasterOfItaly1VP': 'Master of Italy 1 VP', 'MasterOfItaly2VP': 'Master of Italy 2 VP',
    'WarWinner1VP': 'War Winner 1 VP', 'WarWinner2VP': 'War Winner 2 VP',
    'PhonyScotland-1VP': 'Scotland phony war -1 VP', 'PhonyVenice-1VP': 'Venice phony war -1 VP',
    'NewTestament_English': 'English New Testament', 'NewTestament_French': 'French New Testament',
    'NewTestament_German': 'German New Testament', 'BibleEnglish': 'English Bible', 'BibleFrench': 'French Bible',
    'BibleGerman': 'German Bible', 'BibleEnglish1VP': 'English Bible complete', 'BibleFrench1VP': 'French Bible complete',
    'BibleGerman1VP': 'German Bible complete',
    'Hapsburg_Conquest': 'Hapsburg Conquest Underway', 'Hapsburg_Exploration': 'Hapsburg Exploration Underway',
    'French_Exploration': 'French Exploration Underway', 'English_Exploration': 'English Exploration Underway',
    'English_Conquest': 'English Conquest Underway', 'French_Conquest': 'French Conquest Underway',
    'Mercator': "Mercator's Map", 'Galleons': 'Galleons', 'Smallpox': 'Smallpox', 'Plantations': 'Plantations',
    'Potosi': 'Potosi Silver Mines', 'ColonialGovernor': 'Colonial Governor',
    'Raider_English': 'English raider', 'Raider_French': 'French raider', 'Raider_Protestant': 'Protestant raider',
    'MississippiRiver1VP': 'Mississippi River 1 VP', 'Aztecs2VP': 'Aztecs 2 VP', 'Maya1VP': 'Maya 1 VP',
    'AmazonRiver2VP': 'Amazon River 2 VP', 'Inca2VP': 'Inca 2 VP', 'Circumnavigation3VP': 'Circumnavigation 3 VP',
    'PacificStrait1VP': 'Pacific Strait 1 VP', 'GreatLakes1VP': 'Great Lakes 1 VP',
    'StLawrenceRiver1VP': 'St. Lawrence River 1 VP',
}
FLIPS = {   # markers with two sides: picture -> (back picture, front level, back level)
    'Hapsburg_Exploration': ('Hapsburg_ExplorationCharted', '-1: Uncharted', '0: Charts Available'),
    'French_Exploration': ('French_ExplorationCharted', '-1: Uncharted', '0: Charts Available'),
    'English_Exploration': ('English_ExplorationCharted', '-1: Uncharted', '0: Charts Available'),
    'ColonialGovernor': ('NativeUprising', 'Colonial Governor', 'Native Uprising'),
}
LOANED = {p: f'Loaned_{p}' for p in ['Ottoman', 'Hapsburg', 'England', 'France', 'Papacy']}
CONTROL = {   # control markers (2.4): hex (catholic/protestant sides) and square (key)
    'Ottoman': ('Ottoman_hex', 'Ottoman_hex_back', 'Ottoman_key', 'Ottoman_key_back'),
    'Hapsburg': ('Hapsburg_hex', 'Hapsburg_hex_back', 'Hapsburg_key', 'Hapsburg_key_back'),
    'England': ('England_hex', 'England_hex_back', 'England_key', 'England_key_back'),
    'France': ('France_hex', 'France_hex_back', 'France_key', 'France_key_back'),
    'Papacy': ('Papacy_hex', 'Papacy_hex_back', 'Papacy_key', 'Papacy_key_back'),
    'Protestant': ('Protestant_hex', 'Protestant_hex_back', None, None),
    'Independent': ('Independent_hex', 'Independent_hex_back', 'Independent_key', 'Independent_key_back'),
}


def nice(pic):
    """A readable name from a picture name: Duke_of_Alva -> Duke of Alva, DeSoto -> De Soto."""
    import re
    s = pic.replace('_', ' ')
    s = re.sub(r'(?<=[a-z])(?=[A-Z])', ' ', s)
    return {'Cabot Hapsburg': 'Cabot (Hapsburg)', 'Cabot English': 'Cabot (English)', 'Cabot French': 'Cabot (French)',
            'Puerto Rico': 'Puerto Rico', 'De Vaca': 'de Vaca', 'Leon': 'de León', 'Cortez': 'Cortés',
            'Cordova': 'Córdoba (conquistador)'}.get(s, s)


def pieces():
    """[{name, pics, levels, power, group, kind}] for every piece in the palette."""
    out = []

    def add(name, pics, power, group, kind, levels=None):
        out.append({'name': name, 'pics': [p + '.svg' for p in pics], 'levels': levels or [''] * len(pics),
                    'power': power, 'group': group, 'kind': kind})

    for pw in POWERS:
        for d in REGULARS.get(pw, []):
            add(f'{pw} regular ({d})', [f'{UNIT_PIC[pw]}Reg-{d}'], pw, pw, 'land')
        for d in MERCS.get(pw, []):
            add(f'{pw} mercenary ({d})', [f'{UNIT_PIC[pw]}Merc-{d}'], pw, pw, 'land')
        for d in CAVALRY.get(pw, []):
            add(f'{pw} cavalry ({d})', [f'OttomanCav-{d}'], pw, pw, 'land')
        if pw in SQUADRON_PIC:
            add(f'{pw} squadron', [SQUADRON_PIC[pw]], pw, pw, 'naval')
        if pw == 'Ottoman':
            add('Ottoman corsair', ['Ottoman_corsair'], pw, pw, 'naval')
        if pw in CONTROL:
            hx, hb, ky, kb = CONTROL[pw]
            add(f'{pw} control', [hx, hb], pw, pw, 'control', ['', ' (Protestant)'])
            if ky:
                add(f'{pw} key control', [ky, kb], pw, pw, 'control', ['', ' (Protestant)'])
        if pw in LOANED:
            add(f'{pw} Loaned', [LOANED[pw]], pw, pw, 'marker')
        add(f'{pw} VP', [f'VP_{pw}'], pw, pw, 'marker') if pw in MAJORS else None
    for name, pic, pw, kind in LEADERS:
        add(name, [pic], pw, pw if pw in POWERS else 'Independent', 'leader-' + kind)
    add(KNIGHTS[0], [KNIGHTS[1]], 'Independent', 'Independent', 'land')
    for pw, names in DEBATERS.items():
        for n in names:
            add(f'{n} (debater)', [f'{n}Debater', f'{n}Debater_back'], pw, 'Religion', 'debater', ['', ' (committed)'])
    for n in REFORMERS:
        add(f'{n} (reformer)', [f'{n}Reformer'], 'Protestant', 'Religion', 'reformer')
    for pw, names in EXPLORERS.items():
        for n in names:
            add(nice(n), [n], pw, 'New World', 'explorer')
    for pw, names in CONQUISTADORS.items():
        for n in names:
            add(nice(n), [n], pw, 'New World', 'conquistador')
    for pw, names in COLONIES.items():
        for n in names:
            add(nice(n), [n], pw, 'New World', 'colony')
    for w in WIVES:
        add(nice(w), [w, w + '_back'], 'England', 'England', 'wife', ['', ' (died or divorced)'])
    for pic, name in MARKERS.items():
        grp = 'New World' if pic in ('Hapsburg_Conquest', 'Hapsburg_Exploration', 'French_Exploration',
                                     'English_Exploration', 'English_Conquest', 'French_Conquest', 'Mercator',
                                     'Galleons', 'Smallpox', 'Plantations', 'Potosi', 'ColonialGovernor',
                                     'Raider_English', 'Raider_French', 'Raider_Protestant') or pic.endswith('VP') and any(
            k in pic for k in ('River', 'Aztec', 'Maya', 'Inca', 'Circum', 'Pacific', 'Lakes')) else 'Markers'
        if pic in FLIPS:
            back, l1, l2 = FLIPS[pic]
            add(name, [pic, back], '', grp, 'marker', [f' ({l1})', f' ({l2})'])
        else:
            add(name, [pic], '', grp, 'marker')
    return out
