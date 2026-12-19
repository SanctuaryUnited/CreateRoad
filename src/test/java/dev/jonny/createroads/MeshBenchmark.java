package dev.jonny.createroads;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.function.Supplier;

/** Opt-in CPU fixture benchmark. Never an FPS test or a timing assertion. */
public final class MeshBenchmark {
  private static volatile long checksum;

  private record Fixture(
      Map<UUID, RoadSpline> roads, List<RoadJunction> junctions, List<RoadModule> modules) {}

  private static UUID id(String value) {
    return UUID.nameUUIDFromBytes(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  private static RoadSpline road(
      String id, int lanes, List<RoadControlPoint> points, boolean text) {
    var paint = RoadPaint.defaults();
    if (text) {
      List<RoadPaint.Stencil> stencils = new ArrayList<>();
      for (int i = 0; i < 16; i++)
        stencils.add(
            new RoadPaint.Stencil(
                id("stencil" + i), RoadPaint.Kind.TEXT, 0, 0, .12 + i * .045, 1, false, 0, "止まれ"));
      paint = paint.withStencils(stencils);
    }
    return new RoadSpline(
        id(id),
        id("owner"),
        1,
        points,
        new RoadSettings(lanes, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50),
        List.of(),
        paint);
  }

  private static Fixture fixture(int lanes, int length, String module, boolean text) {
    var a =
        road(
            "north-south",
            lanes,
            List.of(
                new RoadControlPoint(new V3(.5, 70, .5), 0),
                new RoadControlPoint(new V3(.5, 70, length + .5), 0)),
            text);
    var b =
        road(
            "east-west",
            lanes,
            List.of(
                new RoadControlPoint(new V3(-length / 2d + .5, 70, length / 2d + .5), 270),
                new RoadControlPoint(new V3(length / 2d + .5, 70, length / 2d + .5), 270)),
            false);
    var j =
        new RoadJunction(
            id("junction"),
            a.at(0, .5),
            List.of(
                new RoadJunction.Attachment(a.id(), 0, .5),
                new RoadJunction.Attachment(b.id(), 0, .5)),
            "CROSSING",
            Set.of(),
            "");
    List<RoadModule> modules = new ArrayList<>();
    if (!module.isEmpty())
      for (var r : List.of(a, b))
        modules.add(
            new RoadModule(RoadModule.identity(r.id(), module), module, List.of(r.id()), Map.of()));
    return new Fixture(Map.of(a.id(), a, b.id(), b), List.of(j), modules);
  }

  private static void measure(String label, Supplier<Long> job) {
    for (int i = 0; i < 3; i++) checksum += job.get();
    double[] times = new double[7];
    for (int i = 0; i < times.length; i++) {
      long start = System.nanoTime();
      checksum += job.get();
      times[i] = (System.nanoTime() - start) / 1e6;
    }
    Arrays.sort(times);
    System.out.printf(
        Locale.ROOT,
        "%s median_ms=%.3f min_ms=%.3f max_ms=%.3f%n",
        label,
        times[3],
        times[0],
        times[6]);
  }

  public static void main(String[] args) {
    System.out.println(
        "module_classes="
            + ModuleMeshBuilder.class.getProtectionDomain().getCodeSource().getLocation());
    if (Arrays.asList(args).contains("--tunnel-exits")) {
      for (boolean curved : List.of(false, true)) {
        var f = new RampDecorationTest().fixture(curved, curved);
        var m =
            new RoadModule(
                RoadModule.identity(f.parent().id(), "tunnel"),
                "tunnel",
                List.of(f.parent().id()),
                Map.of("style", "ARCHED"));
        var roads = Map.of(f.parent().id(), f.parent(), f.child().id(), f.child());
        var patches = f.net().geometry.forRoad(f.parent().id());
        measure(
            curved ? "curved_banked_on_ramp_shell" : "straight_off_ramp_shell",
            () ->
                (long)
                    ModuleMeshBuilder.build(m, f.parent(), patches, List.of(m), roads)
                        .quads()
                        .size());
      }
      System.out.println("checksum=" + checksum);
      return;
    }
    if (Arrays.asList(args).contains("--complete-only")) {
      var fixture = fixture(6, 160, "overpass", false);
      measure(
          "highway_complete",
          () -> {
            var patches = JunctionMeshBuilder.build(fixture.roads, fixture.junctions, List.of());
            long count = patches.stream().mapToLong(p -> p.quads().size()).sum();
            for (var road : fixture.roads.values())
              count +=
                  RoadMeshBuilder.build(road, .5, patches).stream()
                      .mapToLong(s -> s.quads().size())
                      .sum();
            for (var module : fixture.modules)
              count +=
                  ModuleMeshBuilder.build(
                          module,
                          fixture.roads.get(module.roads().getFirst()),
                          patches,
                          fixture.modules,
                          fixture.roads)
                      .quads()
                      .size();
            return count;
          });
      System.out.println("checksum=" + checksum);
      return;
    }
    for (String name : List.of("two_lane", "highway", "tunnel", "lettering")) {
      if (Arrays.asList(args).contains("--tunnel-only") && !name.equals("tunnel")) continue;
      var f =
          switch (name) {
            case "highway" -> fixture(6, 160, "overpass", false);
            case "tunnel" -> fixture(4, 140, "tunnel", false);
            case "lettering" -> fixture(2, 96, "", true);
            default -> fixture(2, 96, "", false);
          };
      measure(
          name + "_junction",
          () ->
              JunctionMeshBuilder.build(f.roads, f.junctions, List.of()).stream()
                  .mapToLong(p -> p.quads().size())
                  .sum());
      var patches = JunctionMeshBuilder.build(f.roads, f.junctions, List.of());
      measure(
          name + "_road_mesh",
          () ->
              f.roads.values().stream()
                  .flatMap(r -> RoadMeshBuilder.build(r, .5, patches).stream())
                  .mapToLong(s -> s.quads().size())
                  .sum());
      if (!f.modules.isEmpty())
        measure(
            name + "_modules",
            () ->
                f.modules.stream()
                    .mapToLong(
                        m ->
                            ModuleMeshBuilder.build(
                                    m,
                                    f.roads.get(m.roads().getFirst()),
                                    patches,
                                    f.modules,
                                    f.roads)
                                .quads()
                                .size())
                    .sum());
      var cache = new ModuleGeometryCache();
      cache.refresh(f.roads, f.modules, patches);
      Map<UUID, RoadSpline> changed = new LinkedHashMap<>();
      for (var r : f.roads.values())
        changed.put(
            r.id(),
            new RoadSpline(
                r.id(),
                r.owner(),
                r.revision() + 1,
                r.points(),
                r.settings().withTrafficSide(RoadSettings.TrafficSide.LEFT),
                r.junctions(),
                r.paint(),
                r.oneWayDirection()));
      measure(
          name + "_traffic_change",
          () -> {
            var next = JunctionMeshBuilder.build(changed, f.junctions, patches);
            var copied = cache.copy();
            copied.invalidate();
            copied.refresh(changed, f.modules, next);
            return next.stream().mapToLong(p -> p.quads().size()).sum();
          });
    }
    System.out.println("checksum=" + checksum);
  }
}
