package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.paint.*;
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
public final class ParkingGameTests {
  @GameTest(batch = "parking_workflow", template = "empty", timeoutTicks = 60000)
  public static void frontageBuildChildBranchPaintPersistAndUndo(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ParkingQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var aPos = h.absolutePos(new BlockPos(10, 8, 10));
    var bPos = aPos.offset(0, 0, 40);
    p.setPos(aPos.getX(), aPos.getY() + 2, aPos.getZ());
    for (var at : List.of(aPos, bPos)) {
      h.getLevel().setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
      h.getLevel().setBlockAndUpdate(at, CreateRoads.PARKING_ANCHOR.get().defaultBlockState());
      ((RoadAnchorBlockEntity) h.getLevel().getBlockEntity(at)).placed(p.getUUID(), 0);
    }
    var a = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(aPos);
    var b = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(bPos);
    var lot =
        ParkingLot.create(
            UUID.randomUUID(),
            p.getUUID(),
            a.point(),
            b.point(),
            new ParkingLot.Spec(18, 2.5, false));
    var t = new CompoundTag();
    t.putString("op", "PARKING_CREATE");
    t.putUUID("lotId", lot.aisle().id());
    for (var key : List.of("frontA", "frontB")) {
      var marker = key.equals("frontA") ? a : b;
      var tag = new CompoundTag();
      tag.putLong("pos", marker.getBlockPos().asLong());
      tag.putUUID("id", marker.id());
      t.put(key, tag);
    }
    t.putDouble("depth", 18);
    t.putDouble("spaceWidth", 2.5);
    t.putBoolean("flipped", false);
    t.put("road", RoadCodec.road(lot.aisle()));
    RoadEditQueue.validateOnly(p, t);
    RoadEditQueue.submit(p, t);
    var n = RoadNetwork.get(h.getLevel());
    var stage = new AtomicInteger();
    var branchId = UUID.randomUUID();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Awaiting parking/branch/paint queue");
          var r = n.road(lot.aisle().id());
          h.assertTrue(r != null, "Lot aisle must commit");
          if (stage.get() == 0) {
            h.assertTrue(
                n.modules().contains(lot.module()),
                "Parking pavement module must commit atomically");
            var mesh = ParkingMesh.build(lot.module(), r, List.of());
            h.assertTrue(!mesh.collision().isEmpty(), "Parking spaces need physical collision");
            var branchPos = aPos.offset(-30, 0, 0);
            h.getLevel()
                .setBlockAndUpdate(branchPos, CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
            var target = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(branchPos);
            target.placed(p.getUUID(), 90);
            var settings = RoadSettings.defaults();
            // Child port at the intermediate aisle node: it must work in both attachment
            // directions.
            var start = AnchorConnections.child(r, 0, 1, 0, settings);
            var end = AnchorConnections.parent(target.point());
            var branch =
                new RoadSpline(
                    branchId,
                    p.getUUID(),
                    0,
                    AnchorConnections.points(start, end),
                    settings,
                    List.of());
            var command = new CompoundTag();
            command.putString("op", "CREATE");
            command.put("road", RoadCodec.road(branch));
            command.put(
                "connections",
                RoadCodec.connections(AnchorConnections.requests(start, end, n.roads())));
            RoadEditQueue.validateOnly(p, command);
            RoadEditQueue.submit(p, command);
            stage.set(1);
            h.fail("Awaiting child branch");
          }
          if (stage.get() == 1) {
            h.assertTrue(
                n.road(branchId) != null && !n.road(branchId).junctions().isEmpty(),
                "Aisle child branch must have graph topology");
            h.assertTrue(n.modules().contains(lot.module()), "Branch must preserve parking module");
            var paint =
                r.paint()
                    .withArtwork(
                        RoadArtwork.EMPTY.withDecal(
                            new RoadArtwork.Decal(
                                UUID.randomUUID(),
                                RoadArtwork.Symbol.NUMBER,
                                0,
                                .5,
                                1,
                                0,
                                0,
                                0,
                                .2,
                                false,
                                "2026",
                                true,
                                false)));
            p.setItemInHand(
                InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
            var command = new CompoundTag();
            command.putString("op", "TOOL_EDIT");
            command.putString("action", "PAINT");
            command.putUUID("id", r.id());
            command.putLong("revision", r.revision());
            command.put("paint", RoadCodec.paint(paint));
            RoadEditQueue.validateOnly(p, command);
            RoadEditQueue.submit(p, command);
            stage.set(2);
            h.fail("Awaiting vertical paint");
          }
          if (stage.get() == 2) {
            h.assertTrue(
                r.paint().artwork().decals().getFirst().vertical(), "Vertical number must commit");
            var restored =
                RoadNetwork.load(
                    n.save(new CompoundTag(), h.getLevel().registryAccess()),
                    h.getLevel().registryAccess());
            h.assertTrue(
                restored.road(r.id()).equals(r) && restored.modules().contains(lot.module()),
                "Parking/vertical paint must persist");
            var undo = new CompoundTag();
            undo.putString("op", "TOOL_EDIT");
            undo.putString("action", "UNDO");
            RoadEditQueue.submit(p, undo);
            stage.set(3);
            h.fail("Awaiting undo");
          }
          h.assertTrue(
              r.paint().artwork().decals().isEmpty(), "Roller undo must preserve lot and branch");
          h.assertTrue(n.road(branchId) != null, "Undo paint cannot delete branch");
          n.removeRoad(branchId);
          n.removeRoad(r.id());
          n.removeModule(lot.module().id());
          for (var at : List.of(aPos, bPos))
            h.getLevel().setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
          n.refreshGeometry();
        });
  }

  @GameTest(batch = "parking_world_collision", template = "empty")
  public static void parkingSpaceUsesWorldCollisionAndSupportsAnEntity(GameTestHelper h) {
    var p =
        FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ParkingStandQA"));
    p.setGameMode(GameType.SURVIVAL);
    var at = h.absolutePos(new BlockPos(10, 12, 10));
    var a =
        new RoadControlPoint(
            new V3(at.getX() + .5, at.getY(), at.getZ() + .5), 0, 0, 0, 1, 12, UUID.randomUUID());
    var b = a.moved(a.position().add(0, 0, 40));
    var lot =
        ParkingLot.create(
            UUID.randomUUID(), p.getUUID(), a, b, new ParkingLot.Spec(18, 2.5, false));
    var n = RoadNetwork.get(h.getLevel());
    n.put(lot.aisle());
    n.put(lot.module());
    n.refreshGeometry();
    double x = at.getX() - 15, z = at.getZ() + 20;
    var box =
        new net.minecraft.world.phys.AABB(
            x - .2, at.getY() - .1, z - .2, x + .2, at.getY() + .1, z + .2);
    h.assertTrue(
        !h.getLevel().noCollision(null, box),
        "World query must collide with a parking space outside the aisle");
    p.setPos(x, at.getY() + 1, z);
    p.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, -2, 0));
    h.assertTrue(
        Math.abs(p.getY() - at.getY() - RoadMeshBuilder.SURFACE_OFFSET) < .03,
        "An entity must stand on the parking pavement");
    n.removeModule(lot.module().id());
    n.removeRoad(lot.aisle().id());
    n.refreshGeometry();
    h.assertTrue(h.getLevel().noCollision(null, box), "Deleting the lot must remove its collision");
    h.succeed();
  }
}
