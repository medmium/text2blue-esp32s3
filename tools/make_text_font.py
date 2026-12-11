"""Build the receiver's fixed-size screen font from Noto Sans CJK SC and the GBK table."""
from pathlib import Path
from argparse import ArgumentParser
import re, struct, subprocess
from PIL import Image, ImageDraw, ImageFont

root = Path(__file__).resolve().parents[1]
args = ArgumentParser(description=__doc__)
args.add_argument('--font', default='/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc')
args.add_argument('--face', type=int, default=2)
p = args.parse_args()
f = ImageFont.truetype(p.font, 16, index=p.face)
coverage = set()
for ran in subprocess.check_output(['fc-query','--index',str(p.face),'--format','%{charset}',p.font],text=True).split():
    v = [int(i,16) for i in ran.split('-')]
    coverage.update(range(v[0],v[-1]+1))
gbk = {int(x,16) for x in re.findall(r'0x([a-fA-F0-9]+)',(root/'include/gbk_table.inc').read_text())}
extras = sorted(((gbk | {0x20ac}) & coverage) - set(range(0x4e00,0xa000)) - set(range(128)))
def glyph(cp,narrow):
    size = 8 if narrow else 16
    ch=chr(cp)
    img=Image.new('L',(16,16))
    ImageDraw.Draw(img).text((0,13),ch,font=f,anchor='ls',fill=255)
    if narrow:
        extent=max(1,min(16,int(f.getlength(ch)+.8)))
        fit=img.crop((0,0,extent,16)).resize((min(8,extent),16),Image.Resampling.LANCZOS)
        img=Image.new('L',(8,16));img.paste(fit,(0,0))
    return img.point(lambda a:255 if a>=78 else 0).convert('1').tobytes()
out=root/'assets/receiver-text.fnt'
# Header: little-endian extra count, codepoints, ASCII 8x16, CJK 16x16, extra 16x16.
with out.open('wb') as fp:
    fp.write(struct.pack('<H',len(extras))+b''.join(struct.pack('<H',c) for c in extras))
    for cp in range(32,127): fp.write(glyph(cp,True))
    for cp in range(0x4e00,0xa000): fp.write(glyph(cp,False))
    for cp in extras: fp.write(glyph(cp,False))
print(f'{out.name}: {out.stat().st_size} bytes, {len(extras)} additional glyphs')
