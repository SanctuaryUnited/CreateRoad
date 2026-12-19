package com.sanctuary.roads.traffic;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.VehicleModel;
import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class DispatchGameTests {
    @GameTest(template="empty", batch="dispatch_features")
    public static void stopPlacementOpensNamingAndPersistsName(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BlockPos.ZERO).above(10);
        var player = menuPlayer(h, pos);
        var state = TrafficBlock.STOP.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        TrafficBlock.STOP.get().setPlacedBy(level, pos, state, player, new ItemStack(TrafficBlock.STOP.get()));
        h.assertTrue(player.containerMenu instanceof StopNameMenu, "Placing the stop opens the naming menu");
        var menu = (StopNameMenu) player.containerMenu;
        h.assertTrue(menu.initialName().isEmpty(), "New stops open with a blank editable name");
        var stop = (TrafficMarker) level.getBlockEntity(pos);
        h.assertTrue(!menu.rename(menuPlayer(h, pos), "Wrong player"), "Another player cannot rename this stop");
        h.assertTrue(!menu.rename(player, "x".repeat(37)), "The server rejects overly long names");
        h.assertTrue(menu.rename(player, "  East Weigh Station  "), "The placer can save the name");
        var restored = new TrafficMarker(pos, state);
        restored.loadWithComponents(stop.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(restored.name().equals("East Weigh Station"), "The stop name survives a save and reload");
        h.assertTrue(TrafficMarker.stations(level, pos).contains(new TrafficMenu.Station(pos, restored.name())),
            "The new name appears in the route editor's stop list");
        player.setPos(pos.getX() + 12.5, pos.getY(), pos.getZ() + 0.5);
        h.assertTrue(!menu.rename(player, "Too far away"), "A remote naming request is rejected");
        var spawn = pos.east();
        var spawnState = TrafficBlock.BUS_SPAWN.get().defaultBlockState();
        level.setBlockAndUpdate(spawn, spawnState);
        player.containerMenu = player.inventoryMenu;
        TrafficBlock.BUS_SPAWN.get().setPlacedBy(level, spawn, spawnState, player, new ItemStack(TrafficBlock.BUS_SPAWN.get()));
        h.assertTrue(player.containerMenu == player.inventoryMenu, "A Bus Spawner does not open a stop naming prompt");
        h.succeed();
    }

    @GameTest(template="empty", batch="dispatch_features")
    public static void instructionEditorUpdatesTheSelectedSchedule(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BlockPos.ZERO).above(14);
        var other = pos.east(2);
        level.setBlockAndUpdate(pos, TrafficBlock.STOP.get().defaultBlockState());
        level.setBlockAndUpdate(other, TrafficBlock.STOP.get().defaultBlockState());
        ((TrafficMarker) level.getBlockEntity(pos)).rename("East Gate");
        ((TrafficMarker) level.getBlockEntity(other)).rename("East Gate");
        var player = menuPlayer(h, pos);
        var schedule = new ItemStack(TrafficBlock.SCHEDULE.get());
        player.getInventory().setItem(player.getInventory().selected, schedule);
        TrafficMenu.open(player, null, Component.literal("Vehicle Schedule"));
        var menu = (TrafficMenu) player.containerMenu;
        int selected = menu.stations().indexOf(new TrafficMenu.Station(other, "East Gate"));
        h.assertTrue(selected >= 0, "Duplicate names can be distinguished by location");
        int revision = menu.schedule().revision();
        var drive = new TrafficEditorPackets.EditStep(menu.containerId, revision, 0,
            VehicleSchedule.Kind.DRIVE.ordinal(), selected, 13, VehicleSchedule.Condition.LOADED.ordinal(), true);
        h.assertTrue(menu.editStep(player, drive), "The new instruction is saved");
        var edit = menu.schedule().steps().getFirst();
        h.assertTrue(edit.stop().equals(other) && edit.name().equals("East Gate") && edit.value() == 13
                && edit.condition() == VehicleSchedule.Condition.LOADED && edit.either(),
            "The server records the selected stop, timer and condition together");
        h.assertTrue(!menu.editStep(player, drive), "An edit from a stale schedule snapshot is rejected");
        var speed = new TrafficEditorPackets.EditStep(menu.containerId, menu.schedule().revision(), 0,
            VehicleSchedule.Kind.SPEED.ordinal(), -1, 42, VehicleSchedule.Condition.TIMER.ordinal(), false);
        h.assertTrue(menu.editStep(player, speed) && menu.schedule().steps().equals(List.of(VehicleSchedule.Step.speed(42))),
            "An existing instruction changes type without inserting a second row");
        h.succeed();
    }

    private static ServerPlayer menuPlayer(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "traffic-test"),
                ClientInformation.createDefault()) {
            @Override public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> data) {
                containerMenu = provider.createMenu(1, getInventory(), this);
                return OptionalInt.of(containerMenu.containerId);
            }
        };
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }

    @GameTest(template="empty",batch="dispatch_features")
    public static void scheduleSlotAndSpawnerSettingsSurviveSave(GameTestHelper h){
        var level=h.getLevel();
        BlockPos pos=h.absolutePos(BlockPos.ZERO).above(10);
        var station=pos.offset(3,0,3);
        level.setBlockAndUpdate(pos,TrafficBlock.TRUCK_SPAWN.get().defaultBlockState());
        level.setBlockAndUpdate(station,TrafficBlock.STOP.get().defaultBlockState());
        var marker=(TrafficMarker)level.getBlockEntity(pos);
        var item=new ItemStack(TrafficBlock.SCHEDULE.get());
        ((TrafficMarker)level.getBlockEntity(station)).addStopToSchedule(item,false);
        var data=VehicleSchedule.read(item);
        var schedule=new VehicleSchedule(data.dimension(),false,List.of(VehicleSchedule.Step.speed(25),
            data.steps().getFirst(),VehicleSchedule.Step.home()));
        schedule.write(item);
        h.assertTrue(marker.scheduleSlot().insertItem(0,item,false).isEmpty(),"Schedule enters the one-item slot");
        h.assertTrue(!marker.scheduleSlot().insertItem(0,item,false).isEmpty(),"Slot holds exactly one schedule");
        marker.home(station);
        marker.configureSpawner(TrafficMenu.INTERVAL,7);
        marker.configureSpawner(TrafficMenu.SPEED,-10);
        marker.configureSpawner(TrafficMenu.FLEET,0);
        var saved=marker.saveWithoutMetadata(level.registryAccess());
        var restored=new TrafficMarker(pos,marker.getBlockState());
        restored.loadWithComponents(saved,level.registryAccess());
        var stored=VehicleSchedule.read(restored.scheduleSlot().getStackInSlot(0));
        h.assertTrue(stored.equals(schedule),"Slot retains the schedule's ordered steps and repeat setting");
        h.assertTrue(restored.interval()==15&&restored.speed()==3&&!restored.fleet().contains(TrafficMenu.choices(marker.kind()).getFirst()),
            "Dispatch settings and chosen fleet persist");
        var visits=stored.visits(restored.home());
        h.assertTrue(visits.size()==2&&visits.getFirst().speed()==25&&visits.getLast().position().equals(station),
            "Speed step applies to the visit and Return Home uses the spawner's assigned stop");
        h.assertTrue(!restored.scheduleSlot().extractItem(0,1,false).isEmpty(),"Schedule can be removed");
        h.succeed();
    }

    @GameTest(template="empty",batch="dispatch_features")
    public static void multilaneRouteMergesForDirectRightAndYieldsBetweenApproaches(GameTestHelper h){
        var level=h.getLevel();
        var base=h.absolutePos(BlockPos.ZERO).above(154);
        V3 origin=new V3(base.getX()+.5,base.getY(),base.getZ()+.5);
        var network=RoadNetwork.get(level);
        UUID node=UUID.randomUUID();
        var southbound=road(origin.add(0,0,-55),origin,0,node);
        var westbound=road(origin,origin.add(-55,0,0),90,node);
        var eastbound=road(origin.add(-55,0,0),origin,-90,node);
        network.put(southbound);network.put(westbound);network.put(eastbound);
        network.put(new RoadJunction(node,origin,List.of(new RoadJunction.Attachment(southbound.id(),0,1),
            new RoadJunction.Attachment(westbound.id(),0,0),new RoadJunction.Attachment(eastbound.id(),0,1)),
            "T",Set.of(),""));
        var nav=new TrafficRoutes(network,3,8);
        var from=new TrafficRoutes.Spot(new TrafficRoutes.Lane(new RoadPath(southbound),1),11);
        var target=new TrafficRoutes.Spot(new TrafficRoutes.Lane(new RoadPath(westbound),0),22);
        // Locate normalizes spots to the same cached road paths the route planner uses.
        var route=nav.route(nav.locate(from.point(),0d),nav.locate(target.point(),90d));
        h.assertTrue(route!=null&&route.merges().size()==1&&route.movements().size()==1,
            "Route picks an upstream lane change and one direct right turn");
        var turn=route.movements().getFirst();
        h.assertTrue(turn.in().lane().index()==0&&turn.out().lane().index()==0,
            "Right turn links the outside approach and receiving lanes");
        var truck=VehicleRegistration.TEST_COUPE.get().create(level);
        truck.setModel(VehicleModel.TITAN);
        var turnIn=turn.in().point();
        truck.moveTo(turnIn.x(),turnIn.y(),turnIn.z(),0,0);
        level.addFreshEntity(truck);
        var other=VehicleRegistration.TEST_COUPE.get().create(level);
        other.setModel(VehicleModel.FOCUS);
        var contrary=new TrafficRoutes.Movement(node,(turn.approach()+2)%8,turn.in(),turn.out(),0,1);
        other.moveTo(origin.x()+10,origin.y(),origin.z()+15,0,0);
        level.addFreshEntity(other);
        h.assertTrue(IntersectionTraffic.permit(level,truck,turn,true),"First approach is admitted");
        h.assertTrue(!IntersectionTraffic.permit(level,other,contrary,true),"Other approach waits for clearance");
        var far=turn.out().point().add(turn.out().forward().mul(20));
        truck.moveTo(far.x(),far.y(),far.z(),90,0);
        h.startSequence().thenIdle(20).thenExecute(()->{
            truck.discard();
            h.assertTrue(IntersectionTraffic.permit(level,other,contrary,true),"Next approach may enter after clearance");
            other.discard();
            network.removeJunction(node);
            network.removeRoad(southbound.id());network.removeRoad(westbound.id());network.removeRoad(eastbound.id());
        }).thenSucceed();
    }

    @GameTest(template="empty",batch="dispatch_features")
    public static void stuckCleanupProtectsOccupants(GameTestHelper h){
        var level=h.getLevel();
        var source=h.absolutePos(BlockPos.ZERO).above(175);
        var car=VehicleRegistration.TEST_COUPE.get().create(level);
        car.setModel(VehicleModel.FOCUS);
        car.setPos(source.getCenter());
        car.beginTraffic(source,List.of(),"S1",false);
        var rider=h.makeMockPlayer(GameType.CREATIVE);
        h.assertTrue(rider.startRiding(car),"AI passenger can board");
        var traffic=new RoadTraffic(source,List.of(),"S1",false);
        var network=RoadNetwork.get(level);
        for(int i=0;i<1_240;i++)traffic.drive(car,level,network);
        h.assertTrue(!car.isRemoved(),"An occupied AI car survives the cleanup timer");
        rider.stopRiding();
        traffic.drive(car,level,network);
        h.assertTrue(car.isRemoved(),"An empty AI car is removed after the stuck timeout");
        h.succeed();
    }

    private static RoadSpline road(V3 from,V3 to,double yaw,UUID node){
        var lanes=new RoadSettings(2,3.5,.5,RoadSettings.Surface.ASPHALT,true,true,1,15,1,0,35)
            .withTrafficSide(RoadSettings.TrafficSide.RIGHT);
        // Two forward lanes, using the same one-way setting as an authored arterial.
        lanes=new RoadSettings(lanes.lanes(),lanes.laneWidth(),lanes.shoulder(),lanes.surface(),true,true,
            lanes.grid(),lanes.yawStep(),lanes.verticalGrid(),lanes.elevation(),lanes.speedLimit(),lanes.junctionMarkings(),
            lanes.trafficSide(),1,2,16,-1);
        return new RoadSpline(UUID.randomUUID(),UUID.randomUUID(),1,
            List.of(new RoadControlPoint(from,yaw),new RoadControlPoint(to,yaw)),lanes,List.of(node));
    }
}
