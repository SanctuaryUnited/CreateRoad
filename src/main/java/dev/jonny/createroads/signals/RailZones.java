package dev.jonny.createroads.signals;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.crossing.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** At-grade track spans and an optional adapter for Create's server-side train registry. */
final class RailZones {
  record Key(UUID module, int group) {}
  record Rail(V3 center, V3 forward, double halfWidth) {}
  record Zone(Key key, RoadPath road, double start, double end, List<Rail> rails) {}
  record Carriage(V3 lead, V3 tail, V3 predicted) {}
  record Trains(boolean available, List<Carriage> positions) {}
  private record Hit(double station, Rail rail) {}
  private record Api(Object manager, Field trains, Field graph, Field speed, Field carriages,
      Method leading, Method trailing, Field node, Field edge, Field station,
      Method location, Method dimension, Method length, Method position) {}

  private static boolean resolved;
  private static boolean loggedFailure;
  private static Api api;

  private RailZones() {}

  static List<Zone> build(RoadNetwork network) {
    var zones = new ArrayList<Zone>();
    for (var module : network.modules()) {
      if (!module.type().equals(CrossingData.TYPE)) continue;
      var road = network.road(module.roads().getFirst());
      if (road == null) continue;
      var path = new RoadPath(road);
      var hits = new ArrayList<Hit>();
      for (var rail : CrossingData.paths(module))
        for (int i = 1; i < rail.size(); i++) intersect(path, rail.get(i - 1), rail.get(i), hits);
      hits.sort(Comparator.comparingDouble(Hit::station));
      for (int first = 0, group = 0; first < hits.size(); group++) {
        var start = hits.get(first++);
        var rails = new ArrayList<Rail>();
        rails.add(start.rail);
        double end = start.station;
        while (first < hits.size() && hits.get(first).station - end <= 14) {
          var next = hits.get(first++);
          if (next.station - end > .12) rails.add(next.rail);
          end = next.station;
        }
        zones.add(new Zone(new Key(module.id(), group), path, Math.max(0, start.station - 2.4),
            Math.min(path.length, end + 2.4), List.copyOf(rails)));
      }
    }
    return List.copyOf(zones);
  }

  private static void intersect(RoadPath road, V3 a, V3 b, List<Hit> hits) {
    var tangent = b.sub(a);
    if (tangent.horizontal() < 1e-6) return;
    var forward = new V3(tangent.x(), 0, tangent.z()).normalized();
    for (int i = 1; i < road.samples.size(); i++) {
      var lo = road.samples.get(i - 1);
      var hi = road.samples.get(i);
      var segment = hi.position().sub(lo.position());
      double det = cross(tangent, segment);
      if (Math.abs(det) < 1e-5) continue;
      var delta = lo.position().sub(a);
      double t = cross(delta, segment) / det;
      double u = cross(delta, tangent) / det;
      if (t < -1e-6 || t > 1 + 1e-6 || u < -1e-6 || u > 1 + 1e-6) continue;
      var center = a.lerp(b, t);
      double roadY = lo.position().y() + segment.y() * u + RoadMeshBuilder.SURFACE_OFFSET;
      if (Math.abs(center.y() - roadY) > CrossingBuilder.HEIGHT_TOLERANCE) continue;
      double station = lo.distance() + u * (hi.distance() - lo.distance());
      var sample = road.at(station);
      double extent = Math.min(65, road.half(sample) / Math.max(.12, Math.abs(sample.right().dot(forward))));
      hits.add(new Hit(station, new Rail(center, forward, extent)));
    }
  }

  static Map<UUID,List<Rail>> streetJunctions(RoadNetwork network) {
    var result=new HashMap<UUID,List<Rail>>();
    for(var module:network.modules()) {
      if(!CrossingData.street(module))continue;
      for(var junction:network.junctions()) {
        if(junction.attachments().stream().noneMatch(a->module.roads().contains(a.road())))continue;
        var query=junction.position();
        for(var rail:CrossingData.paths(module)) {
          Rail nearest=null;
          double distance=7;
          for(int i=1;i<rail.size();i++) {
            var a=rail.get(i-1);
            var delta=rail.get(i).sub(a);
            if(delta.horizontal()<1e-6)continue;
            var point=a.add(delta.mul(Math.clamp(query.sub(a).dot(delta)/delta.dot(delta),0,1)));
            double gap=query.distance(point);
            if(gap>=distance || Math.abs(query.y()-point.y())>.7)continue;
            distance=gap;
            nearest=new Rail(point,new V3(delta.x(),0,delta.z()).normalized(),7);
          }
          if(nearest!=null)result.computeIfAbsent(junction.id(),ignored->new ArrayList<>()).add(nearest);
        }
      }
    }
    return result;
  }

  static boolean warns(Zone zone, Carriage train) {
    return warns(zone.rails,train);
  }

  static boolean warns(List<Rail> rails, Carriage train) {
    for (var rail : rails) {
      if (hit(rail, rail.halfWidth + 4, train.tail, train.lead)
          || hit(rail, rail.halfWidth + 2, train.lead, train.predicted)) return true;
    }
    return false;
  }

  private static boolean hit(Rail rail, double width, V3 start, V3 end) {
    var a = start.sub(rail.center);
    var b = end.sub(rail.center);
    var delta = b.sub(a);
    double lo = a.dot(rail.forward), hi = b.dot(rail.forward);
    if (Math.min(lo, hi) > width || Math.max(lo, hi) < -width) return false;
    if (delta.horizontal() >= .25 && Math.abs(hi - lo) / delta.horizontal() < .77) return false;
    double t = Math.abs(hi - lo) < 1e-6 ? .5 : Math.clamp(-lo / (hi - lo), 0, 1);
    var near = a.lerp(b, t);
    return Math.abs(near.y()) < 1.6 && Math.abs(cross(near, rail.forward)) < 1.55;
  }

  private static double cross(V3 a, V3 b) { return a.x() * b.z() - a.z() * b.x(); }

  static Trains sample(ServerLevel level) {
    if (!CreateTrackBridge.present()) return new Trains(true, List.of());
    try {
      if (!resolved) {
        resolved = true;
        api = resolve();
      }
      if (api == null) return new Trains(false, List.of());
      var result = new ArrayList<Carriage>();
      for (var train : ((Map<?, ?>) api.trains.get(api.manager)).values()) {
        Object graph = api.graph.get(train);
        if (graph == null) continue;
        double speed = api.speed.getDouble(train);
        for (var car : (Collection<?>) api.carriages.get(train)) {
          V3 front = locate(level, graph, api.leading.invoke(car));
          V3 back = locate(level, graph, api.trailing.invoke(car));
          if (front == null || back == null) continue;
          V3 lead = speed < 0 ? back : front;
          V3 tail = speed < 0 ? front : back;
          double advance = Math.abs(speed) < .008 ? 0 : Math.clamp(Math.abs(speed) * 105, 16, 96);
          result.add(new Carriage(lead, tail, lead.add(lead.sub(tail).normalized().mul(advance))));
        }
      }
      return new Trains(true, List.copyOf(result));
    } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
      if (!loggedFailure) {
        loggedFailure = true;
        CreateRoads.LOGGER.warn("Create train positions are unavailable. Linked crossing gates hold closed.", failure);
      }
      return new Trains(false, List.of());
    }
  }

  private static V3 locate(ServerLevel level, Object graph, Object point) throws ReflectiveOperationException {
    var node = api.node.get(point);
    var edge = api.edge.get(point);
    if (node == null || edge == null || !level.dimension().equals(api.dimension.invoke(api.location.invoke(node))))
      return null;
    double length = ((Number) api.length.invoke(edge)).doubleValue();
    if (length < 1e-6) return null;
    var vec = (Vec3) api.position.invoke(edge, graph, api.station.getDouble(point) / length);
    var result = new V3(vec.x, vec.y, vec.z);
    return result.finite() ? result : null;
  }

  private static Api resolve() throws ReflectiveOperationException {
    String prefix = "com.simibubi.create.content.trains.";
    var train = Class.forName(prefix + "entity.Train");
    var carriage = Class.forName(prefix + "entity.Carriage");
    var point = Class.forName(prefix + "entity.TravellingPoint");
    var graph = Class.forName(prefix + "graph.TrackGraph");
    var edge = Class.forName(prefix + "graph.TrackEdge");
    var node = Class.forName(prefix + "graph.TrackNode");
    var location = Class.forName(prefix + "graph.TrackNodeLocation");
    var manager = Class.forName("com.simibubi.create.Create").getField("RAILWAYS").get(null);
    return new Api(manager, manager.getClass().getField("trains"), train.getField("graph"),
        train.getField("speed"), train.getField("carriages"), carriage.getMethod("getLeadingPoint"),
        carriage.getMethod("getTrailingPoint"), point.getField("node1"), point.getField("edge"),
        point.getField("position"), node.getMethod("getLocation"), location.getMethod("getDimension"),
        edge.getMethod("getLength"), edge.getMethod("getPosition", graph, double.class));
  }
}
