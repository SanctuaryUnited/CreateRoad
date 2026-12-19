package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.magnetic.*;
import dev.jonny.createroads.math.V3;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class MagneticGameTests {
  /**
   * Removes a block the way its owner does in game: a creative player break through
   * ServerPlayerGameMode, which fires the authorized-break path that also deletes magnetic links.
   * Non-player removals (explosions, pistons, setBlock) intentionally leave links in place.
   */
  private static void breakAsOwner(GameTestHelper h, UUID owner, BlockPos pos) {
    var level = h.getLevel();
    if (level.getBlockState(pos).isAir()) return;
    var breaker = FakePlayerFactory.get(level, new GameProfile(owner, "AnchorBreakQA"));
    breaker.setGameMode(GameType.CREATIVE);
    var held = breaker.getMainHandItem().copy();
    breaker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    try {
      breaker.gameMode.destroyBlock(pos);
    } finally {
      breaker.setItemInHand(InteractionHand.MAIN_HAND, held);
    }
    if (!level.getBlockState(pos).isAir())
      level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
  }

  private static RoadAnchorBlockEntity anchor(GameTestHelper h, BlockPos local, UUID owner,
      Direction mount, double heading) {
    var pos = h.absolutePos(local);
    h.getLevel().setBlockAndUpdate(pos, CreateRoads.MAGNETIC_ANCHOR.get().defaultBlockState()
        .setValue(BlockStateProperties.FACING, mount));
    var block = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(pos);
    block.placed(owner, heading);
    return block;
  }

  @GameTest(template = "empty", batch = "magnetic_solid_barrier")
  public static void solidBarrierStopsMagnetizedVehicleAndDeletionClearsContact(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var a = universal(h,new BlockPos(6,70,4),owner,0);
    var b = universal(h,new BlockPos(6,70,38),owner,0);
    var player = FakePlayerFactory.get(level,new GameProfile(owner,"BarrierQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CreateRoads.TOOL.get()));
    player.setPos(Vec3.atCenterOf(a.getBlockPos()));
    try {
      var request = new CompoundTag();
      request.putString("op","MAGNETIC_BUILD");
      request.putLong("a",a.getBlockPos().asLong());
      request.putLong("b",b.getBlockPos().asLong());
      request.putDouble("width",7);
      var draftId = UUID.randomUUID();
      var barrier = new dev.jonny.createroads.module.RoadModule(UUID.randomUUID(),"barrier",List.of(draftId),
          java.util.Map.of("side","RIGHT"));
      request.put("style",new MagneticTrack.Style(1,-1,false,null,false).withShoulder(1)
          .withDecorations(List.of(barrier)).save());
      MagneticNetwork.edit(player,request);
      var track = MagneticNetwork.tracks(level).stream().filter(road -> road.usesAnchor(a.getBlockPos()))
          .findFirst().orElseThrow();
      var bike = VehicleRegistration.TEST_COUPE.get().create(level);
      bike.setModel(VehicleModel.CYBER_CYCLE);
      var point = track.at(8).point(-track.widthAt(8)*.5+bike.model().width*.5+.28,.09);
      bike.moveTo(point.x(),point.y(),point.z(),0,0);
      h.assertTrue(MagneticMotion.engage(bike),"Bike engages the magnetic track");
      for (int i=0;i<15;i++) MagneticMotion.drive(bike,.3,1);
      var blocked = positionOn(track,bike);
      h.assertTrue(blocked.frame().distance() < 10,"The solid edge stops the bike even below the LED");
      var edit = operation("MAGNETIC_EDIT",track);
      edit.putDouble("width",track.width);
      edit.put("style",track.style.withDecorations(List.of()).save());
      MagneticNetwork.edit(player,edit);
      var remaining = MagneticNetwork.tracks(level).stream().filter(road -> road.id.equals(track.id))
          .findFirst().orElseThrow();
      // Use the still-live replacement and a fresh grip at the same path and position.
      var second = VehicleRegistration.TEST_COUPE.get().create(level);
      second.setModel(VehicleModel.CYBER_CYCLE);
      second.moveTo(bike.getX(),bike.getY(),bike.getZ(),0,0);
      h.assertTrue(MagneticMotion.engage(second),"After deletion the same track still takes magnetic grip");
      for (int i=0;i<14;i++) MagneticMotion.drive(second,.3,1);
      h.assertTrue(positionOn(remaining,second).frame().distance() > 11,"Deleting the barrier clears collision");
      h.succeed();
    } finally {
      breakAsOwner(h, owner, a.getBlockPos());
      breakAsOwner(h, owner, b.getBlockPos());
    }
  }

  @GameTest(template="empty",batch="magnetic_scheduled",timeoutTicks=320)
  public static void scheduledBusUsesGroundConnectionAndPhasesThroughBlocks(GameTestHelper h) {
    trafficFixture(h,true);
  }

  @GameTest(template="empty",batch="magnetic_real_streetlight",timeoutTicks=300)
  public static void magneticStreetlightIlluminatesAndRemovesOwnedNodes(GameTestHelper h) {
    var level=h.getLevel();
    long savedTime=level.getDayTime();
    level.setDayTime(6000);
    var owner=UUID.randomUUID();
    var a=anchor(h,new BlockPos(6,75,4),owner,Direction.UP,0);
    var b=anchor(h,new BlockPos(6,75,30),owner,Direction.UP,0);
    var p=FakePlayerFactory.get(level,new GameProfile(owner,"TrackLightQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CreateRoads.TOOL.get()));
    p.setPos(Vec3.atCenterOf(a.getBlockPos()));
    var request=new CompoundTag();
    request.putString("op","MAGNETIC_BUILD");
    request.putLong("a",a.getBlockPos().asLong());
    request.putLong("b",b.getBlockPos().asLong());
    request.putDouble("width",7);
    var lamp=new dev.jonny.createroads.module.RoadModule(UUID.randomUUID(),"street_light",
        List.of(UUID.randomUUID()),java.util.Map.of("spacing","8","height","4","brightness","12"));
    request.put("style",MagneticTrack.Style.DEFAULT.withDecorations(List.of(lamp)).save());
    MagneticNetwork.edit(p,request);
    var track=MagneticNetwork.tracks(level).stream().filter(r->r.usesAnchor(a.getBlockPos())).findFirst().orElseThrow();
    var position=MagneticDeckMesh.streetLights(track,MagneticNetwork.exits(level,track),
        MagneticNetwork.junctionDecks(level,track),MagneticApproach.NONE).getFirst().position();
    var light=BlockPos.containing(position.x(),position.y(),position.z());
    h.startSequence().thenIdle(12).thenExecute(()->{
      h.assertTrue(level.getBlockState(light).isAir(),"Magnetic streetlight stays off by day");
      level.setDayTime(18000);
    }).thenWaitUntil(()->{
      h.assertTrue(level.getBlockState(light).is(Blocks.LIGHT),"Magnetic fixture installed a vanilla light node");
      h.assertTrue(level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,light.below())>=10,
          "Magnetic streetlight illuminates the nearby air");
      level.setDayTime(2000);
    }).thenWaitUntil(()->h.assertTrue(level.getBlockState(light).isAir(),"Dawn removes the magnetic light node"))
        .thenExecute(()->level.setDayTime(18000))
        .thenWaitUntil(()->h.assertTrue(level.getBlockState(light).is(Blocks.LIGHT),"Magnetic lantern relights at night"))
        .thenExecute(()->{
          breakAsOwner(h, owner, a.getBlockPos());
          breakAsOwner(h, owner, b.getBlockPos());
        }).thenWaitUntil(()->h.assertTrue(level.getBlockState(light).isAir(),"Deleting the segment cleans up owned light nodes"))
        .thenExecute(()->level.setDayTime(savedTime)).thenSucceed();
  }

  @GameTest(template="empty",batch="magnetic_ambient",timeoutTicks=320)
  public static void ambientVehicleSpawnsAndDrivesOnMagneticRoad(GameTestHelper h) {
    trafficFixture(h,false);
  }

  private static void trafficFixture(GameTestHelper h,boolean scheduled) {
    var level=h.getLevel();
    var owner=UUID.randomUUID();
    var normalPos=h.absolutePos(new BlockPos(7,76,17));
    var endLocal=new BlockPos(7,76,53);
    var end=universal(h,endLocal,owner,0);
    level.setBlockAndUpdate(normalPos,CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
    var normal=(RoadAnchorBlockEntity)level.getBlockEntity(normalPos);
    normal.placed(owner,0);
    var track=MagneticNetwork.get(level).build(normal,end,owner,7);
    var network=dev.jonny.createroads.road.RoadNetwork.get(level);
    var b=new V3(normalPos.getX()+.5,normalPos.getY(),normalPos.getZ()+.5);
    var road=new dev.jonny.createroads.road.RoadSpline(UUID.randomUUID(),owner,1,List.of(
        new dev.jonny.createroads.road.RoadControlPoint(b.add(0,0,-23),0),
        new dev.jonny.createroads.road.RoadControlPoint(b,0)),
        new dev.jonny.createroads.road.RoadSettings(1,7,0,
            dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT,false,true,1,15,1,0,30),List.of());
    network.put(road);network.refreshGeometry();
    for(int z=-16;z<64;z+=16){
      var chunk=new net.minecraft.world.level.ChunkPos(normalPos.offset(0,0,z));
      level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
      level.getChunk(normalPos.offset(0,0,z));
    }
    var spawn=normalPos.offset(0,0,scheduled?-9:10);
    var stop=normalPos.offset(0,0,27);
    var obstruction=normalPos.offset(0,0,18);
    var types=com.sanctuary.roads.traffic.TrafficBlock.SPAWN;
    level.setBlockAndUpdate(spawn,types.get().defaultBlockState());
    if(scheduled)level.setBlockAndUpdate(stop,com.sanctuary.roads.traffic.TrafficBlock.STOP.get().defaultBlockState());
    level.setBlockAndUpdate(obstruction,Blocks.STONE.defaultBlockState());
    var spawner=(com.sanctuary.roads.traffic.TrafficMarker)level.getBlockEntity(spawn);
    spawner.select(scheduled?VehicleModel.SC_TRANSIT_4207:VehicleModel.FOCUS);
    if(scheduled)spawner.configure(List.of(stop),"MAG",false);
    var vehicle=spawner.dispatch(level);
    h.assertTrue(vehicle!=null,"Traffic dispatcher finds the magnetic lane and ground connection");
    h.startSequence().thenWaitUntil(()->{
      h.assertTrue(vehicle.getZ()>obstruction.getZ()+1,
          "Traffic crosses the solid route obstruction ("+vehicle.position()+" "+vehicle.routeNext()+")");
      h.assertTrue(MagneticMotion.trackId(vehicle)!=null,"Vehicle stays attached beyond the obstruction");
    }).thenWaitUntil(()->{
      if(scheduled)h.assertTrue(vehicle.routeNext().startsWith("Now at"),
          "Scheduled bus arrives on the magnetic lane ("+vehicle.position()+", "+vehicle.routeNext()+")");
    }).thenExecute(()->{
      vehicle.removeTrafficRig();
      network.removeRoad(road.id());
      for(var pos:List.of(spawn,stop,obstruction,normalPos,end.getBlockPos()))
        breakAsOwner(h, owner, pos);
      for(int z=-16;z<64;z+=16){
        var chunk=new net.minecraft.world.level.ChunkPos(normalPos.offset(0,0,z));
        level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
      }
    }).thenSucceed();
  }

  @GameTest(template="empty",batch="magnetic_tractor")
  public static void magneticTractorTowsLinkedBoxTrailer(GameTestHelper h) {
    var level=h.getLevel();
    var owner=UUID.randomUUID();
    var a=universal(h,new BlockPos(7,82,3),owner,0);
    var b=universal(h,new BlockPos(7,82,46),owner,0);
    var track=MagneticNetwork.get(level).build(a,b,owner,8);
    var truck=VehicleRegistration.TEST_COUPE.get().create(level);
    truck.setModel(VehicleModel.TITAN);
    var at=track.at(18).point(0,.078);
    truck.moveTo(at.x(),at.y(),at.z(),0,0);
    truck.beginTraffic(a.getBlockPos(),List.of(),"Rig",false);
    level.getChunkAt(truck.blockPosition());
    level.addFreshEntity(truck);
    try {
      h.assertTrue(truck.attachTrafficTrailer(VehicleModel.BOX_TRAILER),"A fifth-wheel rig can be assembled on the level span");
      var trailer=truck.freightTrailer();
      h.assertTrue(MagneticMotion.engage(truck),"A tractor can attach to the magnetic deck");
      for(int i=0;i<15;i++) MagneticMotion.drive(truck,.4,0,true,null,0,true);
      h.assertTrue(positionOn(track,truck).frame().distance()>22,"The tractor completes the magnetic sweep");
      h.assertTrue(trailer.magneticMode()!=0&&trailer.getZ()<truck.getZ()-6,
          "Trailer inherits the track pose behind its tractor");
    } finally {
      truck.removeTrafficRig();
      breakAsOwner(h, owner, a.getBlockPos());
      breakAsOwner(h, owner, b.getBlockPos());
    }
    h.succeed();
  }

  @GameTest(template="empty",batch="magnetic_ambient_roll",timeoutTicks=240)
  public static void ambientVehicleKeepsMagneticGripIntoInvertedSection(GameTestHelper h) {
    var level=h.getLevel();
    var owner=UUID.randomUUID();
    var a=universal(h,new BlockPos(7,80,2),owner,0);
    var b=universal(h,new BlockPos(7,80,52),owner,0);
    b.adjustMagnetic(0,180);
    var track=MagneticNetwork.get(level).build(a,b,owner,8);
    var spawn=a.getBlockPos().south(3);
    for(int z=0;z<64;z+=16){
      var pos=a.getBlockPos().south(z);
      var chunk=new net.minecraft.world.level.ChunkPos(pos);
      level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
      level.getChunk(pos);
    }
    level.setBlockAndUpdate(spawn,com.sanctuary.roads.traffic.TrafficBlock.SPAWN.get().defaultBlockState());
    var marker=(com.sanctuary.roads.traffic.TrafficMarker)level.getBlockEntity(spawn);
    marker.select(VehicleModel.FOCUS);
    var vehicle=marker.dispatch(level);
    h.assertTrue(vehicle!=null,"The spawner dispatches onto the rotating magnetic deck");
    h.startSequence().thenWaitUntil(()->{
      h.assertTrue(track.id.equals(MagneticMotion.trackId(vehicle))&&Math.abs(MagneticMotion.roll(vehicle))>145,
          "Ambient traffic remains attached as the road rolls upside down ("+vehicle.position()+")");
    }).thenExecute(()->{
      vehicle.removeTrafficRig();
      for(var pos:List.of(spawn,a.getBlockPos(),b.getBlockPos()))
        breakAsOwner(h, owner, pos);
      for(int z=0;z<64;z+=16){
        var chunk=new net.minecraft.world.level.ChunkPos(a.getBlockPos().south(z));
        level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
      }
    }).thenSucceed();
  }

  private static MagneticTrack.Projection positionOn(MagneticTrack track,com.sanctuary.roads.vehicle.RoadVehicle car) {
    return track.project(new V3(car.getX(),car.getY(),car.getZ()));
  }

  @GameTest(template = "empty", batch = "magnetic_two_way_grated_lanes")
  public static void magneticLaneChangesStayOnTheirSide(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var a = universal(h,new BlockPos(3,70,4),owner,0);
    var b = universal(h,new BlockPos(3,70,48),owner,0);
    var player = FakePlayerFactory.get(level,new GameProfile(owner,"LaneQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CreateRoads.TOOL.get()));
    player.setPos(Vec3.atCenterOf(a.getBlockPos()));
    try {
      var tag = new CompoundTag();
      tag.putString("op","MAGNETIC_BUILD");
      tag.putLong("a",a.getBlockPos().asLong());
      tag.putLong("b",b.getBlockPos().asLong());
      tag.putDouble("width",14);
      tag.put("style",new MagneticTrack.Style(4,-1,false,null,false,4,1,32,List.of(),0,
          MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Marking.DASHED,true,
          MagneticTrack.Colors.DEFAULT,true).save());
      MagneticNetwork.edit(player,tag);
      var track = MagneticNetwork.tracks(level).stream()
          .filter(link -> link.usesAnchor(a.getBlockPos())).findFirst().orElseThrow();
      for (int facing : new int[]{1,-1}) {
        var bike = VehicleRegistration.TEST_COUPE.get().create(level);
        bike.setModel(VehicleModel.CYBER_CYCLE);
        var start = track.at(facing > 0 ? 5 : 39).point(-5.25*facing,.09);
        bike.moveTo(start.x(),start.y(),start.z(),facing > 0 ? 0 : 180,0);
        bike.setAssist(true);
        h.assertTrue(MagneticMotion.engage(bike),"Bike engages the magnetic lane");
        for (int i=0;i<25;i++) h.assertTrue(MagneticMotion.drive(bike,.24,-1),"Bike changes to the inner same-direction lane");
        var inner = track.project(new V3(bike.getX(),bike.getY(),bike.getZ())).lateral();
        h.assertTrue(Math.abs(inner + 1.75*facing) < .22,"Inner lane reached for either direction");
        MagneticMotion.drive(bike,.24,0);
        for (int i=0;i<20;i++) MagneticMotion.drive(bike,.24,-1);
        var limited = track.project(new V3(bike.getX(),bike.getY(),bike.getZ())).lateral();
        h.assertTrue(Math.abs(limited-inner) < .24,"A repeated lane change cannot cross the unpainted median");
        bike.setAssist(false);
        for (int i=0;i<27;i++) MagneticMotion.drive(bike,.24,-1);
        var manual = track.project(new V3(bike.getX(),bike.getY(),bike.getZ())).lateral();
        h.assertTrue(manual*facing <= -bike.model().width*.5+.02,"Manual magnetic grip also keeps the body on its side");
      }
      h.succeed();
    } finally {
      breakAsOwner(h, owner, a.getBlockPos());
      breakAsOwner(h, owner, b.getBlockPos());
    }
  }

  @GameTest(template = "empty", batch = "magnetic_anchor_authority")
  public static void onlyAnAuthorizedBreakRemovesMagneticLinks(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var a = anchor(h, new BlockPos(4, 5, 4), owner, Direction.UP, 0);
    var b = anchor(h, new BlockPos(4, 5, 24), owner, Direction.UP, 0);
    var c = anchor(h, new BlockPos(14, 5, 4), owner, Direction.UP, 0);
    var d = anchor(h, new BlockPos(14, 5, 24), owner, Direction.UP, 0);
    var n = MagneticNetwork.get(level);
    var kept = n.build(a, b, owner, 4);
    var removed = n.build(c, d, owner, 4);
    try {
      var stranger = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "StrangerQA"));
      stranger.setGameMode(GameType.CREATIVE);
      stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      h.assertTrue(!stranger.gameMode.destroyBlock(a.getBlockPos())
              && !level.getBlockState(a.getBlockPos()).isAir() && MagneticNetwork.live(level, kept),
          "Another player cannot break an anchor that carries someone else's magnetic track");
      level.setBlockAndUpdate(a.getBlockPos(), Blocks.AIR.defaultBlockState());
      h.assertTrue(MagneticNetwork.live(level, kept),
          "A non-player removal (explosion, piston, command) keeps the magnetic track");
      breakAsOwner(h, owner, c.getBlockPos());
      h.assertTrue(!MagneticNetwork.live(level, removed), "The owner's break removes the magnetic track");
      // The documented upgrade step: the owner deletes a track whose anchor is gone with the Hammer.
      var hammer = FakePlayerFactory.get(level, new GameProfile(owner, "OrphanDeleteQA"));
      hammer.setGameMode(GameType.CREATIVE);
      hammer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
      hammer.setPos(Vec3.atCenterOf(b.getBlockPos()));
      var delete = new CompoundTag();
      delete.putString("op", "MAGNETIC_DELETE");
      delete.putUUID("id", kept.id);
      delete.putLong("revision", kept.revision);
      MagneticNetwork.edit(hammer, delete);
      h.assertTrue(!MagneticNetwork.live(level, kept),
          "The owner can delete a magnetic track left behind by a non-player anchor removal");
    } finally {
      n.removeAt(level, a.getBlockPos());
      for (var marker : new RoadAnchorBlockEntity[] {b, c, d}) breakAsOwner(h, owner, marker.getBlockPos());
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_wheels")
  public static void magneticCarClimbsAndContinuesAcrossARealSharedAnchor(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var a = anchor(h, new BlockPos(5, 5, 5), owner, Direction.EAST, 0);
    var b = anchor(h, new BlockPos(5, 13, 5), owner, Direction.EAST, 0);
    var c = anchor(h, new BlockPos(5, 22, 5), owner, Direction.EAST, 0);
    var n = MagneticNetwork.get(level);
    var first = n.build(a, b, owner, 4);
    var second = n.build(b, c, owner, 4);
    try {
      var car = VehicleRegistration.TEST_COUPE.get().create(level);
      car.setModel(VehicleModel.CYBER_CYCLE);
      var start = first.at(1).point(0, .1);
      car.moveTo(start.x(), start.y(), start.z(), 0, -90);
      h.assertTrue(MagneticMotion.engage(car), "Bike acquires wall-facing grip");
      for (int tick = 0; tick < 19; tick++)
        h.assertTrue(MagneticMotion.drive(car, .45, 0), "Bike holds the climbing spline");
      h.assertTrue(car.getY() > first.at(first.length).position().y() + 1.4,
          "Bike traverses the vertical seam to the second track. Start " + start + ", end " + car.position()
              + ", seam " + first.at(first.length).position());
      h.assertTrue(Math.abs(car.getXRot()) >= 85, "Bike points toward the climb");

      var save = n.save(new CompoundTag(), level.registryAccess());
      var loaded = MagneticNetwork.load(save, level.registryAccess()).save(new CompoundTag(), level.registryAccess());
      h.assertTrue(save.equals(loaded), "Restart preserves magnetic links and orientations");
      h.assertTrue(MagneticNetwork.live(level, second), "Second span is indexed");
    } finally {
      for (var a0 : new RoadAnchorBlockEntity[] {a, b, c})
        breakAsOwner(h, owner, a0.getBlockPos());
    }
    h.assertTrue(!MagneticNetwork.live(level, first) && !MagneticNetwork.live(level, second),
        "Breaking an anchor removes its spans");
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_walk")
  public static void magneticWalkingContinuesThroughAnInvertedRoll(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var a = anchor(h, new BlockPos(5, 6, 4), owner, Direction.UP, 0);
    var b = anchor(h, new BlockPos(5, 6, 20), owner, Direction.UP, 0);
    b.adjustMagnetic(0, 360);
    var track = MagneticNetwork.get(level).build(a, b, owner, 4);
    try {
      var player = h.makeMockPlayer(GameType.SURVIVAL);
      var start = track.at(0).point(0, .06);
      player.moveTo(start.x(), start.y(), start.z(), 0, 0);
      for (int tick = 0; tick < 40; tick++) player.travel(new Vec3(0, 0, 1));
      var view = MagneticMotion.walkView(player, 1);
      h.assertTrue(view != null && view.up().dot(new V3(0, 1, 0)) < -.8,
          "Walking reaches the underside with local up inverted");
      h.assertTrue(player.getZ() > start.z() + 7.5 && MagneticMotion.supports(player),
          "The forward input advances the player and maintains support");

      var sprinter = h.makeMockPlayer(GameType.SURVIVAL);
      sprinter.moveTo(start.x(), start.y(), start.z(), 0, 0);
      sprinter.setSprinting(true);
      for (int tick = 0; tick < 40; tick++) sprinter.travel(new Vec3(0, 0, 1));
      h.assertTrue(sprinter.getZ() > player.getZ() + 2 && MagneticMotion.supports(sprinter),
          "Sprint input advances faster through the inverted part of the roll");
      double stopped = sprinter.getZ();
      sprinter.travel(Vec3.ZERO);
      h.assertTrue(Math.abs(stopped - sprinter.getZ()) < .001, "Releasing movement stops sprinting drift");

      var car = VehicleRegistration.TEST_COUPE.get().create(level);
      car.setModel(VehicleModel.RXR_DEMON);
      var entry = track.at(.5).point(0, .09);
      car.moveTo(entry.x(), entry.y(), entry.z(), 0, 0);
      h.assertTrue(MagneticMotion.engage(car), "Motorcycle grips the roll entry");
      for (int tick = 0; tick < 25; tick++)
        h.assertTrue(MagneticMotion.drive(car, .32, 0), "Motorcycle grips throughout the roll");
      h.assertTrue(car.getZ() > start.z() + 7.5 && Math.abs(MagneticMotion.roll(car)) > 145,
          "Motorcycle advances and inverts during the same roll");
    } finally {
      breakAsOwner(h, owner, a.getBlockPos());
      breakAsOwner(h, owner, b.getBlockPos());
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_walk_seam")
  public static void playerSprintsUpWallAcrossSharedAnchor(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var a = anchor(h, new BlockPos(5, 45, 5), owner, Direction.EAST, 0);
    var b = anchor(h, new BlockPos(5, 53, 5), owner, Direction.EAST, 0);
    var c = anchor(h, new BlockPos(5, 62, 5), owner, Direction.EAST, 0);
    var network = MagneticNetwork.get(level);
    var first = network.build(a, b, owner, 4);
    var second = network.build(b, c, owner, 4);
    try {
      var wall = b.getBlockPos();
      for (int dx : new int[]{-3, 3})
        for (int dz : new int[]{-3, 3})
          level.getChunk((wall.getX() + dx) >> 4, (wall.getZ() + dz) >> 4);
      var player = h.makeMockPlayer(GameType.SURVIVAL);
      double half = player.getBbHeight() * .5;
      var start = first.at(first.length - 2).point(0, half + .055).add(0, -half, 0);
      player.moveTo(start.x(), start.y(), start.z(), 0, -90);
      player.setSprinting(true);
      for (int tick = 0; tick < 22; tick++) {
        double before = player.getY();
        player.travel(new Vec3(0, 0, 1));
        double step = player.getY() - before;
        h.assertTrue(step > .06 && step < .30 && player.onGround() && MagneticMotion.supports(player),
            "Wall sprint stays attached and advances continuously, tick " + tick + ", step " + step
                + ", position " + player.position() + ", grip " + MagneticMotion.supports(player));
      }
      h.assertTrue(second.project(new V3(player.getX(), player.getY() + half, player.getZ()))
          .frame().distance() > 3, "Sprint crosses the shared anchor onto the next link");
    } finally {
      for (var marker : new RoadAnchorBlockEntity[] {a, b, c})
        breakAsOwner(h, owner, marker.getBlockPos());
    }
    h.succeed();
  }
  @GameTest(template = "empty", batch = "magnetic_junctions_and_boost")
  public static void magneticDockRoutesAndBoostEditsSurviveRoundTrip(GameTestHelper h) {
    var level = h.getLevel();
    var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "MagneticQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var owner = player.getUUID();
    var a = anchor(h, new BlockPos(13, 7, 3), owner, Direction.UP, 0);
    var b = anchor(h, new BlockPos(13, 7, 23), owner, Direction.UP, 0);
    var right = anchor(h, new BlockPos(4, 7, 13), owner, Direction.UP, 90);
    var left = anchor(h, new BlockPos(22, 7, 13), owner, Direction.UP, 270);
    var wall = anchor(h, new BlockPos(13, 20, 13), owner, Direction.EAST, 0);
    var above1 = anchor(h, new BlockPos(4, 12, 13), owner, Direction.UP, 90);
    var above2 = anchor(h, new BlockPos(22, 12, 13), owner, Direction.UP, 90);
    player.setPos(Vec3.atCenterOf(a.getBlockPos()).add(0, 2, 0));
    var network = MagneticNetwork.get(level);
    var trunk = network.build(a, b, owner, 7);
    var bridge = network.build(above1, above2, owner, 5);
    try {
      for (var end : new RoadAnchorBlockEntity[] {right, left, wall}) {
        var data = new CompoundTag();
        data.putUUID("track", trunk.id);
        data.putLong("revision", trunk.revision);
        data.putDouble("unit", .5);
        var request = new CompoundTag();
        request.putString("op", "MAGNETIC_BRANCH");
        request.put("start", data);
        request.putLong("b", end.getBlockPos().asLong());
        request.putDouble("width", 7);
        request.put("style", MagneticTrack.Style.DEFAULT.save());
        MagneticNetwork.edit(player, request);
      }
      var exits = MagneticNetwork.exits(level, trunk);
      h.assertTrue(exits.size() == 3, "The interior dock has three explicit exits, including a wall exit");
      h.assertTrue(MagneticNetwork.exits(level, bridge).isEmpty(), "Overlapping bridge stays independent");
      var rightExit = exits.stream().filter(exit -> exit.track().end.anchor().equals(right.getBlockPos())).findFirst().orElseThrow();
      var wallExit = exits.stream().filter(exit -> exit.track().end.anchor().equals(wall.getBlockPos())).findFirst().orElseThrow();
      var wallTurn = MagneticNetwork.turnout(level, trunk, 1, wallExit);
      h.assertTrue(wallTurn != null && wallTurn.frames().size() > 8
          && wallTurn.frames().getLast().up().dot(wallExit.track().at(wallTurn.departure()).up()) > .98,
          "The floor-to-wall exit has a continuous oriented turn");

      var bike = VehicleRegistration.TEST_COUPE.get().create(level);
      bike.setModel(VehicleModel.CYBER_CYCLE);
      bike.setAssist(true);
      var start = trunk.at(4).point(0, .09);
      bike.moveTo(start.x(), start.y(), start.z(), 0, 0);
      h.assertTrue(MagneticMotion.engage(bike), "Bike acquires the trunk");
      MagneticMotion.requestTurn(bike, 1);
      for (int step = 0; step < 24; step++)
        h.assertTrue(MagneticMotion.drive(bike, .4, 0), "Bike stays attached through an interior dock");
      var rightProjection = rightExit.track().project(new V3(bike.getX(), bike.getY(), bike.getZ()));
      h.assertTrue(rightProjection.frame().distance() > 3.5 && rightProjection.height() < .35,
          "Right turn joins the selected outgoing span");

      var edit = operation("MAGNETIC_EDIT", trunk);
      edit.putDouble("width", 7);
      edit.put("style", new MagneticTrack.Style(2, -1, false,
          new MagneticTrack.Boost(.25, .29, 0), false).save());
      MagneticNetwork.edit(player, edit);
      var changed = MagneticNetwork.tracks(level).stream().filter(link -> link.id.equals(trunk.id)).findFirst().orElseThrow();
      h.assertTrue(changed.boost(changed.length * .27, -1) && !changed.boost(changed.length * .27, 1)
          && changed.crossesBoost(changed.length * .23, -1, changed.length * .31, -1)
          && !changed.crossesBoost(changed.length * .23, 1, changed.length * .31, 1),
          "The marked lane alone triggers a short boost even when a tick crosses the whole zone");
      edit = operation("MAGNETIC_EDIT", changed);
      edit.putDouble("width", 7);
      edit.put("style", new MagneticTrack.Style(2, -1, true,
          new MagneticTrack.Boost(.25, .29, -1), false, 2, 1, 32, List.of(), 0,
          MagneticTrack.Marking.SOLID_DASHED, MagneticTrack.Marking.SHORT_DASHED).save());
      MagneticNetwork.edit(player, edit);
      var full = MagneticNetwork.tracks(level).stream().filter(link -> link.id.equals(trunk.id)).findFirst().orElseThrow();
      h.assertTrue(full.boost(full.length * .27, 1) && full.boost(full.length * .27, -1),
          "Full-width boost covers both lanes");
      h.assertTrue(full.style.medianMarking() == MagneticTrack.Marking.SOLID_DASHED
              && full.style.dividerMarking() == MagneticTrack.Marking.SHORT_DASHED,
          "The authoritative Hammer edit accepts both magnetic marking patterns");
      var saved = network.save(new CompoundTag(), level.registryAccess());
      h.assertTrue(saved.equals(MagneticNetwork.load(saved, level.registryAccess()).save(new CompoundTag(), level.registryAccess())),
          "Marking patterns, boost and junction attachments persist");
      var undo = new CompoundTag();
      undo.putString("op", "MAGNETIC_HISTORY");
      MagneticNetwork.edit(player, undo);
      h.assertTrue(MagneticNetwork.live(level, changed), "Undo restores the lane-specific boost");
      undo.putBoolean("redo", true);
      MagneticNetwork.edit(player, undo);
      h.assertTrue(MagneticNetwork.live(level, full) && MagneticNetwork.exits(level, full).size() == 3,
          "Redo restores full-width boost without losing branches");
    } finally {
      for (var anchor : new RoadAnchorBlockEntity[] {a, b, right, left, wall, above1, above2})
        breakAsOwner(h, owner, anchor.getBlockPos());
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_automatic_wall_junction")
  public static void hammerLinksFormAWallJunctionWithThreeRoutableExits(GameTestHelper h) {
    var level = h.getLevel();
    var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "WallForkQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var owner = player.getUUID();
    var min = h.absolutePos(new BlockPos(0, 0, 0));
    var max = h.absolutePos(new BlockPos(31, 0, 31));
    for (int x = Math.min(min.getX(), max.getX()) >> 4; x <= Math.max(min.getX(), max.getX()) >> 4; x++)
      for (int z = Math.min(min.getZ(), max.getZ()) >> 4; z <= Math.max(min.getZ(), max.getZ()) >> 4; z++)
        level.getChunk(x, z);
    var a = anchor(h, new BlockPos(23, 70, 3), owner, Direction.DOWN, 0);
    var b = anchor(h, new BlockPos(13, 63, 14), owner, Direction.EAST, 0);
    var c = anchor(h, new BlockPos(23, 53, 25), owner, Direction.UP, 0);
    var d = anchor(h, new BlockPos(25, 72, 24), owner, Direction.DOWN, 0);
    var e = anchor(h, new BlockPos(13, 77, 14), owner, Direction.EAST, 0);
    player.setPos(Vec3.atCenterOf(b.getBlockPos()).add(1, 0, 0));
    try {
      build(player, a, b);
      for (var target : new RoadAnchorBlockEntity[] {c, d, e}) build(player, b, target);
      var incoming = MagneticNetwork.tracks(level).stream()
          .filter(track -> track.start.anchor().equals(a.getBlockPos())).findFirst().orElseThrow();
      var exits = MagneticNetwork.exits(level, incoming);
      h.assertTrue(exits.size() == 3 && MagneticNetwork.armsAt(level, b.getBlockPos()) == 4,
          "Four ordinary Hammer links automatically share the wall junction");
      h.assertTrue(exits.stream().allMatch(exit -> exit.station() == incoming.length && exit.entry() == 0),
          "Every branch leaves the same physical B anchor");
      var decks = MagneticNetwork.junctionDecks(level, incoming);
      h.assertTrue(decks.size() == 1 && !decks.getFirst().triangles.isEmpty()
          && decks.getFirst().up.dot(new V3(1, 0, 0)) > .98, "The shared deck is oriented on the wall");
      player.setPos(Vec3.atCenterOf(b.getBlockPos()).add(0, 40, 0));
      var reached = new java.util.HashSet<UUID>();
      for (int choice = 0; choice < 3; choice++) {
        var bike = VehicleRegistration.TEST_COUPE.get().create(level);
        bike.setModel(VehicleModel.CYBER_CYCLE);
        var initial = incoming.at(incoming.length - 7);
        var start = initial.point(0, .08);
        var f = initial.forward();
        float yaw = (float) Math.toDegrees(Math.atan2(-f.x(), f.z()));
        float pitch = (float) -Math.toDegrees(Math.atan2(f.y(), f.horizontal()));
        bike.moveTo(start.x(), start.y(), start.z(), yaw, pitch);
        h.assertTrue(MagneticMotion.engage(bike), "Bike acquires the inverted approach");
        for (int press = 0; press <= choice; press++) MagneticMotion.requestTurn(bike, 1);
        UUID exitReached = null;
        for (int tick = 0; tick < 53 && exitReached == null; tick++) {
          h.assertTrue(MagneticMotion.drive(bike, .36, 0), "Bike keeps grip through wall route " + choice);
          var position = new V3(bike.getX(), bike.getY(), bike.getZ());
          for (var exit : exits) {
            var projection = exit.track().project(position);
            if (projection.frame().distance() > 5 && Math.abs(projection.lateral()) < .22
                && Math.abs(projection.height()) < .27 && Math.abs(projection.overhang()) < .23) {
              exitReached = exit.track().id;
              break;
            }
          }
        }
        var current = new V3(bike.getX(), bike.getY(), bike.getZ());
        var local = current.sub(incoming.at(incoming.length).position());
        var details = exits.stream().map(exit -> {
          var q = exit.track().project(current);
          return String.format(java.util.Locale.ROOT, "on %s: station %.2f, across %.2f, above %.2f, overhang %.2f",
              exit.track().end.anchor(), q.frame().distance(), q.lateral(), q.height(), q.overhang());
        }).toList();
        h.assertTrue(exitReached != null && reached.add(exitReached),
            "Cycling choices reaches a different physical branch, option " + choice
                + ", initial " + start.sub(incoming.at(incoming.length).position()) + ", local position " + local
                + ", speed " + MagneticMotion.speed(bike) + ", " + details);
      }
      var network = MagneticNetwork.get(level);
      var persisted = network.save(new CompoundTag(), level.registryAccess());
      h.assertTrue(persisted.equals(MagneticNetwork.load(persisted, level.registryAccess())
          .save(new CompoundTag(), level.registryAccess())), "Auto-junction needs only the saved shared anchor links");
      breakAsOwner(h, owner, c.getBlockPos());
      h.assertTrue(MagneticNetwork.armsAt(level, b.getBlockPos()) == 3
          && MagneticNetwork.exits(level, incoming).size() == 2, "Removing an arm updates the junction");
    } finally {
      for (var marker : new RoadAnchorBlockEntity[] {a, b, c, d, e})
        breakAsOwner(h, owner, marker.getBlockPos());
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_two_branch_fork")
  public static void hammerBuildsBothBranchesBeforeApproach(GameTestHelper h) {
    var level = h.getLevel();
    var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "MagneticForkQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var owner = player.getUUID();
    var a = universal(h, new BlockPos(16, 70, 20), owner, 0);
    var b = universal(h, new BlockPos(1, 70, 42), owner, 45);
    var c = universal(h, new BlockPos(31, 70, 42), owner, 315);
    var approach = universal(h, new BlockPos(16, 70, 2), owner, 0);
    var markers = java.util.List.of(a,b,c,approach);
    player.setPos(Vec3.atCenterOf(a.getBlockPos()));
    try {
      buildWithShoulders(player,a,b,.5);
      var first = MagneticNetwork.tracks(level).stream()
          .filter(track -> track.end.anchor().equals(b.getBlockPos())).findFirst().orElseThrow();
      h.assertTrue(MagneticNetwork.junctionDecks(level,first).isEmpty(), "One arm is a plain span");
      buildWithShoulders(player,a,c,1);
      var second = MagneticNetwork.tracks(level).stream()
          .filter(track -> track.end.anchor().equals(c.getBlockPos())).findFirst().orElseThrow();
      var decks = MagneticNetwork.junctionDecks(level,first);
      h.assertTrue(decks.size() == 1 && decks.getFirst().joins(second)
          && !decks.getFirst().triangles.isEmpty(), "The second Hammer link creates one shared fork deck");
      h.assertTrue(!decks.getFirst().shoulders.isEmpty()
          && first.widthAt(0) == 6 && second.widthAt(0) == 7,
          "Unequal shoulder widths grow the deck while sharing a fork band");
      h.assertTrue(MagneticNetwork.exits(level,first).stream().anyMatch(exit -> exit.track() == second),
          "Both branches share the same routing anchor");
      buildWithShoulders(player,approach,a,.5);
      var incoming = MagneticNetwork.tracks(level).stream()
          .filter(track -> track.start.anchor().equals(approach.getBlockPos())).findFirst().orElseThrow();
      var expanded = MagneticNetwork.junctionDecks(level,incoming);
      h.assertTrue(expanded.size() == 1 && expanded.getFirst().joins(first)
          && expanded.getFirst().joins(second) && MagneticNetwork.exits(level,incoming).size() == 2,
          "The approach feeds the same fork and exposes both exits");
      var save = MagneticNetwork.get(level).save(new CompoundTag(),level.registryAccess());
      h.assertTrue(save.equals(MagneticNetwork.load(save,level.registryAccess())
          .save(new CompoundTag(),level.registryAccess())), "Fork links round-trip through the existing save format");
      breakAsOwner(h, owner, approach.getBlockPos());
      h.assertTrue(MagneticNetwork.junctionDecks(level,first).getFirst().joins(second),
          "Removing the approach restores the original two-branch deck");
      breakAsOwner(h, owner, c.getBlockPos());
      h.assertTrue(MagneticNetwork.junctionDecks(level,first).isEmpty(),
          "Removing a branch restores the original plain span");
    } finally {
      for (var marker : markers)
        breakAsOwner(h, owner, marker.getBlockPos());
    }
    h.succeed();
  }

  private static RoadAnchorBlockEntity universal(GameTestHelper h,BlockPos offset,UUID owner,double yaw) {
    var position = h.absolutePos(offset);
    h.getLevel().setBlockAndUpdate(position,CreateRoads.ROAD_ANCHOR.get().defaultBlockState()
        .setValue(MagneticAnchorBlock.MAGNETIC,true));
    var marker = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(position);
    marker.placed(owner,yaw);
    h.assertTrue(MagneticTrack.Port.of(marker).magnetic(),
        "Universal anchor's magnetic mode is read by the track solver");
    return marker;
  }

  private static void buildWithShoulders(net.minecraft.server.level.ServerPlayer player,
      RoadAnchorBlockEntity from,RoadAnchorBlockEntity to,double shoulder) {
    var tag = new CompoundTag();
    tag.putString("op","MAGNETIC_BUILD");
    tag.putLong("a",from.getBlockPos().asLong());
    tag.putLong("b",to.getBlockPos().asLong());
    tag.putDouble("width",5);
    tag.put("style",MagneticTrack.Style.DEFAULT.withShoulder(shoulder).save());
    MagneticNetwork.edit(player,tag);
  }

  @GameTest(template = "empty", batch = "magnetic_full_loop")
  public static void motorcycleCompletesAWholeVerticalLoop(GameTestHelper h) {
    var level=h.getLevel();
    var owner=UUID.randomUUID();
    var network=MagneticNetwork.get(level);
    var anchors=new java.util.ArrayList<RoadAnchorBlockEntity>();
    var spans=new java.util.ArrayList<MagneticTrack>();
    var locations=java.util.List.of(new BlockPos(1,78,1),new BlockPos(1,78,11),
        new BlockPos(3,90,23),new BlockPos(5,102,11),new BlockPos(7,90,-1),
        new BlockPos(9,78,11),new BlockPos(9,78,23));
    Direction[] mounts={Direction.UP,Direction.UP,Direction.NORTH,Direction.DOWN,
        Direction.SOUTH,Direction.UP,Direction.UP};
    var along=java.util.List.of(new V3(0,0,1),new V3(0,0,1),new V3(0,1,0),new V3(0,0,-1),
        new V3(0,-1,0),new V3(0,0,1),new V3(0,0,1));
    try {
      for(int i=0;i<locations.size();i++) {
        level.getChunkAt(h.absolutePos(locations.get(i)));
        anchors.add(anchor(h,locations.get(i),owner,mounts[i],heading(mounts[i],along.get(i))));
      }
      for(int i=1;i<anchors.size();i++)
        spans.add(network.build(anchors.get(i-1),anchors.get(i),owner,3.5));
      var bike=VehicleRegistration.TEST_COUPE.get().create(level);
      bike.setModel(VehicleModel.CYBER_CYCLE);
      var start=spans.getFirst().at(1).point(0,.09);
      bike.moveTo(start.x(),start.y(),start.z(),0,0);
      h.assertTrue(MagneticMotion.engage(bike),"Bike engages the loop approach");
      var finish=spans.getLast();
      boolean inverted=false, exited=false;
      double peak=start.y();
      for(int i=0;i<600;i++) {
        h.assertTrue(MagneticMotion.drive(bike,.40,0),"Bike keeps grip through full loop, step " + i);
        inverted|=Math.abs(MagneticMotion.roll(bike))>145;
        peak=Math.max(peak,bike.getY());
        var p=finish.project(new V3(bike.getX(),bike.getY(),bike.getZ()));
        if(p.frame().distance()>5 && Math.abs(p.lateral())<1
            && Math.abs(p.height())<.3 && Math.abs(p.overhang())<.2) {
          exited=true;
          break;
        }
      }
      h.assertTrue(inverted && peak>start.y()+20 && exited,"Bike visits inverted apex and reaches offset exit");
      bike.discard();
    } finally {
      for(var marker:anchors) breakAsOwner(h, owner, marker.getBlockPos());
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_inversion_preset")
  public static void hammerBuildsAndRestoresASingleInversion(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var player = FakePlayerFactory.get(level,new GameProfile(owner,"InversionQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CreateRoads.TOOL.get()));
    var entry = anchor(h,new BlockPos(4,80,45),owner,Direction.UP,0);
    var preset = MagneticInversion.Preset.HALF_LOOP_TO_HALF_ROLL.defaults();
    var port = preset.suggestedEnd(MagneticTrack.Port.of(entry));
    level.getChunkAt(port.anchor());
    player.setPos(Vec3.atCenterOf(entry.getBlockPos()));
    var request = new CompoundTag();
    request.putString("op","MAGNETIC_BUILD");
    request.putLong("a",entry.getBlockPos().asLong());
    request.putLong("b",port.anchor().asLong());
    request.putUUID("inversionAnchor",entry.id());
    request.putDouble("width",7);
    request.put("style",new MagneticTrack.Style(2,-1,true,null,false).withShoulder(.5).save());
    request.put("inversion",preset.save());

    try {
      h.assertTrue(MagneticNetwork.canStartInversion(level,entry,List.of()),"Unused anchor accepts the preset");
      var draft = MagneticNetwork.buildPreview(player,request);
      h.assertTrue(level.isEmptyBlock(port.anchor()),"Preview leaves the exit position empty");
      MagneticNetwork.edit(player,request);
      var exit = (RoadAnchorBlockEntity)level.getBlockEntity(port.anchor());
      h.assertTrue(exit != null && exit.owner().equals(owner) && MagneticTrack.Port.of(exit).equals(port),
          "Build places the computed anchor with the correct owner and orientation");
      var track = MagneticNetwork.tracks(level).stream()
          .filter(link -> link.usesAnchor(entry.getBlockPos())).findFirst().orElseThrow();
      h.assertTrue(track.inversion.equals(preset) && track.frames.equals(draft.frames),
          "The server uses the preview geometry for one saved A-to-B link");
      h.assertTrue(!MagneticNetwork.canStartInversion(level,entry,List.of()),"A connected anchor cannot start a preset");
      boolean rejected = false;
      try { MagneticNetwork.buildPreview(player,request); }
      catch (IllegalArgumentException expected) { rejected = true; }
      h.assertTrue(rejected,"A replay at the now-connected anchor is rejected");
      h.assertTrue(MagneticTrack.load(track.save()).frames.equals(track.frames),"Saved links restore all inversion frames");

      for (int x = net.minecraft.util.Mth.floor(track.bounds.minX) >> 4;
           x <= net.minecraft.util.Mth.floor(track.bounds.maxX) >> 4; x++)
        for (int z = net.minecraft.util.Mth.floor(track.bounds.minZ) >> 4;
             z <= net.minecraft.util.Mth.floor(track.bounds.maxZ) >> 4; z++)
          level.getChunk(x,z);
      var bike = VehicleRegistration.TEST_COUPE.get().create(level);
      bike.setModel(VehicleModel.CYBER_CYCLE);
      var start = track.at(6).point(-1.75,.12);
      bike.moveTo(start.x(),start.y(),start.z(),0,0);
      h.assertTrue(MagneticMotion.engage(bike),"Bike attaches at the entry");
      boolean inverted = false, finished = false;
      double furthest = 0;
      for (int tick=0;tick<460;tick++) {
        h.assertTrue(MagneticMotion.drive(bike,.38,0),"Grip through the combined preset at tick " + tick);
        var station = track.project(new V3(bike.getX(),bike.getY(),bike.getZ())).frame();
        furthest = Math.max(furthest,station.distance());
        inverted |= station.up().y() < -.96;
        if (station.distance() > track.length-4) {
          finished = station.up().y() > .96;
          break;
        }
      }
      h.assertTrue(inverted && finished,"Bike passes the inverted section and exits upright. Reached "
          + furthest + " of " + track.length + " blocks. Inverted: " + inverted);
      bike.discard();

      var history = new CompoundTag();
      history.putString("op","MAGNETIC_HISTORY");
      MagneticNetwork.edit(player,history);
      h.assertTrue(MagneticNetwork.canStartInversion(level,entry,List.of()) && level.isEmptyBlock(port.anchor()),
          "Undo releases Anchor A and removes the generated exit");
      history.putBoolean("redo",true);
      level.setBlockAndUpdate(port.anchor(),Blocks.OBSIDIAN.defaultBlockState());
      MagneticNetwork.edit(player,history);
      h.assertTrue(level.getBlockState(port.anchor()).is(Blocks.OBSIDIAN)
          && MagneticNetwork.canStartInversion(level,entry,List.of()),"Redo preserves a block placed in the exit space");
      breakAsOwner(h, owner, port.anchor());
      MagneticNetwork.edit(player,history);
      h.assertTrue(MagneticNetwork.tracks(level).stream().anyMatch(link -> link.id.equals(track.id)
          && link.frames.equals(track.frames)),"Redo restores the same segment ID and frames");
      var restored = (RoadAnchorBlockEntity)level.getBlockEntity(port.anchor());
      h.assertTrue(restored != null && restored.id().equals(exit.id()) && MagneticTrack.Port.of(restored).equals(port),
          "Redo restores the exit's identity and orientation");
    } finally {
      breakAsOwner(h, owner, entry.getBlockPos());
      breakAsOwner(h, owner, port.anchor());
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_inversion_automatic_ceiling")
  public static void inversionPlacesCeilingExitOnlyIfSpaceIsClear(GameTestHelper h) {
    var level = h.getLevel();
    var owner = UUID.randomUUID();
    var player = FakePlayerFactory.get(level,new GameProfile(owner,"InversionCeilingQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CreateRoads.TOOL.get()));
    var entry = anchor(h,new BlockPos(12,80,8),owner,Direction.UP,0);
    var preset = MagneticInversion.Preset.HALF_LOOP.defaults();
    var port = preset.suggestedEnd(MagneticTrack.Port.of(entry));
    level.getChunkAt(port.anchor());
    player.setPos(Vec3.atCenterOf(entry.getBlockPos()));
    var request = new CompoundTag();
    request.putString("op","MAGNETIC_BUILD");
    request.putLong("a",entry.getBlockPos().asLong());
    request.putLong("b",port.anchor().asLong());
    request.putUUID("inversionAnchor",entry.id());
    request.putDouble("width",7);
    request.put("inversion",preset.save());

    try {
      level.setBlockAndUpdate(port.anchor(),Blocks.STONE.defaultBlockState());
      MagneticNetwork.edit(player,request);
      h.assertTrue(level.getBlockState(port.anchor()).is(Blocks.STONE)
          && MagneticNetwork.canStartInversion(level,entry,List.of()),"A blocked exit leaves the road and block untouched");
      breakAsOwner(h, owner, port.anchor());
      MagneticNetwork.edit(player,request);
      var exit = (RoadAnchorBlockEntity)level.getBlockEntity(port.anchor());
      h.assertTrue(exit != null && exit.getBlockState().is(CreateRoads.ROAD_ANCHOR.get())
          && MagneticTrack.Port.of(exit).equals(port) && port.mount() == Direction.DOWN,
          "A half loop generates a ceiling-mounted universal anchor");
    } finally {
      breakAsOwner(h, owner, entry.getBlockPos());
      breakAsOwner(h, owner, port.anchor());
    }
    h.succeed();
  }

  private static int heading(Direction mount,V3 tangent) {
    double best=-2;
    int result=0;
    for(int yaw=0;yaw<360;yaw+=15) {
      var d=dev.jonny.createroads.math.Snapping.direction(yaw);
      var v=mount.getRotation().transform((float)d.x(),0,(float)d.z(),new org.joml.Vector3f());
      double match=new V3(v.x,v.y,v.z).dot(tangent);
      if(match>best) {best=match;result=yaw;}
    }
    return result;
  }

  private static void build(net.minecraft.server.level.ServerPlayer player,
      RoadAnchorBlockEntity from, RoadAnchorBlockEntity to) {
    var tag = new CompoundTag();
    tag.putString("op", "MAGNETIC_BUILD");
    tag.putLong("a", from.getBlockPos().asLong());
    tag.putLong("b", to.getBlockPos().asLong());
    tag.putDouble("width", 5);
    MagneticNetwork.edit(player, tag);
  }

  private static CompoundTag operation(String name, MagneticTrack track) {
    var tag = new CompoundTag();
    tag.putString("op", name);
    tag.putUUID("id", track.id);
    tag.putLong("revision", track.revision);
    return tag;
  }

}
