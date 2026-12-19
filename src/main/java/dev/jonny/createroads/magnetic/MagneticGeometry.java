package dev.jonny.createroads.magnetic;

/** Rejects new cross-sections whose inner offsets reverse along their travel direction. */
public final class MagneticGeometry {
  private MagneticGeometry() {}

  public static void validateSpan(MagneticTrack track) {
    if (track.inversion != null && track.inversion.preset() == MagneticInversion.Preset.VERTICAL_LOOP
        && track.inversion.sideways() < track.maxWidth() + 1)
      throw new IllegalArgumentException("Widen the loop's sideways span to clear both road decks.");
    var previous = MagneticDeckMesh.section(track,0);
    for (var frame : track.frames.subList(1,track.frames.size())) {
      var section = MagneticDeckMesh.section(track,frame.distance());
      var tangent = previous.frame().forward().add(frame.forward()).normalized();
      for (int side : new int[] {-1,1}) {
        for (double height : new double[] {0,-MagneticDeckMesh.THICKNESS}) {
          var old = previous.at(side*previous.halfWidth(),height);
          var next = section.at(side*section.halfWidth(),height);
          if (next.sub(old).dot(tangent) >= 0) continue;
          throw new IllegalArgumentException(
              "The magnetic deck folds at an inside edge. Widen the curve or reduce the road width.");
        }
      }
      previous = section;
    }
  }

  public record Profile(int first, int last, double laneWidth) {}

  /** Only a unique tangent-aligned connection can seed a new deck's endpoint profile. */
  public static Profile continuation(MagneticTrack.Port first, MagneticTrack.Port last,
      java.util.Collection<MagneticTrack> tracks, int lanes, int endLanes, double width) {
    var direction = last.point().sub(first.point()).normalized();
    var a = endpoint(first,direction,tracks);
    var b = endpoint(last,direction.mul(-1),tracks);
    double unit = a != null ? a.laneWidth : b != null ? b.laneWidth : width;
    return new Profile(a == null ? lanes : a.first,b == null ? endLanes : b.first,unit);
  }

  public static double connectedShoulder(MagneticTrack.Port first, MagneticTrack.Port last,
      java.util.Collection<MagneticTrack> tracks, double fallback) {
    for (var port : java.util.List.of(first,last)) {
      for (var track : tracks) {
        if (track.anchored(true) && track.start.anchor().equals(port.anchor())
            || track.anchored(false) && track.end.anchor().equals(port.anchor()))
          return track.style.shoulder();
      }
    }
    return fallback;
  }

  private static Profile endpoint(MagneticTrack.Port port, dev.jonny.createroads.math.V3 tangent,
      java.util.Collection<MagneticTrack> tracks) {
    Profile result = null;
    for (var track : tracks) {
      for (boolean first : new boolean[] {true,false}) {
        if (!track.anchored(first) || !(first ? track.start : track.end).anchor().equals(port.anchor()))
          continue;
        var at = track.at(first ? 0 : track.length);
        if (port.up().dot(at.up()) < .97 || Math.abs(tangent.dot(at.forward())) < .94) continue;
        double outward = at.forward().dot(tangent) * (first ? 1 : -1);
        // The new arm must head away from the previously built arm.
        if (outward > -.94) continue;
        if (result != null) return null;
        int count = first ? track.style.lanes() : track.style.endLanes();
        result = new Profile(count,count,track.width/track.style.lanes());
      }
    }
    return result;
  }
}
