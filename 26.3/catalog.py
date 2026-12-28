"""Compile a pinned public SkyBlock data snapshot to a local read-only recipe index."""
import base64
from hashlib import sha256
import json
from pathlib import Path
import re
from urllib.request import urlopen

SOURCE = ('https://raw.githubusercontent.com/aetheria-org/Aetheria-REPO/'
          '584b2397526b1a836517fe7b4d6c15d1fc7d6ad8/itemData/itemData.json')
SHA256 = 'bf1f42f33732efcb5ac1a53a697d5ea9364cb410240d98eef76fa7516f1becc6'
COLORS = 'white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split()
WOOD = 'oak spruce birch jungle acacia dark_oak'.split()
RENAME = dict(skull='player_head', grass='grass_block', web='cobweb', deadbush='dead_bush',
              snow='snow_block', snow_layer='snow', slime='slime_block', brick_block='bricks',
              hardened_clay='terracotta', golden_rail='powered_rail', firework_charge='firework_star',
              fireworks='firework_rocket', lit_pumpkin='jack_o_lantern', melon_block='melon', melon='melon_slice',
              monster_egg='infested_stone', mob_spawner='spawner', nether_brick='nether_bricks',
              netherbrick='nether_brick', noteblock='note_block', quartz_ore='nether_quartz_ore',
              reeds='sugar_cane', speckled_melon='glistering_melon_slice', stone_stairs='cobblestone_stairs',
              stone_slab2='red_sandstone_slab', trapdoor='oak_trapdoor', waterlily='lily_pad',
              yellow_flower='dandelion', bed='red_bed', fence='oak_fence', fence_gate='oak_fence_gate',
              boat='oak_boat', sign='oak_sign', tallgrass='short_grass', wooden_door='oak_door',
              wooden_button='oak_button', wooden_pressure_plate='oak_pressure_plate')
VARIANTS = dict(skull='skeleton_skull wither_skeleton_skull zombie_head player_head creeper_head dragon_head',
                stone='stone granite polished_granite diorite polished_diorite andesite polished_andesite',
                stonebrick='stone_bricks mossy_stone_bricks cracked_stone_bricks chiseled_stone_bricks',
                fish='cod salmon tropical_fish pufferfish', cooked_fish='cooked_cod cooked_salmon',
                red_flower='poppy blue_orchid allium azure_bluet red_tulip orange_tulip white_tulip pink_tulip oxeye_daisy',
                double_plant='sunflower lilac tall_grass large_fern rose_bush peony',
                dye='ink_sac red_dye green_dye cocoa_beans lapis_lazuli purple_dye cyan_dye light_gray_dye gray_dye pink_dye lime_dye yellow_dye light_blue_dye magenta_dye orange_dye bone_meal',
                stone_slab='smooth_stone_slab sandstone_slab petrified_oak_slab cobblestone_slab brick_slab stone_brick_slab nether_brick_slab quartz_slab',
                prismarine='prismarine prismarine_bricks dark_prismarine', sand='sand red_sand',
                dirt='dirt coarse_dirt podzol', coal='coal charcoal',
                golden_apple='golden_apple enchanted_golden_apple')


def icon(row):
    key = row['itemid'].removeprefix('minecraft:')
    n = int(row.get('damage') or 0)
    if key == 'skull' and row.get('texture'):
        return 'player_head'
    if key in VARIANTS:
        choices = VARIANTS[key].split()
        return choices[n if 0 <= n < len(choices) else 0]
    if key in ('wool', 'carpet', 'stained_glass', 'stained_glass_pane', 'stained_hardened_clay', 'banner'):
        color = COLORS[15 - n % 16 if key == 'banner' else n % 16]
        return color + '_' + ('terracotta' if key == 'stained_hardened_clay' else key)
    if key in ('log', 'log2', 'leaves', 'leaves2', 'planks', 'wooden_slab', 'sapling'):
        offset = 4 if key.endswith('2') else 0
        return WOOD[(n + offset) % 6] + '_' + key.rstrip('2').removeprefix('wooden_')
    if key == 'spawn_egg':
        return {54:'zombie', 58:'enderman', 66:'witch', 67:'endermite', 94:'squid', 96:'mooshroom'}.get(n, 'chicken') + '_spawn_egg'
    return RENAME.get(key, key.replace('record_', 'music_disc_'))


def skull(row):
    if not row.get('texture'):
        return ''
    try:
        raw = base64.b64decode(row['texture'] + '===').decode('utf-8', 'ignore')
        match = re.search(r'textures\.minecraft\.net/texture/([0-9a-fA-F]{50,64})', raw)
        return match.group(1).lower() if match else ''
    except ValueError:
        return ''


def elapsed(seconds):
    h, rest = divmod(int(seconds), 3600)
    m, s = divmod(rest, 60)
    return ' '.join(f'{n}{u}' for n, u in ((h,'h'), (m,'m'), (s,'s')) if n)


def stats(row):
    # Keep only short numeric equipment attributes. Do not store the source lore.
    result = []
    for line in row.get('lore') or []:
        plain = re.sub('§.', '', line)
        if re.fullmatch(r'(?:Gear Score|Damage|Strength|Crit Chance|Crit Damage|Ferocity|Health|'
                        r'Defense|Intelligence|Speed|Mining Fortune|Mining Speed|Magic Find|'
                        r'Attack Speed|Farming Fortune|Sea Creature Chance): [+-]?[\d,.]+%?', plain):
            result.append(plain)
    return result[:7]


def recipes(source, data):
    for r in data['recipes']:
        kind = r.get('type', 'crafting')
        result = (r.get('overrideOutputId') or source) + ':' + str(r.get('count', 1))
        if kind == 'crafting':
            yield ['Crafting', result, [r[f'{letter}{col}'] for letter in 'ABC' for col in range(1, 4)], '']
        elif kind == 'forge':
            yield ['Forge', result, r['inputs'], elapsed(r.get('duration', 0))]
        elif kind == 'npc_shop':
            yield ['Shop', r['result'], r['cost'], source]
        elif kind == 'trade':
            amount = (':' + str(r['min']) + '-' + str(r['max'])) if 'min' in r else ''
            yield ['Trade', r['result'], [r['cost'] + amount], '']
        elif kind == 'katgrade':
            inputs = [r['input'], *r.get('items', [])]
            if r.get('coins'): inputs.append('SKYBLOCK_COIN:' + str(r['coins']))
            yield ['Pet upgrade', r['output'], inputs, elapsed(r.get('time', 0))]
        elif kind == 'drops':
            for drop in r.get('drops', []):
                yield ['Drop', drop['id'], [source], drop.get('chance') or '']
        else:
            raise ValueError('Unexpected recipe kind ' + kind)


def prepare(path, target):
    if path is None:
        with urlopen(SOURCE, timeout=45) as response:
            raw = response.read(12 * 1024 * 1024)
    else:
        raw = Path(path).read_bytes()
    raw = raw.replace(b'\r\n', b'\n').rstrip()
    if sha256(raw).hexdigest() != SHA256:
        raise ValueError('Expected the pinned SkyBlock itemData.json from ' + SOURCE)
    data = json.loads(raw)
    items = [[key, row['name'], icon(row), skull(row), stats(row)] for key, row in data.items()]
    entries = [recipe for key, row in data.items() for recipe in recipes(key, row)]
    if len(items) != 8230 or sum(r[0] == 'Crafting' for r in entries) != 2469:
        raise ValueError('Unexpected item or recipe count')
    for kind, result, ingredients, note in entries:
        if not result or len(ingredients) > 9 or not all(isinstance(i, str) for i in ingredients):
            raise ValueError((kind, result, ingredients))
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(dict(source=SOURCE, items=items, recipes=entries), ensure_ascii=False,
                                 separators=(',', ':')), encoding='utf8')
    print(f'Catalog: {len(items)} items, {len(entries)} recipes and acquisition records')
