package dev.jonny.createroads.road;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.RoadModule;
import java.util.*;
import net.minecraft.nbt.CompoundTag;

/**
 * Merge-first construction; the road remains the editable spline, this module stores its intent.
 */
public final class RampBuilder {
  public record Spec(int lane, double taper, int angle, boolean entrance, boolean addedLane) {
    public Spec {
      if (lane < 0
          || lane >= LaneLayout.MAX_LANES
          || !Double.isFinite(taper)
          || taper < 8
          || taper > 64
          || angle < 5
          || angle > 45) throw new IllegalArgumentException("Invalid ramp settings.");
    }
  }

  public static CompoundTag encode(Spec s) {
    var t = new CompoundTag();
    t.putInt("lane", s.lane());
    t.putDouble("taper", s.taper());
    t.putInt("angle", s.angle());
    t.putBoolean("entrance", s.entrance());
    t.putBoolean("addedLane", s.addedLane());
    return t;
  }

  public static Spec decode(CompoundTag t) {
    return new Spec(
        t.getInt("lane"),
        t.getDouble("taper"),
        t.getInt("angle"),
        t.getBoolean("entrance"),
        t.getBoolean("addedLane"));
  }

  public static List<RoadControlPoint> seed(
      RoadSpline parent, RoadSpline.Hit hit, Spec spec, RoadSettings settings) {
    if (spec.lane() >= parent.settings().maxLanes())
      throw new IllegalArgumentException("Missing parent lane.");
    int lane = spec.lane(), dir = parent.laneDirection(lane) * (spec.entrance() ? -1 : 1);
    var path = new RoadPath(parent);
    double anchor = path.distance(hit.segment(), hit.t());
    var startSample = path.at(anchor);
    double offset = path.laneOffset(lane, startSample);
    int side = offset >= 0 ? 1 : -1;
    V3 start = RoadConnections.lanePoint(parent, lane, hit.segment(), hit.t());
    List<RoadControlPoint> points = new ArrayList<>();
    V3 tangent = parent.tangent(hit.segment(), hit.t());
    V3 forward = new V3(tangent.x(), 0, tangent.z()).normalized().mul(dir);
    points.add(
        new RoadControlPoint(
            Snapping.position(start, settings.grid(), settings.verticalGrid()),
            Snapping.heading(new V3(0, 0, 0), forward)));
    int count = spec.addedLane() ? 2 : 1;
    for (int i = 1; i <= count; i++) {
      double requested = anchor + dir * spec.taper() * i;
      var sample = path.at(requested);
      V3 along = new V3(sample.right().z() * -1, 0, sample.right().x()).mul(dir);
      // right() is the legacy transverse (physical-left) basis; forward is (-right.z,0,right.x).
      V3 center = sample.position();
      double extra = requested - Math.clamp(requested, 0, path.length);
      if (extra != 0) {
        V3 slope = parent.derivative(sample.segment(), sample.t());
        center =
            center.add(
                new V3(slope.x(), slope.y(), slope.z())
                    .mul(extra / Math.max(.001, slope.horizontal())));
      }
      double lateral = path.half(sample) + settings.width() / 2 - .2;
      if (i == 2) lateral += Math.tan(Math.toRadians(spec.angle())) * spec.taper();
      V3 end = center.add(sample.right().mul(side * lateral));
      double yaw = Snapping.heading(new V3(0, 0, 0), along);
      if (i == count) {
        V3 outward = sample.right().mul(side);
        double turn = along.x() * outward.z() - along.z() * outward.x();
        yaw = Snapping.wrap(yaw + (turn > 0 ? spec.angle() : -spec.angle()));
      }
      // Coordinates stay grid-aligned. Explicit merge angles override the normal yaw preset.
      points.add(
          new RoadControlPoint(
              Snapping.position(end, settings.grid(), settings.verticalGrid()), yaw));
    }
    return List.copyOf(points);
  }

  public static RoadModule module(
      RoadSpline parent, RoadSpline child, RoadConnections.Request link, Spec s) {
    return new RoadModule(
        RoadModule.identity(child.id(), "ramp"),
        "ramp",
        List.of(parent.id(), child.id()),
        Map.of(
            "lane",
            Integer.toString(s.lane()),
            "taper",
            Double.toString(s.taper()),
            "angle",
            Integer.toString(s.angle()),
            "entrance",
            Boolean.toString(s.entrance()),
            "addedLane",
            Boolean.toString(s.addedLane()),
            "segment",
            Integer.toString(link.segment()),
            "t",
            Double.toString(link.t())));
  }
}
