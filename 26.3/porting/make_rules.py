"""Build verified 26.3 JVM link changes from the pinned Minecraft and mod artifacts."""

from pathlib import Path
import sys
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classindex import index


P = 'net/minecraft/'
F = 'net/fabricmc/fabric/api/'
GL = 'com/mojang/blaze3d/'
RP = 'com/mojang/renderpearl/api/'
J = 'java/lang/'
U = 'java/util/'
COMPAT = 'port263/Compat'


def desc(result, *arguments):
    def t(name):
        return name if len(name) == 1 or name.startswith('[') else 'L' + name + ';'
    return '(' + ''.join(map(t, arguments)) + ')' + t(result)


class Rules:
    def __init__(self):
        self.entries = {}
        self.lambdas = []

    def method(self, owner, name, signature, target, new_name, new_desc=None, op='same'):
        self.entries['method', owner, name, signature] = (op, target, new_name, new_desc or signature, '')

    def rename(self, owner, name, new_name, result, *args):
        self.method(owner, name, desc(result, *args), owner, new_name)

    def bridge(self, owner, name, new_name, result, *args, static=False):
        self.method(owner, name, desc(result, *args), COMPAT, new_name,
                    desc(result, *args) if static else desc(result, owner, *args), op='static')

    def field(self, owner, name, signature, target, new_name, new_type=None, value='', op='same'):
        self.entries['field', owner, name, signature] = (op, target, new_name, new_type or signature, value)

    def define(self, owner, name, signature, new_name):
        self.entries['definition', owner, name, signature] = ('same', owner, new_name, signature, '')

    def lambda_(self, owner, name, new_name):
        self.lambdas.append(('lambda', owner, name, new_name))

    def selector(self, mixin, old, new):
        self.lambdas.append(('selector', mixin, old, new))

    def save(self, path):
        tuples = [(*key, *value) for key, value in self.entries.items()] + self.lambdas
        path.write_text(''.join('\t'.join(row) + '\n' for row in tuples), encoding='utf8')


def add_shared(rules):
    mc = P + 'client/Minecraft'
    options = P + 'client/Options'
    g = P + 'client/gui/'
    gfx, font, gui, screen = (g + name for name in ('GuiGraphicsExtractor', 'Font', 'Gui', 'screens/Screen'))
    text = P + 'network/chat/Component'
    text_run = P + 'util/FormattedCharSequence'
    identifier = P + 'resources/Identifier'
    pose = GL + 'vertex/PoseStack'
    item, stack = P + 'world/item/Item', P + 'world/item/ItemStack'
    block, state = P + 'world/level/block/Block', P + 'world/level/block/state/BlockState'
    fmt = P + 'ChatFormatting'
    event = F + 'event/Event'
    rules.field(mc, 'screen', 'L' + screen + ';', COMPAT, 'screen', desc(screen, mc), op='static')
    rules.bridge(mc, 'setScreen', 'setScreen', 'V', screen)
    rules.bridge(mc, 'getOverlay', 'overlay', g + 'screens/Overlay')
    rules.field(options, 'hideGui', 'Z', COMPAT, 'hideGui', desc('Z', options), op='static')
    for old, name, ret, args in (
        ('getChat', 'chat', g + 'components/ChatComponent', ()),
        ('getTabList', 'tabList', g + 'components/PlayerTabOverlay', ()),
        ('setSubtitle', 'subtitle', 'V', (text,)),
        ('setTitle', 'title', 'V', (text,)),
        ('setTimes', 'titleTimes', 'V', ('I', 'I', 'I')),
    ):
        rules.bridge(gui, old, name, ret, *args)
    rules.bridge(P + 'client/player/LocalPlayer', 'displayClientMessage', 'displayMessage', 'V', text, 'Z')
    rules.rename(g + 'components/ChatComponent', 'addMessage', 'addClientSystemMessage', 'V', text)
    rules.rename(g + 'components/ChatComponent', 'addMessage', 'addPlayerMessage', 'V', text,
                 P + 'network/chat/MessageSignature', P + 'client/multiplayer/chat/GuiMessageTag')
    for text_type in (J + 'String', text, text_run):
        rules.rename(gfx, 'drawString', 'text', 'V', font, text_type, 'I', 'I', 'I')
        rules.rename(gfx, 'drawString', 'text', 'V', font, text_type, 'I', 'I', 'I', 'Z')
        rules.rename(gfx, 'drawCenteredString', 'centeredText', 'V', font, text_type, 'I', 'I', 'I')
    rules.bridge(gfx, 'drawString', 'drawString', 'I', font, J + 'String', 'I', 'I', 'I', 'Z')
    for flags in ((), ('Z',)):
        rules.bridge(gfx, 'drawString', 'drawOrdered', 'I', font, text_run, 'I', 'I', 'I', *flags)
    rules.rename(gfx, 'renderItem', 'item', 'V', stack, 'I', 'I')
    for count in ((), (J + 'String',)):
        rules.rename(gfx, 'renderItemDecorations', 'itemDecorations', 'V', font, stack, 'I', 'I', *count)
    rules.rename(gfx, 'submitOutline', 'outline', 'V', 'I', 'I', 'I', 'I', 'I')
    rules.rename(gfx, 'flush', 'nextStratum', 'V')
    rules.bridge(gfx, 'drawManaged', 'drawManaged', 'V', J + 'Runnable')
    rules.bridge(gfx, 'pose', 'guiPose', pose)
    for arguments in (
        ('I', 'I', 'F', 'F', 'I', 'I', 'I', 'I'),
        ('I', 'I', 'I', 'I', 'F', 'F', 'I', 'I', 'I', 'I'),
        ('I', 'I', 'I', 'I', 'I', 'I'),
    ):
        rules.bridge(gfx, 'blit', 'drawTexture', 'V', identifier, *arguments)
    rules.bridge(gfx, 'renderTooltip', 'tooltip', 'V', font, U + 'List', 'I', 'I',
                 g + 'screens/inventory/tooltip/ClientTooltipPositioner', identifier)
    gui_state = P + 'client/renderer/state/gui/GuiRenderState'
    rules.method(gfx, '<init>', desc('V', mc, gui_state), gfx, '<init>',
                 desc('V', mc, gui_state, 'I', 'I'), op='pushTwoZeroes')
    rules.rename(gui_state, 'submitGuiElement', 'addGuiElement', 'V', P + 'client/renderer/state/gui/GuiElementRenderState')
    for old, new, type_ in (('getPosition', 'position', P + 'world/phys/Vec3'), ('getXRot', 'xRot', 'F'),
                            ('getYRot', 'yRot', 'F'), ('getEntity', 'entity', P + 'world/entity/Entity')):
        rules.rename(P + 'client/Camera', old, new, type_)
    rules.rename(P + 'client/renderer/GameRenderer', 'getMainCamera', 'mainCamera', P + 'client/Camera')
    rules.rename(pose, 'mulPose', 'rotate', 'V', 'org/joml/Quaternionfc')
    rules.method(pose, 'mulPose', desc('V', 'org/joml/Quaternionf'), pose, 'rotate', desc('V', 'org/joml/Quaternionfc'))
    rules.method(pose, 'mulPose', desc('V', 'org/joml/Matrix4f'), pose, 'mulPose', desc('V', 'org/joml/Matrix4fc'))
    vertex = GL + 'vertex/VertexConsumer'
    rules.method(vertex, 'addVertexWith2DPose', desc(vertex, 'org/joml/Matrix3x2f', 'F', 'F'), vertex,
                 'addVertexWith2DPose', desc(vertex, 'org/joml/Matrix3x2fc', 'F', 'F'))
    sr = g + 'navigation/ScreenRectangle'
    rules.method(sr, 'transformMaxBounds', desc(sr, 'org/joml/Matrix3x2f'), sr, 'transformMaxBounds',
                 desc(sr, 'org/joml/Matrix3x2fc'))
    rules.bridge(P + 'util/Util$OS', 'openUri', 'openUri', 'V', J + 'String')
    rules.bridge(stack, 'is', 'itemIs', 'Z', item)
    rules.bridge(state, 'is', 'blockIs', 'Z', block)
    rules.bridge(fmt, 'getByName', 'formatByName', fmt, J + 'String', static=True)
    rules.bridge(fmt, 'getById', 'formatById', fmt, 'I', static=True)
    rules.bridge(fmt, 'getChar', 'formatChar', 'C')
    rules.bridge(fmt, 'getColor', 'formatColor', J + 'Integer')
    rules.bridge(P + 'world/scores/DisplaySlot', 'teamColorToSlot', 'teamSlot', P + 'world/scores/DisplaySlot', fmt,
                 static=True)
    rules.bridge(P + 'world/scores/PlayerTeam', 'getColor', 'teamColor', fmt)
    for math in ('cos', 'sin'):
        mth = P + 'util/Mth'
        rules.method(mth, math, '(F)F', mth, math, '(D)F', op='f2d')
    for old, new, type_ in (
        ('getCount', 'count', 'I'), ('getParticle', 'particle', P + 'core/particles/ParticleOptions'),
        ('getX', 'x', 'D'), ('getY', 'y', 'D'), ('getZ', 'z', 'D'),
        ('getXDist', 'xDist', 'F'), ('getYDist', 'yDist', 'F'), ('getZDist', 'zDist', 'F'),
    ):
        rules.rename(P + 'network/protocol/game/ClientboundLevelParticlesPacket', old, new, type_)
    rules.bridge(P + 'network/protocol/game/ClientboundLevelParticlesPacket', 'getMaxSpeed', 'particleSpeed', 'F')
    rules.bridge(P + 'world/entity/InterpolationHandler', 'position', 'interpolationPosition', P + 'world/phys/Vec3')
    rules.rename(P + 'client/multiplayer/MultiPlayerGameMode', 'handleInventoryMouseClick', 'handleContainerInput',
                 'V', 'I', 'I', 'I', P + 'world/inventory/ContainerInput', P + 'world/entity/player/Player')
    rules.rename(P + 'client/sounds/SoundManager', 'playDelayed', 'playDelayed', 'V',
                 P + 'client/resources/sounds/SoundInstance', 'I')
    rules.bridge(P + 'client/sounds/SoundManager', 'play', 'playSound', 'V', P + 'client/resources/sounds/SoundInstance')
    rules.rename(P + 'sounds/SoundEvent', 'getLocation', 'location', identifier)
    rules.rename(P + 'client/resources/sounds/SoundInstance', 'getLocation', 'getIdentifier', identifier)
    rules.rename(P + 'world/entity/player/Inventory', 'getSelected', 'getSelectedItem', stack)
    rules.rename(g + 'screens/inventory/InventoryScreen', 'renderEntityInInventoryFollowsMouse',
                 'extractEntityInInventoryFollowsMouse', 'V', gfx, 'I', 'I', 'I', 'I', 'I', 'F', 'F', 'F',
                 P + 'world/entity/LivingEntity')
    rules.rename(F + 'client/keymapping/v1/KeyMappingHelper', 'registerKeyBinding', 'registerKeyMapping',
                 P + 'client/KeyMapping', P + 'client/KeyMapping')
    level_events = F + 'client/event/lifecycle/v1/ClientLevelEvents'
    rules.field(level_events, 'AFTER_CLIENT_WORLD_CHANGE', 'L' + event + ';', level_events, 'AFTER_CLIENT_LEVEL_CHANGE')
    rules.lambda_(level_events + '$AfterClientLevelChange', 'afterWorldChange', 'afterLevelChange')
    screen_events = F + 'client/screen/v1/ScreenEvents'
    for when in ('after', 'before'):
        rules.rename(screen_events, when + 'Render', when + 'Extract', event, screen)
        rules.lambda_(screen_events + '$' + when.title() + 'Extract', when + 'Render', when + 'Extract')
    rules.rename(F + 'client/screen/v1/Screens', 'getButtons', 'getWidgets', U + 'List', screen)
    hud = F + 'client/rendering/v1/hud/HudElement'
    rules.rename(hud, 'render', 'extractRenderState', 'V', gfx, P + 'client/DeltaTracker')
    rules.lambda_(hud, 'render', 'extractRenderState')
    kb_type = GL + 'platform/InputConstants$Type'
    rules.field(kb_type, 'KEYSYM', 'L' + kb_type + ';', kb_type, 'KEYBOARD')
    rules.rename(P + 'client/input/KeyEvent', 'scancode', 'key', 'I')
    rules.bridge(P + 'client/input/KeyEvent', 'key', 'legacyKey', 'I')
    rules.bridge(P + 'client/input/KeyEvent', 'modifiers', 'legacyModifiers', 'I')
    rules.bridge(GL + 'platform/InputConstants', 'isKeyDown', 'keyDown', 'Z', GL + 'platform/Window', 'I', static=True)
    rules.bridge('org/lwjgl/glfw/GLFW', 'glfwGetMouseButton', 'mouseState', 'I', 'J', 'I', static=True)
    mapping = P + 'client/KeyMapping'
    category = mapping + '$Category'
    for key_args in ((J + 'String', kb_type, 'I', J + 'String'), (J + 'String', kb_type, 'I', category),
                     (J + 'String', 'I', category)):
        rules.method(mapping, '<init>', desc('V', *key_args), COMPAT, 'keyMapping', desc(mapping, *key_args),
                     op='constructor')
    buffer_source = 'port263/LegacyBuffers'
    world_text = (J + 'String', 'F', 'F', 'I', 'Z', 'org/joml/Matrix4f', buffer_source, font + '$DisplayMode', 'I', 'I')
    for result, wrapper in (('V', 'drawText'), ('I', 'drawTextAndMeasure')):
        rules.method(font, 'drawInBatch', desc(result, *world_text), buffer_source, wrapper,
                     desc(result, font, *world_text), op='static-interface')
    geometry = 'port263/LegacyGeometry'
    vertex = GL + 'vertex/VertexConsumer'
    box = P + 'world/phys/AABB'
    rules.rename(geometry, 'addChainedFilledBoxVertices', 'filledBox', 'V', pose, vertex, *'DDDDDDFFFF')
    rules.rename(geometry, 'renderLineBox', 'lineBox', 'V', pose + '$Pose', vertex, *'DDDDDDFFFF')
    rules.rename(geometry, 'renderLineBox', 'lineBox', 'V', pose + '$Pose', vertex, box, *'FFFF')
    for old, new, args in (('addChainedFilledBoxVertices', 'filledBox', tuple('DDDDDDFFFF')),
                           ('renderLineBox', 'lineBox', (box, *'FFFF'))):
        shape = desc('V', pose, vertex, *args)
        rules.method(P + 'client/renderer/LevelRenderer', old, shape, geometry, new)
    layer = P + 'client/renderer/rendertype/RenderType'
    layer_factory = layer + 's'
    for method, args in (('beaconBeam', (identifier, 'Z')), ('lines', ()), ('debugFilledBox', ()), ('debugQuads', ())):
        rules.method(layer, method, desc(layer, *args), layer_factory, method)
    rules.bridge(layer, 'bufferSize', 'bufferSize', 'I')
    rules.bridge(RP + 'commands/CommandEncoder', 'clearColorTexture', 'clearColorTexture', 'V', RP + 'textures/GpuTexture', 'I')
    rules.bridge(P + 'nbt/CompoundTag', 'remove', 'nbtRemove', 'V', J + 'String')
    rules.bridge(P + 'nbt/ListTag', 'add', 'nbtListAdd', 'Z', J + 'Object')
    cycle = g + 'components/CycleButton'
    rule = desc('port263/LegacyCycle', U + 'function/Function')
    rules.method(cycle, 'builder', rule, 'port263/LegacyCycle', 'builder')


def add_nef(rules):
    g = P + 'client/gui/'
    # These are reads made by the old mod, including the bundled MoulConfig.
    # Keep original SDL events intact when the mod delegates to vanilla.
    rules.bridge(P + 'client/input/MouseButtonEvent', 'button', 'legacyMouse', 'I')
    input_adapter = 'com/nef/notenoughfakepixel/platform/NefInput'
    key = P + 'client/input/KeyEvent'
    constants = GL + 'platform/InputConstants'
    rules.method(key, '<init>', '(III)V', input_adapter, 'event', desc(key, *'III'), op='constructor')
    rules.method(key, 'key', '()I', input_adapter, 'key', desc('I', key), op='static')
    rules.method(constants, 'isKeyDown', desc('Z', GL + 'platform/Window', 'I'), input_adapter, 'held')
    rules.method(constants + '$Type', 'getOrCreate', desc(constants + '$Key', 'I'), input_adapter, 'binding',
                 desc(constants + '$Key', constants + '$Type', 'I'), op='static')
    rules.method(constants + '$Key', 'getValue', '()I', input_adapter, 'value',
                 desc('I', constants + '$Key'), op='static')
    helper = 'com/nef/notenoughfakepixel/platform/NefGuiCompat'
    game_renderer = P + 'client/renderer/GameRenderer'
    render_state = P + 'client/renderer/state/gui/GuiRenderState'
    rules.field(game_renderer, 'guiRenderState', 'L' + render_state + ';', helper, 'guiRenderState',
                desc(render_state, game_renderer), op='static')
    gfx = g + 'GuiGraphicsExtractor'
    args = RP + 'pipeline/RenderPipeline', g + 'render/TextureSetup', *'IIIII', J + 'Integer'
    rules.method(gfx, 'submitColoredRectangle', desc('V', *args), helper, 'submitColoredRectangle',
                 desc('V', gfx, *args), op='static')
    texture = P + 'client/renderer/texture/AbstractTexture'
    rules.method(texture, 'setFilter', '(ZZ)V', helper, 'setFilter', desc('V', texture, 'Z', 'Z'), op='static')
    rules.selector('ClientPlayNetworkHandlerMixin',
                   'Lnet/minecraft/world/entity/player/Inventory;setStack(ILnet/minecraft/world/item/ItemStack;)V',
                   'Lnet/minecraft/world/entity/player/Inventory;setItem(ILnet/minecraft/world/item/ItemStack;)V')
    rules.selector('ClientPlayerEntityMixin', 'tickMovement', 'aiStep')
    rules.selector('ClientPlayerInteractionManagerMixin', 'handleInventoryMouseClick', 'handleContainerInput')
    rules.selector('ClientPlayerInteractionManagerMixin', 'interactAt', 'interact')
    rules.selector('DrawContextMixin',
                   'renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V',
                   'item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V')
    rules.selector('DrawContextMixin',
                   'renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V',
                   'itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V')
    rules.selector('DrawContextMixin', 'renderTooltip', 'tooltip')
    rules.selector('LivingEntityMixin', 'getCurrentSwingDuration', 'getModifiedSwingDuration')
    rules.selector('LivingEntityMixin', 'handleStatus', 'handleEntityEvent')


def moved_fields(rules, missing):
    owners = {
        P + 'world/item/Items': ('item', P + 'world/item/Item'),
        P + 'world/level/block/Blocks': ('block', P + 'world/level/block/Block'),
        P + 'sounds/SoundEvents': ('sound', P + 'sounds/SoundEvent'),
    }
    for line in missing.read_text(encoding='utf8').splitlines():
        tag, owner, field, signature, *_ = line.split('\t')
        if tag != '9':
            continue
        if owner == P + 'world/entity/EntityType':
            rules.field(owner, field, signature, P + 'world/entity/EntityTypes', field)
        elif owner in owners:
            wrapper, target = owners[owner]
            key = 'entity.cat.ambient' if field == 'CAT_AMBIENT' else field.lower()
            if signature == 'L' + target + ';':
                rules.field(owner, field, signature, COMPAT, wrapper, desc(target, J + 'String'), key, 'static')


def own_overrides(rules, jar, game):
    with ZipFile(jar) as archive:
        local = index(archive)
    with ZipFile(game) as archive:
        vanilla = index(archive, P + 'client/gui/')
    g = P + 'client/gui/'
    gfx = g + 'GuiGraphicsExtractor'
    screens = {g + 'screens/Screen', g + 'components/AbstractWidget', g + 'components/Renderable'}

    def renderable(name, seen):
        if name in screens:
            return True
        if name in seen:
            return False
        seen.add(name)
        cls = local.get(name) or vanilla.get(name)
        return cls is not None and any(renderable(parent, seen) for parent in cls.parents)

    for name in (*local, *vanilla):
        if not renderable(name, set()):
            continue
        for old, new, signature in (
            ('render', 'extractRenderState', desc('V', gfx, 'I', 'I', 'F')),
            ('renderBackground', 'extractBackground', desc('V', gfx, 'I', 'I', 'F')),
            ('renderWidget', 'extractWidgetRenderState', desc('V', gfx, 'I', 'I', 'F')),
            ('renderLabels', 'extractLabels', desc('V', gfx, 'I', 'I')),
            ('renderTooltip', 'extractTooltip', desc('V', gfx, 'I', 'I')),
        ):
            rules.method(name, old, signature, name, new)
            if name in local and (old, signature) in local[name].methods:
                rules.define(name, old, signature, new)


def main():
    root = Path(__file__).resolve().parent
    work = root.parent
    game = work / 'fabric-26.3-libs' / 'minecraft-client.jar'
    for name, report in (('notenoughfakepixel', 'nef'),):
        jar = root / f'{name}-mapped-inspection.jar'
        rules = Rules()
        add_shared(rules)
        add_nef(rules)
        moved_fields(rules, root / f'{report}-missing.tsv')
        own_overrides(rules, jar, game)
        rules.save(root / f'{name}-rewrites.tsv')
        print(f'{name}: configured {len(rules.entries)} method and field transformations')


if __name__ == '__main__':
    main()
