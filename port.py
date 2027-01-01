# Dipakai GitHub Actions: nyesuaiin source (basis 26.3) ke versi lain.
import sys, glob, zipfile, pathlib, os

mc = sys.argv[1]
src = pathlib.Path('src/main/java/animedraft')

def edit(name, old, new):
    p = src / name
    s = p.read_text(encoding='utf-8')
    if old not in s:
        sys.exit(f'port.py: tidak ketemu di {name}: {old}')
    p.write_text(s.replace(old, new), encoding='utf-8')

def find_class(simple):
    roots = ['.gradle', os.path.expanduser('~/.gradle')]
    for root in roots:
        for jar in glob.glob(root + '/**/*.jar', recursive=True, include_hidden=True):
            try:
                for n in zipfile.ZipFile(jar).namelist():
                    if n.endswith('/' + simple + '.class') and n.startswith(('net/minecraft/', 'com/mojang/')):
                        return n[:-6].replace('/', '.')
            except zipfile.BadZipFile:
                pass
    sys.exit('port.py: class tidak ketemu: ' + simple)

if mc == '26.1':
    edit('DraftClient.java', 'client.gui.screen()', 'client.screen')
    edit('DraftClient.java', 'client.gui.setScreen', 'client.setScreen')

if mc == '26.4':
    # 26.4 wants a Holder for UI sounds
    for screen in ('DraftScreen.java', 'BattleScreen.java'):
        edit(screen, 'SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("animedraft", id))',
             'net.minecraft.core.Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("animedraft", id)))')
        edit(screen, 'extractBackground(GuiGraphicsExtractor graphics, int x, int y, float delta) {',
             'extractBackground(GuiGraphicsExtractor graphics) {')
        edit(screen, 'extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float delta) {',
             'extractRenderState(GuiGraphicsExtractor graphics) {\n        int x = graphics.mouseX(), y = graphics.mouseY();')
        edit(screen, 'net.minecraft.client.renderer.RenderPipelines', 'net.minecraft.client.gui.GuiPipeline')
        edit(screen, 'RenderPipelines.GUI_TEXTURED', 'GuiPipeline.TEXTURED')
    edit('DraftClient.java', 'import net.minecraft.client.renderer.texture.DynamicTexture;',
         f"import {find_class('TextureResources')};\nimport {find_class('ExternalTextureProvider')};")
    edit('DraftClient.java', 'register(id, new DynamicTexture(() -> "animedraft", image));',
         'registerProvider(id, new ExternalTextureProvider(TextureResources.from2dImage(() -> "animedraft", image)));')

# sounds.json: sounds/<name>.ogg if you added one, otherwise a vanilla sound
import json
SOUNDS = {'swap': 'block.bell.use', 'timer': 'block.note_block.bit', 'throw': 'entity.ender_pearl.throw', 'place': 'block.amethyst_block.place', 'drum': 'block.note_block.basedrum', 'rare': 'block.note_block.chime', 'epic': 'block.beacon.activate', 'legendary': 'item.totem.use', 'secret': 'entity.ender_dragon.growl', 'common': 'entity.experience_orb.pickup', 'rank': 'block.note_block.pling', 'detail': 'entity.player.levelup', 'click': 'ui.button.click', 'spin': 'block.note_block.hat', 'winner': 'ui.toast.challenge_complete'}
assets = pathlib.Path('src/main/resources/assets/animedraft')
(assets / 'sounds').mkdir(parents=True, exist_ok=True)
(assets / 'sounds.json').write_text(json.dumps({
    name: {'sounds': ['animedraft:' + name] if (assets / 'sounds' / (name + '.ogg')).is_file()
           else [{'name': 'minecraft:' + vanilla, 'type': 'event'}]}
    for name, vanilla in SOUNDS.items()}, indent=2))

# effect textures and item models for the custom ability visuals
exec(pathlib.Path('fxart.py').read_text(encoding='utf-8'))
