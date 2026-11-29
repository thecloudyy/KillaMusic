"""Extract the supplied bird by chroma; preserve its photographed silhouette."""
from pathlib import Path
from PIL import Image
import shutil

ROOT = Path(__file__).resolve().parents[1]
source = ROOT / 'assets/source/bird-original.jpeg'
if not source.exists():
    source.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(Path(r'C:\Users\user\Downloads\WhatsApp Image 2026-11-28 at 02.56.47.jpeg'), source)
im = Image.open(source).convert('RGB')
mask = Image.new('L', im.size)
mask.putdata([round(max(0, min(1, (r-b-12)/58))*255) if r>g and g>b else 0 for r,g,b in im.getdata()])
box = mask.getbbox()
mask = mask.crop(box)
out = ROOT / 'assets/branding'
out.mkdir(parents=True, exist_ok=True)
for name, color in [('blue', '#2563eb'), ('white', '#ffffff')]:
    bird = Image.new('RGBA', mask.size, color)
    bird.putalpha(mask)
    bird.save(out / f'bird-{name}.png')
    canvas = Image.new('RGBA', (1024,1024), (0,0,0,0))
    bird.thumbnail((740,740), Image.Resampling.LANCZOS)
    # Resize from the source mask at high quality; no tracing or reshaping.
    scale = min(740/mask.width,740/mask.height)
    bird = Image.new('RGBA', (round(mask.width*scale),round(mask.height*scale)), color)
    bird.putalpha(mask.resize(bird.size, Image.Resampling.LANCZOS))
    canvas.alpha_composite(bird, ((1024-bird.width)//2,(1024-bird.height)//2))
    canvas.save(out / f'logo-{name}-1024.png')
icon = Image.new('RGBA',(1024,1024),'#2563eb')
icon.alpha_composite(Image.open(out / 'logo-white-1024.png'))
icon.save(out/'icon.png')
icon.save(out/'icon.ico',sizes=[(16,16),(24,24),(32,32),(48,48),(64,64),(128,128),(256,256)])
res=ROOT/'app/src/main/res'
for name in ['blue','white']:
    shutil.copyfile(out/f'logo-{name}-1024.png',res/f'drawable/bird_{name}.png')
for density, size in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
    folder=res/f'mipmap-{density}'
    folder.mkdir(exist_ok=True)
    icon.resize((size,size),Image.Resampling.LANCZOS).save(folder/'ic_launcher.png')
print(f'Bird crop {box}; branding generated in {out}')
