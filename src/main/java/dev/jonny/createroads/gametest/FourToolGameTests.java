package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class FourToolGameTests {
  private static ServerPlayer player(GameTestHelper h, Item tool) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "FourToolQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
    var pos = h.absolutePos(new BlockPos(8, 8, 8));
    p.setPos(pos.getX(), pos.getY(), pos.getZ());
    return p;
  }

  private static RoadSpline road(GameTestHelper h, ServerPlayer p) {
    var pos = h.absolutePos(new BlockPos(8, 4, 4));
    return new RoadSpline(
        UUID.randomUUID(),
        p.getUUID(),
        1,
        List.of(
            new RoadControlPoint(
                new V3(pos.getX() + .5, pos.getY(), pos.getZ() + .5),
                0,
                0,
                0,
                1,
                12,
                UUID.randomUUID()),
            new RoadControlPoint(
                new V3(pos.getX() + .5, pos.getY(), pos.getZ() + 16.5),
                0,
                0,
                0,
                1,
                12,
                UUID.randomUUID())),
        RoadSettings.defaults(),
        List.of());
  }

  private static CompoundTag command(String action) {
    var t = new CompoundTag();
    t.putString("op", "TOOL_EDIT");
    t.putString("action", action);
    return t;
  }

  private static CompoundTag selected(String action, RoadSpline r) {
    var t = command(action);
    var list = new ListTag();
    var v = new CompoundTag();
    v.putUUID("id", r.id());
    v.putLong("revision", r.revision());
    list.add(v);
    t.put("selection", list);
    return t;
  }

  @GameTest(batch = "four_tools_wand", template = "empty", timeoutTicks = 6000)
  public static void wandPasteMoveDeleteUndoKeepsOriginal(GameTestHelper h) {
    var p = player(h, CreateRoads.ROAD_WAND.get());
    var r = road(h, p);
    var n = RoadNetwork.get(h.getLevel());
    n.put(r);
    n.refreshGeometry();
    var paste = command("PASTE");
    paste.put("blueprint", ToolEdits.encode(GeometryState.input(List.of(r), List.of(), List.of())));
    paste.put("origin", RoadCodec.vector(r.at(0, 0)));
    paste.put("translation", RoadCodec.vector(new V3(16, 3, 0)));
    paste.putDouble("yaw", 15);
    RoadEditQueue.submit(p, paste);
    var stage = new AtomicInteger();
    var clone = new UUID[1];
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for Wand transaction");
          if (stage.get() == 0) {
            var copy =
                n.roads().stream()
                    .filter(v -> v.owner().equals(p.getUUID()) && !v.id().equals(r.id()))
                    .findFirst()
                    .orElse(null);
            h.assertTrue(copy != null, "Paste must create a fresh road");
            h.assertTrue(
                !copy.points().getFirst().anchor().equals(r.points().getFirst().anchor()),
                "Paste must remap anchor identities");
            h.assertTrue(n.road(r.id()).equals(r), "Paste must preserve original");
            clone[0] = copy.id();
            var move = selected("MOVE", copy);
            move.put("origin", RoadCodec.vector(copy.at(0, 0)));
            move.put("translation", RoadCodec.vector(new V3(0, 1, 0)));
            move.putDouble("yaw", 0);
            RoadEditQueue.submit(p, move);
            stage.set(1);
            h.assertTrue(false, "Waiting for move");
          }
          if (stage.get() == 1) {
            h.assertTrue(
                Math.abs(n.road(clone[0]).at(0, 0).y() - r.at(0, 0).y() - 4) < 1e-7,
                "Move must update elevation");
            RoadEditQueue.submit(p, selected("DELETE", n.road(clone[0])));
            stage.set(2);
            h.assertTrue(false, "Waiting for delete");
          }
          if (stage.get() == 2) {
            h.assertTrue(n.road(clone[0]) == null, "Delete removes copied road");
            RoadEditQueue.submit(p, command("UNDO"));
            stage.set(3);
            h.assertTrue(false, "Waiting for undo");
          }
          h.assertTrue(
              n.road(clone[0]) != null && n.road(r.id()).equals(r),
              "Undo restores selection and preserves original");
          var saved = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(
              saved.road(clone[0]).equals(n.road(clone[0])), "Transformed anchors must persist");
          n.removeRoad(clone[0]);
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }

  @GameTest(batch = "four_tools_roller", template = "empty", timeoutTicks = 6000)
  public static void retiredRollerCannotConstructOrChangeAppearance(GameTestHelper h) {
    var p = player(h, CreateRoads.RETIRED_ROLLER.get());
    var r = road(h, p);
    var n = RoadNetwork.get(h.getLevel());
    n.put(r);
    n.refreshGeometry();
    var forged = new CompoundTag();
    forged.putString("op", "CREATE");
    forged.put("road", RoadCodec.road(r));
    boolean rejected = false;
    try {
      RoadEditQueue.validateOnly(p, forged);
    } catch (IllegalArgumentException e) {
      rejected = true;
    }
    h.assertTrue(rejected, "Roller must never construct roads");
    var appearance = new CompoundTag();
    appearance.putString("op", "APPEARANCE");
    appearance.putUUID("id", r.id());
    appearance.putLong("revision", r.revision());
    appearance.put("paint", RoadCodec.paint(r.paint().withLaneColor(0, 14)));
    boolean appearanceRejected = false;
    try {
      RoadEditQueue.validateOnly(p, appearance);
    } catch (IllegalArgumentException expected) {
      appearanceRejected = true;
    }
    h.assertTrue(appearanceRejected, "Retired Roller cannot edit appearance");
    h.assertTrue(n.road(r.id()).equals(r), "Retired requests preserve existing geometry and paint");
    n.removeRoad(r.id());
    n.refreshGeometry();
    h.succeed();
  }

  @GameTest(batch = "four_tools_axe", template = "empty", timeoutTicks = 6000)
  public static void isolatedAnchorRotationAndUndoAreAuthoritative(GameTestHelper h) {
    var p = player(h, CreateRoads.ROAD_AXE.get());
    var pos = h.absolutePos(new BlockPos(6, 4, 6));
    h.getLevel().setBlockAndUpdate(pos, CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
    var a = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(pos);
    a.placed(p.getUUID(), 0);
    var t = command("ROTATE_ANCHOR");
    t.putUUID("anchor", a.id());
    t.put("position", RoadCodec.vector(a.point().position()));
    t.putDouble("expectedYaw", 0);
    t.putDouble("yaw", 15);
    RoadEditQueue.submit(p, t);
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for Axe");
          if (stage.get() == 0) {
            h.assertTrue(a.yaw() == 15, "Isolated marker must rotate");
            RoadEditQueue.submit(p, command("UNDO"));
            stage.set(1);
            h.assertTrue(false, "Waiting for Axe undo");
          }
          h.assertTrue(
              a.yaw() == 0 && a.getBlockPos().equals(pos),
              "Undo restores yaw without moving anchor: yaw="
                  + a.yaw()
                  + ", actual="
                  + a.getBlockPos()
                  + ", expected="
                  + pos);
        });
  }

  @GameTest(batch = "four_tools_anchor_delete", template = "empty", timeoutTicks = 6000)
  public static void breakingParentRemovesBothIncidentEdgesAndKeepsUnrelatedRoad(GameTestHelper h) {
    var p = player(h, CreateRoads.TOOL.get());
    var o = h.absolutePos(new BlockPos(6, 4, 6));
    h.getLevel().setBlockAndUpdate(o, CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
    var anchor = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(o);
    anchor.placed(p.getUUID(), 0);
    var cp = anchor.point();
    var a =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            1,
            List.of(new RoadControlPoint(cp.position().add(0, 0, -16), 0), cp),
            RoadSettings.defaults(),
            List.of());
    var b =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            1,
            List.of(cp, new RoadControlPoint(cp.position().add(0, 0, 16), 0)),
            RoadSettings.defaults(),
            List.of());
    var unrelated = road(h, p);
    var n = RoadNetwork.get(h.getLevel());
    n.put(a);
    n.put(b);
    n.put(unrelated);
    n.refreshGeometry();
    h.assertTrue(p.gameMode.destroyBlock(o), "Real player block-break path must remove marker");
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for parent removal transaction");
          h.assertTrue(
              n.road(a.id()) == null && n.road(b.id()) == null,
              "Both incoming and outgoing edges must be removed");
          h.assertTrue(n.road(unrelated.id()).equals(unrelated), "Unrelated roads must remain");
          n.removeRoad(unrelated.id());
          n.refreshGeometry();
        });
  }
}
