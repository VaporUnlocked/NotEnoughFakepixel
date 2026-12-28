"""Exercise the built NEF mod in two new, isolated 26.3 clients. Requires a graphical desktop."""
from argparse import ArgumentParser
import os
from pathlib import Path
import shutil
import subprocess
from zipfile import ZipFile


def companion(root, libraries, api, mod):
    here = Path(__file__).resolve().parent
    classes = root / 'test-classes'
    modules = root / 'api'
    classes.mkdir()
    modules.mkdir()
    with ZipFile(api) as archive:
        for path in archive.namelist():
            if path.startswith('META-INF/jars/') and path.endswith('.jar'):
                (modules / Path(path).name).write_bytes(archive.read(path))
    cp = os.pathsep.join(map(str, [libraries / '*', modules / '*', mod]))
    subprocess.run(['javac', '-proc:none', '--release', '25', '-encoding', 'UTF-8',
                    '-cp', cp, '-d', classes, *sorted((here / 'src').rglob('*.java'))], check=True)
    path = root / 'integration-test-only.jar'
    with ZipFile(path, 'w') as archive:
        for base in [classes, here / 'resources']:
            for source in base.rglob('*'):
                if source.is_file():
                    archive.write(source, source.relative_to(base).as_posix())
    return path


def launch(args, directory, fixture, settings=None):
    directory.mkdir()
    native = directory / 'native'
    native.mkdir()
    mods = directory / 'mods'
    mods.mkdir()
    for jar in (args.mod, args.fabric_api, fixture):
        shutil.copyfile(jar, mods / jar.name)
    config = directory / 'config' / 'notenoughfakepixel.json'
    if settings:
        config.parent.mkdir()
        shutil.copyfile(settings, config)
    (directory / 'options.txt').write_text('soundCategory_music:0.0\nfullscreen:false\nonboardAccessibility:false\nguiScale:2\n', encoding='utf8')
    cmd = [args.java, '-Xmx2G', '--enable-native-access=ALL-UNNAMED',
           '--add-exports', 'java.base/jdk.internal.misc=ALL-UNNAMED',
           f'-Dorg.lwjgl.system.SharedLibraryExtractPath={native}', f'-Djna.tmpdir={native}',
           f'-Dio.netty.native.workdir={native}', '-Dnef.integration=true',
           '-Dnef.reload=' + ('true' if settings else 'false'),
           '-cp', str(args.runtime_libraries / '*'), 'net.fabricmc.loader.impl.launch.knot.KnotClient',
           '--username', 'PortCheck', '--version', '26.3', '--gameDir', str(directory),
           '--assetsDir', str(args.assets), '--assetIndex', args.asset_index,
           '--uuid', '00000000000000000000000000000001', '--accessToken', '0', '--clientId', '0',
           '--xuid', '0', '--versionType', 'Fabric', '--disableMultiplayer', '--width', '960', '--height', '600']
    if args.graphics_backend:
        cmd += ['--graphicsBackend', args.graphics_backend]
    log = directory / 'console.txt'
    print('Starting', directory, flush=True)
    with log.open('w', encoding='utf8') as out:
        result = subprocess.run(cmd, cwd=directory, stdout=out, stderr=subprocess.STDOUT,
                                env=dict(os.environ, ALSOFT_DRIVERS='null'), timeout=120)
    text = log.read_text(encoding='utf8', errors='replace')
    for line in text.splitlines():
        if 'NEF-CHECK PASS' in line or 'NEF-CHECK FAILED' in line:
            print(line, flush=True)
    if result.returncode or 'NEF-CHECK FINISHED' not in text or 'NEF-CHECK FAILED' in text:
        raise SystemExit(f'Integration check failed (client exit {result.returncode:#x}). See {log}')
    return config


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    for name in ('mod', 'fabric-api', 'runtime-libraries', 'assets', 'output'):
        parser.add_argument('--' + name, type=lambda arg: Path(arg).resolve(), required=True)
    parser.add_argument('--asset-index', default='26.3-34')
    parser.add_argument('--graphics-backend')
    parser.add_argument('--java', default='java', help='Client JVM executable if different from the compiler JDK')
    args = parser.parse_args()
    if not (args.assets / 'indexes' / (args.asset_index + '.json')).is_file():
        parser.error('Missing asset index')
    args.output.mkdir(parents=True, exist_ok=False)
    fixture = companion(args.output, args.runtime_libraries, args.fabric_api, args.mod)
    saved = launch(args, args.output / 'fresh', fixture)
    launch(args, args.output / 'reload', fixture, saved)
    print('Both clients completed. Inspect the screenshots in each instance.')
