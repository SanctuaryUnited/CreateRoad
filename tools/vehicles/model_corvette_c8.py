"""Build and export the roof-down C8. Run in Blender with -- <output dir>."""
from collections import defaultdict
from math import atan2, cos, pi, sin, sqrt
from pathlib import Path
import json
import sys

import bpy
from mathutils import Vector

ASSETS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/create_roads'
ARGUMENTS = sys.argv[sys.argv.index('--') + 1:]
OUTPUT = Path(ARGUMENTS[0]).resolve()
OUTPUT.mkdir(parents=True, exist_ok=True)
MODEL = 'corvette_c8_convertible'
AXLES = (-2.125, 2.21875)
TRACK = 1.22
WHEEL_Z = .452
RADIUS = .452
WHEEL_WIDTH = .5
STATIONS = [ # longitudinal coordinate, half width, fender height, deck height
    (-3.76,1.10,.70,.69),(-3.57,1.25,.79,.75),(-3.31,1.37,.92,.82),
    (-2.79,1.46,1.061,.884),(-2.15,1.50,1.179,.945),(-1.67,1.47,1.164,1.012),
    (-1.23,1.40,1.13,1.12),(-.80,1.35,1.12,1.18),(-.20,1.35,1.14,1.19),
    (.30,1.43,1.19,1.23),(.92,1.46,1.32,1.28),(1.56,1.48,1.39,1.25),
    (2.21,1.50,1.37,1.21),(2.78,1.47,1.30,1.17),(3.32,1.42,1.241,1.17),
    (3.64,1.34,1.194,1.133),(3.74,1.26,1.158,1.106),
]
PALETTE = {
    'Orange body': (0xfa6908,'primary',.29,.35),
    'Black aero trim': (0x21252b,'secondary',.36,.22),
    'Seat accents': (0xfa6908,'primary',.58,0),
    'Grille void': (0x101219,None,.79,0),
    'Grille bars': (0x292d32,None,.66,.1),
    'Rubber': (0x17191e,None,.84,0),
    'Wheel metal': (0x34383f,None,.35,.6),
    'Brake disc': (0x747881,None,.44,.66),
    'Red caliper': (0xb92417,None,.34,.23),
    'Cabin leather': (0x24242a,None,.74,0),
    'Display glass': (0x284955,None,.4,0),
    'Windshield': (0x87a8b5,None,.14,.1),
    'Light housing': (0x1c2429,None,.32,.28),
    'LED white': (0xebf9ff,None,.28,0),
    'LED red': (0xf62e27,None,.3,0),
    'Rear lens': (0x6b1822,None,.32,0),
    'Reverse lens': (0xe2ebff,None,.32,0),
    'Polished steel': (0xa1a6ae,None,.34,.75),
}

bpy.ops.wm.read_factory_settings(use_empty=True)


def linear(value):
    value /= 255
    return value / 12.92 if value <= .04045 else ((value + .055) / 1.055) ** 2.4


MATERIALS = {}
for name, (rgb, slot, roughness, metallic) in PALETTE.items():
    material = bpy.data.materials.new(name)
    material.use_nodes = True
    color = tuple(linear(rgb >> shift & 255) for shift in (16,8,0))
    shader = material.node_tree.nodes.get('Principled BSDF')
    material.diffuse_color = (*color,1)
    shader.inputs['Base Color'].default_value = material.diffuse_color
    shader.inputs['Roughness'].default_value = roughness
    shader.inputs['Metallic'].default_value = metallic
    if name.startswith('LED') or name == 'Display glass':
        shader.inputs['Emission Color'].default_value = (*color,1)
        shader.inputs['Emission Strength'].default_value = 2.5 if name.startswith('LED') else .45
    if name == 'Windshield':
        shader.inputs['Alpha'].default_value = .15
    if slot:
        material['paint_slot'] = slot
    MATERIALS[name] = material


def end_profile(x, y, z):
    """Sweep the bumpers inward around the corners and back under their lower edges."""
    outside = max(0, (abs(x) - .30) / 1.08)
    if y < -2.42:
        t = min(1, (-y - 2.42) / 1.34)
        return y + t*t*(.42*outside**2.25 + .10*max(0, (.72-z)/.52))
    if y > 2.42:
        t = min(1, (y - 2.42) / 1.32)
        return y - t*t*(.36*outside**2.15 + .105*max(0, (.80-z)/.59))
    return y


def source_station(x, y, z):
    """Sample the swept body on the original grid, keeping all voxel faces axis-aligned."""
    if abs(y) <= 2.42:
        return y
    low, high = (y-.62,y) if y<0 else (y,y+.62)
    for _ in range(9):
        middle = (low+high)*.5
        if end_profile(x,middle,z)<y:
            low=middle
        else:
            high=middle
    return (low+high)*.5


def mesh(name, points, faces, material, group='body', smooth=False, pivot=None, wrap=True):
    if wrap and pivot is None and material != 'Stage':
        points = [(x,end_profile(x,y,z),z) for x,y,z in points]
    data = bpy.data.meshes.new(name)
    data.from_pydata(points, [], faces)
    data.update()
    obj = bpy.data.objects.new(name, data)
    PARTS.objects.link(obj)
    data.materials.append(MATERIALS[material])
    obj['group'] = group
    if pivot is not None:
        obj['wheel'] = pivot
    if smooth:
        for face in data.polygons:
            face.use_smooth = True
    return obj


def box(name, a, b, material, group='body', pivot=None):
    return mesh(name, [(x,y,z) for z in (a[2],b[2]) for y in (a[1],b[1]) for x in (a[0],b[0])],
                [(2,3,1,0),(4,5,7,6),(0,1,5,4),(1,3,7,5),(3,2,6,7),(2,0,4,6)],material,group,pivot=pivot)


def slab(name, contour, offset, material, group='body', pivot=None):
    width = len(contour)
    points = list(contour) + [tuple(Vector(p)+Vector(offset)) for p in contour]
    faces = [tuple(range(width)),tuple(reversed(range(width,width*2)))]
    faces += [(i+1 if i+1<width else 0,i,i+width,(i+1)%width+width) for i in range(width)]
    obj=mesh(name,points,faces,material,group,pivot=pivot)
    # Recalculate on closed solids so front, rear and mirrored accents export consistently.
    import bmesh
    bm=bmesh.new(); bm.from_mesh(obj.data); bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces)); bm.to_mesh(obj.data); bm.free()
    return obj


def bar(name,a,b,width,depth,material,group='body',pivot=None):
    a,b=Vector(a),Vector(b)
    delta=(b-a).normalized()
    ref=Vector((0,0,1)) if abs(delta.z)<.95 else Vector((0,1,0))
    right=delta.cross(ref).normalized()*(width*.5)
    up=delta.cross(right).normalized()*(depth*.5)
    return slab(name,[tuple(a+right+up),tuple(a-right+up),tuple(a-right-up),tuple(a+right-up)],b-a,material,group,pivot)


def station_tangents():
    """Use slope-limited cubic tangents so the side panels flow through the stations."""
    slopes = [tuple((b[c]-a[c])/(b[0]-a[0]) for c in range(1,4))
              for a,b in zip(STATIONS,STATIONS[1:])]
    middle = [tuple(2*a*b/(a+b) if a*b>0 else 0 for a,b in zip(left,right))
              for left,right in zip(slopes,slopes[1:])]
    return [slopes[0], *middle, slopes[-1]]


TANGENTS = station_tangents()


def shape(y):
    for i,(a,b) in enumerate(zip(STATIONS,STATIONS[1:])):
        if y<=b[0]:
            span=b[0]-a[0]
            t=max(0,(y-a[0])/span)
            h0=(1+2*t)*(1-t)**2
            h1=t*(1-t)**2
            h2=t*t*(3-2*t)
            h3=t*t*(t-1)
            return tuple(h0*v+h1*span*l+h2*w+h3*span*r
                         for v,w,l,r in zip(a[1:],b[1:],TANGENTS[i],TANGENTS[i+1]))
    return STATIONS[-1][1:]


def arch(y):
    distance=min(abs(y-axle) for axle in AXLES)
    return WHEEL_Z+sqrt(.565**2-distance**2) if distance<.565 else .29


def intake(y,z):
    if not (.31<y<1.36 and .48<z<1.18):return 0
    center=.95-.34*(z-.70)
    return max(0,1-abs(y-center)/.46)*max(0,1-abs(z-.80)/.37)


def flank(y,z):
    w,shoulder,_=shape(y)
    t=(z-.29)/(shoulder-.29)
    # A stronger rocker tuck leaves a distinct rounded shoulder above the tire.
    t=min(1,max(0,t))
    lateral=w*(.824+.176*sin(pi*t*.71))
    door = max(0,1-abs(y-.05)/1.74)
    crease = .076*door*max(0,1-abs(z-(.71+.10*y))/.24)
    return lateral-.20*intake(y,z)-crease


def top(y,x):
    w,shoulder,center=shape(y)
    t=min(1,abs(x)/(w*.945))
    inset = .037 * max(0,1-abs(y+2.46)/1.27) * max(0,1-abs(t-.51)/.24)
    return center+(shoulder-center)*t**1.82+.014*sin(t*pi)-inset


def sill(y):
    return .79+.15*max(0,1-abs(y+.25)/.95)


def grid_mesh(name, cells, step, origin, groups, pivot=None):
    """Expose only exterior faces, merging adjacent faces of the same material in each slice."""
    planes=defaultdict(set)
    vertices=defaultdict(list)
    quads=defaultdict(list)
    for loc, material in cells.items():
        for axis in range(3):
            u,v=(axis+1)%3,(axis+2)%3
            for sign in (-1,1):
                neighbor=list(loc); neighbor[axis]+=sign
                if tuple(neighbor) not in cells:
                    planes[(axis,sign,loc[axis]+(sign>0),material)].add((loc[u],loc[v]))
    for (axis,sign,index,material),mask in planes.items():
        u,v=(axis+1)%3,(axis+2)%3
        while mask:
            i,j=min(mask)
            w=h=1
            while (i+w,j) in mask:w+=1
            while all((x,j+h) in mask for x in range(i,i+w)):h+=1
            mask.difference_update((x,y) for x in range(i,i+w) for y in range(j,j+h))
            quad=[]
            for s,t in ((i,j),(i+w,j),(i+w,j+h),(i,j+h)):
                point=[0,0,0]; point[axis]=index; point[u]=s; point[v]=t
                quad.append(tuple(origin[d]+point[d]*step for d in range(3)))
            if sign<0:quad.reverse()
            start=len(vertices[material]);vertices[material].extend(quad)
            quads[material].append(tuple(range(start,start+4)))
    for material, points in vertices.items():
        mesh(f'{name} – {material}',points,quads[material],material,groups.get(material,'body'),pivot=pivot,wrap=False)


def voxel_body():
    step=1/16
    origin=(-1.5,-3.8125,0)
    cells={}
    for j in range(122):
        y=origin[1]+(j+.5)*step
        for k in range(23):
            z=(k+.5)*step
            if z<.24:
                continue
            for i in range(24):
                x=abs(origin[0]+(i+.5)*step)
                sample=source_station(x,y,z)
                if not STATIONS[0][0]<=sample<=STATIONS[-1][0]:
                    continue
                if x>flank(sample,z) or z>top(sample,x) or x>.91 and z<arch(sample):
                    continue
                if -1.07<sample<.85 and x<sill(sample) and z>.47:
                    continue
                dark_trim=z<=.34 or (sample>=3.49 and z<.53)
                material='Black aero trim' if dark_trim else 'Orange body'
                cells[i,j,k]=material
                cells[47-i,j,k]=material
    grid_mesh('Voxel Coachwork',cells,step,origin,{'Black aero trim':'trim'})


def skin(name, rows, material, group='body', reverse=False):
    count=len(rows[0]); points=[p for row in rows for p in row]
    quads=[]
    for row in range(len(rows)-1):
        for col in range(count-1):
            index=row*count+col
            face=(index,index+count,index+count+1,index+1)
            quads.append(face[::-1] if reverse else face)
    return mesh(name,points,quads,material,group,smooth=True)


def smooth_body():
    sections=sorted({p[0] for p in STATIONS}|{-3.76+i*.05 for i in range(151)}|{-1.07,.85}|{
        a+s*k/10 for a in AXLES for s in (-1,1) for k in range(1,6)}|
        {a+s*.5645 for a in AXLES for s in (-1,1)}|{a+s*.5655 for a in AXLES for s in (-1,1)})
    for sign in (-1,1):
        panels=[]
        for y in sections:
            w,z,_=shape(y)
            low=min(z-.10,arch(y))
            panels.append([(sign*flank(y,value),y,value) for value in [low+(z-low)*j/8 for j in range(9)]])
        skin(f'Fenders and door {sign}',panels,'Orange body',reverse=sign<0)
        # Close the rim of the fender with a dark lining just behind the painted skin.
        skin(f'Wheel well lip {sign}',[[(sign*flank(y,min(shape(y)[1]-.10,arch(y))),y,min(shape(y)[1]-.10,arch(y))),
             (sign*.93,y,min(shape(y)[1]-.10,arch(y))-.022)] for y in sections], 'Grille void', reverse=sign>0)
        for name,selected,inner in [
            ('Front hood',[y for y in sections if y<=-1.07],lambda _:0),
            ('Door top',[y for y in sections if -1.07<=y<=.85],sill),
            ('Rear deck',[y for y in sections if y>=.85],lambda _:0),
        ]:
            rows=[]
            for y in selected:
                w,z,_=shape(y); outer=flank(y,z)
                row=[]
                for index in range(13):
                    f=index/12
                    x=inner(y)*(1-f)+outer*f
                    row.append((sign*x,y,top(y,x)*(1-f**8)+z*f**8))
                rows.append(row)
            skin(f'{name} {sign}',rows,'Orange body',reverse=sign>0)
        skin(f'Inner door {sign}',[[(sign*sill(y),y,top(y,sill(y))),
             (sign*sill(y)*.91,y,.45)] for y in sections if -1.07<=y<=.85], 'Cabin leather', reverse=sign<0)
    for y in (STATIONS[0][0],STATIONS[-1][0]):
        _,shoulder,_=shape(y)
        outer=flank(y,shoulder)
        boundary=.53 if y>0 else .29
        def fascia_rows(lower, limit, count):
            rows=[]
            for layer in range(count+1):
                row=[]
                for column in range(49):
                    t=column/24-1
                    z=lower+(limit(t)-lower)*layer/count
                    row.append((t*flank(y,z),y,z))
                rows.append(row)
            return rows
        def deck_edge(t):
            return top(y,t*outer)*(1-abs(t)**8)+shoulder*abs(t)**8
        skin('Curved front fascia' if y<0 else 'Curved rear fascia',
             fascia_rows(boundary,deck_edge,8),'Orange body',reverse=y<0)
        if y>0:
            skin('Rear diffuser facing',fascia_rows(.29,lambda _:boundary,4),'Black aero trim','trim')
    box('Chassis floor',(-.88,-3.64,.23),(.88,3.68,.42),'Black aero trim','trim')


def wheel(index,sign,y,voxel):
    x=sign*TRACK; pivot=(x,y,WHEEL_Z)
    if voxel:
        step=1/24; origin=(x-WHEEL_WIDTH*.5,y-.458,WHEEL_Z-.458)
        cells={}
        for ix in range(12):
            for j in range(22):
                dy=origin[1]+(j+.5)*step-y
                for k in range(22):
                    dz=origin[2]+(k+.5)*step-WHEEL_Z
                    r=sqrt(dy*dy+dz*dz)
                    edge=min(ix,11-ix)
                    if r>RADIUS-(.028 if edge==0 else 0):continue
                    if r>=.321 or edge>3:
                        mat='Rubber' if r>=.323 else 'Brake disc'
                    elif r<=.095 or abs(sin(atan2(dz,dy)*5))<.30:
                        mat='Wheel metal'
                    else:continue
                    cells[ix,j,k]=mat
        grid_mesh('Voxel wheel',cells,step,origin,{},index)
    else:
        for label,prof,material in [
            ('Tire',[(-.248,.315),(-.248,.402),(-.209,.444),(-.136,.452),(.136,.452),(.209,.444),(.248,.402),(.248,.315)],'Rubber'),
            ('Rim ring',[(.214,.278),(.214,.333),(.250,.333),(.250,.303)],'Wheel metal'),
            ('Brake disc',[(.120,.06),(.120,.266),(.134,.266),(.134,.06)],'Brake disc'),
            ('Hub',[(.174,0),(.174,.096),(.254,.096),(.254,0)],'Wheel metal')]:
            points=[(x+sign*off,y+cos(n*pi/18)*r,WHEEL_Z+sin(n*pi/18)*r) for off,r in prof for n in range(36)]
            faces=[]
            ring=len(prof)
            for j in range(ring):
                for k in range(36):
                    a=j*36+k;b=j*36+(k+1)%36;c=((j+1)%ring)*36+(k+1)%36;d=((j+1)%ring)*36+k
                    quad=(a,b,c,d);faces.append(quad if sign>0 else quad[::-1])
            mesh(label,points,faces,material,pivot=index,smooth=label=='Tire')
        for k in range(5):
            angle=k*pi*2/5
            for skew in (-.14,.14):
                a=(x+sign*.215,y+.052*cos(angle),WHEEL_Z+.052*sin(angle))
                b=(x+sign*.237,y+.308*cos(angle+skew),WHEEL_Z+.308*sin(angle+skew))
                bar('Split wheel spoke',a,b,.035,.028,'Wheel metal',pivot=index)
    # Calipers are stationary and inboard of the turning wheel.
    q=x+sign*.14
    box('Red brake caliper',(q-.027,y+.155,.50),(q+.027,y+.245,.63),'Red caliper')
    return pivot


def fascia_insert(name, contour, material, group='body', reverse=False):
    """Put enough samples along each insert to follow the curved bumper behind it."""
    a,b,c,d=map(Vector,contour)
    rows=[[tuple(left.lerp(right,i/12)) for i in range(13)]
          for left,right in ((a,b),(d,c))]
    return skin(name,rows,material,group,reverse=reverse)


def accents(voxel):
    # The bumper grille and splitter sit in front of the painted shell.
    slab('Front splitter',[(-1.25,-3.63,.216),(-1.13,-3.80,.216),(-.82,-3.88,.216),(-.36,-3.89,.216),
         (.36,-3.89,.216),(.82,-3.88,.216),(1.13,-3.80,.216),(1.25,-3.63,.216),
         (1.27,-3.29,.216),(-1.27,-3.29,.216)],(0,0,.086),'Black aero trim','trim')
    for sign in (-1,1):
        def local(points):return [(sign*x,y,z) for x,y,z in points]
        fascia_insert('Outer grille',local([(.51,-3.812,.338),(1.23,-3.812,.350),
             (1.20,-3.812,.689),(.66,-3.812,.672)]),'Grille void',reverse=sign>0)
        for k in range(4):
            z=.393+k*.066
            fascia_insert('Horizontal intake vane',local([(.59,-3.818,z),(1.17,-3.818,z),
                 (1.17,-3.818,z+.016),(.59,-3.818,z+.016)]),'Grille bars',reverse=sign>0)
        def hood(x,y,lift):return (x,y,top(y,x)+lift)
        line=[hood(.56,-3.49,.020),hood(1.19,-3.44,.022),hood(1.32,-2.93,.024),hood(.93,-3.01,.018)]
        slab('Recessed headlamp housing',local(line),(0,0,-.031),'Light housing')
        line=[hood(.616,-3.443,.048),hood(1.15,-3.399,.052),hood(1.276,-2.979,.053)]
        for a,b in zip(line,line[1:]):
            bar('White angular running light',local([a])[0],local([b])[0],.050,.019,'LED white','headlights')
        for x,y in ((.87,-3.25),(1.00,-3.16)):
            bar('Headlamp projector',local([hood(x-.045,y,.031)])[0],local([hood(x+.042,y+.041,.032)])[0],
                .047,.017,'Reverse lens')
        intake_outline=[(-.03,1.12),(.67,1.21),(1.27,.98),(1.12,.55),(.70,.53),(.91,.82)]
        slab('Sculpted side intake',local([(flank(y,z)+.032,y,z) for y,z in intake_outline]),
             (sign*-.121,0,0),'Black aero trim','trim')
        bar('Sill aero lip',(sign*1.14,-1.53,.387),(sign*1.26,1.51,.408),.12,.086,'Black aero trim','trim')
        rear_gap=.068 if voxel else .004
        def rear(points):
            return [(sign*x,y+rear_gap,z) for x,y,z in points]
        fascia_insert('Rear brake-light housing',rear([(.34,3.747,.974),(1.24,3.747,.977),
             (1.25,3.747,1.188),(.36,3.747,1.192)]),'Light housing',reverse=sign<0)
        for region in (.43,.83):
            a,b,c,d=rear([(region,3.779,1.153),(region+.075,3.783,1.017),
                           (region+.30,3.783,1.017),(region+.36,3.772,1.144)])
            for left,right in ((a,b),(b,c),(c,d)):
                bar('Red tail signature',left,right,.051,.039,'LED red','taillights')
            a,b=rear([(region+.12,3.783,1.12),(region+.27,3.783,1.12)])
            bar('Brake lamp',a,b,.024,.021,'LED red','brake_lights')
        for x in (.80,1.06):
            x*=sign
            box('Squared metal exhaust tip',(x-.096,3.62,.33),(x+.096,3.78,.48),'Polished steel')
            box('Recessed exhaust mouth',(x-.074,3.741,.349),(x+.074,3.784,.458),'Grille void')
        fascia_insert('Rear side extractor',rear([(.87,3.760,.565),(1.26,3.760,.576),
             (1.26,3.760,.937),(.87,3.760,.938)]),'Grille void',reverse=sign<0)
        for k in range(4):
            z=.607+k*.079
            fascia_insert('Rear extractor vane',rear([(.895,3.768,z),(1.233,3.768,z),
                 (1.233,3.768,z+.017),(.895,3.768,z+.017)]),'Grille bars',reverse=sign<0)
        bar('Mirror stalk',(sign*1.16,-.98,1.21),(sign*1.39,-.99,1.33),.088,.078,'Black aero trim','trim')
        shell=[(1.225,-1.005,1.329),(1.335,-1.083,1.339),(1.468,-1.037,1.353),
              (1.494,-.952,1.353),(1.451,-.889,1.348),(1.284,-.904,1.331)]
        slab('Swept mirror housing',local(shell),(0,0,.074),'Orange body')
        slab('Mirror glass',local([(1.275,-.892,1.344),(1.434,-.875,1.361),
             (1.434,-.875,1.410),(1.275,-.892,1.395)]),(0,-.020,0),'Polished steel')
    box('Central front intake',(-.487,-3.804,.345),(.487,-3.758,.650),'Grille void')
    for x in (-.35,-.18,0,.18,.35):
        box('Central grille upright',(x-.015,-3.818,.378),(x+.015,-3.792,.617),'Grille bars')
    slab('Tapered rear diffuser',[(-1.19,3.34,.29),(-1.10,3.68,.26),(-.73,3.77,.255),(.73,3.77,.255),
         (1.10,3.68,.26),(1.19,3.34,.29)],(0,0,.266),'Black aero trim','trim')
    for x in (-.68,-.36,0,.36,.68):
        slab('Diffuser strake',[(x-.019,3.34,.32),(x-.019,3.76,.24),(x-.019,3.77,.47),(x-.019,3.34,.45)],
             (.038,0,0),'Black aero trim','trim')
    slab('Swept rear spoiler',[(-1.22,3.27,1.334),(-1.17,3.45,1.348),(-.88,3.48,1.344),
         (.88,3.48,1.344),(1.17,3.45,1.348),(1.22,3.27,1.334),(1.03,3.17,1.314),
         (.56,3.14,1.302),(-.56,3.14,1.302),(-1.03,3.17,1.314)],(0,0,.060),'Black aero trim','trim')
    for x in (-.87,.87):
        box('Spoiler upright',(x-.06,3.21,1.21),(x+.06,3.35,1.32),'Black aero trim','trim')
    for x in (-.43,.43):
        slab('Rear deck cooling grille',[(x-.29,1.25,1.271),(x+.29,1.25,1.271),
             (x+.245,2.66,1.234),(x-.245,2.66,1.234)],(0,0,.035),'Grille void')
        for i in range(10):
            y=1.31+i*.129; z=1.316-i*.004
            bar('Rear deck cooling vane',(x-.244,y,z),(x+.244,y,z),.048,.033,'Black aero trim','trim')
    plate=(.039 if voxel else 0)
    box('License plate',(-.24,3.742+plate,.675),(.24,3.776+plate,.825),'Grille bars')
    bar('Silver sill of plate',(-.17,3.78+plate,.746),(.17,3.78+plate,.746),.016,.013,'Polished steel')
    slab('Reverse light',[(-.09,3.752,.50),(.09,3.752,.50),(.07,3.754,.535),(-.07,3.754,.535)],
         (0,-.015,0),'Reverse lens','reverse_lights')


def interior(voxel):
    # The game uses a native right-hand cockpit and mirrors asymmetric trim for LHD.
    bottom=[]
    upper=[]
    for i in range(17):
        u=(i-8)/8
        corner=abs(u)**5
        bottom.append((1.095*u,-1.53+.132*corner,1.196+.036*corner))
        upper.append((.89*u,-.517+.049*corner,1.844-.092*corner))
    for i in range(16):
        bar('Curved windshield header',upper[i],upper[i+1],.080,.082,'Black aero trim','trim')
        bar('Windshield cowl',bottom[i],bottom[i+1],.089,.067,'Black aero trim','trim')
    for index in (0,-1):
        a,b=Vector(bottom[index]),Vector(upper[index])
        if voxel:
            for j in range(14):
                x,y,z=a.lerp(b,j/14)
                box('Stepped windshield pillar',(x-.046,y-.060,z-.030),
                    (x+.046,y+.061,z+.080),'Black aero trim','trim')
        else:
            bar('Raked windshield pillar',a,b,.098,.082,'Black aero trim','trim')
    skin('Curved windshield',[bottom,upper],'Windshield','glass',reverse=True)
    box('Cockpit rear bulkhead',(-.87,.77,.43),(.87,.856,1.219),'Cabin leather','cabin')
    box('Dashboard',(-1.018,-1.23,.88),(1.018,-.88,1.195),'Cabin leather','cabin')
    box('Dash accent',(-.97,-.878,1.076),(.97,-.862,1.122),'Seat accents','dash_accent')
    box('Instrument binnacle',(-.86,-.97,1.181),(-.29,-.772,1.28),'Cabin leather','cabin')
    slab('Driver instrument screen',[(-.79,-.77,1.199),(-.38,-.77,1.199),(-.38,-.77,1.25),(-.79,-.77,1.25)],
         (0,-.015,0),'Display glass','displays')
    box('Console',(-.125,-.93,.50),(.125,.63,.77),'Cabin leather','cabin')
    slab('Center touchscreen',[(-.182,-.815,.983),(.139,-.815,.983),(.139,-.869,1.206),(-.182,-.869,1.206)],
         (0,-.022,0),'Display glass','displays')
    bx=-.58
    center=(bx,-.737,1.126)
    bar('Steering column',(bx,-.93,1.09),center,.089,.083,'Grille bars','cabin')
    count=12 if voxel else 24
    points=[(bx+.227*cos(t*pi*2/count),-.724+.056*sin(t*pi*2/count),1.12+.213*sin(t*pi*2/count)) for t in range(count)]
    for i,p in enumerate(points):bar('Steering wheel rim',p,points[(i+1)%count],.058,.057,'Cabin leather','cabin')
    for i in (0,count//2,3*count//4):bar('Steering wheel spoke',center,points[i],.035,.035,'Polished steel','cabin_trim')
    box('Steering wheel hub',(bx-.081,-.725,1.071),(bx+.081,-.673,1.165),'Cabin leather','cabin')
    for x in (-.58,.58):
        slab('Bucket cushion',[(x-.247,-.46,.47),(x+.247,-.46,.47),(x+.235,.267,.51),(x-.235,.267,.51)],
             (0,0,.130),'Cabin leather','cabin')
        slab('Bucket back',[(x-.231,.23,.53),(x+.231,.23,.53),(x+.226,.428,1.33),(x-.226,.428,1.33)],
             (0,.155,0),'Cabin leather','cabin')
        box('Headrest',(x-.146,.372,1.275),(x+.146,.550,1.548),'Cabin leather','cabin')
        for sign in (-1,1):
            z0=(x+sign*.222,.229,.55);z1=(x+sign*.185,.420,1.335)
            bar('Orange seat bolster',z0,z1,.095,.105,'Seat accents','cabin_trim')
            bar('Cushion bolster',(x+sign*.229,-.48,.566),(x+sign*.215,.238,.601),.096,.118,'Seat accents','cabin_trim')
        slab('Rear buttress',[(x-.258,.72,1.245),(x+.258,.72,1.245),(x+.197,.69,1.49),(x-.197,.69,1.49)],
             (0,.59,-.20),'Orange body')
        slab('Buttress dark cap',[(x-.179,.707,1.478),(x+.179,.707,1.478),
             (x+.197,1.275,1.292),(x-.197,1.275,1.292)],(0,0,.028),'Black aero trim','trim')


def game_vector(p):
    return (p.x,p.z,-p.y)


def export(style,pivots):
    groups=defaultdict(list)
    materials={}
    for obj in PARTS.objects:
        data=obj.data
        material=data.materials[0].name
        rgb,slot,_,_=PALETTE[material]
        materials[material]={'paint_slot':slot}
        wheel=obj.get('wheel')
        group=obj['group'] if wheel is None else f'wheel_{wheel}'
        pivot=Vector(pivots[wheel]) if wheel is not None else Vector((0,0,0))
        triangles = defaultdict(list)
        data.calc_loop_triangles()
        for triangle in data.loop_triangles:
            triangles[triangle.polygon_index].append(tuple(triangle.vertices))
        for face in data.polygons:
            if face.area < 1e-9:
                continue
            indices = tuple(face.vertices)
            faces = triangles[face.index] if len(indices) > 4 else [indices]
            for indices in faces:
                corners=indices if len(indices)==4 else (*indices,indices[-1])
                quad={'v':[round(v,5) for i in corners for v in game_vector(data.vertices[i].co-pivot)],
                    'n':[round(v,5) for v in game_vector(face.normal)],'m':material,'c':rgb}
                if face.use_smooth:
                    quad['vn']=[round(v,5) for i in corners for v in game_vector(data.vertices[i].normal)]
                groups[group].append(quad)
    out={'materials':materials,'groups':groups,'wheel_instances':[
        {'pivot':game_vector(Vector(pivot)),'groups':[f'wheel_{index}'],'steers':pivot[1]<0}
        for index,pivot in enumerate(pivots)]}
    (ASSETS/style/f'{MODEL}.json').write_text(json.dumps(out,separators=(',',':'))+'\n')
    print(f'{style} exported: {sum(map(len,groups.values()))} quads')


def simple_stage_mat(name,rgb,rough):
    m=bpy.data.materials.new(name);m.use_nodes=True
    color=tuple(linear(rgb >> shift & 255) for shift in (16,8,0))
    shader=m.node_tree.nodes.get('Principled BSDF');shader.inputs['Base Color'].default_value=(*color,1)
    shader.inputs['Roughness'].default_value=rough
    return m


def stage(scene):
    global PARTS
    parts=PARTS
    PARTS=bpy.data.collections.new('Studio lights and camera')
    scene.collection.children.link(PARTS)
    MATERIALS['Stage']=simple_stage_mat('Studio floor',0x212b37,.38)
    box('Studio floor',(-200,-200,-.09),(200,200,-.008),'Stage')
    ambient=bpy.data.worlds.new('Studio atmosphere');scene.world=ambient;ambient.color=(.22,.25,.30)
    for label, location, energy, size, color in (
        ('Softbox',(-4,-5,7),1400,8,(1,.90,.78)),('Rim',(4,5,5),1600,5,(.54,.72,1)),
        ('Fill',(-2,5,4),550,5,(1,.56,.34)),('Front fill',(5,-5,3),600,5,(.79,.91,1))):
        lamp=bpy.data.lights.new(label,'AREA');lamp.energy=energy;lamp.shape='DISK';lamp.size=size;lamp.color=color
        obj=bpy.data.objects.new(label,lamp);PARTS.objects.link(obj);obj.location=location
        obj.rotation_euler=(-obj.location).to_track_quat('-Z','Y').to_euler()
    for label,location in [('Front three-quarter',(8,-11,3.9)),('Rear three-quarter',(-7,10,4.0)),('Side',(10,0,2.4)),('Straight front',(0,-12,2.10))]:
        data=bpy.data.cameras.new(label);data.type='ORTHO';data.ortho_scale=8.85
        cam=bpy.data.objects.new(label,data);PARTS.objects.link(cam);cam.location=location
        cam.rotation_euler=(Vector((0,0,.72))-cam.location).to_track_quat('-Z','Y').to_euler()
        if label=='Front three-quarter':scene.camera=cam
    scene.render.engine='CYCLES';scene.cycles.samples=28;scene.cycles.use_denoising=False
    scene.cycles.max_bounces=4;scene.render.resolution_x=1300;scene.render.resolution_y=774
    scene.render.image_settings.file_format='PNG';scene.view_settings.view_transform='Khronos PBR Neutral'
    PARTS=parts


scenes=[]
for style in ('smooth','voxel'):
    scene=bpy.data.scenes.new('C8 Convertible · '+style.capitalize());bpy.context.window.scene=scene
    PARTS=bpy.data.collections.new('C8 '+style.capitalize()+' | Editable vehicle mesh')
    scene.collection.children.link(PARTS)
    voxel=style=='voxel'
    if voxel:voxel_body()
    else:smooth_body()
    accents(voxel);interior(voxel)
    pivots=[]
    for y in AXLES:
        for sign in (-1,1):pivots.append(wheel(len(pivots),sign,y,voxel))
    export(style,pivots)
    for obj in PARTS.objects:
        if obj['group'] in ('cabin','cabin_trim','dash_accent','displays'):obj.scale.x=-1
    for index,pivot in enumerate(pivots):
        marker=bpy.data.objects.new(f'Wheel pivot {index+1}',None);PARTS.objects.link(marker)
        marker.location=pivot;marker.empty_display_size=.17
    stage(scene)
    scenes.append(scene)

for scene in list(bpy.data.scenes):
    if scene not in scenes:bpy.data.scenes.remove(scene)
bpy.context.window.scene=scenes[0]
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=='VIEW_3D':
            area.spaces.active.region_3d.view_perspective='CAMERA'
            area.spaces.active.overlay.show_overlays=False
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(OUTPUT/'C8-Convertible.blend'),compress=True)
for scene in ([] if '--no-render' in ARGUMENTS else scenes):
    style=scene.name.split(' · ')[-1]
    scene.render.filepath=str(OUTPUT/f'C8-{style}-Front.png')
    bpy.ops.render.render(scene=scene.name,write_still=True)
    scene.camera=next(camera for camera in scene.objects if camera.type=='CAMERA'
        and camera.data.name.startswith('Rear three-quarter'))
    scene.render.filepath=str(OUTPUT/f'C8-{style}-Rear.png')
    bpy.ops.render.render(scene=scene.name,write_still=True)
