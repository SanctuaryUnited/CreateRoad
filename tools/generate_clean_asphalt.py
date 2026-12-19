"""Export approved image source to dye-neutral 32px grain variants and spline atlas.
Requires Pillow. Vanilla block model selection provides stable position-seeded variation.
"""
from pathlib import Path
from PIL import Image
import json, random, statistics
root=Path(__file__).resolve().parents[1]
p=root/'src/main/resources/assets/create_roads'
a=Image.open(root/'tools/asset_sources/clean-asphalt-neutral.png').convert('L').resize((32,32),Image.Resampling.BOX)
values=list(a.getdata());mean=statistics.mean(values);sigma=statistics.pstdev(values)
pixels=[round(max(218,min(255,240+(v-mean)*6/max(sigma,1)))) for v in values]
for i in range(8):
 data=pixels.copy()
 if i:random.Random(912731+i).shuffle(data)
 image=Image.new('RGB',(32,32));image.putdata([(v,v,v) for v in data]);image.save(p/'textures/block'/f'asphalt_clean_{i}.png')
 if i==0:image.save(p/'textures/block/asphalt.png')
 for family in ['asphalt','shoulder']:
  model=json.loads((p/'models/block'/f'modular_{family}.json').read_text())
  model['textures']={'all':f'create_roads:block/asphalt_clean_{i}','particle':'create_roads:block/asphalt'}
  (p/'models/block'/f'modular_{family}_clean_{i}.json').write_text(json.dumps(model,indent=2))
for family in ['asphalt','shoulder']:
 variants=[{'model':f'create_roads:block/modular_{family}_clean_{i}','y':rotation,'weight':1} for i in range(8) for rotation in [0,90,180,270]]
 (p/'blockstates'/f'modular_{family}.json').write_text(json.dumps({'variants':{'':variants}},indent=2))
# Only replace the asphalt slot; all other materials/marking white remain pixel-identical.
classic=Image.open(p/'textures/misc/road_atlas.png').convert('RGBA');size=classic.height
atlas=Image.new('RGBA',(128,32))
for slot in range(4):
 image=(Image.open(p/'textures/block/asphalt.png').convert('RGBA') if slot==1 else classic.crop((slot*size,0,(slot+1)*size,size)).resize((32,32),Image.Resampling.NEAREST))
 atlas.paste(image,(slot*32,0))
atlas.save(p/'textures/misc/road_atlas_clean.png')
(p/'textures/misc/road_atlas_clean.png.mcmeta').write_text('{"texture":{"blur":false,"clamp":true}}')
print('Exported eight 32px neutral grain textures, 32 weighted variants per road block, and clean spline atlas.')
