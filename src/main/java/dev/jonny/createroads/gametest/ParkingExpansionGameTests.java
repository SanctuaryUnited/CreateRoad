package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.parking.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class ParkingExpansionGameTests {
  private record Fixture(
      net.minecraft.server.level.ServerPlayer player, ParkingPlan plan, CompoundTag command) {}

  private static Fixture fixture(GameTestHelper h, int length) {
    var p =
        FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ParkingExpanded"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var ap = h.absolutePos(new BlockPos(10, 20, 10));
    var bp = ap.offset(0, 0, length);
    p.setPos(ap.getX(), ap.getY() + 2, ap.getZ());
    for (var pos : List.of(ap, bp)) {
      h.getLevel().setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
      h.getLevel().getChunk(pos);
      h.getLevel().setBlockAndUpdate(pos, CreateRoads.PARKING_ANCHOR.get().defaultBlockState());
      ((RoadAnchorBlockEntity) h.getLevel().getBlockEntity(pos)).placed(p.getUUID(), 0);
    }
    var a = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(ap);
    var b = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(bp);
    var plan =
        new ParkingPlan(
            UUID.randomUUID(),
            p.getUUID(),
            a.point(),
            b.point(),
            new ParkingLot.Spec(54, 2.5, false),
            7,
            5.5,
            11,
            3);
    var t = new CompoundTag();
    plan.write(t);
    t.putString("op", "PARKING_CREATE");
    for (var pair : List.of(Map.entry("frontA", a), Map.entry("frontB", b))) {
      var v = new CompoundTag();
      v.putLong("pos", pair.getValue().getBlockPos().asLong());
      v.putUUID("id", pair.getValue().id());
      t.put(pair.getKey(), v);
    }
    t.put("road", RoadCodec.road(plan.road(0, 0)));
    return new Fixture(p, plan, t);
  }

  private static void undo(Fixture f) {
    var t = new CompoundTag();
    t.putString("op", "TOOL_EDIT");
    t.putString("action", "UNDO");
    RoadEditQueue.submit(f.player(), t);
  }

  @GameTest(batch = "parking_expanded", template = "empty", timeoutTicks = 60000)
  public static void backgroundBuildSurvivesToolSwitchPersistsAndUndoes(GameTestHelper h) {
    var f = fixture(h, 40);
    RoadEditQueue.submit(f.player(), f.command());
    f.player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    var n = RoadNetwork.get(h.getLevel());
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(f.player()), "Awaiting background build / undo");
          if (stage.get() == 0) {
            h.assertTrue(
                ParkingGeneration.roads(n.input(), f.plan().id()).size() == 3,
                "All aisles commit after tool switch");
            h.assertTrue(
                n.modules().stream()
                        .filter(
                            m ->
                                m.type().equals("parking")
                                    && ParkingPlan.lotId(m).equals(f.plan().id()))
                        .count()
                    == f.plan().total(),
                "Every cell must commit");
            var restored =
                RoadNetwork.load(
                    n.save(new CompoundTag(), h.getLevel().registryAccess()),
                    h.getLevel().registryAccess());
            h.assertTrue(restored.input().equals(n.input()), "Expanded lot must persist");
            var ledger = ParkingAnchors.get(h.getLevel());
            var copy =
                ParkingAnchors.load(
                    ledger.save(new CompoundTag(), h.getLevel().registryAccess()),
                    h.getLevel().registryAccess());
            h.assertTrue(
                copy.save(new CompoundTag(), null).equals(ledger.save(new CompoundTag(), null)),
                "Frontage ledger must persist");
            f.player()
                .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
            undo(f);
            stage.set(1);
            h.fail("Awaiting single undo");
          }
          h.assertTrue(
              ParkingGeneration.roads(n.input(), f.plan().id()).isEmpty(),
              "One undo removes multi-batch lot");
        });
  }

  @GameTest(batch = "parking_expanded_cancel", template = "empty", timeoutTicks = 60000)
  public static void cancelKeepsCommittedPiecesAndUndoRemovesThem(GameTestHelper h) {
    var f = fixture(h, 200);
    RoadEditQueue.submit(f.player(), f.command());
    var n = RoadNetwork.get(h.getLevel());
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          if (stage.get() == 0) {
            h.assertTrue(
                n.road(f.plan().id()) != null && RoadEditQueue.busy(f.player()),
                "Awaiting first batch");
            var t = new CompoundTag();
            t.putString("op", "CANCEL_JOB");
            RoadEditQueue.submit(f.player(), t);
            stage.set(1);
            h.fail("Awaiting cancellation");
          }
          h.assertTrue(!RoadEditQueue.busy(f.player()), "Awaiting cancel/undo");
          if (stage.get() == 1) {
            h.assertTrue(n.road(f.plan().id()) != null, "Cancel keeps pieces");
            undo(f);
            stage.set(2);
            h.fail("Awaiting undo");
          }
          h.assertTrue(
              ParkingGeneration.roads(n.input(), f.plan().id()).isEmpty(),
              "Canceled partial lot has one undo");
        });
  }

  @GameTest(batch = "parking_expanded_edit", template = "empty", timeoutTicks = 60000)
  public static void paintResizeUndoAndDeleteWholeLot(GameTestHelper h) {
    var f = fixture(h, 40);
    RoadEditQueue.submit(f.player(), f.command());
    var n = RoadNetwork.get(h.getLevel());
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(f.player()), "Awaiting create/paint/edit/undo/delete");
          var r = n.road(f.plan().id());
          if (stage.get() == 0) {
            h.assertTrue(r != null, "Lot must commit");
            f.player()
                .setItemInHand(
                    InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
            var t = new CompoundTag();
            t.putString("op", "TOOL_EDIT");
            t.putString("action", "PAINT");
            t.putUUID("id", r.id());
            t.putLong("revision", r.revision());
            t.put("paint", RoadCodec.paint(r.paint().withLaneColor(0, 9)));
            RoadEditQueue.submit(f.player(), t);
            stage.set(1);
            h.fail("Awaiting paint");
          }
          if (stage.get() == 1) {
            h.assertTrue(r.paint().laneColors().getOrDefault(0, -1) == 9, "Paint must commit");
            f.player()
                .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
            var t = f.command().copy();
            t.putString("op", "PARKING_UPDATE");
            t.putDouble("spaceWidth", 1);
            t.putLong("revision", r.revision());
            t.put(
                "expectedModule",
                RoadCodec.module(
                    n.input()
                        .modules()
                        .get(dev.jonny.createroads.module.RoadModule.identity(r.id(), "parking"))));
            RoadEditQueue.submit(f.player(), t);
            stage.set(2);
            h.fail("Awaiting lot edit");
          }
          if (stage.get() == 2) {
            h.assertTrue(r.paint().laneColors().getOrDefault(0, -1) == 9, "Edit preserves paint");
            h.assertTrue(
                ParkingLot.spec(
                            n.input()
                                .modules()
                                .get(
                                    dev.jonny.createroads.module.RoadModule.identity(
                                        r.id(), "parking")))
                        .spaceWidth()
                    == 1,
                "One-block spacing commits");
            undo(f);
            stage.set(3);
            h.fail("Awaiting lot undo");
          }
          if (stage.get() == 3) {
            h.assertTrue(
                r.paint().laneColors().getOrDefault(0, -1) == 9, "Undo preserves separate paint");
            h.assertTrue(
                ParkingLot.spec(
                            n.input()
                                .modules()
                                .get(
                                    dev.jonny.createroads.module.RoadModule.identity(
                                        r.id(), "parking")))
                        .spaceWidth()
                    == 2.5,
                "Undo restores spacing");
            var t = new CompoundTag();
            t.putString("op", "DELETE");
            t.putUUID("id", r.id());
            t.putLong("revision", r.revision());
            RoadEditQueue.submit(f.player(), t);
            stage.set(4);
            h.fail("Awaiting deletion");
          }
          h.assertTrue(
              ParkingGeneration.roads(n.input(), f.plan().id()).isEmpty(),
              "Root deletion removes whole lot");
        });
  }
}
