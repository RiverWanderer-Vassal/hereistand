# Here I Stand: rights and release checklist

| Item | Answer |
|---|---|
| Game, designer, publisher, year | Here I Stand, 500th Anniversary Edition; Ed Beach; GMT Games; 2017 (rules and scenario book 2023 printing) |
| In print? | Yes (2nd printing of the 500th Anniversary Edition) |
| Publisher's Vassal policy (link) | GMT Games Fan Creation Policy, https://www.gmtgames.com/t-licensing.aspx (read 2026-12-12): Vassal modules allowed without approval, free, with GMT's notice; the notice is in the About box, module/LICENSE.txt, README and LICENSE |
| Permission for a public module (who, when, link to the email) | Standard GMT Vassal approval/licence, assumed on Mark's ruling (2026-12-08); nothing to wait for |
| Art used, and its source | Map, counters and cards from the community module Here I Stand 500th v3.5.0 (Vassal Library; no licence file; its notes give the maintainer's contact). Used under the assumed GMT Vassal approval (Mark, 2026-12-08) |
| Rules PDF in the module? (only with permission) | Yes: rules, scenario book and player aids, under the same approval |
| Where GMT's material is kept | Private repo RiverWanderer-Vassal/art-gmt (`here-i-stand/art`), never in this public code repo (Mark, 2026-12-10). Code: shared Vassal code (core-files.txt) LGPL 2.1; the game's own code under the Fan Module Source Licence 1.0 from v0.3.129 (Mark, 2026-12-12; `LICENSE`) |
| Sounds, fonts, icons: sources and licences | (also in module/CREDITS.txt) |

## Before a public release
- [x] Permission in hand (or the publisher's published policy covers it), quoted above
- [ ] `module/LICENSE.txt` and `module/CREDITS.txt` complete; "unofficial, not endorsed by" line present
- [ ] No rules PDF or scans shipped without permission
- [ ] `./build.sh` passes; played by hand in Vassal 3.8.0 and the newest 3.8.x, including online
- [ ] Game Library page text from `module/DESCRIPTION.md`
