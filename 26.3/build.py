"""Build the NotEnoughFakepixel Fabric port for Minecraft 26.3."""

from argparse import ArgumentParser
from hashlib import file_digest
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile
sys.path.insert(0, str(Path(__file__).resolve().parent))
from catalog import prepare


PINNED = {
    'base': ('sha256', '6433157ed2521528c36f67052343fcf1db22315d5598e1140bc86371420caa0a'),
    'yarn': ('sha256', 'f519adc8a75e1a9ab75d70734f18a4404e29148a3dd3080f19f33480dfe9067b'),
    'mojang': ('sha1', '7e62354a697f95cf5e7d5981face0583676a9ef7'),
    'fabric_api': ('sha256', '5a75198715a50a86787658617b03b97da9936d32df04896748c12135ba709de3'),
    'game': ('sha256', '4508d006323f24fa02876310c192d739af56516eb259000ac50f0909a68c9a2d'),
}


def verify(path, pin):
    algorithm, expected = PINNED[pin]
    with path.open('rb') as file:
        actual = file_digest(file, algorithm).hexdigest()
    if actual != expected:
        raise SystemExit(f'{path.name} differs from the pinned {pin} input.')


def run(*args):
    result = subprocess.run([str(arg) for arg in args])
    if result.returncode:
        raise SystemExit(result.returncode)


def build(args, work):
    source = Path(__file__).resolve().parent
    for script in ('combine_mappings.py', 'classindex.py'):
        shutil.copyfile(source / script, work / script)
    port = work / 'porting'
    shutil.copytree(source / 'porting', port)
    prepare(args.catalog, port / 'catalog.json')
    libraries = work / 'fabric-26.3-libs'
    libraries.mkdir()
    for jar in args.runtime_libraries.glob('*.jar'):
        shutil.copyfile(jar, libraries / jar.name)
    tools = port / 'tools'
    tools.mkdir()
    asm = sorted(libraries.glob('asm-*.jar'))
    gson = sorted(libraries.glob('gson-*.jar'))
    if len(asm) < 4 or not gson or not (libraries / 'fabric-loader-0.19.5.jar').is_file():
        raise SystemExit('The runtime library directory needs Fabric Loader 0.19.5, ASM and Gson.')
    cp = os.pathsep.join(str(entry) for entry in [tools, *asm, *gson])
    run('javac', '--release', '25', '-cp', cp, '-d', tools, port / 'RemapLegacy.java', port / 'PatchRuntime.java')

    api = work / 'api'
    api.mkdir()
    with ZipFile(args.fabric_api) as archive:
        for name in archive.namelist():
            if name.startswith('META-INF/jars/') and name.endswith('.jar'):
                (api / Path(name).name).write_bytes(archive.read(name))
    if not any(api.glob('fabric-api-base-*.jar')):
        raise SystemExit('The Fabric API input lacks its nested modules.')

    mappings = port / 'notenoughfakepixel-intermediary-to-mojang.tiny'
    mapped = port / 'notenoughfakepixel-mapped-inspection.jar'
    game = libraries / 'minecraft-client.jar'
    run(sys.executable, work / 'combine_mappings.py', args.yarn, args.mojang, mappings)
    run('java', '-cp', cp, 'RemapLegacy', args.base, mappings, mapped, port / '26.3-classes.tsv')
    run(sys.executable, work / 'classindex.py', mapped, '--compare', game, *sorted(api.glob('*.jar')),
        '--output', port / 'nef-missing.tsv')
    run(sys.executable, port / 'make_rules.py')
    run(sys.executable, port / 'build_stage.py', 'notenoughfakepixel', '--output', args.output)


def main():
    parser = ArgumentParser(description=__doc__)
    for name in ('base', 'yarn', 'mojang', 'fabric-api', 'runtime-libraries'):
        parser.add_argument('--' + name, type=Path, required=True)
    parser.add_argument('--catalog', type=Path, help='Offline copy of the pinned itemData.json')
    parser.add_argument('--output', type=Path, default=Path('build/notenoughfakepixel-1.2.6-dev.2-mc26.3.jar'))
    args = parser.parse_args()
    for name in ('base', 'yarn', 'mojang', 'fabric_api'):
        verify(getattr(args, name), name)
    verify(args.runtime_libraries / 'minecraft-client.jar', 'game')
    args.output = args.output.resolve()
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix='nef-26.3-', dir=args.output.parent) as work:
        build(args, Path(work))


if __name__ == '__main__':
    main()
