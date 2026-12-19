package dev.jonny.createroads.gametest;

import dev.jonny.createroads.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class PhaseTwoGameTests {
  private static CompoundTag edit(String op, RoadSpline road) {
    var t = new CompoundTag();
    t.putString("op", op);
    t.putUUID("id", road.id());
    t.putLong("revision", road.revision());
    return t;
  }

  @GameTest(
      batch = "roads_async_rollercommitsindependentmarkingsandjapanesetext",
      template = "empty",
      timeoutTicks = 12000)
  public static void rollerCommitsIndependentMarkingsAndJapaneseText(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 4);
    n.put(r);
    n.refreshGeometry();
    var b =
        new RoadPaint.Boundary(
            RoadPaint.Pattern.SOLID_DASHED, 0x123abc, .17, 2.3, 4.5, .4, true, true);
    var text =
        new RoadPaint.Stencil(
            UUID.randomUUID(), RoadPaint.Kind.TEXT, 0, 0, .5, .75, false, 0, "安全・徐行", 0, 0, 0, .2);
    var paint = r.paint().withBoundaries(Map.of(-1, b)).withStencils(List.of(text));
    var t = edit("PAINT", r);
    t.put("paint", RoadCodec.paint(paint));
    RoadEditQueue.submit(p, t);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for paint worker");
          var actual = n.road(r.id());
          h.assertTrue(
              actual.paint().equals(paint),
              "Paint Roller must commit independently configured boundaries and Unicode text");
          h.assertTrue(
              !actual.paint().boundary(-2, actual.settings()).equals(b),
              "Right edge must remain independent");
          var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(loaded.road(r.id()).paint().equals(paint), "Paint must persist");
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_manualdecorationscommitandremainindependentofasphalt",
      template = "empty",
      timeoutTicks = 12000)
  public static void manualDecorationsCommitAndRemainIndependentOfAsphalt(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    n.put(r);
    n.refreshGeometry();
    var a =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(r.id()),
            Map.of("from", ".1", "to", ".4", "side", "LEFT", "decorStyle", "STEEL"));
    var b =
        new RoadModule(
            UUID.randomUUID(),
            "barrier",
            List.of(r.id()),
            Map.of("from", ".6", "to", ".9", "side", "RIGHT", "decorStyle", "SOLID"));
    var t = edit("DECOR", r);
    var tags = new ListTag();
    tags.add(RoadCodec.module(a));
    tags.add(RoadCodec.module(b));
    t.put("decorations", tags);
    RoadEditQueue.submit(p, t);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for decoration worker");
          var actual = n.road(r.id());
          h.assertTrue(
              actual.revision() == r.revision() + 1, "Decoration edit must be revision guarded");
          h.assertTrue(
              actual.points().equals(r.points()) && actual.paint().equals(r.paint()),
              "Decoration edit must preserve road geometry and paint");
          h.assertTrue(
              n.modules().containsAll(List.of(a, b)), "Both independent sections must commit");
          h.assertTrue(
              n.moduleGeometry.entries().stream().filter(e -> e.road().id().equals(r.id())).count()
                  == 2,
              "Separate cached meshes are required");
          var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(
              loaded.modules().containsAll(List.of(a, b)),
              "Decoration ranges and identities must persist");
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_rollercannotpaintordecorateanotherplayersroad",
      template = "empty",
      timeoutTicks = 12000)
  public static void rollerCannotPaintOrDecorateAnotherPlayersRoad(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, UUID.randomUUID(), 2);
    n.put(r);
    n.refreshGeometry();
    var t = edit("DECOR", r);
    t.put("decorations", new ListTag());
    RoadEditQueue.submit(p, t);
    var paint = edit("PAINT", r);
    paint.put(
        "paint",
        RoadCodec.paint(
            r.paint()
                .withBoundaries(
                    Map.of(
                        -1,
                        new RoadPaint.Boundary(
                            RoadPaint.Pattern.NONE, 0, .1, 3, 3, .3, false, false)))));
    RoadEditQueue.submit(p, paint);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for denied edits");
          h.assertTrue(n.road(r.id()).equals(r), "Unauthorized edits must be rejected");
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_staledecorationrevisionandforeignmoduleidentityarerejected",
      template = "empty",
      timeoutTicks = 12000)
  public static void staleDecorationRevisionAndForeignModuleIdentityAreRejected(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var other = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    n.put(r);
    n.put(other);
    var foreign = new RoadModule(UUID.randomUUID(), "guardrail", List.of(other.id()), Map.of());
    n.put(foreign);
    n.refreshGeometry();
    var stale = edit("DECOR", r);
    stale.putLong("revision", r.revision() - 1);
    stale.put("decorations", new ListTag());
    RoadEditQueue.submit(p, stale);
    var spoof = new RoadModule(foreign.id(), "guardrail", List.of(r.id()), Map.of());
    var tags = new ListTag();
    tags.add(RoadCodec.module(spoof));
    var edit = edit("DECOR", r);
    edit.put("decorations", tags);
    RoadEditQueue.submit(p, edit);
    var colliding = new RoadModule(r.id(), "guardrail", List.of(r.id()), Map.of());
    var collidingTags = new ListTag();
    collidingTags.add(RoadCodec.module(colliding));
    var badId = edit("DECOR", r);
    badId.put("decorations", collidingTags);
    RoadEditQueue.submit(p, badId);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for invalid requests");
          h.assertTrue(n.road(r.id()).equals(r), "Stale edits must not change road");
          h.assertTrue(
              n.modules().contains(foreign), "A foreign decoration ID must not be overwritten");
          n.removeRoad(r.id());
          n.removeRoad(other.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_structuralsettingsapplypreservesmanualdecorations",
      template = "empty",
      timeoutTicks = 12000)
  public static void structuralSettingsApplyPreservesManualDecorations(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var manual =
        new RoadModule(
            UUID.randomUUID(),
            "barrier",
            List.of(r.id()),
            Map.of("from", ".2", "to", ".8", "side", "LEFT", "decorStyle", "SOLID"));
    var tunnel = new RoadModule(UUID.randomUUID(), "tunnel", List.of(r.id()), Map.of());
    n.put(r);
    n.put(manual);
    n.put(tunnel);
    n.refreshGeometry();
    var data = new CompoundTag();
    data.putString("op", "UPDATE");
    data.put("road", RoadCodec.road(r));
    data.put("modules", new ListTag());
    data.putBoolean("settingsOnly", true);
    RoadEditQueue.submit(p, data);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for structural edit");
          h.assertTrue(n.road(r.id()).revision() > r.revision(), "Settings edit must finish");
          h.assertTrue(
              n.modules().contains(manual),
              "Road details Apply must preserve independent manual sections");
          h.assertTrue(
              !n.modules().contains(tunnel), "Unchecked structural tunnel must be removed");
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_deletingmanualsectionsremovestheirservercollision",
      template = "empty",
      timeoutTicks = 12000)
  public static void deletingManualSectionsRemovesTheirServerCollision(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var manual =
        new RoadModule(
            UUID.randomUUID(),
            "barrier",
            List.of(r.id()),
            Map.of("from", ".1", "to", ".9", "side", "LEFT", "decorStyle", "SOLID"));
    n.put(r);
    n.put(manual);
    n.refreshGeometry();
    var pos = RoadMeshBuilder.edge(new RoadPath(r).at(20), r.settings().width() / 2 - .1, .5);
    var box =
        new net.minecraft.world.phys.AABB(
            pos.x() - .08,
            pos.y() - .08,
            pos.z() - .08,
            pos.x() + .08,
            pos.y() + .08,
            pos.z() + .08);
    h.assertTrue(!n.collisions.query(box).isEmpty(), "Initial solid barrier must collide");
    var data = edit("DECOR", r);
    data.put("decorations", new ListTag());
    RoadEditQueue.submit(p, data);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for section delete");
          h.assertTrue(!n.modules().contains(manual), "Manual section must be removed");
          h.assertTrue(
              n.collisions.query(box).isEmpty(),
              "Deleted section must not leave invisible collision");
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }
}
