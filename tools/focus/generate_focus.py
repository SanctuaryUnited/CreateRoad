#!/usr/bin/env python3
"""Author the Focus hatchback on a 1/32-block grid, then generate the smooth pair."""
from collections import defaultdict
import json
import math
from pathlib import Path
import numpy as np
from generate_smooth_vehicles import generate

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/create_roads"
GRID = 32
MATERIALS = {
    "blue": (0x1C50CA, "primary"), "trim": (0x222831, "secondary"),
    "silver": (0xA7AEB9, None), "grille": (0x141B22, None),
    "glass": (0x344755, None), "rubber": (0x171C22, None),
    "tread": (0x232933, None), "fabric": (0x373E49, None),
    "screen": (0x4786A5, None), "headlamp": (0xEDF8FF, None),
    "tail": (0xE23243, None), "reverse": (0xD8EFF6, None), "indicator": (0xFFAD46, None),
    "badge": (0x233C7C, None),
}

class Volume:
    def __init__(self, low, high):
        self.low = np.array(low)
        self.high = np.array(high)
        self.cells = np.zeros(self.high - self.low, dtype=np.uint16)
        self.x, self.y, self.z = np.ogrid[low[0]:high[0], low[1]:high[1], low[2]:high[2]]
        self.x = (self.x + .5) / GRID
        self.y = (self.y + .5) / GRID
        self.z = (self.z + .5) / GRID
        self.parts = [None]
        self.ids = {}

    def part(self, group, material):
        key = (group, material)
        if key not in self.ids:
            self.ids[key] = len(self.parts)
            self.parts.append(key)
        return self.ids[key]

    def put(self, group, material, mask):
        self.cells[np.broadcast_to(mask, self.cells.shape)] = self.part(group, material)

    def cut(self, mask):
        self.cells[np.broadcast_to(mask, self.cells.shape)] = 0

    def box(self, group, material, low, high):
        lo = np.maximum(np.rint(np.array(low) * GRID).astype(int), self.low) - self.low
        hi = np.minimum(np.rint(np.array(high) * GRID).astype(int), self.high) - self.low
        if np.all(hi > lo):
            self.cells[tuple(slice(a,b) for a,b in zip(lo,hi))] = self.part(group,material)

    def line(self, group, material, start, end, thickness):
        start, end = np.array(start), np.array(end)
        for t in np.linspace(0,1, max(2, math.ceil(np.linalg.norm(end-start)*GRID*2))):
            point = start + (end-start)*t
            self.box(group,material,point-thickness/2,point+thickness/2)

    def quads(self, independent=()):
        groups = defaultdict(list)
        for axis in range(3):
            u,v = (axis+1)%3,(axis+2)%3
            here = self.cells.transpose(axis,u,v)
            for sign in (-1,1):
                neighbor = np.roll(here, -sign, axis=0)
                neighbor[-1 if sign>0 else 0] = 0
                exposed = (here != 0) & (neighbor == 0)
                if independent:
                    # Keep boundaries of independently rendered parts even when embedded.
                    for subset in independent:
                        ids = [i for i, key in enumerate(self.parts) if key and key[0] in subset]
                        exposed |= (here != 0) & (neighbor != 0) & (np.isin(here,ids) != np.isin(neighbor,ids))
                for plane in np.flatnonzero(exposed.any(axis=(1,2))):
                    labels = np.where(exposed[plane],here[plane],0)
                    for uid in np.unique(labels):
                        if uid==0:
                            continue
                        mask = labels == uid
                        coords = np.argwhere(mask)
                        normal = [0,0,0]
                        normal[axis] = sign
                        group, material = self.parts[uid]
                        for a,b in coords:
                            if not mask[a,b]:
                                continue
                            w,h = 1,1
                            while a+w<mask.shape[0] and mask[a+w,b]:
                                w+=1
                            while b+h<mask.shape[1] and mask[a:a+w,b+h].all():
                                h+=1
                            mask[a:a+w,b:b+h] = False
                            corners = [(a,b),(a+w,b),(a+w,b+h),(a,b+h)]
                            if sign<0:
                                corners.reverse()
                            vertices=[]
                            for s,t in corners:
                                p=[0,0,0]
                                p[axis]=(self.low[axis]+plane+(sign>0))/GRID
                                p[u]=(self.low[u]+s)/GRID
                                p[v]=(self.low[v]+t)/GRID
                                vertices.extend(p)
                            groups[group].append({"v":vertices,"n":normal,"c":MATERIALS[material][0],"m":material})
        return groups


def profile(value, pairs):
    return np.interp(value, *zip(*pairs))


def segment(x, y, a, b):
    dx, dy = b[0]-a[0], b[1]-a[1]
    t = np.clip(((x-a[0])*dx+(y-a[1])*dy)/(dx*dx+dy*dy),0,1)
    return np.hypot(x-a[0]-t*dx,y-a[1]-t*dy)


def body(rally):
    lift = .125 if rally else 0
    car = Volume((-48,0,-106),(48,78,106))
    x,y,z = car.x,car.y-lift,car.z
    side = np.abs(x)
    sill = profile(z,[(-3.30,.48),(-2.93,.33),(-1,.36),(1.8,.33),(2.85,.29),(3.30,.49)])
    width = profile(z,[(-3.30,1.02),(-3.04,1.27),(-2.43,1.40),(-1.84,1.43),(-.65,1.385),
                       (.75,1.406),(1.91,1.4375),(2.55,1.401),(3.08,1.24),(3.30,.94)])
    shoulder = profile(z,[(-3.30,1.18),(-3.02,1.39),(-2.20,1.42),(-.70,1.36),
                          (.60,1.365),(1.46,1.373),(2.30,1.276),(3.05,1.115),(3.30,1.03)])
    belt = shoulder+.072*(1-np.clip(side/1.42,0,1))
    lower = width-.14*np.clip((.78-y)/.43,0,1)**2-.051*np.clip((y-1.11)/.3,0,1)
    arch_radius = .785 if rally else .693
    distance = np.minimum(np.hypot(z-1.9375,y-(.65625-lift if rally else .59375)),
                          np.hypot(z+1.9375,y-(.65625-lift if rally else .59375)))
    arches = (distance<arch_radius)&(side>.92)&(y<1.27)
    shell = (y>sill)&(y<belt)&(side<lower)
    car.put("body","blue",shell&~arches)
    car.put("rockers","trim",(y>sill)&(y<sill+.115)&(side>=lower-.09)&(side<lower+.028)&~arches)
    arch_lip=(distance>=arch_radius)&(distance<arch_radius+.083)&(side>=lower-.05)&(side<lower+(.065 if rally else .032))&(y>sill)&(y<belt)
    car.put("arch_trim" if rally else "body","trim" if rally else "blue",arch_lip)
    for a,b in [((1.28,1.41),(1.35,.49)),((-.12,1.39),(-.20,.48)),((-1.46,1.42),(-1.65,.63)),((-1.62,.49),(1.35,.49))]:
        seam=segment(z,y,a,b)<.018
        car.put("door_detail","grille",seam&shell&~arches&(side>lower-.047))
    for center in (.22,-1.15):
        handle=(np.abs(z-center)<.116)&(y>1.12)&(y<1.17)&(side>=lower-.016)&(side<lower+.030)
        car.put("door_detail","blue",handle)
    hood_crease=(z>1.43)&(z<2.93)&(np.abs(side-(.45+.14*(z-1.43)))<.038)
    car.put("body","blue",hood_crease&(y>=belt-.015)&(y<belt+.032))

    roofline=profile(z,[(-3.04,1.38),(-2.76,1.61),(-2.32,1.96),(-1.92,2.19),(-1.39,2.27),
                        (-.58,2.30),(.17,2.26),(.54,2.15),(.91,1.87),(1.43,1.40)])
    crown=roofline-.115*np.clip((side-.45)/.75,0,1)**2
    roof_side=profile(z,[(-3.04,.90),(-2.30,1.12),(-1,1.23),(.65,1.23),(1.43,1.21)])-.22*np.clip((y-1.39)/.86,0,1)
    cab=(z>-3.04)&(z<1.43)&(y>belt-.014)&(y<crown)&(side<roof_side)
    cap=cab&(y>crown-.052)
    flank=cab&(side>roof_side-.053)
    car.put("glass","glass",cap|flank)
    car.put("roof","blue",cap&(z>=-1.96+.11*side)&(z<=.53-.13*side))
    a_pillar=(z>.42)&(z<1.43)&(y>crown-.105)
    d_pillar=(z<-1.86)&(z>-2.88)&((y>crown-.094)|(z<-2.23+.35*(y-1.65)))
    car.put("body","blue",flank&(a_pillar|d_pillar))
    car.put("trim","trim",flank&((np.abs(z+.14+.09*(y-1.45))<.067)|(np.abs(z+1.37)<.067)|(y<belt+.061)))
    car.put("roof","blue",(z>-2.165)&(z<-1.86)&(side<1.06)&(y>crown-.052)&(y<crown+.030))
    for hand in (-1,1):
        car.box("trim","trim",(hand*1.22-.068,1.409+lift,.99),(hand*1.22+.068,1.52+lift,1.10))
        car.box("body","blue",(hand*1.385-.105,1.476+lift,.895),(hand*1.385+.105,1.592+lift,1.146))
        car.box("turn_signals","indicator",(hand*1.385-.099,1.507+lift,1.146),(hand*1.385+.099,1.540+lift,1.177))

    # Trapezoidal grille with a bright surround and swept lamps on the same fascia.
    nose=3.297-.162*(side/1.30)**2-.094*((y-.78)/.57)**2
    car.cut((z>nose)&(z>2.65))
    face=(z>nose-.041)&(z<=nose+.012)
    grille=(y>.703)&(y<1.023)&(side<.916-.22*np.abs((y-.86)/.18))
    surround=(y>.674)&(y<1.056)&(side<.955-.22*np.abs((y-.86)/.19))
    car.put("grille","silver",face&surround)
    car.put("grille","grille",face&grille)
    honey=(np.sin(x*108+y*61)*np.sin(y*102)<-.62)
    car.put("grille","trim",face&grille&honey)
    car.put("badge","badge",((x/.12)**2+((y-.892)/.051)**2<1)&(z>3.265)&(z<3.3125))
    lower_intake=(y>.414)&(y<.64)&(side<.99-.22*np.clip((.62-y)/.21,0,1))
    car.put("grille","grille",face&lower_intake)
    swept=segment(side,y,(.78,1.056),(1.319,1.225))
    lamp_z=3.18-.88*(side-.78)
    lamp=(side>.78)&(side<1.358)&(np.abs(z-lamp_z)<.075)&(swept<.104)
    car.put("lamp_housing","grille",lamp)
    car.put("headlights","headlamp",lamp&(swept<.046)&(z>lamp_z+.015))
    car.put("fog_lights","headlamp",(np.hypot(side-1.13,y-.566)<.081)&(z>3.03)&(z<3.126))
    rear_skin=-3.27+.33*side**2
    taillamp=((np.abs(z-rear_skin)<.11)&(side>.70)&(side<1.29)&
        (segment(side,y,(.72,1.195),(1.26,1.46))<.117))
    car.put("taillights","tail",taillamp)
    car.put("brake_lights","tail",taillamp&(y>1.30)&(z<rear_skin))
    car.put("reverse_lights","reverse",taillamp&(side<.86)&(y<1.23))
    car.put("trim","grille",(z<rear_skin+.09)&(z>rear_skin-.035)&(y>.47)&(y<.62)&(side<1.19))
    car.box("badge","silver",(-.274,.80+lift,-3.31),(.274,.951+lift,-3.257))
    if rally:
        for hand in (-1,1):
            for axle in (-1.9375,1.9375):
                cx=hand*1.224
                car.box("mud_flaps","trim",(cx-.223,.18,axle-.766),(cx+.223,.79,axle-.703))
        car.box("skid_plate","silver",(-.81,.31,2.83),(.81,.43,3.17))
    # Cut the seating, footwell, and cargo volume through the beltline. Leave the sills
    # and outer doors intact; Blender supplies the removable cabin trim and floor.
    cavity = (
        (side < 1.16) & (y > .42)
        & (z > -2.64) & (z < 1.43 - .22*np.clip((y-.55)/.75,0,1))
    )
    car.cut(cavity & (y < belt+.028) & (y < 1.52))
    return car.quads(independent=(("glass",),))


def wheel(rally):
    radius=.65625 if rally else .59375
    car=Volume((-8,-21,-21),(8,21,21))
    face=np.abs(car.x)
    radial=np.hypot(car.y,car.z)
    angle=np.arctan2(car.y,car.z)
    tread=radius-.040*np.clip((face-.19)/.06,0,1)
    tire=(radial<tread)&(radial>radius*(.58 if rally else .71))
    car.put("tire","rubber",tire)
    if rally:
        phase=((angle+math.pi*2+face*3)*26/math.tau)%1
        car.put("tire","tread",tire&(radial>tread-.041)&(phase>.22)&(phase<.76))
        car.cut(tire&(radial>tread-.047)&(phase<.18))
    rim_radius=radius*(.63 if rally else .76)
    hub=radial<.105
    lip=(radial>rim_radius-.043)&(radial<rim_radius)
    spokes=(np.abs(np.sin(angle*(6 if rally else 5)+radial*2.5))<.25)&(radial<rim_radius)
    car.put("rim","trim",(hub|lip|spokes)&(face<.187))
    car.put("rim","silver",(lip|spokes)&(face>=.165)&(face<.227))
    car.put("rim","badge",hub&(face>=.160)&(face<.23))
    car.put("brake_discs","silver",(radial<rim_radius*.80)&(face<.095))
    return car.quads()


def round_tire(rally):
    radius=.65625 if rally else .59375
    inner=radius*(.58 if rally else .71)
    profile=[(-.236,inner),(-.236,radius-.042),(-.186,radius),(.186,radius),(.236,radius-.042),(.236,inner)]
    count=40
    output=[]
    for i in range(count):
        a,b=i*math.tau/count,(i+1)*math.tau/count
        for j,(xa,ra) in enumerate(profile):
            xb,rb=profile[(j+1)%len(profile)]
            material="tread" if rally and j==2 and i%2==0 else "rubber"
            vertices=[(xa,ra*math.cos(a),ra*math.sin(a)),(xb,rb*math.cos(a),rb*math.sin(a)),
                      (xb,rb*math.cos(b),rb*math.sin(b)),(xa,ra*math.cos(b),ra*math.sin(b))]
            vertices.reverse()
            normal=np.cross(np.subtract(vertices[1],vertices[0]),np.subtract(vertices[2],vertices[0]))
            normal=normal/np.linalg.norm(normal)
            output.append({"v":[round(v,6) for point in vertices for v in point],"n":normal.tolist(),
                           "c":MATERIALS[material][0],"m":material})
    return output


def write(rally):
    groups=body(rally)
    rotating=wheel(rally)
    groups.update(rotating)
    model={
        "groups":groups,
        "materials":{name:{"rgb":f"#{color:06x}","paint_slot":paint} for name,(color,paint) in MATERIALS.items()},
        "wheel_instances":[{"id":f"{end}_{hand}","pivot":[x,.65625 if rally else .59375,z],
                            "groups":list(rotating),"steers":end=="front"}
                           for end,z in (("front",1.9375),("rear",-1.9375))
                           for hand,x in (("left",-1.21875),("right",1.21875))]
    }
    output=ASSETS/"voxel"/("ford_focus_rally.json" if rally else "ford_focus.json")
    output.write_text(json.dumps(model,separators=(",",":")))
    generate(output, extra_detail=("grille","mud_flaps","skid_plate"))
    smooth=ASSETS/"smooth"/output.name
    rounded=json.loads(smooth.read_text())
    rounded["groups"]["tire"]=round_tire(rally)
    for group in ("rim","brake_discs"):
        rounded["groups"][group]=rotating[group]
    # Constrain surface-net overshoot to the vehicle envelope without moving wheel pivots.
    for group, faces in rounded["groups"].items():
        if group in rotating:
            continue
        for face in faces:
            points=np.array(face["v"]).reshape(4,3)
            points=np.clip(points,[-1.5,0,-3.3125],[1.5,2.4375,3.3125])
            face["v"]=points.ravel().tolist()
    smooth.write_text(json.dumps(rounded,separators=(",", ":")))


if __name__=="__main__":
    write(False)
    write(True)
