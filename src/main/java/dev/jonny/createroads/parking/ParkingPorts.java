package dev.jonny.createroads.parking;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

public final class ParkingPorts {
  private ParkingPorts() {}

  public enum Access {
    TWO_WAY,
    ENTRANCE_ONLY,
    EXIT_ONLY
  }

  public static RoadSettings access(RoadSettings s, Access mode, boolean atStart) {
    int flow =
        mode == Access.TWO_WAY ? 0 : (mode == Access.ENTRANCE_ONLY ? 1 : -1) * (atStart ? -1 : 1);
    return s.withProfile(flow, s.endLanes(), s.transitionLength());
  }

  public static List<RoadMeshBuilder.Quad> arrows(RoadSpline r) {
    var p = new RoadPath(r);
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (double d = Math.min(3, p.length / 2); d < p.length; d += 24)
      for (var lane : r.group().children()) {
        var s = p.at(d);
        var at = RoadMeshBuilder.edge(s, p.laneOffset(lane.lane(), s), .045);
        var f = r.tangent(s.segment(), s.t()).normalized().mul(lane.direction());
        var side = new V3(f.z(), 0, -f.x()).mul(Math.min(.4, r.settings().laneWidth() * .23));
        var tip = at.add(f.mul(.8));
        var b = at.sub(f.mul(.1));
        var q = new RoadMeshBuilder.Quad(tip, b.add(side), b.sub(side), b.sub(side), 0xff71e6fa);
        if (q.normal().y() < 0) q = new RoadMeshBuilder.Quad(q.d(), q.c(), q.b(), q.a(), q.color());
        out.add(q);
      }
    return List.copyOf(out);
  }
}
