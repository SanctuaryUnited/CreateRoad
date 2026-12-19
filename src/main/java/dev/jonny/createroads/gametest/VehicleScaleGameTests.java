package dev.jonny.createroads.gametest;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.RoadVehicle;
import com.sanctuary.roads.vehicle.VehicleModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class VehicleScaleGameTests {
  @GameTest(template = "empty")
  public static void cityBusSpawnsWithCorrectClearanceAndPassengerSeats(GameTestHelper h) {
    var player = h.makeMockPlayer(GameType.CREATIVE);
    var passenger = h.makeMockPlayer(GameType.CREATIVE);
    player.setYRot(0);
    // Keep the entire 12-block hull in one loaded chunk, above the flat test structures.
    var origin = h.absolutePos(BlockPos.ZERO);
    var floor = new BlockPos((origin.getX() & ~15) + 8, origin.getY() + 12, (origin.getZ() & ~15) + 8);
    for(BlockPos pos:BlockPos.betweenClosed(floor.offset(-2,1,-6),floor.offset(2,4,6)))
      h.getLevel().setBlock(pos,Blocks.AIR.defaultBlockState(),2);
    h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
    var model = VehicleModel.SC_TRANSIT_4207;
    var busItem = VehicleRegistration.VEHICLE_ITEMS.get(model).get();
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(busItem));
    var at = Vec3.atBottomCenterOf(floor.above());
    player.moveTo(at.x+3,at.y,at.z,0,0);
    passenger.moveTo(at.x+3,at.y,at.z+1,0,0);
    var context = new UseOnContext(player, InteractionHand.MAIN_HAND,
        new BlockHitResult(at, Direction.UP, floor, false));
    h.assertTrue(h.getLevel().mayInteract(player, floor), "Placement fixture permits interaction");
    var expectedHull = new AABB(at.x - 1.5, at.y + .05, at.z - 6, at.x + 1.5, at.y + 2.85, at.z + 6);
    h.assertTrue(h.getLevel().getBlockCollisions(null,expectedHull).iterator().hasNext()==false, "Placement fixture has room for the full bus");
    h.assertTrue(busItem.useOn(context).consumesAction(), "Bus item places a vehicle");
    var bus = h.getLevel().getEntitiesOfClass(RoadVehicle.class,
        new AABB(at, at).inflate(1)).stream()
        .filter(vehicle -> vehicle.model() == model).findFirst().orElse(null);
    h.assertTrue(bus != null, "Placed bus has the SC Transit model ID");
    var hull = bus.getBoundingBox();
    near(h, 3, hull.getXsize(), "bus width");
    near(h, 2.8, hull.getYsize(), "bus clearance");
    near(h, 12, hull.getZsize(), "bus length");
    h.assertTrue(!bus.mirrorCabin() && !bus.allowsDrift(), "Bus uses its left-hand-drive service cab");
    bus.interact(player, InteractionHand.MAIN_HAND);
    bus.interact(passenger, InteractionHand.MAIN_HAND);
    h.assertTrue(bus.driver() == player && bus.hasPassenger(passenger), "Driver and passenger can board");
    bus.positionRider(player);
    bus.positionRider(passenger);
    near(h, bus.getX() + model.seat(0).x, player.getX(), "driver is on the left");
    near(h, bus.getZ() + model.seat(1).z, passenger.getZ(), "passenger occupies their own seating row");
    h.assertTrue(bus.getPickResult().is(busItem), "Bus retains the registered item when picked");
    var loaded = VehicleRegistration.TEST_COUPE.get().create(h.getLevel());
    loaded.load(bus.saveWithoutId(new CompoundTag()));
    h.assertTrue(loaded.model() == model, "Saved buses restore the same vehicle");
    near(h, 2.8, loaded.getBoundingBox().getYsize(), "saved bus clearance");
    passenger.stopRiding();
    player.stopRiding();
    bus.discard();
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void bikeBoundsAndRiderFollowTheResizedModel(GameTestHelper h) {
    var p = h.makeMockPlayer(GameType.CREATIVE);
    Vec3 origin = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 4, 5)));
    for (var model : new VehicleModel[] {VehicleModel.CYBER_CYCLE, VehicleModel.RXR_DEMON}) {
      var vehicle = VehicleRegistration.TEST_COUPE.get().create(h.getLevel());
      vehicle.setModel(model);
      vehicle.moveTo(origin.x, origin.y, origin.z, 0, 0);
      var bounds = vehicle.getBoundingBox();
      near(h, model.width, bounds.getXsize(), "width at zero yaw");
      near(h, model.height, bounds.getYsize(), "height at zero yaw");
      near(h, model.length, bounds.getZsize(), "length at zero yaw");
      near(h, model.wheelbase, model.frontAxle() - model.rearAxle(), "axle spacing");

      vehicle.moveTo(origin.x, origin.y, origin.z, 45, -14);
      var hull = vehicle.getBoundingBox();
      near(h, (model.length + model.width) / Math.sqrt(2), hull.getXsize(), "rotated hull");
      h.assertTrue(p.startRiding(vehicle, true), "Test player mounts the bike");
      vehicle.positionRider(p);
      var saddle = new Vec3(vehicle.bodyOrientation(1).transform(model.seat(0).toVector3f()));
      near(h, origin.x + saddle.x, p.getX(), "rider lateral placement");
      near(h, origin.y + saddle.y - .704, p.getY(), "rider hips on tilted saddle");
      near(h, origin.z + saddle.z, p.getZ(), "rider longitudinal placement");
      p.stopRiding();

      var restored = VehicleRegistration.TEST_COUPE.get().create(h.getLevel());
      restored.load(vehicle.saveWithoutId(new CompoundTag()));
      h.assertTrue(restored.model() == model, "Saved bike retains its model ID");
      near(h, hull.getXsize(), restored.getBoundingBox().getXsize(), "saved bike hull");
    }
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void articulatedBusSeatsStayAssignedAndMoveWithRearCarriage(GameTestHelper h) {
    var bus = VehicleRegistration.TEST_COUPE.get().create(h.getLevel());
    var model = VehicleModel.SC_TRANSIT_4271;
    bus.setModel(model);
    bus.moveTo(0, 100, 0, 0, 0);
    near(h, 19, bus.getBoundingBox().getZsize(), "articulated length");
    var riders = new java.util.ArrayList<net.minecraft.world.entity.player.Player>();
    var eyes = new java.util.HashSet<Vec3>();
    for (int i = 0; i < model.seats(); i++) {
      var player = h.makeMockPlayer(GameType.CREATIVE);
      h.assertTrue(player.startRiding(bus), "Each modeled seat can be occupied");
      h.assertTrue(eyes.add(bus.cockpitEye(player)), "Every passenger has a distinct seat");
      riders.add(player);
    }
    h.assertTrue(riders.size()==49 && bus.driver()==riders.getFirst(), "Driver and 48 passenger seats");
    h.assertTrue(!h.makeMockPlayer(GameType.CREATIVE).startRiding(bus), "A full bus rejects another rider");
    Vec3 rear = bus.cockpitEye(riders.getLast());
    riders.getFirst().stopRiding();
    h.assertTrue(bus.driver()==null && rear.equals(bus.cockpitEye(riders.getLast())),
        "Passengers keep their seats when the driver leaves");
    var replacement = h.makeMockPlayer(GameType.CREATIVE);
    h.assertTrue(replacement.startRiding(bus) && bus.driver()==replacement, "Vacant driver seat can be reused");
    var restored = VehicleRegistration.TEST_COUPE.get().create(h.getLevel());
    var tag=bus.saveWithoutId(new CompoundTag());
    tag.putFloat("Articulation", .4F);
    restored.load(tag);
    h.assertTrue(restored.model()==model, "Saved articulated bus retains its variant");
    near(h, .4, restored.articulation(1), "saved articulation");
    for (var rider : riders) rider.stopRiding();
    replacement.stopRiding();
    h.succeed();
  }

  @GameTest(template = "empty", batch = "corvette_c8_customization")
  public static void corvettePlacementPreservesTwoPaintChannelsAndDriveSide(GameTestHelper h) {
    var level = h.getLevel();
    var player = h.makeMockPlayer(GameType.CREATIVE);
    var passenger = h.makeMockPlayer(GameType.CREATIVE);
    var origin = h.absolutePos(BlockPos.ZERO);
    var floor = new BlockPos((origin.getX() & ~15) + 8, origin.getY() + 36, (origin.getZ() & ~15) + 8);
    level.getChunkAt(floor);
    for (BlockPos block : BlockPos.betweenClosed(floor.offset(-2,1,-4), floor.offset(2,3,4))) {
      level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
    }
    level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
    var pos = Vec3.atBottomCenterOf(floor.above());
    player.moveTo(pos.x + 3, pos.y, pos.z, 0, 0);
    passenger.moveTo(pos.x + 3, pos.y, pos.z + 1, 0, 0);
    var model = VehicleModel.CORVETTE_C8;
    var item = VehicleRegistration.VEHICLE_ITEMS.get(model).get();
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
    h.assertTrue(level.mayInteract(player, floor), "The fixture permits item placement");
    var bounds = new AABB(pos.x - model.width / 2, pos.y + .05, pos.z - model.length / 2,
        pos.x + model.width / 2, pos.y + model.height + .05, pos.z + model.length / 2);
    h.assertTrue(!level.getBlockCollisions(null, bounds).iterator().hasNext(), "The fixture clears the Corvette hull");
    var hit = new BlockHitResult(pos, Direction.UP, floor, false);
    h.assertTrue(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
        "The Corvette item places a road vehicle");
    var car = level.getEntitiesOfClass(RoadVehicle.class, new AABB(pos,pos).inflate(1)).stream()
        .filter(vehicle -> vehicle.model() == model).findFirst().orElseThrow();
    try {
      h.assertTrue(car.getPickResult().is(item) && model.seats() == 2, "Correct item and two-seat model");
      for (int dye = 0; dye < 16; dye++) {
        car.setPaint(true, dye);
        car.setPaint(false, 15 - dye);
        h.assertTrue(car.paint(true) == dye && car.paint(false) == 15 - dye,
            "Both paint channels accept all sixteen independent dye values");
      }
      h.assertTrue(player.startRiding(car) && passenger.startRiding(car), "Both seats are usable");
      var left = car.cockpitEye(player);
      var leftPassenger = car.cockpitEye(passenger);
      h.assertTrue(!car.rightHandDrive() && left.x > 0 && leftPassenger.x < 0, "Default seats are left-hand drive");
      car.setRightHandDrive(true);
      var right = car.cockpitEye(player);
      near(h, -left.x, right.x, "driver camera switches sides");
      near(h, left.y, right.y, "camera height is preserved");
      near(h, -leftPassenger.x, car.cockpitEye(passenger).x, "passenger swaps sides too");
      var restored = VehicleRegistration.TEST_COUPE.get().create(level);
      restored.load(car.saveWithoutId(new CompoundTag()));
      h.assertTrue(restored.model() == model && restored.rightHandDrive()
          && restored.paint(true) == 15 && restored.paint(false) == 0,
          "Entity storage preserves drive side and both colors");
      player.stopRiding();
      passenger.stopRiding();
    } finally {
      car.discard();
      level.removeBlock(floor, false);
    }
    h.succeed();
  }

  private static void near(GameTestHelper h, double expected, double actual, String label) {
    h.assertTrue(Math.abs(expected - actual) < 1e-5, label + " expected " + expected + ", got " + actual);
  }
}
