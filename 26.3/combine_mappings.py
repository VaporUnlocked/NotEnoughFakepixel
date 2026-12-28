"""Compose Fabric intermediary mappings with Mojang's mapping file."""

import argparse
import json
import re
from collections import Counter, defaultdict
from pathlib import Path
from zipfile import ZipFile


PRIMITIVES = {
    'void': 'V', 'boolean': 'Z', 'byte': 'B', 'char': 'C', 'short': 'S',
    'int': 'I', 'long': 'J', 'float': 'F', 'double': 'D',
}
LINE_PREFIX = re.compile(r'^\d+:\d+:')
DESCRIPTOR_CLASS = re.compile(r'L([^;]+);')


def read_official(path):
    official = {}
    raw_members = defaultdict(list)
    owner = None
    for raw in path.read_text(encoding='utf-8-sig').splitlines():
        line = raw.strip()
        if not line or line.startswith('#'):
            continue
        if raw[:1].isspace():
            signature, name = line.rsplit(' -> ', 1)
            raw_members[owner].append((LINE_PREFIX.sub('', signature), name))
        else:
            named, owner = line.removesuffix(':').rsplit(' -> ', 1)
            official[named] = owner

    def typed(name):
        dimensions = 0
        while name.endswith('[]'):
            name = name[:-2]
            dimensions += 1
        scalar = PRIMITIVES.get(name)
        if scalar is None:
            scalar = 'L' + official.get(name, name).replace('.', '/') + ';'
        return '[' * dimensions + scalar

    names = {obf.replace('.', '/'): name.replace('.', '/') for name, obf in official.items()}
    members = {}
    for obf_owner, entries in raw_members.items():
        owner = obf_owner.replace('.', '/')
        for signature, obf_name in entries:
            return_type, declaration = signature.split(maxsplit=1)
            method = '(' in declaration
            if method:
                name, parameters = declaration.split('(', 1)
                parameters = parameters.split(')', 1)[0]
                args = ''.join(typed(param) for param in parameters.split(',')) if parameters else ''
                descriptor = f'({args}){typed(return_type)}'
                # Inlined foreign methods can appear on a line for the caller.
                if '.' in name:
                    continue
            else:
                name = declaration
                descriptor = typed(return_type)
            members[(owner, obf_name, descriptor)] = name
    return names, members


def read_intermediary(path):
    with ZipFile(path) as archive:
        rows = archive.read('mappings/mappings.tiny').decode().splitlines()
    header = rows.pop(0).split('\t')
    namespaces = header[3:]
    base, destination = (namespaces.index(ns) for ns in ('official', 'intermediary'))
    yarn = namespaces.index('named') if 'named' in namespaces else None
    if base:
        raise ValueError('The Tiny mappings must describe their descriptors in the official namespace')
    classes = {}
    members = defaultdict(list)
    for line in rows:
        columns = line.split('\t')
        if columns[0] == 'c':
            owner = columns[1 + base]
            classes[owner] = (columns[1 + destination], columns[1 + yarn] if yarn is not None else '')
        elif columns[:2] in (['', 'm'], ['', 'f']):
            yarn_name = columns[3 + yarn] if yarn is not None and len(columns) > 3 + yarn else ''
            members[owner].append((columns[1], columns[2], columns[3 + base], columns[3 + destination], yarn_name))
    return classes, members


def compose(args):
    classes, members = read_intermediary(args.intermediary)
    names, official_members = read_official(args.mojang)
    overrides = json.loads(args.overrides.read_text()) if args.overrides else {}
    with_yarn = any(yarn for _, yarn in classes.values())
    rows = ['tiny\t2\t0\tintermediary\tnamed' + ('\tyarn' if with_yarn else '')]
    counts = Counter()
    for obf, (intermediary, yarn) in classes.items():
        named = names.get(obf)
        if named is None:
            if obf.startswith(('net/minecraft/', 'com/mojang/')) and not obf.startswith('net/minecraft/class_'):
                named = obf
            else:
                counts['class_missing'] += 1
                continue
        target = overrides.get(named, named)
        rows.append(f'c\t{intermediary}\t{target}' + (f'\t{yarn}' if with_yarn else ''))
        counts['class'] += 1
        emitted = set()
        for kind, descriptor, obf_name, intermediary_name, yarn_name in members[obf]:
            mojang_name = official_members.get((obf, obf_name, descriptor))
            if mojang_name is None:
                if not intermediary_name.startswith(('method_', 'field_')):
                    mojang_name = obf_name
                else:
                    counts['member_missing'] += 1
                    continue
            source_desc = DESCRIPTOR_CLASS.sub(lambda match: 'L' + classes.get(match[1], (match[1], ''))[0] + ';', descriptor)
            source_key = (kind, intermediary_name, source_desc)
            if source_key in emitted:
                continue
            emitted.add(source_key)
            rows.append(f'\t{kind}\t{source_desc}\t{intermediary_name}\t{mojang_name}' +
                        (f'\t{yarn_name}' if with_yarn else ''))
            counts['member'] += 1
    args.output.write_text('\n'.join(rows) + '\n', encoding='utf8')
    print(dict(counts))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('intermediary', type=Path)
    parser.add_argument('mojang', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--overrides', type=Path)
    compose(parser.parse_args())
