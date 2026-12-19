import bpy,json,sys
from pathlib import Path
from mathutils import Vector
scene=bpy.context.scene
target=Path(sys.argv[sys.argv.index('--')+1])
groups={}; materials={}; wheels=[]
source=json.loads((target/'smooth/sc_transit_4207.json').read_text())
def point(v): return Vector((v.x,v.z,3.5-v.y))
for w in source['wheel_instances']:
 x,y,z=w['pivot']; name=w['groups'][0]
 wheels.append({**w,'pivot':[x,y,z+3.5]})
 if z<0:wheels.append({**w,'pivot':[x,y,z-3.5],'groups':['rear/'+name]})
pivots={w['groups'][0]:Vector(w['pivot']) for w in wheels}
graph=bpy.context.evaluated_depsgraph_get()
for c in scene.collection.children:
 if not c.name.startswith('4271'): continue
 part='rear/' if 'Rear carriage' in c.name else 'joint/' if 'Bellows' in c.name else ''
 for ob in c.all_objects:
  if ob.type!='MESH': continue
  group=part+ob.get('render_part','body')
  obj=ob.evaluated_get(graph); m=obj.to_mesh(); m.calc_loop_triangles()
  pivot=pivots.get(group,Vector())
  coords=[point(obj.matrix_world@v.co)-pivot for v in m.vertices]
  tris={}
  for tri in m.loop_triangles:tris.setdefault(tri.polygon_index,[]).append(tuple(tri.vertices))
  mat=ob.data.materials[0]
  def rgb(v):
   x=max(0,min(1,v));return round(255*(12.92*x if x<=.0031308 else 1.055*x**(1/2.4)-.055))
  r,g,b=map(rgb,mat.diffuse_color[:3]);key=mat.name
  materials[key]={'paint_slot':{'blue':'primary','ivory':'secondary'}.get(key)}
  for p in m.polygons:
   n=p.normal
   for vs in ([tuple(p.vertices)] if len(p.vertices)<=4 else tris[p.index]):
    if len(vs)==3: vs=(*vs,vs[-1])
    groups.setdefault(group,[]).append({'v':[round(u,5) for i in vs for u in coords[i]],'n':[round(k,5) for k in (n.x,n.z,-n.y)],'c':r<<16|g<<8|b,'m':key})
  obj.to_mesh_clear()
assert set(pivots)<=set(groups),set(pivots)-set(groups)
for kind in ('smooth','voxel'):
 (target/kind/'sc_transit_4271.json').write_text(json.dumps({'materials':materials,'wheel_instances':wheels,'groups':groups},separators=(',',':'))+'\n')
