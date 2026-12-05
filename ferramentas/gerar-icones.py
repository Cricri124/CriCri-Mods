"""Recorta a arte existente. Pillow, sem rede, geração por IA ou arte substituta.
Execute da raiz: python ferramentas/gerar-icones.py
"""
from pathlib import Path
import hashlib
import json
import shutil
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'fusionApp/src/main/res'
OUT = ROOT / 'docs/icone-opcoes'
OUT.mkdir(parents=True, exist_ok=True)
source = OUT / 'arte-original.png'
if not source.exists():
    shutil.copyfile(RES / 'mipmap-mdpi/ic_launcher_foreground.png', source)
art = Image.open(source).convert('RGBA')
assert art.size == (1378, 1378), 'A arte mudou: revisar o recorte antes de gerar.'

# Contorno escuro do visor dentro da região conferida na arte. Preenche entre as
# bordas de cada linha: mantém todos os pixels internos, inclusive riscos e luzes.
mask = Image.new('L', art.size)
draw = ImageDraw.Draw(mask)
for y in range(400, 1018):
    xs = [x for x in range(405, 970) if max(art.getpixel((x, y))[:3]) < 115]
    if xs:
        draw.line((min(xs), y, max(xs), y), fill=255)
mask = mask.filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.MinFilter(5))
cut = art.copy()
cut.putalpha(mask)
cut = cut.crop(mask.getbbox())

def front(size, fraction):
    obj = cut.copy()
    obj.thumbnail((round(size * fraction), round(size * fraction)), Image.Resampling.LANCZOS)
    layer = Image.new('RGBA', (size, size))
    layer.alpha_composite(obj, ((size - obj.width) // 2, (size - obj.height) // 2))
    return layer

def legacy(size, bg):
    canvas = Image.new('RGBA', (size, size), bg)
    canvas.alpha_composite(front(size, .80))
    return canvas

art.resize((512, 512), Image.Resampling.LANCZOS).save(OUT / '01-arte-inteira.png')
legacy(512, '#101820').save(OUT / '02-visor-nave.png')
legacy(512, '#557B38').save(OUT / '03-visor-verde.png')

# No adaptive, toda a arte cabe no círculo seguro: diagonal < 66/108.
layer = front(432, .45)
(RES / 'drawable-nodpi').mkdir(exist_ok=True)
layer.save(RES / 'drawable-nodpi/icone_cricri_frente.png')
alpha = layer.getchannel('A')
bounds = alpha.getbbox()
assert ((bounds[2]-bounds[0])**2 + (bounds[3]-bounds[1])**2)**.5 <= 432*66/108
mono_alpha = alpha.point(lambda v: 255 if v >= 128 else 0)
inner = mono_alpha.filter(ImageFilter.MinFilter(9))
from PIL import ImageChops
outline = ImageChops.subtract(mono_alpha, inner)
# A rachadura central já faz parte do desenho. Mantém os seus pixels escuros.
dark = layer.convert('RGB').point(lambda v: v).convert('L').point(lambda v: 255 if v < 70 else 0)
dark = ImageChops.multiply(dark, mono_alpha)
mono = Image.new('RGBA', layer.size, 'white')
mono.putalpha(ImageChops.lighter(outline, dark))
mono.save(RES / 'drawable-nodpi/icone_cricri_mono.png')
preview = Image.new('RGBA', (512, 512), '#CADDE1')
themed = mono.resize((512, 512), Image.Resampling.LANCZOS)
ink = Image.new('RGBA', (512, 512), '#17313C')
ink.putalpha(themed.getchannel('A'))
preview.alpha_composite(ink)
preview.save(OUT / 'android-13-monocromatico.png')

# 05/12: o CriCri escolheu a 01 (a arte inteira, a mesma do app de hoje). O adaptive usa a arte inteira
# como fundo (o visor fica dentro da área segura) e a frente transparente; o splash usa a mesma arte.
art.resize((432, 432), Image.Resampling.LANCZOS).save(RES / 'drawable-nodpi/icone_cricri_arte.png')
for density, size in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)]:
    folder = RES / ('mipmap-' + density)
    folder.mkdir(exist_ok=True)
    art.resize((size, size), Image.Resampling.LANCZOS).save(folder / 'app_icon.png')

# Prévias das máscaras reais: o adaptive exibe a região central de 72/108.
adaptive = art.resize((432, 432), Image.Resampling.LANCZOS)
visible = adaptive.crop((72, 72, 360, 360)).resize((512, 512), Image.Resampling.LANCZOS)
for name, radius in [('redondo', 256), ('quadrado', 100)]:
    shape = Image.new('L', (512, 512))
    ImageDraw.Draw(shape).rounded_rectangle((0, 0, 511, 511), radius=radius, fill=255)
    p = visible.copy()
    p.putalpha(shape)
    p.save(OUT / ('aplicado-' + name + '.png'))

report = {'origem': 'arte-original.png', 'sha256': hashlib.sha256(source.read_bytes()).hexdigest(),
          'aplicada': '01-arte-inteira', 'adaptive': [432, 432], 'area_segura': 'diagonal da arte menor que 66/108',
          'previas': {p.name: list(Image.open(p).size) for p in OUT.glob('*.png') if p != source}}
(OUT / 'verificacao.json').write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print('Ícones e prévias gerados a partir da arte original.')
