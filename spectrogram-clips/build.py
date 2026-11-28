#!/usr/bin/env python3
"""Build a Patchbay mod against the user's original macOS Bitwig 6.1.7 JAR."""
import argparse, json, shutil, subprocess
from pathlib import Path

root = Path(__file__).resolve().parent
p = argparse.ArgumentParser()
p.add_argument('--bitwig', type=Path, required=True, help='Directory containing original bitwig.jar and libs.jar')
p.add_argument('--patchbay', type=Path, required=True)
a = p.parse_args()
bitwig, patchbay = a.bitwig.resolve(), a.patchbay.resolve()
build = root/'build'; build.mkdir(exist_ok=True)
classes = build/'classes'
if classes.exists(): shutil.rmtree(classes)
classes.mkdir()
def run(*cmd): subprocess.run([str(x) for x in cmd], check=True)
kit = patchbay/'modkit/bml-modkit.jar'
run('java','-jar',kit,'compile-jar',bitwig/'bitwig.jar',build/'compile.jar')
cp = ':'.join(map(str,[build/'compile.jar',bitwig/'libs.jar',patchbay/'modkit/bml-api.jar',patchbay/'mods/preferences-composition-framework/helper.jar',patchbay/'mods/action-menu-composition-framework/helper.jar']))
run('javac','--release','21','-cp',cp,'-d',classes,*sorted((root/'src').rglob('*.java')))
run('java','-jar',kit,'finish',classes,build/'hooks.json',bitwig/'bitwig.jar',bitwig/'libs.jar',patchbay/'mods/preferences-composition-framework/helper.jar',patchbay/'mods/action-menu-composition-framework/helper.jar')
data = json.loads((build/'hooks.json').read_text())
targets = {}
def target(value):
    for k,v in targets.items():
        if v == value: return k
    k = 'target-'+str(len(targets)+1); targets[k]=value; return k
hooks=[]
for h in data['hooks']:
    h=dict(h); h.pop('helper_class',None); h['target']=target(h['target'])
    if 'match' in h:
        m=h['match']; h['match']={'opcode':m['opcode'],'target':target(m['target']),'occurrence':m['occurrence']}
    hooks.append(h)
manifest={'manifest_version':2,
    'mod':{'id':'spectrogram-clips','name':'Audio Clips: Spectrogram Prototype','version':'0.3.0-dev.19',
           'author':'Palette','description':'Source spectrogram with fade-aware caching and appearance controls; macOS 6.1.7.'},
    'built_against':{'bitwig_version':'6.1.7','platform':'macos','architecture':'universal'},
    'helper':{'jar':'helper.jar','class':'uk.co.palette.spectrogram.SpectrogramHooks'},
    'hooks':hooks,'opens':[target(x) for x in data['access']],'targets':targets}
manifest['requires']=[{'id':i,'min_version':v} for i,v in [('preferences-composition-framework','1.0.0'),('action-menu-composition-framework','0.6.0-dev.2')]]
manifest['registrations']=[{'id':k,'consumer':i,'descriptor':k+'.properties','jar':'helper.jar'} for k,i in [('preferences','preferences-composition-framework'),('actions','action-menu-composition-framework')]]
out=build/'mods/spectrogram-clips'; out.mkdir(parents=True,exist_ok=True)
for k,cls in [('preferences','SpectrogramSettings'),('actions','ClipViewActions')]:
    (out/(k+'.properties')).write_text('api.version=1\nprovider.class=uk.co.palette.spectrogram.'+cls+'\n')
(out/'mod.json').write_text(json.dumps(manifest,indent=2)+'\n')
run('jar','cf',out/'helper.jar','-C',classes,'.')
for name in ['README.md','NOTICE.md','VALIDATION.md']:
    if (root/name).exists(): shutil.copy2(root/name,out/name)
print('MOD_BUILD_OK',out)
