package dev.jonny.createroads.module;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Main-thread, loaded-chunk-only measurements. Fluids never count as a foundation. */
public final class ModuleSupportPlanner {
  public static final int COLUMNS_PER_TICK = 8;

  public static RoadModule plan(
      RoadModule module, RoadSpline road, RoadNetwork network, Level level) {
    if (!module.type().equals("overpass")) return module.withPiers(List.of());
    var task = new Task(module, road, network);
    while (!task.step(level, 32)) {}
    return task.result();
  }

  /** Small representative preview; final authoritative measurements happen in the server queue. */
  public static RoadModule preview(RoadModule module, RoadSpline road, Level level) {
    var task = new Task(module, road, null);
    task.step(level, 8);
    return task.result();
  }

  public static RoadModule preview(RoadModule module, RoadSpline road, Level level,
      GeometryState.Input existing) {
    var task = new Task(module,road,null,existing);
    task.step(level,12);
    return task.result();
  }

  private record Landing(RoadModule deck, RoadPath path, AABB bounds) {
    Landing(RoadModule deck, RoadPath path) {
      this(deck,path,landingBounds(path,deck.deckExtra()));
    }

    boolean nearby(V3 point) {
      return point.x()>=bounds.minX && point.x()<=bounds.maxX
          && point.z()>=bounds.minZ && point.z()<=bounds.maxZ;
    }

    double station(V3 point) {
      double nearest = Double.POSITIVE_INFINITY, station = 0;
      var samples = path.samples;
      for (int i = 1; i < samples.size(); i++) {
        var a = samples.get(i-1);
        var b = samples.get(i);
        var delta = b.position().sub(a.position());
        double x = point.x()-a.position().x(), z = point.z()-a.position().z();
        double square = delta.x()*delta.x()+delta.z()*delta.z();
        if (square < 1e-8) continue;
        double t = Math.clamp((x*delta.x()+z*delta.z())/square,0,1);
        double dx=x-t*delta.x(), dz=z-t*delta.z();
        double d = dx*dx+dz*dz;
        if (d < nearest) {
          nearest = d;
          station = a.distance()+t*(b.distance()-a.distance());
        }
      }
      return station;
    }
  }

  private static AABB landingBounds(RoadPath path, double extra) {
    var first=path.samples.getFirst().position();
    var bounds=new AABB(first.x(),first.y(),first.z(),first.x(),first.y(),first.z());
    for(var station:path.samples) {
      var p=station.position();
      bounds=bounds.minmax(new AABB(p.x(),p.y(),p.z(),p.x(),p.y(),p.z()));
    }
    return bounds.inflate(path.road.settings().maxWidth()*.5+extra+.5);
  }

  public static final class Task {
    private final RoadModule module;
    private final RoadPath path;
    private final RoadNetwork network;
    private final Set<UUID> excluded = new HashSet<>();
    private final List<Landing> landings;
    private final List<RoadModule.Pier> piers = new ArrayList<>();
    private final double to;
    private double distance;
    private int side;

    public Task(RoadModule module, RoadSpline road, RoadNetwork network) {
      this(module,road,network,network==null?null:network.input());
    }

    private Task(RoadModule module, RoadSpline road, RoadNetwork network, GeometryState.Input input) {
      module.validate();
      this.module = module;
      this.path = new RoadPath(road);
      this.network = network;
      double from = module.from() * path.length;
      to = module.to() * path.length;
      distance = from + Math.min(3, (to - from) / 3);
      excluded.add(road.id());
      excluded.add(module.id());
      if (network != null)
        for (var m : network.modules()) if (m.roads().contains(road.id())) excluded.add(m.id());
      landings=module.stackedSupports() && input!=null ? input.modules().values().stream()
          .filter(m->m.type().equals("overpass") && m.deckExtra()>0 && !m.roads().contains(road.id()))
          .filter(m->input.roads().containsKey(m.roads().getFirst()))
          .map(m->new Landing(m,new RoadPath(input.roads().get(m.roads().getFirst())))).toList()
          : List.of();
    }

    public boolean step(Level level, int budget) {
      if (budget < 1) throw new IllegalArgumentException("Positive support budget required.");
      for (int count = 0; count < budget && distance < to - .25; count++) {
        var sample = path.at(distance);
        if(module.stackedSupports()) {
          stack(level,sample);
          distance+=module.spacing();
          continue;
        }
        int sign = side == 0 ? -1 : 1;
        if (++side == 2) {
          side = 0;
          distance += module.spacing();
        }
        var pos = pierCenter(sample,sign);
        double top = pos.y() - module.deckThickness() - .08;
        double base = module.autoSupports() ? foundation(level,pos,top) : top-module.supportLength();
        var pier = pier(level,pos,base,top);
        if(pier!=null)add(pier);
      }
      return distance >= to - .25;
    }

    private V3 pierCenter(RoadSpline.Sample sample,int sign) {
      double edge=path.half(sample)+module.deckExtra();
      return RoadMeshBuilder.edge(sample,sign*Math.max(0,edge-module.supportWidth()/2-.2),0);
    }

    private void stack(Level level,RoadSpline.Sample upper) {
      var left = pierCenter(upper,-1);
      var right = pierCenter(upper,1);
      if(left.distance(right)<=module.supportWidth()+.25)return;
      RoadModule.Pier bestLeft=null, bestRight=null;
      for(var landing:landings) {
        if(!landing.nearby(left) || !landing.nearby(right))continue;
        var middle=landing.path.at(landing.station(upper.position()));
        if(Math.abs(middle.right().dot(upper.right()))<.94)continue;
        double underLeft=landingBase(landing,left), underRight=landingBase(landing,right);
        if(!Double.isFinite(underLeft)||!Double.isFinite(underRight)
            || Math.min(left.y(),right.y())-module.deckThickness()-.08-Math.max(underLeft,underRight)<4)
          continue;
        var l=pier(level,left,underLeft,left.y()-module.deckThickness()-.08);
        var r=pier(level,right,underRight,right.y()-module.deckThickness()-.08);
        if(l!=null && r!=null && (bestLeft==null || l.base()+r.base()>bestLeft.base()+bestRight.base())) {
          bestLeft=l;
          bestRight=r;
        }
      }
      if(bestLeft!=null) {
        add(bestLeft);
        add(bestRight);
      }
    }

    private double landingBase(Landing landing,V3 center) {
      double half=module.supportWidth()*.5;
      double station=landing.station(center);
      var p=landing.path;
      if(station<landing.deck.from()*p.length+half+.15
          || station>landing.deck.to()*p.length-half-.15)return Double.NaN;
      var sample=p.at(station);
      double lateral=center.sub(sample.position()).dot(sample.right());
      double radius=half*(Math.abs(sample.right().x())+Math.abs(sample.right().z()));
      double roadEdge=p.half(sample);
      double inner=Math.max(roadEdge+.12,roadEdge+landing.deck.deckExtra()-landing.deck.railSetback()+.17);
      if(Math.abs(lateral)-radius<inner
          || Math.abs(lateral)+radius>roadEdge+landing.deck.deckExtra()-.12)return Double.NaN;
      double y=RoadMeshBuilder.edge(sample,lateral,0).y();
      // Account for banking over the whole footing so it does not float above the low edge.
      return Math.min(y,Math.min(RoadMeshBuilder.edge(sample,lateral-radius,0).y(),
          RoadMeshBuilder.edge(sample,lateral+radius,0).y()));
    }

    private RoadModule.Pier pier(Level level,V3 pos,double base,double top) {
      if(!Double.isFinite(base)||top-base<.25||base<level.getMinBuildHeight())return null;
      double half=module.supportWidth()*.5;
      var column=new AABB(pos.x()-half,base+.01,pos.z()-half,pos.x()+half,top-.01,pos.z()+half);
      if(network!=null&&!network.collisions.query(column,excluded).isEmpty()||blocked(level,column))return null;
      return new RoadModule.Pier(pos,base,top,module.supportWidth());
    }

    private void add(RoadModule.Pier pier) {
      if(piers.size()==256)
        throw new IllegalArgumentException("Too many supports in this section; increase support spacing.");
      piers.add(pier);
    }

    public RoadModule result() {
      return module.withPiers(piers);
    }
  }

  public static double foundation(Level level, V3 pos, double top) {
    int x = (int) Math.floor(pos.x()), z = (int) Math.floor(pos.z());
    if (!level.hasChunk(x >> 4, z >> 4)) return Double.NaN;
    for (int y = Math.min(level.getMaxBuildHeight() - 1, (int) Math.floor(top));
        y >= level.getMinBuildHeight();
        y--) {
      var p = new BlockPos(x, y, z);
      var state = level.getBlockState(p);
      if (state.isFaceSturdy(level, p, Direction.UP)) {
        var shape = state.getCollisionShape(level, p);
        if (!shape.isEmpty()) return y + shape.max(Direction.Axis.Y);
      }
    }
    return Double.NaN;
  }

  private static boolean blocked(Level level, AABB column) {
    for (int x = (int) Math.floor(column.minX); x <= Math.floor(column.maxX); x++)
      for (int z = (int) Math.floor(column.minZ); z <= Math.floor(column.maxZ); z++) {
        if (!level.hasChunk(x >> 4, z >> 4)) return true;
        for (int y = (int) Math.floor(column.minY); y <= Math.floor(column.maxY); y++) {
          var p = new BlockPos(x, y, z);
          for (var box : level.getBlockState(p).getCollisionShape(level, p).toAabbs())
            if (box.move(p).intersects(column)) return true;
        }
      }
    return false;
  }
}
