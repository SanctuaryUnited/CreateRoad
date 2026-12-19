"""Build the editable Focus cockpit and export its model parts using Blender 4.3."""
from collections import defaultdict
import json
import math
from pathlib import Path
import sys

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/create_roads"
OUT = Path(sys.argv[sys.argv.index("--") + 1]).resolve()

PALETTE = {
    "instrument": (0x161A22, None), "dash": (0x343D49, None),
    "lower_dash": (0x242B35, None), "carpet": (0x303641, None),
    "cloth": (0x485763, None), "bolster": (0x252D38, None),
    "seam": (0x6595B3, None), "aluminum": (0xB5C2CA, None),
    "button": (0x66747C, None), "backlit": (0x68CEED, None),
    "warning": (0xF88B3F, None), "rear_lens": (0xF692A0, None),
    "exterior_trim": (0x232933, "secondary"), "body_color": (0x1C50CA, "primary"),
    "rally_harness": (0xD94A41, None), "rally_lamp": (0xF9E5BB, None),
    "liner": (0x63666C, None),
}


def material(key, color, alpha=1.0):
    ident = f"{key}.{color:06x}.{alpha}"
    if ident in bpy.data.materials:
        return bpy.data.materials[ident]
    mat = bpy.data.materials.new(ident)
    rgb = tuple((((color >> shift) & 255) / 255) ** 2.2 for shift in (16, 8, 0))
    mat.diffuse_color = (*rgb, alpha)
    mat.use_nodes = True
    shader = mat.node_tree.nodes.get("Principled BSDF")
    shader.inputs["Base Color"].default_value = (*rgb, 1)
    shader.inputs["Roughness"].default_value = .31 if key in ("body_color", "blue", "glass") else .52
    if alpha < 1:
        shader.inputs["Alpha"].default_value = alpha
        mat.surface_render_method = 'DITHERED'
    if key in ("backlit", "warning", "rally_lamp"):
        shader.inputs["Emission Color"].default_value = (*rgb, 1)
        shader.inputs["Emission Strength"].default_value = .33
    return mat


def collection(name, parent):
    item = bpy.data.collections.new(name)
    parent.children.link(item)
    return item


def mesh_object(name, verts, faces, target):
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    target.objects.link(obj)
    return obj


def import_base(model, target):
    pivots = defaultdict(list)
    for wheel in model["wheel_instances"]:
        for group in wheel["groups"]:
            pivots[group].append(wheel["pivot"])
    for group, faces in model["groups"].items():
        for i, (x, y, z) in enumerate(pivots.get(group, [(0, 0, 0)])):
            verts, polys, finishes, normals = [], [], [], []
            for q in faces:
                v = q["v"]
                unique = {}
                for j in range(0, 12, 3):
                    n = q.get("vn", [])
                    nx, ny, nz = n[j:j+3] if n else q["n"]
                    unique[(v[j]+x, v[j+2]+z, v[j+1]+y)] = (nx,nz,ny)
                corners = list(unique)
                if len(corners) < 3:
                    continue
                polys.append(list(reversed(range(len(verts), len(verts) + len(corners)))))
                verts.extend(corners)
                normals.extend(unique[v] for v in reversed(corners))
                finishes.append((q.get("m", group), q["c"]))
            obj = mesh_object(f"{group} {i+1}" if i else group, verts, polys, target)
            slots = {}
            for poly, key in zip(obj.data.polygons, finishes):
                if key not in slots:
                    slots[key] = len(slots)
                    obj.data.materials.append(material(*key, alpha=.22 if group == "glass" else 1))
                poly.material_index = slots[key]
                poly.use_smooth = True
            obj.data.normals_split_custom_set(normals)
            obj["part"] = group


class Focus:
    def __init__(self, root, smooth, rally):
        self.shell = collection("Body and glass", root)
        self.interior = collection("Cabin", root)
        self.details = collection("Exterior details", root)
        self.smooth = smooth
        self.rally = rally
        self.lift = .125 if rally else 0
        self.parts = []

    def add(self, name, vertices, faces, color, group="cabin", exterior=False, bevel=0):
        obj = mesh_object(name, vertices, faces, self.details if exterior else self.interior)
        obj.data.materials.append(material(color, PALETTE[color][0]))
        obj["part"], obj["finish"] = group, color
        self.parts.append(obj)
        if self.smooth and bevel:
            mod = obj.modifiers.new("Rounded edges", "BEVEL")
            mod.width, mod.segments = bevel, 2
        return obj

    def box(self, name, x, z, y, w, d, h, color, *, group="cabin", exterior=False, bevel=.022, tilt=0):
        if not exterior:
            y += self.lift
        c, s = math.cos(tilt), math.sin(tilt)
        verts = []
        for sx, sz, sy in ((-1,-1,-1),(1,-1,-1),(1,1,-1),(-1,1,-1),
                           (-1,-1,1),(1,-1,1),(1,1,1),(-1,1,1)):
            a, b = sz*d/2, sy*h/2
            v = (x+sx*w/2, z+a*c-b*s, y+a*s+b*c)
            verts.append(v if self.smooth else tuple(round(k*64)/64 for k in v))
        faces = [(3,2,1,0),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)]
        return self.add(name, verts, faces, color, group, exterior, bevel)

    def steering_ring(self):
        center = (-.50, .66, 1.20 + self.lift)
        if not self.smooth:
            for i in range(-8, 9):
                for j in range(-8, 9):
                    if 6.3 <= math.hypot(i, j) < 8.3:
                        self.box("Stepped rim", -.50+i/40, .66+j*.006, 1.20+j/40,
                                 .031, .07, .031, "instrument")
            return
        vertices, faces = [], []
        count, sides = 28, 6
        for i in range(count):
            a = math.tau * i / count
            for j in range(sides):
                b = math.tau * j / sides
                radius = .182 + .028*math.cos(b)
                vertices.append((center[0]+radius*math.cos(a),
                                 center[1]+.028*math.sin(b)+(radius*math.sin(a))*.23,
                                 center[2]+radius*math.sin(a)))
        for i in range(count):
            for j in range(sides):
                a = i*sides+j
                b = ((i+1)%count)*sides+j
                faces.append((a,b,((i+1)%count)*sides+(j+1)%sides,i*sides+(j+1)%sides))
        ring = self.add("Steering wheel rim",vertices,faces,"instrument")
        for poly in ring.data.polygons:
            poly.use_smooth = True

    def cabin(self):
        B = self.box
        B("Cabin floor",0,-.50,.46,2.32,3.85,.14,"carpet")
        B("Cargo deck",0,-2.17,.66,2.15,.84,.15,"carpet")
        B("Rear parcel shelf",0,-2.21,1.17,2.13,.39,.07,"dash")
        B("Upper dashboard",0,1.085,1.29,2.24,.57,.20,"dash",bevel=.073)
        B("Lower dashboard",0,1.137,1.075,2.21,.45,.25,"lower_dash",bevel=.055)
        for side in (-1,1):
            B("Dash accent",side*.66,.794,1.205,.75,.055,.027,"aluminum",group="cabin_trim")
            B("Side demister vent",side*.93,1.18,1.395,.22,.23,.03,"instrument")
            B("Dash side vent",side*.91,.798,1.28,.23,.035,.12,"instrument")
            for k in range(3):
                B("Vent louver",side*.91,.774,1.24+k*.036,.18,.025,.018,"button")
        B("Glove box",.64,.896,1.055,.68,.033,.16,"instrument")
        B("Glove box latch",.64,.873,1.098,.18,.045,.029,"button")
        B("Instrument hood",-.50,.827,1.355,.58,.18,.16,"instrument",bevel=.045)
        B("Instrument face",-.50,.728,1.345,.49,.035,.102,"lower_dash")
        for x in (-.652,-.348):
            B("Gauge bezel",x,.704,1.35,.142,.022,.09,"aluminum")
            B("Gauge dial",x,.687,1.35,.119,.024,.071,"instrument")
            B("Gauge needle",x-.014,.67,1.35,.065,.018,.019,"warning",group="displays")
            for j in range(3):
                B("Gauge tick",x-.039+j*.037,.67,1.378,.018,.018,.018,"backlit",group="displays")
        B("Trip computer",-.50,.701,1.335,.087,.021,.046,"backlit",group="displays")
        B("Radio housing",0,.791,1.16,.43,.17,.38,"instrument",bevel=.045)
        B("Radio bezel",0,.692,1.255,.32,.034,.124,"aluminum",group="cabin_trim")
        B("Radio screen",0,.665,1.255,.282,.043,.086,"lower_dash")
        B("Radio display",0,.641,1.268,.209,.023,.022,"backlit",group="displays")
        B("Radio status",-.054,.64,1.242,.10,.023,.019,"backlit",group="displays")
        B("Hazard switch",0,.683,1.046,.071,.028,.037,"warning")
        for x in (-.135,0,.135):
            B("Climate dial",x,.69,1.106,.078,.075,.067,"button",bevel=.024)
        B("Center tunnel",0,-.05,.65,.36,1.68,.28,"lower_dash",bevel=.051)
        B("Shift plate",0,.43,.809,.22,.25,.027,"aluminum",group="cabin_trim")
        B("Shifter boot",0,.43,.84,.105,.123,.06,"instrument")
        B("Shift lever",0,.408,.925,.045,.054,.143,"aluminum",tilt=.17)
        B("Shift knob",0,.397,1.004,.093,.093,.069,"instrument")
        B("Handbrake",.093,-.077,.868,.064,.33,.071,"instrument",tilt=.12)
        B("Armrest",0,-.57,.846,.31,.38,.109,"bolster",bevel=.036)
        B("Cupholder insert",0,.065,.794,.191,.165,.022,"instrument")
        self.steering_ring()
        B("Steering column",-.50,.785,1.20,.097,.32,.085,"lower_dash")
        B("Steering wheel hub",-.50,.62,1.20,.159,.07,.093,"bolster")
        for side in (-1,1):
            B("Steering spoke",-.50+side*.125,.658,1.19,.125,.048,.044,"aluminum")
            B("Control stalk",-.50+side*.165,.787,1.229,.19,.041,.031,"instrument")
        B("Lower spoke",-.50,.65,1.098,.053,.045,.155,"aluminum")
        for i,x in enumerate((-.69,-.52,-.36)):
            B("Pedal",x,1.022,.655,.088 if i==2 else .113,.10,.17,"aluminum",tilt=-.23)
        for s in (-1,1):
            x = s*.50
            B("Front seat base",x,.13,.643,.49,.64,.164,"bolster",bevel=.053)
            B("Front seat insert",x,.15,.724,.324,.55,.076,"cloth",bevel=.031)
            B("Front seat back",x,-.234,1.015,.459,.16,.596,"bolster",bevel=.061,tilt=.16)
            B("Front backrest insert",x,-.132,1.02,.31,.064,.455,"cloth",bevel=.024,tilt=.16)
            for side in (-1,1):
                B("Seat side bolster",x+side*.191,.125,.761,.084,.507,.118,"bolster",bevel=.035)
                B("Contrast seat seam",x+side*.15,.145,.765,.018,.461,.021,"seam")
                B("Head restraint post",x+side*.076,-.274,1.351,.035,.036,.158,"aluminum")
            B("Front head restraint",x,-.274,1.465,.295,.134,.19,"bolster",bevel=.037)
            B("Belt buckle",x-s*.278,.012,.756,.052,.079,.132,"instrument")
            B("Belt release",x-s*.278,.006,.823,.05,.053,.019,"rally_harness")
            for d in (.21,-1.21):
                B("Padded door card",s*1.112,d,1.006,.17,1.075,.55,"lower_dash",bevel=.036)
                B("Door insert",s*1.015,d+.027,1.105,.081,.74,.189,"cloth",bevel=.024)
                B("Door armrest",s*.974,d,1.015,.142,.57,.08,"bolster")
                B("Door release",s*.96,d+.27,1.203,.045,.20,.056,"aluminum",group="cabin_trim")
                B("Door speaker",s*.998,d+.343,.83,.034,.212,.165,"instrument")
                B("Door pocket edge",s*.979,d-.052,.79,.076,.44,.061,"dash")
            if self.rally:
                for belt in (-1,1):
                    B("Rally shoulder strap",x+belt*.103,-.087,1.116,.042,.026,.366,"rally_harness",tilt=.16)
                    B("Rally lap strap",x+belt*.101,.055,.777,.044,.22,.021,"rally_harness")
        B("Rear bench",0,-1.155,.666,1.89,.64,.164,"bolster",bevel=.053)
        for x in (-.61,0,.61):
            B("Rear seat insert",x,-1.115,.747,.489,.505,.067,"cloth",bevel=.031)
            B("Rear seat back",x,-1.57,1.008,.586,.154,.53,"bolster",tilt=.13,bevel=.042)
            B("Rear backrest insert",x,-1.483,1.016,.406,.041,.338,"cloth",tilt=.13)
            B("Rear head restraint",x,-1.617,1.34,.24,.132,.16,"bolster",bevel=.033)
        B("Rear roof liner",0,-1.09,2.169,1.52,1.21,.058,"liner")
        B("Front roof liner",0,-.102,2.156,1.53,.63,.069,"liner")
        B("Dome light",0,-.01,2.116,.248,.138,.032,"aluminum")
        B("Rearview stem",0,.463,1.948,.048,.073,.137,"instrument",tilt=.19)
        B("Rearview housing",0,.437,1.889,.38,.079,.101,"instrument")
        B("Rearview glass",0,.391,1.89,.329,.017,.071,"aluminum",group="cabin_trim")

    def roof_panel(self):
        """A closed shell for the swept roof area above the glass pillars."""
        from bisect import bisect_right
        profile = [(-2.12,2.135),(-1.92,2.19),(-1.39,2.27),(-.58,2.30),
                   (.17,2.26),(.54,2.15)]
        def crown(z):
            i = min(len(profile)-1,max(1,bisect_right([q[0] for q in profile],z)))
            a,b = profile[i-1],profile[i]
            return a[1]+(b[1]-a[1])*(z-a[0])/(b[0]-a[0])
        across, along = 12, 24
        row = across + 1
        vertices = []
        for depth in (0,-.053):
            for j in range(along+1):
                t = j/along
                for i in range(row):
                    side = i/across*2-1
                    span = .99+.08*math.sin(t*math.pi)
                    x = span*side
                    start = -2.111 + .203*abs(side)
                    stop = .555 - .185*abs(side)
                    z = start+(stop-start)*t
                    y = crown(z)-.115*max(0,(abs(x)-.45)/.75)**2
                    vertices.append((x,z,y+self.lift+depth))
        layer = len(vertices)//2
        faces = []
        for j in range(along):
            for i in range(across):
                a = j*row+i
                ring = (a,a+1,a+row+1,a+row)
                faces.extend((ring,tuple(k+layer for k in reversed(ring))))
        boundary = list(range(row)) + [j*row+across for j in range(1,along+1)]
        boundary += [along*row+i for i in range(across-1,-1,-1)]
        boundary += [j*row for j in range(along-1,0,-1)]
        for a,b in zip(boundary,boundary[1:]+boundary[:1]):
            faces.append((b,a,a+layer,b+layer))
        obj = self.add("Swept roof panel",vertices,faces,"body_color","roof",True)
        for poly in list(obj.data.polygons)[:along*across*2]:
            poly.use_smooth = True

    def exterior(self):
        def part(name,x,d,y,w,z,h,color,group="trim",bevel=.022,tilt=0):
            return self.box(name,x,d,y,w,z,h,color,exterior=True,group=group,bevel=bevel,tilt=tilt)
        lift = self.lift
        part("Front splitter",0,2.995,.462+lift,2.19,.525,.069,"exterior_trim",bevel=.031)
        for s in (-1,1):
            part("Intake strake",s*1.005,3.067,.579+lift,.158,.151,.037,"exterior_trim")
            part("Low sill insert",s*1.344,.026,.476+lift,.174,2.25,.083,"exterior_trim")
            part("Spoiler bracket",s*.68,-2.09,2.102+lift,.183,.36,.137,"exterior_trim",tilt=.18)
            part("Exhaust surround",s*.85,-3.016,.596+lift,.256,.287,.126,"instrument")
            part("Exhaust finish",s*.85,-3.17,.595+lift,.165,.065,.083,"aluminum")
        part("Hatch spoiler",0,-2.278,2.169+lift,1.69,.473,.106,"body_color","roof",.043,.12)
        part("Spoiler brake strip",0,-2.514,2.146+lift,.704,.046,.035,"rear_lens","brake_lights")
        part("Rear diffuser lip",0,-3.047,.471+lift,1.44,.407,.094,"exterior_trim")
        for x in (-.52,-.26,0,.26,.52):
            part("Diffuser fin",x,-3.045,.42+lift,.056,.348,.122,"exterior_trim",tilt=-.11)
        if self.rally:
            part("Rally light bar",0,3.199,.695+lift,1.17,.155,.22,"exterior_trim",bevel=.044)
            for x in (-.42,-.14,.14,.42):
                part("Auxiliary lamp",x,3.288,.698+lift,.215,.043,.144,"rally_lamp","fog_lights",.04)
            part("Front tow tab",.637,3.167,.488+lift,.133,.104,.156,"rally_harness")


def export(model, focus, path):
    deps = bpy.context.evaluated_depsgraph_get()
    for obj in focus.parts:
        evaluated = obj.evaluated_get(deps)
        mesh = evaluated.to_mesh()
        color = obj["finish"]
        target = model["groups"].setdefault(obj["part"], [])
        for poly in mesh.polygons:
            indices = list(reversed(poly.vertices))
            pieces = [indices] if len(indices) <= 4 else [
                [indices[0], indices[i], indices[i+1]] for i in range(1, len(indices)-1)]
            for face in pieces:
                if len(face) == 3:
                    face = [*face, face[-1]]
                vertices = [mesh.vertices[idx].co for idx in face]
                if (vertices[1]-vertices[0]).cross(vertices[2]-vertices[0]).length < 1e-8:
                    continue
                normal = poly.normal
                data = {
                    "v": [round(c, 6) for v in vertices for c in (v.x,v.z,v.y)],
                    "n": [round(c, 6) for c in (normal.x,normal.z,normal.y)],
                    "c": PALETTE[color][0], "m": color,
                }
                if poly.use_smooth:
                    data["vn"] = [round(c,6) for idx in face for n in [mesh.vertices[idx].normal]
                                  for c in (n.x,n.z,n.y)]
                target.append(data)
        evaluated.to_mesh_clear()
    model["materials"].update({key:{"rgb":f"#{value:06x}","paint_slot":slot}
                               for key,(value,slot) in PALETTE.items()})
    path.write_text(json.dumps(model, separators=(",",":")))


def aim(obj, target):
    obj.rotation_euler = (Vector(target)-obj.location).to_track_quat('-Z','Y').to_euler()


def camera(name, loc, target, studio, lens):
    obj = bpy.data.objects.new(name, bpy.data.cameras.new(name))
    studio.objects.link(obj)
    obj.location = loc
    obj.data.lens = lens
    obj.data.clip_start = .025
    aim(obj,target)
    return obj


def light(name, loc, target, energy, size, studio):
    data = bpy.data.lights.new(name, "AREA")
    data.energy, data.shape, data.size = energy, "DISK", size
    obj = bpy.data.objects.new(name, data)
    studio.objects.link(obj)
    obj.location = loc
    aim(obj,target)
    return obj


def main():
    OUT.mkdir(parents=True,exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = "FORD FOCUS — STREET & RALLY"
    variants = {}
    for name in ("Street","Rally"):
        for style in ("Smooth","Voxel"):
            smooth, rally = style=="Smooth", name=="Rally"
            path = ASSETS/style.lower()/("ford_focus_rally.json" if rally else "ford_focus.json")
            model = json.loads(path.read_text())
            model["groups"] = {k:[q for q in faces if q.get("m") not in PALETTE]
                               for k,faces in model["groups"].items()}
            root = collection(f"{name} · {style}", scene.collection)
            focus = Focus(root, smooth, rally)
            if smooth:
                model["groups"].pop("roof", None)
            import_base(model, focus.shell)
            if smooth:
                focus.roof_panel()
            focus.cabin()
            focus.exterior()
            export(model, focus, path)
            variants[name,style] = root, focus

    studio = collection("Studio cameras and lights", scene.collection)
    scene.camera = camera("Front three-quarter",(-7.9,10.4,5.1),(0,.16,1.02),studio,48)
    exterior = scene.camera
    interior = camera("Cabin cutaway",(2.99,-2.68,4.34),(-.12,-.48,.98),studio,37)
    light("Softbox",(-3,4.8,7),(0,0,0),1400,7,studio)
    light("Roof fill",(4,-4,5),(0,0,0),1050,6,studio)
    light("Front fill",(1,7,3),(0,0,0),440,5,studio)
    floor = mesh_object("Studio floor",[(-200,-200,-.025),(200,-200,-.025),
                                       (200,200,-.025),(-200,200,-.025)],[(0,1,2,3)],studio)
    floor.data.materials.append(material("Studio",0x3B4963))
    scene.world = bpy.data.worlds.new("Studio World")
    scene.world.use_nodes = True
    scene.world.node_tree.nodes.get("Background").inputs[0].default_value = (.23,.27,.36,1)
    scene.world.node_tree.nodes.get("Background").inputs[1].default_value = .39
    scene.render.engine = "CYCLES"
    scene.cycles.samples = 48
    scene.cycles.use_denoising = False
    scene.render.resolution_x, scene.render.resolution_y = 1152, 768
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = "PNG"

    def visible(key):
        for k,(root,_) in variants.items():
            root.hide_render = root.hide_viewport = k!=key

    visible(("Street","Smooth"))
    scene.view_settings.view_transform = "AgX"
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == 'VIEW_3D':
                area.spaces.active.region_3d.view_distance = 11
                area.spaces.active.region_3d.view_rotation = exterior.rotation_euler.to_quaternion()
                area.spaces.active.region_3d.view_location = (0,0,1)
                area.spaces.active.shading.color_type = 'MATERIAL'
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT/"Ford-Focus-Visual-Pass-2.blend"))

    def preview(name, view):
        scene.camera = view
        scene.render.filepath = str(OUT/(name+".png"))
        bpy.ops.render.render(write_still=True)

    preview("focus-street",exterior)
    visible(("Rally","Voxel"))
    preview("focus-rally",exterior)
    visible(("Street","Smooth"))
    _,focus = variants["Street","Smooth"]
    focus.shell.hide_render = True
    focus.details.hide_render = True
    for obj in focus.interior.objects:
        if "roof liner" in obj.name.lower() or obj.name.startswith(("Rearview","Dome light")):
            obj.hide_render = True
    preview("focus-cabin",interior)


if __name__ == "__main__":
    main()
