"""Verificação estática do rework; NÃO executa Gradle, javac, emulador ou rede."""
from pathlib import Path
import json
import re
import subprocess
import xml.etree.ElementTree as E
from PIL import Image

ROOT=Path(__file__).resolve().parents[1]
RES=ROOT/'fusionApp/src/main/res'
A='{http://schemas.android.com/apk/res/android}'
defs={}
xmls=list(RES.rglob('*.xml'))+[ROOT/'fusionApp/src/main/AndroidManifest.xml']
errors=[]
for p in RES.rglob('*'):
    if not p.is_file():continue
    kind=p.parent.name.split('-')[0]
    if kind!='values':defs.setdefault(kind,set()).add(p.stem)
for p in xmls:
    root=E.parse(p).getroot()
    if p.parent.name.startswith('values'):
        seen=set()
        for n in root:
            kind=n.get('type') if n.tag=='item' else n.tag
            name=n.get('name')
            if name:
                if (kind,name) in seen:errors.append(f'{p.name}: duplicado {kind}/{name}')
                seen.add((kind,name));defs.setdefault(kind,set()).add(name)
    local_ids=set()
    for n in root.iter():
        value=n.get(A+'id','')
        if value.startswith('@+id/'):
            name=value[5:];defs.setdefault('id',set()).add(name)
            if name in local_ids:errors.append(f'{p.name}: id duplicado {name}')
            local_ids.add(name)
    if any(n.tag=='gradient' for n in root.iter()):errors.append(f'{p.name}: gradiente decorativo')

external_prefix=('Widget.Material','Theme.Material','ThemeOverlay.Material','TextAppearance.Material','ShapeAppearance.Material')
for p in xmls:
    for kind,name in re.findall(r'@(?:\+)?([a-z]+)/([A-Za-z0-9_.]+)',p.read_text(encoding='utf-8')):
        if name not in defs.get(kind,set()) and not name.startswith(external_prefix):errors.append(f'{p.relative_to(ROOT)}: referência ausente {kind}/{name}')
for p in (ROOT/'fusionApp/src').rglob('*.java'):
    # Ignora recursos explicitamente qualificados por android/androidx/material.
    for kind,name in re.findall(r'(?<![\w.])R\.(id|string|layout|drawable|color|mipmap|style)\.([A-Za-z0-9_]+)',p.read_text(encoding='utf-8')):
        names=defs.get(kind,set())
        found=name in names or kind=='style' and name in {n.replace('.','_') for n in names}
        if not found:errors.append(f'{p.name}: recurso ausente {kind}/{name}')

def depth(node):return 1+max((depth(n) for n in node),default=0)
layouts={}
for p in (RES/'layout').glob('*.xml'):
    rel=p.relative_to(ROOT).as_posix();root=E.parse(p).getroot()
    old=subprocess.run(['git','show','HEAD:'+rel],cwd=ROOT,capture_output=True).stdout
    item={'nos':sum(1 for _ in root.iter()),'profundidade':depth(root)}
    if old:
        base=E.fromstring(old);item.update(nos_antes=sum(1 for _ in base.iter()),profundidade_antes=depth(base))
    layouts[p.name]=item

icons={}
for p in (ROOT/'docs/icone-opcoes').glob('*.png'):
    with Image.open(p) as im:
        im.load();icons[p.name]=list(im.size)
        if p.name!='arte-original.png' and im.size!=(512,512):errors.append(f'{p.name}: não tem 512x512')
for folder in ['mipmap-anydpi-v26','mipmap-anydpi-v33']:
    for name in ['app_icon','app_icon_round']:
        root=E.parse(RES/folder/(name+'.xml')).getroot()
        if root.find('background') is None or root.find('foreground') is None:errors.append('Adaptive incompleto')
        if folder.endswith('33') and root.find('monochrome') is None:errors.append('Monocromático ausente')

styles=E.parse(RES/'values/styles.xml').getroot()
known={n.get('name') for n in styles}
aar_root=Path.home()/'.gradle/caches/modules-2/files-2.1/com.google.android.material/material/1.14.0'
deps=list(aar_root.rglob('*.aar'))
if deps:
    import zipfile
    with zipfile.ZipFile(deps[0]) as z:
        known.update(n.get('name') for n in E.fromstring(z.read('res/values/values.xml')) if n.tag=='style')
    for n in styles:
        parent=n.get('parent','')
        if parent and not parent.startswith(('android:','@style/')) and parent not in known:errors.append('Estilo pai ausente: '+parent)

report={'tipo':'verificação estática; sem compilação ou execução de testes JVM','xmls_lidos':len(xmls),'layouts':layouts,'icones':icons,'erros':sorted(set(errors))}
(ROOT/'docs/VERIFICACAO-DESIGN.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'xmls':len(xmls),'erros':report['erros'],'layouts':len(layouts),'pngs':len(icons)},ensure_ascii=True))
raise SystemExit(1 if errors else 0)
