"""Build isolated 26.3 test JARs while retaining untouched remapped input JARs."""

from argparse import ArgumentParser
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classindex import ClassFile


def access_entries(text, game):
    lines = []
    cache = {}
    ignored = []
    for raw in text.splitlines():
        tokens = raw.split('\t')
        if len(tokens) < 3 or tokens[1] not in ('class', 'method', 'field'):
            lines.append(raw)
            continue
        _, kind, owner, *signature = tokens
        if owner not in cache:
            try:
                cache[owner] = ClassFile(game.read(owner + '.class'))
            except KeyError:
                cache[owner] = None
        cls = cache[owner]
        if cls is None or (kind != 'class' and tuple(signature) not in
                           (cls.fields if kind == 'field' else cls.methods)):
            ignored.append(raw)
        else:
            lines.append(raw)
    return '\n'.join(lines) + '\n', ignored


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('mod', choices=['notenoughfakepixel'])
    parser.add_argument('--no-mixins', action='store_true', help='Isolate entrypoint failures in a test build')
    parser.add_argument('--omit', nargs='*', default=[], help='Isolate bugs in the listed diagnostic mixins')
    parser.add_argument('--output', type=Path, help='Save a regular port build to this path')
    args = parser.parse_args()
    port = Path(__file__).resolve().parent
    work = port.parent
    source = port / 'nef'
    jail = port / ('stage-' + args.mod)
    classes = jail / 'classes'
    classes.mkdir(parents=True, exist_ok=True)
    supplies = work / 'fabric-26.3-libs'
    game = supplies / 'minecraft-client.jar'
    jars = sorted([*supplies.glob('*.jar'), *(work / 'api').glob('*.jar')])
    with ZipFile(supplies / 'fabric-loader-0.19.5.jar') as loader:
        mixin_extras = next(name for name in loader.namelist() if name.startswith('META-INF/jars/mixinextras-'))
        compile_extras = jail / Path(mixin_extras).name
        compile_extras.write_bytes(loader.read(mixin_extras))
    original = port / (args.mod + '-mapped-inspection.jar')
    javac = shutil.which('javac')
    if not javac:
        raise SystemExit('Java compiler missing')
    wrapper_classpath = os.pathsep.join(str(p) for p in [*jars, original, compile_extras])
    new_sources = [str(path) for path in source.rglob('*.java')]
    new_sources += [str(path) for path in (port / 'common').glob('*.java')]
    compiled = subprocess.run([javac, '--release', '25', '-encoding', 'UTF-8', '-proc:none', '-cp', wrapper_classpath, '-d', str(classes), *new_sources])
    if compiled.returncode:
        raise SystemExit(compiled.returncode)
    with ZipFile(original) as mod, ZipFile(game) as minecraft:
        catalog = classes / 'assets' / 'notenoughfakepixel' / 'catalog.json'
        catalog.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(port / 'catalog.json', catalog)
        defaults = catalog.parent / 'repository'
        defaults.mkdir(exist_ok=True)
        for feed in ('fairysouls.json', 'accessories.json', 'pets.json'):
            shutil.copyfile(port / 'repository' / feed, defaults / feed)
        metadata = json.loads(mod.read('fabric.mod.json'))
        if args.output and (args.no_mixins or args.omit):
            raise SystemExit('An output artifact requires every mixin to be enabled.')
        metadata['version'] = '1.2.6-dev.2+mc26.3' if args.output else '1.2.6-dev.2+mc26.3.test'
        deps = metadata['depends']
        for old in list(deps.keys()):
            if old.startswith('fabric-') and old != 'fabric-language-kotlin':
                del deps[old]
        deps.update({'fabric-api': '>=0.164.0', 'fabricloader': '>=0.19.5', 'java': '>=25', 'minecraft': '26.3'})
        widener = metadata.pop('accessWidener', None)
        if widener:
            remapped, ignored = access_entries(mod.read(widener).decode('utf8'), minecraft)
            (classes / widener).write_text(remapped, encoding='utf8')
            metadata['accessWidener'] = widener
            (jail / 'missing-aw.txt').write_text('\n'.join(ignored) + '\n', encoding='utf8')
        if args.no_mixins:
            metadata.pop('mixins', None)
        for settings in metadata.get('mixins', []):
            mixin_path = settings if isinstance(settings, str) else settings['config']
            config = json.loads(mod.read(mixin_path))
            config['compatibilityLevel'] = 'JAVA_25'
            config.pop('refmap', None)
            for stage in ('client', 'mixins', 'server'):
                if stage in config:
                    config[stage] = [part for part in config[stage] if part not in args.omit]
            if args.mod == 'notenoughfakepixel':
                config['client'].extend(['GuiStateAccessor', 'RenderPipelinesAccessor', 'RenderTypeInvoker',
                                         'TextureSamplerAccessor', 'HiddenPlayerPickingMixin', 'LocalOffhandRenderMixin',
                                         'DropItemMixin', 'ScreenSelectionMixin', 'ContainerBackgroundMixin'])
            (classes / mixin_path).write_text(json.dumps(config, indent=2) + '\n', encoding='utf8')
        (classes / 'fabric.mod.json').write_text(json.dumps(metadata, indent=2) + '\n', encoding='utf8')
        manifest = classes / 'META-INF' / 'MANIFEST.MF'
        manifest.parent.mkdir(exist_ok=True)
        manifest.write_bytes(b'Manifest-Version: 1.0\r\nFabric-Jar-Type: classes\r\n'
                             b'Fabric-Minecraft-Version: 26.3\r\nFabric-Loader-Version: 0.19.5\r\n'
                             b'Fabric-Mapping-Namespace: official\r\n\r\n')
    cp = os.pathsep.join(str(p) for p in [port / 'tools', *jars])
    output = args.output or port / (args.mod + ('-load-only-test.jar' if args.no_mixins else '-26.3-test.jar'))
    subprocess.run(['java', '-cp', cp, 'PatchRuntime', str(original), str(port / (args.mod + '-rewrites.tsv')),
                    str(classes), str(output)], check=True)
    print(output)


if __name__ == '__main__':
    main()
