package dev.jonny.createroads.voxel;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder;
import java.util.*;

/** Immutable worker-side voxel surfaces. Never reads a Level or changes physical spline data. */
public final class VoxelMesher {
  private static final int LIMIT = 750000;

  private record Tile(int x, int z, long height, int color, int texture, double offset) {}

  private record Key(int x, int y, int z, int layer) {}

  private record Cube(int x, int y, int z) {}

  private record Material(int color, int texture) {}

  public static List<List<RoadMeshBuilder.Section>> build(
      List<List<RoadMeshBuilder.Section>> lod, double detail) {
    var out = new ArrayList<List<RoadMeshBuilder.Section>>();
    for (int i = 0; i < lod.size(); i++)
      out.add(convert(lod.get(i), Math.min(2, detail * (1 << i))));
    return List.copyOf(out);
  }

  public static List<RoadMeshBuilder.Section> convert(
      List<RoadMeshBuilder.Section> sections, double detail) {
    if (detail != .25 && detail != .5 && detail != 1 && detail != 2)
      throw new IllegalArgumentException("Voxel detail is .25, .5, 1 or 2 blocks");
    var tops = new LinkedHashMap<Key, Tile>();
    var overlay = new LinkedHashMap<Key, Tile>();
    var cubes = new LinkedHashMap<Cube, Material>();
    double shell = .25;
    for (var section : sections)
      for (var q : section.quads()) {
        if (Thread.currentThread().isInterrupted())
          throw new java.util.concurrent.CancellationException();
        if (q.normal().y() > .5 && (q.texture() > 0 || q.offset() > 0)) {
          double grid = q.offset() > 0 ? Math.min(detail, .0625) : detail;
          rasterTop(q, grid, detail, q.offset() > 0 ? overlay : tops);
        } else voxelShell(q, shell, cubes);
        if (tops.size() + overlay.size() + cubes.size() > LIMIT)
          throw new IllegalArgumentException(
              "Voxel mesh exceeds cell budget; select a coarser detail level.");
      }
    var faces = new ArrayList<RoadMeshBuilder.Quad>();
    for (var t : tops.values()) faces.add(top(t, detail));
    for (var t : overlay.values()) faces.add(top(t, Math.min(detail, .0625)));
    // Only exposed road skirts and height risers; do not emit hidden walls between level cells.
    var columns = new HashMap<Long, List<Tile>>();
    for (var t : tops.values())
      columns.computeIfAbsent(column(t.x, t.z), k -> new ArrayList<>()).add(t);
    for (var t : tops.values())
      for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
        double y = t.height / 16d + t.offset;
        Double other = null;
        for (var n : columns.getOrDefault(column(t.x + d[0], t.z + d[1]), List.of())) {
          double h = n.height / 16d + n.offset;
          if (Math.abs(h - y) < .75 && (other == null || Math.abs(h - y) < Math.abs(other - y)))
            other = h;
        }
        double bottom = other == null ? y - .18 : other;
        if (bottom >= y - 1e-7) continue;
        double x = t.x * detail, z = t.z * detail;
        V3 a, b;
        if (d[0] == 1) {
          a = new V3(x + detail, y, z);
          b = new V3(x + detail, y, z + detail);
        } else if (d[0] == -1) {
          a = new V3(x, y, z + detail);
          b = new V3(x, y, z);
        } else if (d[1] == 1) {
          a = new V3(x + detail, y, z + detail);
          b = new V3(x, y, z + detail);
        } else {
          a = new V3(x, y, z);
          b = new V3(x + detail, y, z);
        }
        faces.add(
            new RoadMeshBuilder.Quad(
                a,
                b,
                new V3(b.x(), bottom, b.z()),
                new V3(a.x(), bottom, a.z()),
                t.color,
                t.texture,
                0));
      }
    appendShell(cubes,shell,faces);
    return RoadMeshBuilder.sections(faces);
  }

  /** Three-dimensional shell for bridges, tunnels, rails, trusses, and fixture housings. */
  public static List<RoadMeshBuilder.Section> structures(List<RoadMeshBuilder.Section> sections,
      double cell) {
    var cubes = new LinkedHashMap<Cube,Material>();
    for (var section : sections)
      for (var quad : section.quads()) {
        if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
        voxelShell(quad,cell,cubes);
        if (cubes.size()>LIMIT) throw new IllegalArgumentException("Voxel structure exceeds cell budget.");
      }
    var faces=new ArrayList<RoadMeshBuilder.Quad>();
    appendShell(cubes,cell,faces);
    return RoadMeshBuilder.sections(faces);
  }

  /** Thin faces land on a fine grid over the exposed side instead of filling a whole cube. */
  public static List<RoadMeshBuilder.Section> details(List<RoadMeshBuilder.Section> sections,
      double detail, double shell) {
    var faces=new ArrayList<RoadMeshBuilder.Quad>();
    var seen=new HashSet<Detail>();
    for(var section:sections)for(var q:section.quads()) {
      if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
      var normal=q.normal();
      int axis=axis(normal);
      boolean positive=(axis==0?normal.x():axis==1?normal.y():normal.z())>0;
      var a=project(q.a(),axis); var b=project(q.b(),axis);
      var c=project(q.c(),axis); var d=project(q.d(),axis);
      var projected=new RoadMeshBuilder.Quad(a,b,c,d,q.color());
      int loX=(int)Math.floor(Math.min(Math.min(a.x(),b.x()),Math.min(c.x(),d.x()))/detail);
      int hiX=(int)Math.ceil(Math.max(Math.max(a.x(),b.x()),Math.max(c.x(),d.x()))/detail);
      int loZ=(int)Math.floor(Math.min(Math.min(a.z(),b.z()),Math.min(c.z(),d.z()))/detail);
      int hiZ=(int)Math.ceil(Math.max(Math.max(a.z(),b.z()),Math.max(c.z(),d.z()))/detail);
      if((long)(hiX-loX)*(hiZ-loZ)>LIMIT*4L)throw new IllegalArgumentException("Voxel detail exceeds budget.");
      for(int x=loX;x<hiX;x++)for(int z=loZ;z<hiZ;z++) {
        double u=(x+.5)*detail,v=(z+.5)*detail;
        var tri=triangle(projected,u,v);
        if(tri==null)continue;
        int layer=(int)Math.floor(height(tri,u,v)/shell+(positive?-1e-6:1e-6));
        if(!seen.add(new Detail(x,z,layer,axis,positive,q.color(),q.texture())))continue;
        if(seen.size()>LIMIT)throw new IllegalArgumentException("Voxel detail exceeds cell budget.");
        double y=(layer+(positive?1:0))*shell+(positive?.005:-.005);
        double x0=x*detail,z0=z*detail;
        faces.add(planeQuad(axis,positive,x0,z0,x0+detail,z0+detail,y,q.color()).textured(q.texture()));
      }
    }
    return RoadMeshBuilder.sections(faces);
  }

  private record Detail(int x,int z,int layer,int axis,boolean positive,int color,int texture) {}

  private static long column(int x, int z) {
    return ((long) x << 32) ^ (z & 0xffffffffL);
  }

  private static RoadMeshBuilder.Quad top(Tile t, double step) {
    double x = t.x * step, z = t.z * step, y = t.height / 16d + t.offset;
    return new RoadMeshBuilder.Quad(
        new V3(x, y, z),
        new V3(x, y, z + step),
        new V3(x + step, y, z + step),
        new V3(x + step, y, z),
        t.color,
        t.texture,
        t.offset);
  }

  private static void rasterTop(
      RoadMeshBuilder.Quad q, double step, double roadStep, Map<Key, Tile> out) {
    var vertices = List.of(q.a(), q.b(), q.c(), q.d());
    int x0 = (int) Math.floor(vertices.stream().mapToDouble(V3::x).min().orElseThrow() / step),
        x1 = (int) Math.ceil(vertices.stream().mapToDouble(V3::x).max().orElseThrow() / step);
    int z0 = (int) Math.floor(vertices.stream().mapToDouble(V3::z).min().orElseThrow() / step),
        z1 = (int) Math.ceil(vertices.stream().mapToDouble(V3::z).max().orElseThrow() / step);
    if ((long) (x1 - x0) * (z1 - z0) > LIMIT * 4L)
      throw new IllegalArgumentException("Voxel face exceeds budget");
    for (int x = x0; x < x1; x++)
      for (int z = z0; z < z1; z++) {
        double px = (x + .5) * step, pz = (z + .5) * step;
        var triangle = triangle(q, px, pz);
        if (triangle == null) continue;
        double parentX = (Math.floor(px / roadStep) + .5) * roadStep,
            parentZ = (Math.floor(pz / roadStep) + .5) * roadStep;
        double height = height(triangle, parentX, parentZ) - q.offset();
        long h = (long) Math.floor(height * 16 + 1e-6);
        var key = new Key(x, (int) h, z, (int) Math.round(q.offset() * 10000));
        var t = new Tile(x, z, h, q.color(), q.texture(), q.offset());
        out.merge(key, t, (a, b) -> Integer.compareUnsigned(a.color, b.color) <= 0 ? a : b);
      }
  }

  private static V3[] triangle(RoadMeshBuilder.Quad q, double x, double z) {
    if (inside(q.a(), q.b(), q.c(), x, z)) return new V3[] {q.a(), q.b(), q.c()};
    if (inside(q.a(), q.c(), q.d(), x, z)) return new V3[] {q.a(), q.c(), q.d()};
    return null;
  }

  private static boolean inside(V3 a, V3 b, V3 c, double x, double z) {
    double det = (b.z() - c.z()) * (a.x() - c.x()) + (c.x() - b.x()) * (a.z() - c.z());
    if (Math.abs(det) < 1e-12) return false;
    double u = ((b.z() - c.z()) * (x - c.x()) + (c.x() - b.x()) * (z - c.z())) / det,
        v = ((c.z() - a.z()) * (x - c.x()) + (a.x() - c.x()) * (z - c.z())) / det;
    return u >= -1e-8 && v >= -1e-8 && u + v <= 1 + 1e-8;
  }

  private static double height(V3[] t, double x, double z) {
    var a = t[0];
    var b = t[1];
    var c = t[2];
    double det = (b.z() - c.z()) * (a.x() - c.x()) + (c.x() - b.x()) * (a.z() - c.z());
    double u = ((b.z() - c.z()) * (x - c.x()) + (c.x() - b.x()) * (z - c.z())) / det,
        v = ((c.z() - a.z()) * (x - c.x()) + (a.x() - c.x()) * (z - c.z())) / det;
    return a.y() * u + b.y() * v + c.y() * (1 - u - v);
  }

  private record FacePlane(int side,int plane,int u,int v,int color) {}
  private static final int[][] DIRECTIONS =
      {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};

  private static void appendShell(Map<Cube,Material> cubes,double shell,List<RoadMeshBuilder.Quad> faces) {
    // Merge only untextured coplanar blocks. Keep lighting and culling local to four-block tiles.
    int tile=Math.max(1,(int)Math.round(4/shell));
    var planes=new LinkedHashMap<FacePlane,BitSet>();
    for(var entry:cubes.entrySet()) {
      if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
      var cube=entry.getKey();
      var material=entry.getValue();
      for(int side=0;side<DIRECTIONS.length;side++) {
        var d=DIRECTIONS[side];
        if(cubes.containsKey(new Cube(cube.x+d[0],cube.y+d[1],cube.z+d[2])))continue;
        if(material.texture()!=0) {
          faces.add(cubeFace(cube,shell,side,material.color()).textured(material.texture()));
          continue;
        }
        int axis=side/2;
        int u=axis==0?cube.y:cube.x, v=axis==2?cube.y:cube.z;
        int plane=(axis==0?cube.x:axis==1?cube.y:cube.z)+(side%2==0?1:0);
        var key=new FacePlane(side,plane,Math.floorDiv(u,tile)*tile,Math.floorDiv(v,tile)*tile,material.color());
        planes.computeIfAbsent(key,k->new BitSet(tile*tile)).set(
            Math.floorMod(v,tile)*tile+Math.floorMod(u,tile));
      }
    }
    for(var entry:planes.entrySet()) {
      var key=entry.getKey();
      var cells=entry.getValue();
      for(int first=cells.nextSetBit(0);first>=0;first=cells.nextSetBit(first+1)) {
        int u=first%tile,v=first/tile;
        int width=Math.min(tile-u,cells.nextClearBit(first)-first);
        int length=1;
        while(v+length<tile
            && cells.nextClearBit(first+length*tile)>=first+length*tile+width)length++;
        for(int i=0;i<length;i++)cells.clear(first+i*tile,first+i*tile+width);
        double x=(key.u+u)*shell,z=(key.v+v)*shell;
        faces.add(planeQuad(key.side/2,key.side%2==0,x,z,x+width*shell,z+length*shell,
            key.plane*shell,key.color));
      }
    }
  }

  private static RoadMeshBuilder.Quad planeQuad(int axis,boolean positive,double x,double z,
      double maxX,double maxZ,double y,int color) {
    V3 p=project(new V3(x,y,z),axis),r=project(new V3(x,y,maxZ),axis);
    V3 t=project(new V3(maxX,y,maxZ),axis),w=project(new V3(maxX,y,z),axis);
    return positive==(axis==1)?new RoadMeshBuilder.Quad(p,r,t,w,color)
        :new RoadMeshBuilder.Quad(w,t,r,p,color);
  }

  private static int axis(V3 n) {
    return Math.abs(n.y()) >= Math.abs(n.x()) && Math.abs(n.y()) >= Math.abs(n.z()) ? 1
        : Math.abs(n.x()) > Math.abs(n.z()) ? 0 : 2;
  }

  private static void voxelShell(RoadMeshBuilder.Quad q, double step, Map<Cube, Material> out) {
    var n = q.normal();
    int axis = axis(n);
    boolean positive = (axis == 0 ? n.x() : axis == 1 ? n.y() : n.z()) > 0;
    V3 a = project(q.a(), axis),
        b = project(q.b(), axis),
        c = project(q.c(), axis),
        d = project(q.d(), axis);
    var projected = new RoadMeshBuilder.Quad(a, b, c, d, q.color());
    double loX = Math.min(Math.min(a.x(), b.x()), Math.min(c.x(), d.x())),
        hiX = Math.max(Math.max(a.x(), b.x()), Math.max(c.x(), d.x()));
    double loZ = Math.min(Math.min(a.z(), b.z()), Math.min(c.z(), d.z())),
        hiZ = Math.max(Math.max(a.z(), b.z()), Math.max(c.z(), d.z()));
    int x0 = (int) Math.floor(loX / step),
        x1 = (int) Math.ceil(hiX / step),
        z0 = (int) Math.floor(loZ / step),
        z1 = (int) Math.ceil(hiZ / step);
    if ((long) (x1 - x0) * (z1 - z0) > LIMIT * 4L)
      throw new IllegalArgumentException("Voxel shell exceeds budget");
    for (int i = x0; i < x1; i++)
      for (int j = z0; j < z1; j++) {
        double u = (i + .5) * step, v = (j + .5) * step;
        var tri = triangle(projected, u, v);
        if (tri == null) continue;
        int k = (int) Math.floor(height(tri, u, v) / step + (positive ? -1e-6 : 1e-6));
        Cube key =
            axis == 1 ? new Cube(i, k, j) : axis == 0 ? new Cube(k, i, j) : new Cube(i, j, k);
        out.merge(
            key,
            new Material(q.color(), q.texture()),
            (x, y) -> Integer.compareUnsigned(x.color(), y.color()) <= 0 ? x : y);
      }
  }

  private static V3 project(V3 p, int axis) {
    return axis == 1 ? p : axis == 0 ? new V3(p.y(), p.x(), p.z()) : new V3(p.x(), p.z(), p.y());
  }

  private static RoadMeshBuilder.Quad cubeFace(Cube c, double s, int side, int color) {
    double x = c.x * s, y = c.y * s, z = c.z * s;
    V3 a, b, d, e;
    switch (side) {
      case 0 -> {
        a = new V3(x + s, y, z);
        b = new V3(x + s, y + s, z);
        d = new V3(x + s, y + s, z + s);
        e = new V3(x + s, y, z + s);
      }
      case 1 -> {
        a = new V3(x, y, z + s);
        b = new V3(x, y + s, z + s);
        d = new V3(x, y + s, z);
        e = new V3(x, y, z);
      }
      case 2 -> {
        a = new V3(x, y + s, z);
        b = new V3(x, y + s, z + s);
        d = new V3(x + s, y + s, z + s);
        e = new V3(x + s, y + s, z);
      }
      case 3 -> {
        a = new V3(x + s, y, z);
        b = new V3(x + s, y, z + s);
        d = new V3(x, y, z + s);
        e = new V3(x, y, z);
      }
      case 4 -> {
        a = new V3(x + s, y, z + s);
        b = new V3(x + s, y + s, z + s);
        d = new V3(x, y + s, z + s);
        e = new V3(x, y, z + s);
      }
      default -> {
        a = new V3(x, y, z);
        b = new V3(x, y + s, z);
        d = new V3(x + s, y + s, z);
        e = new V3(x + s, y, z);
      }
    }
    return new RoadMeshBuilder.Quad(a, b, d, e, color);
  }
}
