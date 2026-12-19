package dev.jonny.createroads.anchor;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit legacy migration: exact cubic controls, section-local decoration spans and stencils. */
public final class AnchorConversion {
  private static UUID id(UUID parent, String suffix) {
    return UUID.nameUUIDFromBytes((parent + ":anchors:" + suffix).getBytes(StandardCharsets.UTF_8));
  }

  public static GeometryState.Input convert(GeometryState.Input input, UUID roadId) {
    var source = input.roads().get(roadId);
    if (source == null) throw new IllegalArgumentException("Road disappeared.");
    if (source.settings().transitioning())
      throw new IllegalArgumentException(
          "Finish this road's lane-count transition before converting it.");
    for (var m : input.modules().values())
      if (m.roads().contains(roadId) && m.roads().size() > 1)
        throw new IllegalArgumentException(
            "Reconfigure or remove this road's ramp/group module before converting it.");
    var roads = new LinkedHashMap<>(input.roads());
    var junctions = new LinkedHashMap<>(input.junctions());
    var modules = new LinkedHashMap<>(input.modules());
    int count = source.segments();
    var ids = new ArrayList<UUID>();
    for (int i = 0; i < count; i++) {
      var uuid = i == 0 ? roadId : id(roadId, "section:" + i);
      if (i > 0 && roads.containsKey(uuid))
        throw new IllegalArgumentException("Conversion ID already exists.");
      ids.add(uuid);
    }
    var points = new ArrayList<RoadControlPoint>();
    for (int i = 0; i < source.points().size(); i++) {
      var p = source.points().get(i);
      var a = source.points().get(Math.max(0, i - 1)).position();
      var b = source.points().get(Math.min(source.points().size() - 1, i + 1)).position();
      double grade =
          Double.isNaN(p.grade())
              ? (b.y() - a.y()) / Math.max(.25, b.sub(a).horizontal())
              : p.grade();
      points.add(
          new RoadControlPoint(
              p.position(),
              p.yaw(),
              p.bank(),
              grade,
              p.tension(),
              Double.isNaN(p.grade()) ? 0 : p.transition(),
              p.anchor() == null ? id(roadId, "point:" + i) : p.anchor()));
    }
    double[] distances = new double[count + 1];
    var samples = source.samples(.1);
    for (int i = 0; i < count; i++) {
      final int segment = i;
      distances[i + 1] =
          samples.stream()
              .filter(s -> s.segment() == segment)
              .mapToDouble(RoadSpline.Sample::distance)
              .max()
              .orElse(distances[i]);
    }
    for (var old : new ArrayList<>(junctions.values()))
      if (old.attachments().stream().anyMatch(a -> a.road().equals(roadId))) {
        var attaches =
            old.attachments().stream()
                .map(
                    a ->
                        a.road().equals(roadId)
                            ? new RoadJunction.Attachment(
                                ids.get(a.segment()), 0, a.t(), a.offset(), a.lane())
                            : a)
                .toList();
        var overrides = new LinkedHashMap<String, JunctionApproachStyle>();
        old.markingOverrides()
            .forEach(
                (key, v) -> {
                  if (key.startsWith(roadId + ":")) {
                    var at =
                        old.attachments().stream()
                            .filter(a -> a.road().equals(roadId))
                            .findFirst()
                            .orElseThrow();
                    overrides.put(
                        ids.get(at.segment()) + key.substring(roadId.toString().length()), v);
                  } else overrides.put(key, v);
                });
        junctions.put(
            old.id(),
            new RoadJunction(
                old.id(),
                old.position(),
                attaches,
                old.kind(),
                old.turningRestrictions(),
                old.signalMetadata(),
                overrides));
      }
    for (int i = 1; i < count; i++) {
      UUID jid = id(roadId, "joint:" + i);
      junctions.put(
          jid,
          new RoadJunction(
              jid,
              points.get(i).position(),
              List.of(
                  new RoadJunction.Attachment(ids.get(i - 1), 0, 1),
                  new RoadJunction.Attachment(ids.get(i), 0, 0)),
              "CONTINUATION",
              Set.of(),
              ""));
    }
    for (int i = 0; i < count; i++) {
      final int segment = i;
      UUID uuid = ids.get(i);
      var stencils =
          source.paint().stencils().stream()
              .filter(s -> s.segment() == segment)
              .map(
                  s ->
                      new RoadPaint.Stencil(
                          s.id(),
                          s.kind(),
                          s.lane(),
                          0,
                          s.t(),
                          s.size(),
                          s.reverse(),
                          s.color(),
                          s.text(),
                          s.rotation(),
                          s.lateral(),
                          s.longitudinal(),
                          s.spacing()))
              .toList();
      var paint = source.paint();
      paint =
          new RoadPaint(
              paint.asphalt(),
              paint.shoulder(),
              paint.marking(),
              paint.strength(),
              paint.stripe(),
              paint.guides(),
              paint.chevrons(),
              stencils,
              paint.boundaries());
      var refs =
          junctions.values().stream()
              .filter(j -> j.attachments().stream().anyMatch(a -> a.road().equals(uuid)))
              .map(RoadJunction::id)
              .toList();
      roads.put(
          uuid,
          new RoadSpline(
              uuid,
              source.owner(),
              source.revision() + 1,
              List.of(points.get(i), points.get(i + 1)),
              source.settings(),
              refs,
              paint,
              source.oneWayDirection()));
    }
    for (var m : new ArrayList<>(modules.values()))
      if (m.roads().contains(roadId)) {
        modules.remove(m.id());
        double start = m.from() * distances[count], end = m.to() * distances[count];
        boolean first = true;
        for (int i = 0; i < count; i++) {
          double lo = Math.max(start, distances[i]),
              hi = Math.min(end, distances[i + 1]),
              len = distances[i + 1] - distances[i];
          if (hi - lo < .25) continue;
          var parameters = new HashMap<>(m.parameters());
          parameters.put("from", Double.toString((lo - distances[i]) / len));
          parameters.put("to", Double.toString((hi - distances[i]) / len));
          UUID mid = first ? m.id() : id(m.id(), "section:" + i);
          first = false;
          modules.put(mid, new RoadModule(mid, m.type(), List.of(ids.get(i)), parameters));
        }
      }
    return new GeometryState.Input(roads, junctions, modules);
  }
}
