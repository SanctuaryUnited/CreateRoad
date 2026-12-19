#!/usr/bin/env python3
"""Build rounded vehicle surfaces from the shipped voxel assets, using NumPy and SciPy.

Reconstruct solid regions from oriented voxel faces, filter the sampled field, then
extract a surface-net mesh. Finish with material transfer and per-vertex normals.
Wheel meshes are filtered separately in pivot-local space to preserve articulation.
"""
import json
from pathlib import Path

import numpy as np
from scipy.ndimage import binary_closing, gaussian_filter, map_coordinates
from scipy.spatial import cKDTree

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/create_roads"
STEP = 4
CORNERS = np.array([(x, y, z) for x in (0, 1) for y in (0, 1) for z in (0, 1)])
EDGES = [(i, j) for i in range(8) for j in range(i + 1, 8)
         if np.sum(np.abs(CORNERS[i] - CORNERS[j])) == 1]
DETAIL = {"headlights", "taillights", "brake_lights", "reverse_lights", "turn_signals",
          "marker_lights", "rally_lights", "fog_lights", "displays", "calipers", "brake_discs",
          "cabin", "cabin_trim", "dash_accent", "interior", "door_detail", "badge",
          "badging", "bed_badge", "grille_lettering", "tailgate_lettering", "recovery_hooks"}


def normalized(vector):
    return vector / np.maximum(np.linalg.norm(vector, axis=-1, keepdims=True), 1e-8)


def scalar_field(faces):
    lo = np.floor(minima(faces) * 32).astype(int) - 4
    hi = np.ceil(maxima(faces) * 32).astype(int) + 4
    size = hi - lo + 1
    inside = np.zeros(size, np.uint8)
    for axis in range(3):
        delta = np.zeros(size, np.int16)
        for _, quad, vertices in faces:
            component = quad["n"][axis]
            if not component:
                continue
            lower = np.rint(vertices.min(axis=0) * 32).astype(int) - lo
            upper = np.rint(vertices.max(axis=0) * 32).astype(int) - lo
            face = [slice(l, u) for l, u in zip(lower, upper)]
            face[axis] = lower[axis]
            delta[tuple(face)] += -1 if component > 0 else 1
        filled = np.cumsum(delta, axis=axis) > 0
        filled &= np.expand_dims(delta.sum(axis=axis) == 0, axis)
        inside += filled
    occupied = inside >= 2
    if not occupied.any():
        return None, lo
    occupied |= binary_closing(occupied, iterations=2)
    blurred = gaussian_filter(occupied.astype(np.float32), sigma=1.12)
    # Keep thin panels while downsampling to a smaller rendering mesh.
    shape = np.array(blurred.shape) // STEP * STEP
    x, y, z = shape
    samples = blurred[:x, :y, :z].reshape(x//STEP, STEP, y//STEP, STEP, z//STEP, STEP)
    reduced = np.maximum(samples.mean(axis=(1, 3, 5)), samples.max(axis=(1, 3, 5))*.79)
    return reduced - .27, lo


def minima(faces):
    return np.array([v.min(axis=0) for _, _, v in faces]).min(axis=0)


def maxima(faces):
    return np.array([v.max(axis=0) for _, _, v in faces]).max(axis=0)


def net_geometry(field):
    size = np.array(field.shape) - 1
    samples = np.array([field[x:x+size[0], y:y+size[1], z:z+size[2]] for x, y, z in CORNERS])
    live = (samples.min(axis=0) <= 0) & (samples.max(axis=0) > 0)
    cells = np.argwhere(live)
    values = samples[:, live].T
    offsets = np.zeros(cells.shape)
    count = np.zeros(len(cells))
    for a, b in EDGES:
        valid = (values[:, a] > 0) != (values[:, b] > 0)
        t = values[valid, a] / (values[valid, a] - values[valid, b])
        offsets[valid] += CORNERS[a] + (CORNERS[b] - CORNERS[a]) * t[:, None]
        count[valid] += 1
    vertices = cells + offsets / count[:, None]
    direction = normalized(-np.column_stack([map_coordinates(g, vertices.T, order=1)
                                              for g in np.gradient(field)]))
    index = np.full(size, -1)
    index[live] = np.arange(len(cells))
    output = []
    for axis in range(3):
        a, b = (axis + 1) % 3, (axis + 2) % 3
        left = [slice(None)] * 3
        right = list(left)
        left[axis] = slice(None, -1)
        right[axis] = slice(1, None)
        for p in np.argwhere((field[tuple(left)] > 0) != (field[tuple(right)] > 0)):
            if p[a] < 1 or p[b] < 1 or np.any(p >= size):
                continue
            pa, pb = p.copy(), p.copy()
            pa[a] -= 1
            pb[b] -= 1
            ids = np.array([index[tuple(p)], index[tuple(pa)], index[tuple(pa+pb-p)], index[tuple(pb)]])
            if np.any(ids < 0):
                continue
            if field[tuple(p)] <= 0:
                ids = ids[::-1]
            output.append(ids)
    return vertices, direction, np.array(output)


def material_samples(faces):
    points, owners = [], []
    for index, (_, _, v) in enumerate(faces):
        rows = max(1, int(np.linalg.norm(v[1] - v[0]) * 8))
        cols = max(1, int(np.linalg.norm(v[-1] - v[0]) * 8))
        for row in range(rows):
            for col in range(cols):
                points.append(v[0] + (v[1]-v[0])*((row+.5)/rows) + (v[-1]-v[0])*((col+.5)/cols))
                owners.append(index)
    return cKDTree(points), np.asarray(owners)


def remesh(groups, names):
    faces = [(group, quad, np.asarray(quad["v"]).reshape(4, 3))
             for group in names for quad in groups[group]]
    if not faces:
        return {}
    field, origin = scalar_field(faces)
    if field is None:
        return {name: groups[name] for name in names}
    vertices, normals, quads = net_geometry(field)
    if not len(quads):
        return {name: groups[name] for name in names}
    vertices = (vertices * STEP + origin + STEP*.5) / 32
    tree, owners = material_samples(faces)
    face_centers = vertices[quads].mean(axis=1)
    distances, nearby = tree.query(face_centers, k=min(4, len(owners)))
    if distances.ndim == 1:
        distances, nearby = distances[:, None], nearby[:, None]
    face_dirs = normalized(normals[quads].mean(axis=1))
    old_normals = np.array([q["n"] for _, q, _ in faces])
    candidates = owners[nearby]
    alignment = np.einsum("ik,ijk->ij", face_dirs, old_normals[candidates])
    selected = candidates[np.arange(len(quads)), np.argmin(distances + (1-alignment)*.045, axis=1)]
    result = {}
    for ids, index, face_dir in zip(quads, selected, face_dirs):
        group, source, _ = faces[index]
        v = vertices[ids]
        n = normals[ids]
        if np.dot(np.cross(v[1]-v[0], v[2]-v[0]), face_dir) < 0:
            v, n = v[::-1], n[::-1]
        q = {"v": v.reshape(-1).round(5).tolist(), "n": face_dir.round(4).tolist(),
             "vn": n.reshape(-1).round(4).tolist(), "c": source["c"]}
        if "m" in source:
            q["m"] = source["m"]
        result.setdefault(group, []).append(q)
    return result


def generate(source, extra_detail=()):
    model = json.loads(source.read_text())
    groups = model["groups"]
    spin = {tuple(wheel["groups"]) for wheel in model.get("wheel_instances", [])}
    if "wheel" in groups:
        spin.add(("wheel",))
    rotating = {name for wheel in spin for name in wheel}
    # Use all body faces to find the outer skin, but retain authored instruments and lamps.
    exterior = set(groups) - rotating
    # Separately editable legacy roof assemblies must remain separate from the main body.
    body = exterior - {"roof_rear", "roof_glass", "roof"} if source.stem == "test_coupe" else exterior
    result = remesh(groups, sorted(body))
    for group in body & (DETAIL | {"glass"} | set(extra_detail)):
        result[group] = groups[group]
    for group in exterior - body:
        result[group] = remesh(groups, [group]).get(group, groups[group])
    for wheel in sorted(spin):
        output = remesh(groups, wheel)
        for group in wheel:
            result[group] = output.get(group, [])
    model["groups"] = result
    out = ASSETS / "smooth" / source.name
    out.parent.mkdir(exist_ok=True)
    out.write_text(json.dumps(model, separators=(",", ":")))
    print(f"{source.stem}: {sum(map(len, groups.values()))} voxel faces → {sum(map(len, result.values()))} smooth-model faces", flush=True)


if __name__ == "__main__":
    for model in sorted((ASSETS / "voxel").glob("*.json")):
        if model.stem in {"jeep_trailcat", "alpha_gp"}:
            # These vehicles have independently authored Smooth meshes.
            continue
        generate(model)
