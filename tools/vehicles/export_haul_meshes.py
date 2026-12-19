"""Export the supplied Blender assets with a common 1.10-block hitch height.

Run Blender in background with the source file, this script, and a model ID
after '--'. The game mesh format uses Y up and +Z forward.
"""
from collections import defaultdict
import json
from pathlib import Path
import sys

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/create_roads"
MODEL = sys.argv[sys.argv.index("--") + 1]
CONFIG = {
    "titan_semi": ("TITAN | Tractor", -.070, 1.0, -1),
    "spear_semi": ("SPEAR • TRACTOR", -.178, .8, 1),
    "box_trailer": ("BOX TRAILER • DRY VAN", 8.099, .8, 1),
    "logging_trailer": ("LOGGING TRAILER • CHASSIS", 8.031, .8, 1),
}
collection_name, center, height, mirror = CONFIG[MODEL]
collection = bpy.data.collections[collection_name]
titan = MODEL == "titan_semi"
trailer = MODEL.endswith("_trailer")


def color_channel(value):
    value = min(1, max(0, value))
    return round(255 * (12.92 * value if value <= .0031308 else 1.055 * value ** (1 / 2.4) - .055))


def place(vertex):
    return Vector((vertex.x * mirror, max(0, vertex.z * height), center - vertex.y))


def normal(vector):
    return tuple(round(v, 5) for v in Vector((vector.x * mirror, vector.z / height, -vector.y)).normalized())


def group_for(obj, mat):
    name = f"{obj.name} {mat}".lower()
    if "glass" in mat.lower():
        return "glass"
    if "headlight" in name and "housing" not in name and "bucket" not in name:
        return "headlights"
    if "brake" in name and ("lamp" in name or "led" in mat.lower()):
        return "brake_lights"
    if "tail" in name and ("lamp" in name or "led" in mat.lower()):
        return "taillights"
    if "amber" in mat.lower() or "clearance lamp" in name:
        return "marker_lights"
    return "body"


def paint_slot(mat):
    normalized = mat.lower()
    if (normalized.startswith("paint") and "obsidian" not in normalized and "ivory" not in normalized) or "primary paint" in normalized:
        return "primary"
    if (normalized.startswith("paint") and ("obsidian" in normalized or "ivory" in normalized)) or "secondary paint" in normalized:
        return "secondary"
    return None


graph = bpy.context.evaluated_depsgraph_get()
wheels = []
pivots = {}
for obj in collection.all_objects:
    if obj.type != "EMPTY":
        continue
    if not (obj.name.startswith(("WHEEL_", "BOX_WHEEL_", "LOGGING_WHEEL_")) or obj.name.endswith("Wheel pivot")):
        continue
    group = f"wheel_{len(wheels)}"
    point = place(obj.matrix_world.translation)
    pivots[obj.name] = (group, point)
    wheels.append({"pivot": list(point), "steers": not trailer and point.z > 0, "groups": [group]})

groups = defaultdict(list)
materials = {}
extents = []
for obj in collection.all_objects:
    if obj.type not in {"MESH", "FONT", "CURVE"}:
        continue
    if obj.name.startswith(("Rear logo placeholder","Logo placement guide")):
        continue
    pivot = pivots.get(obj.parent.name if obj.parent else "")
    evaluated = obj.evaluated_get(graph)
    mesh = evaluated.to_mesh()
    if mesh is None:
        continue
    mesh.calc_loop_triangles()
    lift = .381 if titan and obj.name.startswith(("Fifth-wheel plate","Kingpin throat")) else 0
    positions = [place(evaluated.matrix_world @ v.co) + Vector((0, lift, 0)) for v in mesh.vertices]
    extents.extend(positions)
    triangles = defaultdict(list)
    for tri in mesh.loop_triangles:
        triangles[tri.polygon_index].append(tuple(tri.vertices))
    for poly in mesh.polygons:
        if not mesh.materials or mesh.materials[poly.material_index] is None:
            key, value = "unpainted", 0x444B54
        else:
            material = mesh.materials[poly.material_index]
            key = material.name
            r, g, b = map(color_channel, material.diffuse_color[:3])
            value = (r << 16) | (g << 8) | b
        materials[key] = {"paint_slot": paint_slot(key)}
        group = pivot[0] if pivot else group_for(obj, key)
        origin = pivot[1] if pivot else Vector()
        face_normal = evaluated.matrix_world.to_3x3().inverted_safe().transposed() @ poly.normal
        for face in ([tuple(poly.vertices)] if len(poly.vertices) <= 4 else triangles[poly.index]):
            if mirror < 0:
                face = face[::-1]
            if len(face) == 3:
                face = (*face, face[-1])
            groups[group].append({"v": [round(v, 5) for i in face for v in positions[i] - origin],
                                  "n": normal(face_normal), "m": key, "c": value})
    evaluated.to_mesh_clear()

if titan:
    positions = [(x,y,z) for x in (-.56,.56) for y in (.65,1.043) for z in (-2.91,-2.02)]
    faces = [((0,1,3,2),(-1,0,0)),((4,6,7,5),(1,0,0)),((0,4,5,1),(0,-1,0)),
             ((2,3,7,6),(0,1,0)),((0,2,6,4),(0,0,-1)),((1,5,7,3),(0,0,1))]
    materials["mounting pedestal"] = {"paint_slot":None}
    for face,n in faces:
        groups["body"].append({"v":[v for i in face for v in positions[i]],"n":n,"m":"mounting pedestal","c":0x272A2F})

assert len(wheels) == (4 if trailer else 6), wheels
print(MODEL, [(round(min(v[i] for v in extents),3),round(max(v[i] for v in extents),3)) for i in range(3)],
      sum(map(len, groups.values())), [(w["pivot"],w["steers"]) for w in wheels])
data = json.dumps({"materials": materials, "groups": groups, "wheel_instances": wheels}, separators=(",", ":"))
# The supplied models already have voxel geometry, so both renderer settings use the same meshes.
for kind in ("voxel", "smooth"):
    (ROOT / kind / f"{MODEL}.json").write_text(data + "\n")
