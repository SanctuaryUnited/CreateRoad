package dev.jonny.createroads.parking;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;

/** A frontage A→B owns an offset, ordinary road aisle. No block pavement or ticking entities. */
public final class ParkingLot {
  private ParkingLot() {}

  public record Spec(double depth, double spaceWidth, boolean flipped) {
    public Spec {
      if (!Double.isFinite(depth) || depth < 1 || !Double.isFinite(spaceWidth) || spaceWidth < 1)
        throw new IllegalArgumentException(
            "Parking dimensions must be finite and at least 1 block.");
    }
  }

  public record Draft(RoadSpline aisle, RoadModule module) {}

  public static Draft create(
      UUID id, UUID owner, RoadControlPoint a, RoadControlPoint b, Spec spec) {
    var delta = b.position().sub(a.position());
    double length = delta.horizontal();
    if (length < 8 || length > 96 || Math.abs(delta.y()) > .01)
      throw new IllegalArgumentException(
          "Place frontage anchors 8–96 blocks apart at the same elevation.");
    var direction = delta.normalized();
    var back = new V3(-direction.z(), 0, direction.x()).mul(spec.flipped() ? -1 : 1);
    double yaw = Snapping.heading(new V3(0, 0, 0), direction);
    List<RoadControlPoint> points = new ArrayList<>();
    // Intermediate lane ports are automatic and remain stable across a save/reload.
    int sections = Math.max(1, (int) Math.ceil(length / 24));
    for (int i = 0; i <= sections; i++) {
      var p = a.position().add(delta.mul(i / (double) sections)).add(back.mul(spec.depth() / 2));
      points.add(
          new RoadControlPoint(
              p,
              yaw,
              0,
              0,
              1,
              12,
              UUID.nameUUIDFromBytes(
                  (id + ":aisle:" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
    var settings =
        new RoadSettings(
            2,
            3.5,
            0,
            RoadSettings.Surface.ASPHALT,
            false,
            false,
            0,
            15,
            0,
            0,
            15,
            RoadMarkings.defaults(),
            RoadSettings.TrafficSide.RIGHT);
    var aisle = new RoadSpline(id, owner, 1, points, settings, List.of(), RoadPaint.defaults());
    var parameters = new LinkedHashMap<String, String>();
    parameters.put("depth", Double.toString(spec.depth()));
    parameters.put("spaceWidth", Double.toString(spec.spaceWidth()));
    parameters.put("anchorA", a.anchor().toString());
    parameters.put("anchorB", b.anchor().toString());
    parameters.put("flipped", Boolean.toString(spec.flipped()));
    var module =
        new RoadModule(RoadModule.identity(id, "parking"), "parking", List.of(id), parameters);
    module.validate();
    return new Draft(aisle, module);
  }

  public static Spec spec(RoadModule m) {
    return new Spec(
        m.value("depth", 18),
        m.value("spaceWidth", 2.5),
        Boolean.parseBoolean(m.parameters().getOrDefault("flipped", "false")));
  }

  public static void validate(RoadModule m) {
    if (ParkingPlan.modern(m)) {
      ParkingPlan.validate(m);
      return;
    }
    if (m.roads().size() != 1
        || !m.piers().isEmpty()
        || m.parameters().size() != 5
        || !m.parameters()
            .keySet()
            .equals(Set.of("depth", "spaceWidth", "anchorA", "anchorB", "flipped")))
      throw new IllegalArgumentException("Invalid parking references.");
    spec(m);
    UUID.fromString(m.parameters().get("anchorA"));
    UUID.fromString(m.parameters().get("anchorB"));
    if (!Set.of("true", "false").contains(m.parameters().get("flipped")))
      throw new IllegalArgumentException("Invalid parking side.");
  }

  public static int spaces(RoadSpline aisle, RoadModule m) {
    return 2 * (int) Math.floor(new RoadPath(aisle).length / spec(m).spaceWidth());
  }
}
