"""Compile the supplied Steamodded and Pokermon rules into an Android asset overlay."""
import argparse
import csv
import json
import re
import tomllib
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile


def substitute(text, match):
    def group(token):
        name = token[1] or token[2]
        if not name:
            return '$'
        try:
            return match[int(name) if name.isdigit() else name] or ''
        except IndexError:
            return ''
    return re.sub(r'\$(?:\{(\w+)\}|(\w+)|\$)', group, text)


def replace(text, start, end, position, payload):
    if position == 'before':
        end = start
    elif position == 'after':
        start = end
    elif position != 'at':
        raise ValueError(position)
    if re.search(r'\w$', text[:start]) and re.match(r'\w', payload):
        payload = ' ' + payload
    if re.search(r'\w$', payload) and re.match(r'\w', text[end:]):
        payload += ' '
    return text[:start] + payload + text[end:]


def regex(text, rule):
    if rule['pattern'].startswith('if glass_cards > 0 then'):
        # Android nests two events. Match the outer callback.
        rule = dict(rule, pattern=rule['pattern'] + r'(?=\s*end\s*return)')
    pattern = re.sub(r'\(\?<([a-zA-Z_]\w*)>', r'(?P<\1>', rule['pattern'])
    root = rule.get('root_capture', '0').strip('$')
    matches = list(re.finditer(pattern, text))
    for match in reversed(matches[:rule.get('times')]):
        start, end = match.span(int(root) if root.isdigit() else root)
        if start < 0:
            continue
        prefix = substitute(rule.get('line_prepend', ''), match)
        body = ''.join(prefix + s for s in rule['payload'].splitlines(True))
        text = replace(text, start, end, rule['position'], substitute(body, match))
    return text, len(matches)


def pattern(text, rule):
    lines = text.splitlines()
    tests = [re.compile(re.escape(s.strip()).replace(r'\*', '.*').replace(r'\?', '.')).fullmatch
             for s in rule['pattern'].splitlines()]
    width = len(tests)
    matches = [i for i in range(len(lines) - width + 1)
               if tests[0](lines[i].strip()) and all(test(lines[i + j].strip()) for j, test in enumerate(tests))]
    for i in reversed(matches[:rule.get('times')]):
        indent = re.match(r'\s*', lines[i])[0] if rule['match_indent'] else ''
        body = [indent + s for s in rule['payload'].splitlines()]
        start = i + width if rule['position'] == 'after' else i
        end = i if rule['position'] == 'before' else i + width
        lines[start:end] = body
    return '\n'.join(lines) + '\n', len(matches)


def target_path(name):
    if name.startswith('=['):
        return 'Mods/Steamodded/' + name.split('"')[1]
    if name.endswith('.fs'):
        return 'resources/shaders/' + name
    return 'engine/event.lua' if name == 'event.lua' else name


def compile_rules(game, mods, dest, report):
    manifests = []
    for path in sorted(mods.namelist()):
        if re.fullmatch('Mods/[^/]+/lovely/[^/]+[.]toml', path):
            data = tomllib.loads(mods.read(path).decode())
            manifests.append((data['manifest']['priority'], path, data['patches']))
    files = {}
    modules = []
    for _, path, rules in sorted(manifests):
        folder = path.split('/lovely/')[0]
        if path.endswith('/lovely/loader.toml'):
            # Mobile repeats the metadata initialization in save_progress.
            for entry in rules:
                if '_save_d_u' in entry.get('pattern', {}).get('payload', ''):
                    entry['pattern']['times'] = 1
        for number, item in enumerate(rules, 1):
            kind, rule = next(iter(item.items()))
            if rule.get('pattern', '').startswith('self.b_undiscovered = {'):
                rule['pattern'] = rule['pattern'].replace('= {', '= self.b_undiscovered or {', 1)
            count = 1
            if kind == 'module':
                target = folder + '/' + rule['source']
                mods.getinfo(target)
                modules.append((rule['name'], target, rule.get('load_now')))
            else:
                target = target_path(rule['target'])
                if target not in files:
                    data = mods.read(target) if target.startswith('Mods/') else game.read('assets/' + target)
                    files[target] = data.decode().replace('\r\n', '\n')
                if kind == 'copy':
                    body = '\n'.join(mods.read(folder + '/' + src).decode() for src in rule['sources'])
                    parts = [files[target], body]
                    if rule['position'] == 'prepend':
                        parts.reverse()
                    files[target] = '\n'.join(parts)
                else:
                    rule['payload'] = rule['payload'].replace('{{lovely_hack:patch_dir}}', folder)
                    files[target], count = {'pattern': pattern, 'regex': regex}[kind](files[target], rule)
            report.writerow([path, number, kind, target, count, rule.get('times', '')])
    boot = Path(__file__).with_name('init.lua').read_text()
    for name, path, _ in modules:
        boot += f'package.preload["{name}"] = function(...) return assert(love.filesystem.load("{path}"))(...) end\n'
    for name, _, eager in modules:
        if eager:
            boot += f'require("{name}")\n'
    files['main.lua'] = boot + files['main.lua']
    for name in sorted(set(mods.namelist()) | files.keys()):
        raw = files[name].encode() if name in files else mods.read(name)
        data = android_asset('assets/' + name, raw)
        if data is not None:
            dest.writestr('assets/' + name, data)


def android_asset(name, data):
    """Adapt desktop initialization, persistence and menu structure to AN1 1.9."""
    if name == 'assets/Mods/Steamodded/src/ui.lua':
        data = data.replace(b'menu.nodes[1].nodes[1]', b'menu.nodes[1].nodes[2]')
        anchor = b'    gameMainMenuRef(self, change_context)'
        data = data.replace(anchor, anchor + b'\n    if not G.title_top then return end')
    if name == 'assets/Mods/Steamodded/src/utils.lua':
        start = data.index(b'    if not love.filesystem.getInfo(G.SETTINGS.profile')
        end = data.index(b'    meta.unlocked', start)
        data = data[:start] + b"    local meta = G.FILES[G.SETTINGS.profile .. '/meta.jkr'] or {}\n" + data[end:]
    if name == 'assets/Mods/Pokermon/manifest.json':
        # Thunderstore metadata. Steamodded reads Pokermon.json.
        return None
    if name == 'assets/globals.lua':
        data = data.replace(b'self.F_SOUND_THREAD = false', b'self.F_SOUND_THREAD = true')
    if name == 'assets/Mods/Steamodded/src/preflight/logging.lua':
        data = data.replace(b'\ninitializeSocketConnection()', b'').replace(
            b'sendDebugMessage("Steamodded Debug Socket started !", "DebugConsole")', b'')
    if name == 'assets/Mods/Steamodded/src/game_object.lua':
        for axis in (b'x', b'y'):
            expr = b'c.' + axis + b' < 0 || c.' + axis + b' > 1'
            data = data.replace(expr, expr.replace(b'< 0', b'< 0.0') + b'.0')
    if name == 'assets/game.lua':
        # Applying the overlay replaces game.lua, so retain the sandbox's offline behavior.
        data = data.replace(b'if not G.offline_warned and love.platform and love.platform.isOffline then',
                            b'if false then -- Morphe: no offline warning')
        data = data.replace(b"if G.SETTINGS.skip_splash == 'Yes' then", b'if true then -- Morphe: skip intro')
        # Mobile reuses tables on profile refresh. Build fresh vanilla pools before reinjection.
        for key in (b'SEALS', b'TAGS', b'STAKES', b'BLINDS', b'CARDS', b'CENTERS'):
            field = b'self.P_' + key
            data = data.replace(field + b' = ' + field + b' or {', field + b' = {')
        call = b'require "SMODS.preflight.loader".initSteamodded()'
        anchor = b'G.STAGE_OBJECT_INTERRUPT = false'
        data = data.replace(call, b'').replace(anchor, anchor + b'\n    ' + call, 1)
    return data


def stage(directory, target):
    with ZipFile(target, 'w') as bundle:
        for folder, filename, root in [
            ('Steamodded', 'smods-26.1223.0.zip', 'smods-26.1223.0/'),
            ('Pokermon', 'Pokermon-main.zip', 'Pokermon-main/'),
        ]:
            with ZipFile(directory / filename) as src:
                for name in src.namelist():
                    if name.endswith('/') or not name.startswith(root):
                        continue
                    relative = name[len(root):]
                    if any(part in ('', '.', '..') for part in relative.split('/')) or '\\' in relative:
                        raise ValueError(name)
                    bundle.writestr(f'Mods/{folder}/{relative}', src.read(name))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path, help='AN1 1.9 APK')
    parser.add_argument('mods', type=Path, help='Directory containing the two mod ZIPs')
    parser.add_argument('output', type=Path, help='Private overlay ZIP for Morphe')
    args = parser.parse_args()
    if args.output.with_suffix(".rules.csv").exists():
        parser.error("Choose an unused report path")
    if args.output.suffix != '.zip' or args.output.exists():
        parser.error('Choose a new .zip file')
    with TemporaryDirectory(dir=args.output.parent) as temp:
        data = Path(temp) / 'data.zip'
        output = Path(temp) / 'overlay.zip'
        report = Path(temp) / 'rules.csv'
        stage(args.mods, data)
        with ZipFile(args.apk) as game, ZipFile(data) as mods, ZipFile(output, 'w', compression=8) as dest:
            if json.loads(mods.read('Mods/Pokermon/Pokermon.json'))['version'] != '3.9.2-1221a':
                raise ValueError('Expected Pokermon 3.9.2-1221a')
            with report.open('w', newline='') as stream:
                writer = csv.writer(stream)
                writer.writerow(['manifest', 'number', 'kind', 'target', 'matches', 'times'])
                compile_rules(game, mods, dest, writer)
        report.replace(args.output.with_suffix('.rules.csv'))
        output.replace(args.output)


if __name__ == '__main__':
    main()
