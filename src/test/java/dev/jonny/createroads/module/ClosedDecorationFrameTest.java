package dev.jonny.createroads.module;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ClosedDecorationFrameTest {
  @Test
  @SuppressWarnings("unchecked")
  void aClosedIslandRunHasOneSharedFrameAtItsClosingVertex() throws Exception {
    var a = road(new V3(0, 64, -32), new V3(0, 64, 32), 0);
    var b = road(new V3(-32, 64, 0), new V3(32, 64, 0), 270);
    var node =
        new RoadJunction(
            UUID.randomUUID(),
            new V3(0, 64, 0),
            List.of(
                new RoadJunction.Attachment(a.id(), 0, .5),
                new RoadJunction.Attachment(b.id(), 0, .5)),
            "ANCHOR",
            Set.of(),
            "");
    var patch =
        JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(node), List.of())
            .getFirst();
    var p = new V3(-1, 64, 0);
    var q = new V3(1, 64, 0);
    var r = new V3(0, 64, 2);
    var run =
        List.of(
            new JunctionMeshBuilder.Patch.Edge(p, q),
            new JunctionMeshBuilder.Patch.Edge(q, r),
            new JunctionMeshBuilder.Patch.Edge(r, p));
    var method =
        DecorationJunctionBuilder.class.getDeclaredMethod(
            "frames", JunctionMeshBuilder.Patch.class, List.class);
    method.setAccessible(true);
    var frames = (List<RoadSpline.Sample>) method.invoke(null, patch, run);
    assertEquals(
        0,
        frames.getFirst().position().distance(frames.getLast().position()),
        1e-9,
        "A closed rail must not shift its center at the last/first seam");
    assertEquals(
        0,
        frames.getFirst().right().distance(frames.getLast().right()),
        1e-9,
        "Both sides of the closing rail vertex need the same miter");
  }

  private RoadSpline road(V3 a, V3 b, double yaw) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(new RoadControlPoint(a, yaw), new RoadControlPoint(b, yaw)),
        RoadSettings.defaults(),
        List.of());
  }
}
