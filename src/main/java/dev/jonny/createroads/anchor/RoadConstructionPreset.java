package dev.jonny.createroads.anchor;

import dev.jonny.createroads.road.*;
import java.util.*;

/** Construction values only: no coordinates, IDs, paint, modules or connectivity. */
public record RoadConstructionPreset(RoadSettings settings, Shape start, Shape end) {
  public record Shape(double bank, double grade, double tension, double transition) {
    static Shape of(RoadControlPoint p) {
      return new Shape(p.bank(), p.grade(), p.tension(), p.transition());
    }

    RoadControlPoint apply(RoadControlPoint p) {
      return new RoadControlPoint(
          p.position(), p.yaw(), bank, grade, tension, transition, p.anchor());
    }
  }

  public static RoadConstructionPreset copy(RoadSpline road) {
    return new RoadConstructionPreset(
        road.settings(), Shape.of(road.points().getFirst()), Shape.of(road.points().getLast()));
  }

  public List<RoadControlPoint> apply(List<RoadControlPoint> target) {
    if (target.size() < 2) return target;
    var points = new ArrayList<>(target);
    points.set(0, start.apply(points.getFirst()));
    points.set(points.size() - 1, end.apply(points.getLast()));
    return List.copyOf(points);
  }
}
