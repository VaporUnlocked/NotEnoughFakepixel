from collections import Counter, defaultdict
from pathlib import Path
from struct import unpack_from
from zipfile import ZipFile
import argparse
import io
import re

DESCRIPTOR_CLASSES = re.compile(r'L([A-Za-z_$][A-Za-z0-9_$/]*);')


class ClassFile:
    def __init__(self, data):
        self.pool = [None]
        self.fields = {}
        self.methods = {}
        pos = 10
        size = unpack_from('>H', data, 8)[0]
        while len(self.pool) < size:
            tag = data[pos]
            pos += 1
            if tag == 1:
                length = unpack_from('>H', data, pos)[0]
                pos += 2
                entry = (tag, data[pos:pos+length].decode('utf8', 'replace'))
                pos += length
            elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
                entry = (tag, *unpack_from('>HH', data, pos))
                pos += 4
            elif tag in (5, 6):
                entry = (tag,)
                self.pool.append(None)
                pos += 8
            elif tag in (7, 8, 16, 19, 20):
                entry = (tag, unpack_from('>H', data, pos)[0])
                pos += 2
            elif tag == 15:
                entry = (tag, *unpack_from('>BH', data, pos))
                pos += 3
            else:
                raise ValueError(f'constant pool tag {tag}')
            self.pool.append(entry)
        self.flags, this_class, super_class, interfaces = unpack_from('>HHHH', data, pos)
        pos += 8
        self.name = self.string(self.pool[this_class][1])
        self.parents = [self.string(self.pool[super_class][1])] if super_class else []
        for _ in range(interfaces):
            interface = unpack_from('>H', data, pos)[0]
            pos += 2
            self.parents.append(self.string(self.pool[interface][1]))
        for target in (self.fields, self.methods):
            count = unpack_from('>H', data, pos)[0]
            pos += 2
            for _ in range(count):
                flags, name_idx, desc_idx, attributes = unpack_from('>HHHH', data, pos)
                pos += 8
                target[self.string(name_idx), self.string(desc_idx)] = flags
                for _ in range(attributes):
                    _, attr_length = unpack_from('>HI', data, pos)
                    pos += 6 + attr_length

    def string(self, index):
        return self.pool[index][1]

    def refs(self):
        def descriptor_types(descriptor):
            for owner in DESCRIPTOR_CLASSES.findall(descriptor):
                yield 7, owner, '', ''

        for it in self.pool:
            if it is None:
                continue
            if it[0] in (9, 10, 11):
                owner = self.string(self.pool[it[1]][1])
                nat = self.pool[it[2]]
                descriptor = self.string(nat[2])
                yield it[0], owner, self.string(nat[1]), descriptor
                yield from descriptor_types(descriptor)
            if it[0] == 7:
                owner = self.string(it[1])
                if owner.startswith('['):
                    yield from descriptor_types(owner)
                else:
                    yield 7, owner, '', ''
            if it[0] == 16:
                yield from descriptor_types(self.string(it[1]))
        for _, descriptor in [*self.fields, *self.methods]:
            yield from descriptor_types(descriptor)


def index(z, prefix=''):
    return {x[:-6]: ClassFile(z.read(x)) for x in z.namelist()
            if x.endswith('.class') and x.startswith(prefix) and not x.startswith('META-INF/')}


def audit(jars, prefixes):
    links = defaultdict(set)
    for path in jars:
        all_links = defaultdict(set)
        with ZipFile(path) as source:
            classes = index(source)
            print(f'{path.name}: {len(classes)} classes')
            for name, cls in classes.items():
                for tag, owner, key, desc in cls.refs():
                    if not owner.startswith(prefixes):
                        continue
                    all_links[tag, owner, key, desc].add(name)
            for entry in source.namelist():
                if not entry.endswith(('.accesswidener', '.classtweaker')):
                    continue
                for raw in source.read(entry).decode('utf8').splitlines():
                    tokens = raw.split('#', 1)[0].strip().split()
                    if len(tokens) < 3 or tokens[1] not in ('class', 'field', 'method'):
                        continue
                    _, kind, owner, *signature = tokens
                    if owner.startswith(prefixes):
                        if kind == 'class':
                            all_links[7, owner, '', ''].add(entry)
                        else:
                            tag = 9 if kind == 'field' else 10
                            all_links[tag, owner, signature[0], signature[1]].add(entry)
            for member, refs in all_links.items():
                links[member].update(refs)
            print(Counter(member[0] for member in all_links))
            print('    most-referenced classes:')
            print('    ' + ', '.join(f'{x.split("/")[-1]} ({i})' for x,i in Counter(k[1] for k in all_links).most_common(22)))
    return links


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('jars', type=Path, nargs='+')
    parser.add_argument('--prefix', nargs='+', default=['net/minecraft/', 'com/mojang/blaze3d/', 'net/fabricmc/fabric/api/'])
    parser.add_argument('--compare', type=Path, nargs='*', default=[])
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    links = audit(args.jars, tuple(args.prefix))
    lookup = {}
    for path in args.compare:
        with ZipFile(path) as source:
            lookup.update(index(source, ''))
            for nested in source.namelist():
                if nested.startswith('META-INF/jars/') and nested.endswith('.jar'):
                    with ZipFile(io.BytesIO(source.read(nested))) as dependency:
                        lookup.update(index(dependency, ''))
    def has_member(tag, owner, key, desc, seen):
        if owner == 'java/lang/Enum' and tag in (10, 11):
            return (key, desc) in {('name', '()Ljava/lang/String;'), ('ordinal', '()I'),
                                    ('toString', '()Ljava/lang/String;'), ('compareTo', '(Ljava/lang/Enum;)I')}
        if owner in ('java/util/AbstractList', 'java/util/AbstractCollection', 'java/util/List') and tag in (10, 11):
            return (key, desc) == ('iterator', '()Ljava/util/Iterator;')
        if owner == 'java/lang/Object' and tag in (10, 11):
            return (key, desc) in {
                ('equals', '(Ljava/lang/Object;)Z'), ('hashCode', '()I'), ('toString', '()Ljava/lang/String;'),
                ('getClass', '()Ljava/lang/Class;'), ('clone', '()Ljava/lang/Object;'),
            }
        if owner in seen or owner not in lookup:
            return False
        seen.add(owner)
        if tag == 7:
            return True
        cls = lookup[owner]
        members = cls.fields if tag == 9 else cls.methods
        if (key, desc) in members:
            return True
        return key not in ('<init>', '<clinit>') and any(has_member(tag, parent, key, desc, seen) for parent in cls.parents)

    result = {}
    for symbol, refs in sorted(links.items()):
        if not args.compare or not has_member(*symbol, set()):
            result[symbol] = refs
    print(f'{len(result)} references reported')
    if args.output:
        args.output.write_text(''.join(f'{tag}\t{owner}\t{key}\t{desc}\t{len(refs)}\t{",".join(sorted(refs))}\n' for (tag, owner, key, desc), refs in result.items()), encoding='utf8')


if __name__ == '__main__':
    main()
