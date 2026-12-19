"""Build the SC Transit 4207 and export Create: Roads runtime meshes with Blender 4.3."""

from collections import defaultdict
import json
from math import cos, pi, sin
from pathlib import Path
import sys

import bpy
from mathutils import Vector


MODEL = "sc_transit_4207"
ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/create_roads"
OUT = Path(sys.argv[sys.argv.index("--") + 1]).resolve()
OUT.mkdir(parents=True, exist_ok=True)

# Blue and ivory are the garage's primary and secondary paint layers.
COLORS = {
    "blue": (0x1646B3, "primary"), "ivory": (0xF0F1EF, "secondary"),
    "white_trim": (0xD9E0EB, None), "bumper": (0x222833, None),
    "frame": (0x141C27, None), "rail": (0x333F50, None),
    "glass": (0x526889, None), "mirror": (0x7D94A6, None),
    "screen": (0x0C1219, None), "amber": (0xFFA621, None),
    "head": (0xFFEDC5, None), "tail": (0xE1342C, None), "cold": (0xA7D8FF, None),
    "rubber": (0x1B2026, None), "tread": (0x242932, None),
    "steel": (0x586172, None), "bright_metal": (0xAAB4C1, None),
    "floor": (0x404858, None), "mat": (0x303B4B, None), "dash": (0x273245, None),
    "seat": (0x154C9B, None), "seat_dark": (0x163468, None),
    "seat_light": (0x377AB9, None), "grab": (0xEDAF20, None),
    "letter": (0xEEF3FA, None), "button": (0x51CC8C, None),
}

FONT = {
    "A": ("01110","10001","10001","11111","10001","10001","10001"),
    "C": ("01111","10000","10000","10000","10000","10000","01111"),
    "E": ("11111","10000","10000","11110","10000","10000","11111"),
    "I": ("111","010","010","010","010","010","111"),
    "L": ("10000","10000","10000","10000","10000","10000","11111"),
    "N": ("10001","11001","11001","10101","10011","10011","10001"),
    "O": ("01110","10001","10001","10001","10001","10001","01110"),
    "R": ("11110","10001","10001","11110","10100","10010","10001"),
    "S": ("01111","10000","10000","01110","00001","00001","11110"),
    "T": ("11111","00100","00100","00100","00100","00100","00100"),
    "U": ("10001","10001","10001","10001","10001","10001","01110"),
    "Y": ("10001","10001","01010","00100","00100","00100","00100"),
    "0": ("01110","10001","10011","10101","11001","10001","01110"),
    "1": ("010","110","010","010","010","010","111"),
    "2": ("01110","10001","00001","00110","01000","10000","11111"),
    "4": ("00010","00110","01010","10010","11111","00010","00010"),
    "7": ("11111","00001","00010","00100","01000","01000","01000"),
    " ": ("000",)*7,
}


def srgb(color):
    def linear(value):
        value /= 255
        return value / 12.92 if value <= .04045 else ((value + .055) / 1.055)**2.4
    return tuple(linear((color >> shift) & 255) for shift in (16, 8, 0))


def material(key):
    found = bpy.data.materials.get(key)
    if found:
        return found
    mat = bpy.data.materials.new(key)
    mat.use_nodes = True
    rgb = srgb(COLORS[key][0])
    mat.diffuse_color = (*rgb, 1)
    shader = mat.node_tree.nodes["Principled BSDF"]
    shader.inputs["Base Color"].default_value = (*rgb, 1)
    shader.inputs["Roughness"].default_value = .32 if key in ("blue", "ivory", "glass") else .59
    if key == "glass":
        shader.inputs["Alpha"].default_value = .23
        mat.diffuse_color = (*rgb, .23)
    if key in ("amber", "cold", "head", "tail", "button"):
        shader.inputs["Emission Color"].default_value = (*rgb, 1)
        shader.inputs["Emission Strength"].default_value = .42
    if key in ("bright_metal", "steel", "mirror"):
        shader.inputs["Metallic"].default_value = .45
    return mat


def blender_point(point):
    x, y, z = point
    return x, -z, y


def game_point(point):
    x, y, z = point
    return x, z, -y


def collection(name, parent):
    col = bpy.data.collections.new(name)
    parent.children.link(col)
    return col


def create_mesh(name, vertices, faces, group, mat, col):
    data = bpy.data.meshes.new(name)
    data.from_pydata([blender_point(p) for p in vertices], [], faces)
    data.update()
    ob = bpy.data.objects.new(name, data)
    ob.data.materials.append(material(mat))
    ob["render_part"] = group
    col.objects.link(ob)
    return ob


def box_data(x1, x2, y1, y2, z1, z2):
    vertices = [(x, y, z) for x in (x1,x2) for y in (y1,y2) for z in (z1,z2)]
    faces = [(0,1,3,2), (4,6,7,5), (0,4,5,1), (2,3,7,6), (0,2,6,4), (1,5,7,3)]
    return vertices, faces


class Bus:
    def __init__(self, root, smooth):
        self.smooth = smooth
        self.root = root
        self.shell = collection("Body · glazing · exterior", root)
        self.inside = collection("Driver station · seating · handrails", root)
        self.signs = collection("Route signs · livery", root)
        self.wheels = []

    def box(self, name, x1, x2, y1, y2, z1, z2, mat, group="body", col=None, bevel=0):
        vertices, faces = box_data(x1,x2,y1,y2,z1,z2)
        ob = create_mesh(name, vertices, faces, group, mat, col or self.shell)
        if self.smooth and bevel:
            edge = ob.modifiers.new("Rounded panel corners", "BEVEL")
            edge.width, edge.segments = bevel, 2
        return ob

    def strip(self, name, side, y1, y2, z1, z2, mat, group="body", *, outer=1.38, thickness=.07):
        a, b = sorted((side*outer, side*(outer-thickness)))
        self.box(name,a,b,y1,y2,z1,z2,mat,group)

    def lettering(self, name, text, origin, size, right, mat, group="body", gap=.14):
        x,y,z = origin
        dx,dz = right
        verts, faces = [], []
        cursor = 0
        for char in text:
            glyph = FONT[char]
            for row, raster in enumerate(reversed(glyph)):
                for column, bit in enumerate(raster):
                    if bit != "1":
                        continue
                    begin = (cursor+column)*size
                    end = begin+(1-gap)*size
                    start_y = y+row*size
                    end_y = start_y+(1-gap)*size
                    j = len(verts)
                    # The vertex order faces away from the vehicle in each sign orientation.
                    verts.extend((x+dx*u,h,z+dz*u) for u,h in (
                        (begin,start_y),(end,start_y),(end,end_y),(begin,end_y)
                    ))
                    faces.append((j,j+1,j+2,j+3))
            cursor += len(glyph[0])+1
        create_mesh(name,verts,faces,group,mat,self.signs)

    def wheels_at(self, side, axle, front):
        pos = (side*1.10,.47,axle)
        key = f"wheel_{'front' if front else 'rear'}_{'left' if side>0 else 'right'}"
        col = collection(key,self.root)
        pivot = bpy.data.objects.new(key,None)
        pivot.location = blender_point(pos)
        pivot.empty_display_type = "CIRCLE"
        pivot.empty_display_size = .18
        col.objects.link(pivot)
        self.wheels.append({"pivot":list(pos),"steers":front,"groups":[key]})
        if self.smooth:
            outline = [(sin(i*pi/16), -cos(i*pi/16)) for i in range(32)]
        else:
            outline = [(a/8,b/8) for a,b in (
                (0,-8),(3,-8),(3,-7),(5,-7),(5,-6),(6,-6),(6,-5),(7,-5),(7,-3),(8,-3),
                (8,3),(7,3),(7,5),(6,5),(6,6),(5,6),(5,7),(3,7),(3,8),(-3,8),(-3,7),
                (-5,7),(-5,6),(-6,6),(-6,5),(-7,5),(-7,3),(-8,3),(-8,-3),(-7,-3),
                (-7,-5),(-6,-5),(-6,-6),(-5,-6),(-5,-7),(-3,-7),(-3,-8)
            )]
        def tube(name, extents, color, cross_section=outline):
            verts = [(pos[0]+side*u,pos[1]+r*a,pos[2]+r*b) for u,r in extents for a,b in cross_section]
            count = len(cross_section)
            faces = [(i*count+j,i*count+(j+1)%count,((i+1)%len(extents))*count+(j+1)%count,
                      ((i+1)%len(extents))*count+j) for i in range(len(extents)) for j in range(count)]
            if side < 0:
                faces = [f[::-1] for f in faces]
            create_mesh(name,verts,faces,key,color,col)
        tube("Main tire",[(-.145,.425),(-.115,.47),(.13,.47),(.17,.421),(.17,.282),(-.145,.282)],"rubber")
        tube("Tread shoulder",[(-.105,.469),(-.099,.47),(.112,.47),(.12,.469),(.12,.452),(-.105,.452)],"tread")
        tube("Outer rim",[(.178,.285),(.198,.285),(.198,.241),(.175,.241)],"bright_metal")
        tube("Recessed dish",[(.168,.242),(.187,.233),(.186,.092),(.165,.092)],"steel")
        tube("Hub",[(.179,.131),(.207,.121),(.210,.015),(.179,.015)],"rail")
        if not front:
            tube("Inner tire",[(-.433,.417),(-.409,.47),(-.17,.47),(-.151,.404),(-.151,.29),(-.43,.29)],"rubber")
        for i in range(8):
            a=i*pi/4
            x,y,z=pos[0]+side*.207,pos[1]+sin(a)*.178,axle+cos(a)*.178
            self.box("Lug",x-.018,x+.018,y-.018,y+.018,z-.018,z+.018,"bright_metal",key,col)

    def body(self):
        B, S, T = self.box,self.strip,self.lettering
        B("Low-floor chassis", -1.13,1.13,.21,.48,-5.88,5.88,"frame",bevel=.031)
        B("Cabin floor",-1.31,1.31,.424,.52,-5.83,5.85,"floor",bevel=.014)
        B("Middle aisle",- .27,.27,.520,.545,-5.65,4.63,"mat")
        B("Roof cap",-1.38,1.38,2.46,2.63,-5.98,5.97,"ivory",bevel=.041)
        B("Roof crown",-1.28,1.28,2.61,2.68,-5.84,5.82,"ivory",bevel=.028)
        for z,l in ((3.22,1.78),(-3.14,1.95)):
            B("Roof HVAC housing",-1.012,1.012,2.67,2.8,z-l/2,z+l/2,"ivory",bevel=.040)
            for i in range(8):
                h=z-l/2+.20+i*.16
                B("Flush HVAC vent",-.71,.71,2.796,2.8,h,h+.025,"rail")
        for s in (-1,1):
            if s<0:
                bays=[(-5.90,-1.00),(.43,4.18),(5.44,5.90)]
                doors=[(-1.00,.43),(4.18,5.44)]
            else:
                bays=[(-5.90,5.90)]
                doors=[]
            for lo,hi in bays:
                S("Blue beltline",s,.91,1.15,lo,hi,"blue")
                for a,b in ((-6,-3.73),(-2.67,2.67),(3.73,6)):
                    a,b=max(a,lo),min(b,hi)
                    if b>a:
                        S("Ivory lower skirt",s,.29,.43,a,b,"ivory")
                        S("Blue lower side panels",s,.42,.92,a,b,"blue")
                S("Black window header",s,2.31,2.47,lo,hi,"frame")
                S("Black window bottom rail",s,1.14,1.25,lo,hi,"frame")
                S("Passenger windows",s,1.25,2.31,lo+.03,hi-.03,"glass","glass",outer=1.361,thickness=.006)
                for p in (lo,-4.78,-3.78,-2.78,-1.78,-.77,.27,1.30,2.31,3.33,4.14,5.35,hi):
                    if lo<=p<=hi:
                        S("Window mullion",s,1.15,2.46,max(p-.039,lo),min(p+.04,hi),"frame",outer=1.384)
            for lo,hi in doors:
                S("Low entry step",s,.34,.46,lo,hi,"grab",outer=1.395,thickness=.19)
                S("Door lower rail",s,.45,.57,lo,hi,"frame",outer=1.393)
                S("Door header",s,2.33,2.49,lo,hi,"frame",outer=1.39)
                S("Door glass",s,.565,2.35,lo+.045,hi-.045,"glass","glass",outer=1.374,thickness=.005)
                for p in (lo,(lo+hi)/2,hi):
                    S("Bifold door frame",s,.46,2.36,p-.025,p+.03,"frame",outer=1.397)
                S("Door push rail",s,1.15,1.19,lo+.10,hi-.10,"grab",outer=1.342)

            for axle in (-3.2,3.2):
                for shift, low, top in ((0,.94,1.035),(-.49,.43,.94),(.49,.43,.94)):
                    width=.91 if shift==0 else .087
                    S("Stepped arch trim",s,low,top,axle+shift-width/2,axle+shift+width/2,"ivory",outer=1.399)
                self.wheels_at(s,axle,axle>0)
            for z in (-5.50,-2.17,2.45,5.69):
                S("Side clearance marker",s,.53,.60,z,z+.13,"amber","running_lights",outer=1.402)
            S("Mirror mount",s,1.92,2.01,5.66,5.92,"frame",outer=1.499,thickness=.25)
            S("Mirror glass",s,1.72,2.13,5.73,5.79,"mirror",outer=1.50,thickness=.14)
            S("Mirror nose",s,1.72,2.13,5.79,5.86,"frame",outer=1.50,thickness=.15)
            # Ivory diagonal livery under the windows, stepped in the voxel mesh.
            self.livery(s,.44,1.02,1.90 if s>0 else 3.61,1.25 if s>0 else 3.12)
        for s in (-1,1):
            end=s*5.996
            back=s*5.91
            lo,hi=sorted((end,back))
            B("Impact bumper",-1.38,1.38,.255,.495,*sorted((s*5.85,s*6.0)),"bumper",bevel=.034)
            B("Blue end fascia",-1.35,1.35,.47,1.21,lo,hi,"blue",bevel=.025)
            B("Ivory accent bar",-1.33,1.33,.705,.80,*sorted((s*5.993,s*5.999)),"ivory")
            B("Window gasket lower rail",-1.365,1.365,1.12,1.26,lo,hi,"frame")
            B("Glazing",-1.28,1.28,1.24,2.20,*sorted((s*5.953,s*5.961)),"glass","glass")
            B("Sign header",-1.363,1.363,2.18,2.51,lo,hi,"frame",bevel=.010)
            for x in (-1.327,1.24):
                B("Corner glazing pillar",x,x+.087,1.17,2.38,lo,hi,"frame")
            for x in (-1.115,-.592,.592,1.115):
                B("Roof clearance lamp",x-.045,x+.045,2.536,2.59,*sorted((s*5.957,s*5.984)),
                  "amber" if s>0 else "tail","running_lights")
        B("Windshield center post",-.023,.023,1.215,2.19,5.959,5.98,"frame")
        B("Twin route headsign recess",-1.205,1.205,2.199,2.493,5.981,5.998,"screen",bevel=.008)
        for x in (-1.06,1.06):
            B("Headlight bucket",x-.24,x+.24,.495,.89,5.96,5.995,"rail")
            B("Headlights",x-.153,x+.153,.56,.736,5.995,5.999,"head","headlights")
            B("Front turn lamp",x-.065,x+.065,.77,.857,5.994,5.999,"amber","running_lights")
            B("Rear lamp housing",x-.112,x+.112,.47,1.09,-5.999,-5.941,"frame")
            B("Rear brake lamps",x-.094,x+.094,.58,.74,-6.0,-5.994,"tail","brake_lights")
            B("Rear tail lamps",x-.094,x+.094,.79,.923,-6.0,-5.994,"tail","taillights")
            B("Reverse lamp",x-.07,x+.07,.951,1.014,-6.0,-5.994,"head","reverse_lights")
        for i in range(9):
            B("Rear cooling louvers",-.77,.77,.574+i*.043,.595+i*.043,-5.999,-5.96,"frame")
        for x,s in ((-.54,-1),(.54,1)):
            verts = [(x-.016,1.21,5.993),(x+.019,1.21,5.993),
                     (x+s*.29+.018,1.78,5.965),(x+s*.29-.018,1.78,5.965)]
            create_mesh("Windshield wiper",verts,[(0,1,2,3)],"body","frame",self.shell)
        T("Front S1 route number","S1",(-1.13,2.235,6.0),.034,(1,0),"amber","destination_sign")
        T("Sanctuary City front headsign","SANCTUARY CITY",(-.63,2.359,6.0),.0164,(1,0),"amber","destination_sign")
        T("Central Station front headsign","CENTRAL STATION",(-.63,2.226,6.0),.0164,(1,0),"amber","destination_sign")
        B("Rear route display",.65,1.18,1.86,2.148,-5.999,-5.94,"screen")
        T("Rear S1 route display","S1",(1.074,1.934,-6.0),.028,(-1,0),"amber","destination_sign")
        T("Rear SC Transit","SC TRANSIT",(.61,1.005,-6.0),.022,(-1,0),"letter")
        T("Curb-side SC Transit","SC TRANSIT",(-1.405,.628,.52),.036,(0,1),"letter")
        T("Street-side SC Transit","SC TRANSIT",(1.405,.628,1.54),.040,(0,-1),"letter")
        T("Curb fleet ID","4207",(-1.393,2.495,3.90),.021,(0,1),"letter")
        T("Street fleet ID","4207",(1.393,2.495,5.21),.021,(0,-1),"letter")

    def livery(self,side,low,high,start,end):
        x=side*1.385
        if self.smooth:
            points=[(x,low,start),(x,low,start+.55),(x,high,end+.55),(x,high,end)]
            create_mesh("Diagonal ivory stripe",points,[(0,1,2,3) if side<0 else (3,2,1,0)],"body","ivory",self.shell)
        else:
            for i in range(8):
                t=i/8
                z=start+(end-start)*t
                self.strip("Stepped ivory stripe",side,low+(high-low)*t,low+(high-low)*(t+.125),z,z+.55,
                           "ivory",outer=1.385,thickness=.004)

    def interior(self):
        def B(*args,**kwargs):
            return self.box(*args,col=self.inside,**kwargs)
        for z in (2.35,1.39,-1.55,-2.52,-3.49,-4.46,-5.32):
            for x in (.96,.53,-.53,-.96):
                B("Seat pedestal",x-.084,x+.084,.525,.85,z-.13,z+.04,"steel")
                B("Blue seat cushion",x-.190,x+.190,.83,.902,z-.23,z+.22,"seat",bevel=.028)
                B("Passenger seat back",x-.195,x+.195,.84,1.361,z-.257,z-.158,"seat_dark",bevel=.026)
                for i in range(4):
                    for j in range(4):
                        if (i+2*j)%3:
                            c=x-.163+i*.083; h=1.00+j*.075
                            B("Upholstery weave",c,c+.047,h,h+.043,z-.158,z-.155,
                              "seat_light" if (i+j)%2 else "seat")
                B("Seat-back grab rail",x-.17,x+.17,1.344,1.381,z-.26,z-.150,"rail",bevel=.010)
        B("Driver platform",.38,1.31,.53,.705,4.48,5.75,"frame","cabin")
        B("Driver seat base",.52,1.00,.704,1.031,4.72,5.10,"rail","cabin",bevel=.025)
        B("Driver seat cushion",.515,1.005,.97,1.068,4.67,5.145,"seat","cabin",bevel=.034)
        B("Driver seat back",.512,1.008,1.021,1.61,4.63,4.735,"seat_dark","cabin",bevel=.037)
        B("Driver dashboard",.18,1.27,.89,1.375,5.52,5.91,"dash","cabin",bevel=.040)
        B("Instrument binnacle",.49,1.01,1.374,1.49,5.60,5.81,"screen","cabin",bevel=.016)
        B("Controller to driver left",1.054,1.312,1.231,1.388,5.10,5.50,"dash","cabin",bevel=.017)
        for i in range(5):
            B("Console key",1.12+i*.03,1.141+i*.03,1.386,1.4,5.18,5.24,
              "amber" if i in (0,4) else "button","cabin")
        B("Driver console screen",1.066,1.23,1.388,1.402,5.325,5.453,"seat_light","displays")
        B("Steering column",.719,.801,1.25,1.485,5.28,5.62,"frame","cabin",bevel=.015)
        count = 24 if self.smooth else 12
        points = [(.76+r*cos(i*2*pi/count),1.46+r*sin(i*2*pi/count),
                   5.27+.29*r*sin(i*2*pi/count)+d)
                  for r,d in ((.237,-.026),(.237,.026),(.183,.026),(.183,-.026))
                  for i in range(count)]
        faces=[(j*count+i,j*count+(i+1)%count,k*count+(i+1)%count,k*count+i)
               for j in range(4) for i in range(count) for k in ((j+1)%4,)]
        create_mesh("Steering wheel rim",points,faces,"cabin","frame",self.inside)
        B("Steering wheel hub",.630,.89,1.424,1.50,5.231,5.292,"rail","cabin",bevel=.017)
        for s in (-1,1):
            x=s*.35
            B("Yellow overhead grab bar",x-.022,x+.022,2.278,2.324,-5.42,4.28,"grab",bevel=.009)
            for z in (-5.15,-3.04,-1.07,.83,2.78,4.05):
                B("Yellow stanchion",x-.027,x+.027,.542,2.325,z-.026,z+.026,"grab",bevel=.008)
            x=s*.93
            B("Ceiling light channel",x-.075,x+.075,2.421,2.464,-5.44,4.40,"frame",bevel=.009)
            for z in (-5.40,-3.28,-1.16,.96,3.08):
                B("LED cabin light",x-.042,x+.042,2.409,2.431,z,min(z+1.83,4.45),"cold","interior_lights")
        B("Interior destination panel",-.60,.60,2.154,2.456,3.84,3.92,"screen",bevel=.013)
        self.lettering("Cabin S1 Central Station","S1 CENTRAL STATION",(.53,2.238,3.835),.0102,(-1,0),"amber","destination_sign")

    def export(self, path):
        groups=defaultdict(list)
        materials={}
        extents=[[],[],[]]
        pivots={entry["groups"][0]:Vector(entry["pivot"]) for entry in self.wheels}
        graph=bpy.context.evaluated_depsgraph_get()
        for ob in self.root.all_objects:
            if ob.type!="MESH":
                continue
            group=ob["render_part"]
            evaluated=ob.evaluated_get(graph)
            mesh=evaluated.to_mesh()
            mesh.calc_loop_triangles()
            key=ob.data.materials[0].name
            color,paint=COLORS[key]
            materials[key]={"paint_slot":paint}
            points=[Vector(game_point(evaluated.matrix_world @ v.co)) for v in mesh.vertices]
            for p in points:
                for i in range(3):
                    extents[i].append(p[i])
            pivot=pivots.get(group,Vector((0,0,0)))
            triangles=defaultdict(list)
            for tri in mesh.loop_triangles:
                triangles[tri.polygon_index].append(tri.vertices)
            for polygon in mesh.polygons:
                normal=game_point(polygon.normal)
                polygons=[tuple(polygon.vertices)] if len(polygon.vertices)<=4 else triangles[polygon.index]
                for corners in polygons:
                    corners=(*corners,corners[-1]) if len(corners)==3 else corners
                    verts=[round(float(value),5) for i in corners for value in points[i]-pivot]
                    groups[group].append({"v":verts,"n":[round(float(v),5) for v in normal],"m":key,"c":color})
            evaluated.to_mesh_clear()
        bounds=[(round(min(axis),5),round(max(axis),5)) for axis in extents]
        assert bounds==[(-1.5,1.5),(0,2.8),(-6,6)],bounds
        output={"materials":materials,"wheel_instances":self.wheels,"groups":groups}
        path.write_text(json.dumps(output,separators=(",",":"))+"\n")
        print(f"{path.name}: {bounds}, {sum(map(len,groups.values()))} faces",flush=True)


def aim(obj,target):
    obj.rotation_euler=(Vector(target)-obj.location).to_track_quat("-Z","Y").to_euler()


def area(col,name,position,target,power,size,color):
    data=bpy.data.lights.new(name,"AREA")
    data.energy=power
    data.shape="DISK"
    data.size=size
    data.color=color
    obj=bpy.data.objects.new(name,data)
    col.objects.link(obj)
    obj.location=position
    aim(obj,target)


def camera(col,name,position,target,lens):
    data=bpy.data.cameras.new(name)
    obj=bpy.data.objects.new(name,data)
    col.objects.link(obj)
    obj.location=position
    aim(obj,target)
    data.lens=lens
    data.clip_end=10000
    return obj


bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
scene.name="SC Transit 4207 · Smooth"
voxel_scene=bpy.data.scenes.new("SC Transit 4207 · Voxel")
voxel_scene.use_fake_user=True
for target,smooth in ((scene,True),(voxel_scene,False)):
    bpy.context.window.scene=target
    body=collection("SC Transit 4207",target.collection)
    body["Dimensions"]="12.0 blocks long × 3.0 blocks wide × 2.8 blocks high"
    bus=Bus(body,smooth)
    bus.body()
    bus.interior()
    bpy.context.view_layer.update()
    bus.export(ASSETS/("smooth" if smooth else "voxel")/f"{MODEL}.json")

bpy.context.window.scene=scene
stage=collection("Studio · excluded from game export",scene.collection)
ground=bpy.data.meshes.new("Studio pavement")
ground.from_pydata([(-4000,-4000,-.008),(4000,-4000,-.008),(4000,4000,-.008),(-4000,4000,-.008)],[],[(0,1,2,3)])
ob=bpy.data.objects.new("Studio pavement",ground)
ob.data.materials.append(material("floor"))
stage.objects.link(ob)
hero=camera(stage,"Exterior · curbside",(-12.9,-13.0,5.25),(0,-.91,1.20),47)
interior=camera(stage,"Interior · center aisle",(0,4.32,1.94),(0,-3.32,1.74),18)
area(stage,"Main softbox",(-7,-9,10),(0,0,1.3),1900,10,(.94,.97,1))
area(stage,"Roof and side light",(5,4,9),(0,1,1.1),2280,9,(.78,.87,1))
area(stage,"Cab light",(-1,-10,4),(0,-4,1.1),900,6,(1,.91,.76))
area(stage,"Rear ramp light",(-5,7,4),(0,4,1.1),790,7,(.87,.92,1))
for i,y in enumerate((-3,0,3),1):
    area(stage,f"Cabin ceiling bounce {i}",(0,y,2.35),(0,y,.55),19,1.1,(.75,.86,1))
world=bpy.data.worlds.new("Studio ambient")
world.use_nodes=True
world.node_tree.nodes.get("Background").inputs["Color"].default_value=(.33,.41,.56,1)
world.node_tree.nodes.get("Background").inputs["Strength"].default_value=.39
voxel_scene.collection.children.link(stage)
for target in (scene,voxel_scene):
    target.world=world
    target.render.engine="CYCLES"
    target.cycles.samples=60
    target.cycles.use_denoising=False
    target.render.resolution_x=1440
    target.render.resolution_y=825
    target.render.resolution_percentage=100
    target.camera=hero
    target.render.filepath="//SC-Transit-4207-Render.png"
scene.view_settings.view_transform="AgX"
for screen in bpy.data.screens:
    for view in screen.areas:
        if view.type=="VIEW_3D":
            view.spaces.active.region_3d.view_perspective="CAMERA"
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/"SC-Transit-4207.blend"),compress=True)

if "no-render" not in sys.argv:
    for cam,name,width,height in ((hero,"exterior",1440,825),(interior,"interior",1250,660)):
        scene.camera=cam
        scene.render.resolution_x=width
        scene.render.resolution_y=height
        scene.render.resolution_percentage=52 if "draft" in sys.argv else 100
        scene.cycles.samples=11 if "draft" in sys.argv else 72
        scene.render.filepath=str(OUT/f"{name}.png")
        bpy.ops.render.render(write_still=True)
