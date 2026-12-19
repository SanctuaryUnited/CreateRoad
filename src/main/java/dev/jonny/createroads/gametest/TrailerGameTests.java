package dev.jonny.createroads.gametest;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.RoadVehicle;
import com.sanctuary.roads.vehicle.VehicleModel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class TrailerGameTests {
  @GameTest(template = "empty")
  public static void eachTruckCanTowAndReleaseEachTrailer(GameTestHelper h) {
    var player = h.makeMockPlayer(GameType.CREATIVE);
    var base = h.absolutePos(BlockPos.ZERO).above(24);
    Vec3 origin = Vec3.atBottomCenterOf(base);
    for (int dx : new int[]{-18, 0, 18}) {
      for (int dz : new int[]{-18, 0, 18}) {
        h.getLevel().getChunkAt(base.offset(dx, 0, dz));
      }
    }
    for (var truckType : new VehicleModel[]{VehicleModel.TITAN, VehicleModel.SPEAR}) {
      for (var trailerType : new VehicleModel[]{VehicleModel.BOX_TRAILER, VehicleModel.LOGGING_TRAILER}) {
        var truck = create(h, truckType, origin);
        var trailer = create(h, trailerType,
            origin.add(0, 0, truckType.hitchOffset() - trailerType.hitchOffset() - .3));
        truck.setPaint(true, DyeColor.ORANGE.getId());
        trailer.interact(player, InteractionHand.MAIN_HAND);
        var savedTruck = truck.saveWithoutId(new CompoundTag());
        var savedTrailer = trailer.saveWithoutId(new CompoundTag());
        h.assertTrue(savedTruck.hasUUID("HitchPartner") && savedTruck.getUUID("HitchPartner").equals(trailer.getUUID()),
            "Normal trailer interaction connects " + truckType + " and " + trailerType);
        h.assertTrue(savedTrailer.getUUID("HitchPartner").equals(truck.getUUID()), "Connection is reciprocal");
        h.assertTrue(trailer.trailerColor(true) == (DyeColor.ORANGE.getTextureDiffuseColor() & 0xFFFFFF),
            "Trailer adopts the truck's paint");
        h.assertTrue(!player.startRiding(trailer), "Trailer has no driving seat");
        near(h, hitch(truck), hitch(trailer), "Fifth wheel aligns with kingpin");

        trailer.interact(player, InteractionHand.MAIN_HAND);
        h.assertTrue(!truck.saveWithoutId(new CompoundTag()).hasUUID("HitchPartner"), "Disconnect clears both sides");
        truck.load(savedTruck);
        trailer.load(savedTrailer);
        truck.setNoGravity(true);
        trailer.setNoGravity(true);
        Vec3 previous = trailer.position();
        truck.moveTo(origin.x + .75, origin.y, origin.z + 1.35, -15, 0);
        truck.tick();
        near(h, hitch(truck), hitch(trailer), "Reloaded trailer tracks a turning truck");
        h.assertTrue(trailer.position().distanceTo(previous) > .5, "Trailer follows the truck");
        h.assertTrue(Math.abs(trailer.getYRot() - truck.getYRot()) > 1, "Trailer pivots independently");
        trailer.interact(player, InteractionHand.MAIN_HAND);
        Vec3 parked = trailer.position();
        truck.moveTo(origin.x + 2, origin.y, origin.z + 2, 0, 0);
        truck.tick();
        near(h, parked, trailer.position(), "Detached trailer stays parked");
        truck.discard();
        trailer.discard();
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void blockedAndMisalignedHitchRejectsConnection(GameTestHelper h) {
    var base = h.absolutePos(BlockPos.ZERO).above(21);
    Vec3 at = Vec3.atBottomCenterOf(base);
    var player = h.makeMockPlayer(GameType.CREATIVE);
    var truck = create(h, VehicleModel.SPEAR, at);
    var model = VehicleModel.BOX_TRAILER;
    Vec3 rear = at.add(0, 0, truck.model().hitchOffset() - model.hitchOffset());
    var trailer = create(h, model, rear);
    trailer.setYRot(90);
    trailer.interact(player, InteractionHand.MAIN_HAND);
    h.assertTrue(!truck.saveWithoutId(new CompoundTag()).hasUUID("HitchPartner"), "Perpendicular trailer cannot couple");
    trailer.moveTo(rear.x, rear.y, rear.z, 0, 0);
    var obstacle = BlockPos.containing(rear.x, rear.y + 1, rear.z - 4);
    h.getLevel().setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState());
    trailer.interact(player, InteractionHand.MAIN_HAND);
    h.assertTrue(!truck.saveWithoutId(new CompoundTag()).hasUUID("HitchPartner"), "Coupling cannot move a trailer through blocks");
    h.getLevel().setBlockAndUpdate(obstacle, Blocks.AIR.defaultBlockState());
    truck.discard();
    trailer.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 420, batch = "trailer_docking")
  public static void backingUnderTheNoseAndPullingOntoASpline(GameTestHelper h) {
    var level = h.getLevel();
    var base = h.absolutePos(BlockPos.ZERO).above(144);
    var at = Vec3.atBottomCenterOf(base);
    for (int z = -32; z <= 64; z += 16) {
      var chunk = new net.minecraft.world.level.ChunkPos(base.offset(0,0,z));
      level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
      level.getChunkAt(base.offset(0,0,z));
    }
    for (BlockPos p : BlockPos.betweenClosed(base.offset(-6,-1,-20),base.offset(6,-1,43)))
      level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
    var road = new dev.jonny.createroads.road.RoadSpline(java.util.UUID.randomUUID(),java.util.UUID.randomUUID(),1,
        java.util.List.of(
            new dev.jonny.createroads.road.RoadControlPoint(new dev.jonny.createroads.math.V3(at.x,at.y,at.z+8),0),
            new dev.jonny.createroads.road.RoadControlPoint(new dev.jonny.createroads.math.V3(at.x,at.y+2.4,at.z+39),0)),
        new dev.jonny.createroads.road.RoadSettings(1,5,.5,
            dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT,false,true,1,15,1,0,25),
        java.util.List.of());
    var network = dev.jonny.createroads.road.RoadNetwork.get(level);
    network.put(road);network.refreshGeometry();
    var truck = create(h,VehicleModel.SPEAR,at.add(0,0,3));
    var trailer = create(h,VehicleModel.BOX_TRAILER,
        at.add(0,0,truck.model().hitchOffset()-VehicleModel.BOX_TRAILER.hitchOffset()));
    var driver = h.makeMockPlayer(GameType.CREATIVE);
    var coupling = h.makeMockPlayer(GameType.CREATIVE);
    trailer.setYRot(25);
    h.assertTrue(truck.canCollideWith(trailer), "A trailer outside the aligned approach remains solid");
    trailer.setYRot(0);
    h.assertTrue(driver.startRiding(truck), "Driver boards");
    var throttle = new float[]{-1};
    var brake = new boolean[]{false};
    h.onEachTick(()->truck.acceptInput(throttle[0],0,brake[0],false));
    h.startSequence()
        .thenWaitUntil(()->h.assertTrue(truck.getZ() < at.z+.16,
            "Truck backs beneath trailer nose ("+truck.position()+")"))
        .thenExecute(()->{throttle[0]=0;brake[0]=true;})
        .thenWaitUntil(()->h.assertTrue(Math.abs(truck.speed())<.06,"Tractor stops at the fifth wheel"))
        .thenExecute(()->{
          trailer.interact(coupling,InteractionHand.MAIN_HAND);
          h.assertTrue(truck.freightTrailer()==trailer,"Driver can attach the backed-up rig");
          throttle[0]=.6F;brake[0]=false;
        })
        .thenWaitUntil(()->h.assertTrue(trailer.getZ()>at.z+19&&trailer.getY()>at.y+.55,
            "Both parts drive onto the spline incline (tractor "+truck.position()+", trailer "+trailer.position()+")"))
        .thenExecute(()->{
          var hitchedPin=trailer.position().add(new Vec3(0,1.1,trailer.model().hitchOffset())
              .xRot((float)-Math.toRadians(trailer.getXRot())).yRot((float)-Math.toRadians(trailer.getYRot())));
          var plate=truck.position().add(0,truck.bodyOffset(1),0).add(new Vec3(0,1.1,truck.model().hitchOffset())
              .xRot((float)-Math.toRadians(truck.getXRot())).yRot((float)-Math.toRadians(truck.getYRot())));
          near(h,plate,hitchedPin,"Fifth wheel stays seated on slope");
          driver.stopRiding();truck.discard();trailer.discard();
          network.removeRoad(road.id());
          for(int z=-32;z<=64;z+=16){
            var chunk=new net.minecraft.world.level.ChunkPos(base.offset(0,0,z));
            level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
          }
        }).thenSucceed();
  }

  private static RoadVehicle create(GameTestHelper h, VehicleModel model, Vec3 pos) {
    var vehicle = VehicleRegistration.TEST_COUPE.get().create(h.getLevel());
    vehicle.setModel(model);
    vehicle.moveTo(pos.x, pos.y, pos.z, 0, 0);
    h.assertTrue(h.getLevel().addFreshEntity(vehicle), "Spawn " + model);
    return vehicle;
  }

  private static Vec3 hitch(RoadVehicle vehicle) {
    return vehicle.position().add(new Vec3(0, 1.1, vehicle.model().hitchOffset())
        .yRot((float) -Math.toRadians(vehicle.getYRot())));
  }

  private static void near(GameTestHelper h, Vec3 expected, Vec3 actual, String label) {
    h.assertTrue(expected.distanceTo(actual) < .001, label + " expected " + expected + ", got " + actual);
  }
}
