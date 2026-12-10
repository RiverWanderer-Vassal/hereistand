#!/usr/bin/env python3
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
"""Registers this module with the report service and the public issues repo (docs/core-rules.md, "Reporting").

  tools/register-reports.py <fairplay-service clone> <vassal-module-issues clone>
  tools/register-reports.py --print        only show what it would add

Reads "report" in module.json: {"id": "Waterloo200", "vendor": "...", "designer": "...", "series": "...", "blurb": "..."}
(vendor, designer, series and blurb, the README's words after the name, optional; id defaults to the name without spaces). Adds, where missing:
  fairplay-service  src/reports.js   the MODULES line (id, labels, name)
                    wrangler.jsonc   the id in the MODULES variable (the modules the service accepts)
  vassal-module-issues  .github/workflows/labels.yml       the labels, and tagging old issues
                        .github/workflows/categories.yml   the names that give the categories
                        README.md                          the module in the list
Run it once per module, then open a pull request in each repo; Mark deploys the service
(npm run deploy in his fairplay-service clone). Changes nothing that is already there.
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
m = json.load(open(os.path.join(ROOT, 'module.json')))
r = m.get('report') or {}
name, short = m['name'], m.get('short', '')
rid = r.get('id') or re.sub(r'[^A-Za-z0-9]', '', name)
labels = ['mod: ' + name] + [f'{k}: {r[k]}' for k in ('vendor', 'designer', 'series') if r.get(k)]
js = lambda xs: ', '.join(json.dumps(x, ensure_ascii=False) for x in xs)

service_line = f'  {rid}: {{ labels: [{js(labels)}], name: {json.dumps(name, ensure_ascii=False)} }},\n'
cat_line = f'              [[{js([n for n in (name, short) if n])}], [{js(labels)}]],\n'
desc = {'mod': 'Module: ' + name, 'vendor': 'Game published by ', 'designer': 'Game designed by ', 'series': 'Game in the '}
label_lines = [f'          gh label create "mod: {name}" --color "455a64" --description "Module: {name}" --force\n']
for k in ('vendor', 'designer', 'series'):
    if r.get(k):
        d = {'vendor': f'Game published by {r[k]}', 'designer': f'Game designed by {r[k]}', 'series': f'Game in the {r[k]} series'}[k]
        label_lines.append(f'          gh label create "{k}: {r[k]}" --color "ededed" --description "{d}" --force\n')
tag_line = '          tag "mod: ' + name + '" ' + ' '.join(json.dumps(l, ensure_ascii=False) for l in labels[1:]) + '\n'
readme_line = f'- {name}' + (f' ({r["blurb"]})' if r.get('blurb') else '') + '\n'

def add_after(path, pattern, line, present):
    s = open(path, encoding='utf-8').read()
    if present in s: return f'  already there: {os.path.basename(path)}'
    hits = [x for x in re.finditer(pattern, s, re.M)]
    if not hits: sys.exit(f'{path}: could not find where to add ({pattern})')
    at = hits[-1].end()
    s = s[:at] + line + s[at:]
    open(path, 'w', encoding='utf-8').write(s)
    return f'  added to {os.path.relpath(path)}'

if len(sys.argv) == 2 and sys.argv[1] == '--print':
    print(f'report id {rid}; labels {labels}\nfairplay-service src/reports.js MODULES:\n{service_line}'
          f'categories.yml:\n{cat_line}labels.yml:\n{"".join(label_lines)}{tag_line}README.md:\n{readme_line}')
    sys.exit(0)
if len(sys.argv) != 3: sys.exit(__doc__)
svc, iss = sys.argv[1], sys.argv[2]
print(add_after(f'{svc}/src/reports.js', r'^const MODULES = \{\n(?:  .*\n)*?(?=\};)', service_line, f'  {rid}: '))
w = f'{svc}/wrangler.jsonc'; ws = open(w, encoding='utf-8').read()
mm = re.search(r'"MODULES": "([^"]*)"', ws)
if not mm: sys.exit(f'{w}: no MODULES variable')
if rid in mm.group(1).split(','): print('  already there: wrangler.jsonc')
else:
    open(w, 'w', encoding='utf-8').write(ws[:mm.start(1)] + mm.group(1) + ',' + rid + ws[mm.end(1):]); print('  added to wrangler.jsonc')
print(add_after(f'{iss}/.github/workflows/categories.yml', r'^ *const MODULES = \[\n(?: *\[\[.*\n)*', cat_line, f'"mod: {name}"'))
lab = f'{iss}/.github/workflows/labels.yml'
for l in label_lines:
    key = re.search(r'gh label create "([^"]+)"', l).group(1)
    print(add_after(lab, r'^ *gh label create "(?:mod|vendor|designer|series): [^\n]*\n', l, f'gh label create "{key}"'))
print(add_after(lab, r'^ *tag "mod: [^\n]*\n', tag_line, f'tag "mod: {name}"'))
print(add_after(f'{iss}/README.md', r'^- .*\n(?=\n)', readme_line, f'- {name}'))
