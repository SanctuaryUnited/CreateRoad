package dev.jonny.createroads.road;

import java.util.*;

/** Pure snapshot check. Clearance is advisory so stacked sandbox designs remain possible. */
public final class RoadClearance {
  public static double minimum(RoadSpline candidate, Collection<RoadSpline> roads) {
    double best = Double.POSITIVE_INFINITY;
    var samples = candidate.samples(4);
    for (var other : roads) {
      if (other.id().equals(candidate.id())) continue;
      var path = other.samples(3);
      double pad = (candidate.settings().maxWidth() + other.settings().maxWidth()) / 2;
      double x0 = path.stream().mapToDouble(s -> s.position().x()).min().orElse(0) - pad,
          x1 = path.stream().mapToDouble(s -> s.position().x()).max().orElse(0) + pad,
          z0 = path.stream().mapToDouble(s -> s.position().z()).min().orElse(0) - pad,
          z1 = path.stream().mapToDouble(s -> s.position().z()).max().orElse(0) + pad;
      for (var s : samples) {
        var p = s.position();
        if (p.x() < x0 || p.x() > x1 || p.z() < z0 || p.z() > z1) continue;
        for (var v : path) {
          var delta = p.sub(v.position());
          if (delta.horizontal() < pad && Math.abs(delta.y()) > .6)
            best = Math.min(best, Math.abs(delta.y()) - .5);
        }
      }
    }
    return best;
  }
}
