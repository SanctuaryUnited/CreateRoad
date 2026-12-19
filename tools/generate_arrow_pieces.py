from PIL import Image,ImageDraw
from pathlib import Path
import json, math
p=Path(__file__).resolve().parents[1]/'src/main/resources/assets/create_roads';tex=p/'textures/block'
S=16
masks={}
def make(kind):
 a=Image.new('RGBA',(16,16));d=ImageDraw.Draw(a)
 if kind=='arrow_head':
  hi=Image.new('RGBA',(64,64));ImageDraw.Draw(hi).polygon([(32,0),(60,32),(40,28),(40,64),(24,64),(24,28),(4,32)],fill='white');a=hi.resize((16,16),Image.Resampling.NEAREST)
 elif kind=='arrow_neck':d.rectangle((6,0,9,15),fill='white')
 else:
  # The quarter-turn is sampled at pixel centers; all ports use the same [6,10) interval.
  for y in range(16):
   for x in range(16):
    r=math.hypot(x+.5, y+.5-16);left=(6<=r<10 and y>=6 and x<10)
    right=(6<=math.hypot(x+.5-16,y+.5-16)<10 and y>=6 and x>=6)
    stem=6<=x<10
    on={'arrow_corner':left,'arrow_branch_left':stem or left,'arrow_branch_right':stem or right,'arrow_fork':left or right,'arrow_branch_three':stem or left or right}[kind]
    if on:a.putpixel((x,y),(255,255,255,255))
 return a
variants=json.loads((p/'blockstates/road_marking.json').read_text())
base=json.loads((p/'models/block/mark_arrow.json').read_text())
item=json.loads((p/'models/item/road_marking.json').read_text());item['overrides']=[]
names=['arrow_head','arrow_neck','arrow_corner','arrow_branch_left','arrow_branch_right','arrow_fork','arrow_branch_three']
labels=['Arrow Head','Arrow Neck','Arrow Corner','Arrow Branch Left','Arrow Branch Right','Arrow Fork','Three-Way Arrow Branch']
lang=json.loads((p/'lang/en_us.json').read_text())
for index,(kind,label) in enumerate(zip(names,labels)):
 a=make(kind);a.save(tex/f'mark_{kind}.png');masks[kind]=a
 m=json.loads(json.dumps(base));m['textures']['mark']='create_roads:block/mark_'+kind
 (p/'models/block'/f'mark_{kind}.json').write_text(json.dumps(m,indent=2))
 for direction,rotation in [('north',0),('east',90),('south',180),('west',270)]:variants['variants'][f'facing={direction},pattern={kind}']={'model':'create_roads:block/mark_'+kind,'y':rotation}
 (p/'models/item'/f'{kind}.json').write_text(json.dumps({'parent':'minecraft:item/generated','textures':{'layer0':'create_roads:block/mark_'+kind}},indent=2))
 item['overrides'].append({'predicate':{'custom_model_data':index+1},'model':'create_roads:item/'+kind})
 lang['item.create_roads.'+kind]=label
(p/'blockstates/road_marking.json').write_text(json.dumps(variants,indent=2));(p/'models/item/road_marking.json').write_text(json.dumps(item,indent=2));(p/'lang/en_us.json').write_text(json.dumps(lang,indent=2,ensure_ascii=False))
print('Wrote seven segmented arrow pieces, models, item variants and translations')
