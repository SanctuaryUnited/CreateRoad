package dev.jonny.createroads.gametest;

import com.sanctuary.roads.traffic.TrafficBlock;
import com.sanctuary.roads.traffic.TrafficMarker;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadControlPoint;
import dev.jonny.createroads.road.RoadJunction;
import dev.jonny.createroads.road.RoadNetwork;
import dev.jonny.createroads.road.RoadSettings;
import dev.jonny.createroads.road.RoadSpline;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class TrafficGameTests {
    private static final RoadSettings LANE=new RoadSettings(1,5,.6,RoadSettings.Surface.ASPHALT,
        false,true,1,15,1,0,30);

    @GameTest(template="empty",timeoutTicks=520,batch="road_traffic")
    public static void scheduledBusTurnsStopsAndWaitsForRiderAtDespawn(GameTestHelper h){
        var level=h.getLevel();
        var base=h.absolutePos(BlockPos.ZERO).above(72);
        var join=base.offset(4,0,30);
        var spawn=base.offset(4,0,12);
        var stop=join.offset(18,0,0);
        var exit=join.offset(30,0,0);
        var obstacle=join.east(11);
        level.setBlockAndUpdate(obstacle,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        for(int x=-16;x<=64;x+=16)for(int z=-16;z<=64;z+=16)
            level.getChunk(base.offset(x,0,z));
        // Adjacent test chunks may not be entity ticking until their tickets settle.
        for(int x=-16;x<=64;x+=16)for(int z=-16;z<=64;z+=16){
            var chunk=new net.minecraft.world.level.ChunkPos(base.offset(x,0,z));
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
        }
        UUID junctionId=UUID.randomUUID(), owner=UUID.randomUUID();
        var a=road(owner,base.offset(4,0,0),join,List.of(junctionId));
        var b=road(owner,join,join.offset(43,0,0),List.of(junctionId));
        var network=RoadNetwork.get(level);
        network.put(a);network.put(b);
        network.put(new RoadJunction(junctionId,point(join),
            List.of(new RoadJunction.Attachment(a.id(),0,1),new RoadJunction.Attachment(b.id(),0,0)),
            "T",Set.of(),""));
        network.refreshGeometry();
        level.setBlockAndUpdate(stop,TrafficBlock.STOP.get().defaultBlockState());
        level.setBlockAndUpdate(exit,TrafficBlock.DESPAWN.get().defaultBlockState());
        level.setBlockAndUpdate(spawn,TrafficBlock.SPAWN.get().defaultBlockState());
        var spawner=(TrafficMarker)level.getBlockEntity(spawn);
        spawner.select(VehicleModel.SC_TRANSIT_4207);
        spawner.configure(List.of(stop),"S1",false);
        var bus=spawner.dispatch(level);
        h.assertTrue(bus!=null,"Spawner dispatches a bus with a reachable scheduled stop");
        var rider=h.makeMockPlayer(GameType.CREATIVE);
        bus.interact(rider,InteractionHand.MAIN_HAND);
        h.assertTrue(bus.hasPassenger(rider)&&bus.driver()==null,"A player can board without taking control");
        h.assertTrue(bus.saveWithoutId(new CompoundTag()).contains("RoadTraffic"),"Traffic schedule is saved");
        h.startSequence()
            .thenWaitUntil(()->{
                h.assertTrue(bus.routeNext().startsWith("Now at"),"Bus has reached the stop ("+bus.position()+", "+bus.routeNext()+", "+bus.speed()+")");
                h.assertTrue(Math.abs(bus.getX()-(stop.getX()+.5))<.6,"Bus stopped at the correct station after turning");
            })
            .thenWaitUntil(()->h.assertTrue(bus.routeNext().equals("Out of service"),"Bus has completed its dwell"))
            .thenWaitUntil(()->h.assertTrue(Math.abs(bus.getX()-(exit.getX()+.5))<.6&&Math.abs(bus.speed())<.045,
                "Bus has reached the exit while occupied ("+bus.position()+", yaw "+bus.getYRot()+", speed "+bus.speed()+", target "+exit+")"))
            .thenIdle(8)
            .thenExecute(()->{
                h.assertTrue(!bus.isRemoved(),"Occupied traffic bus waits at the exit");
                rider.stopRiding();
            })
            .thenWaitUntil(()->h.assertTrue(bus.isRemoved(),"Unoccupied bus despawns"))
            .thenExecute(()->{
                level.setBlockAndUpdate(obstacle,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                network.removeJunction(junctionId);
                network.removeRoad(a.id());
                network.removeRoad(b.id());
                for(int x=-16;x<=64;x+=16)for(int z=-16;z<=64;z+=16){
                    var chunk=new net.minecraft.world.level.ChunkPos(base.offset(x,0,z));
                    level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED,chunk,2,chunk);
                }
            }).thenSucceed();
    }

    @GameTest(template="empty",batch="road_traffic")
    public static void scheduleRejectsUnconnectedOverlappingRoads(GameTestHelper h){
        var level=h.getLevel();
        var base=h.absolutePos(BlockPos.ZERO).above(108);
        var spawn=base.offset(0,0,9);
        var stop=base.offset(13,0,23);
        UUID owner=UUID.randomUUID();
        var a=road(owner,base,base.offset(0,0,40),List.of());
        var b=road(owner,base.offset(-18,0,23),base.offset(27,0,23),List.of());
        var network=RoadNetwork.get(level);
        network.put(a);network.put(b);network.refreshGeometry();
        level.setBlockAndUpdate(spawn,TrafficBlock.SPAWN.get().defaultBlockState());
        level.setBlockAndUpdate(stop,TrafficBlock.STOP.get().defaultBlockState());
        var marker=(TrafficMarker)level.getBlockEntity(spawn);
        marker.select(VehicleModel.FOCUS);
        marker.configure(List.of(stop),"Disconnected",false);
        h.assertTrue(marker.dispatch(level)==null,"Overlapping splines do not create a traffic connection");
        network.removeRoad(a.id());network.removeRoad(b.id());
        h.succeed();
    }

    private static RoadSpline road(UUID owner,BlockPos a,BlockPos b,List<UUID> nodes){
        double yaw=Math.toDegrees(Math.atan2(a.getX()-b.getX(),b.getZ()-a.getZ()));
        return new RoadSpline(UUID.randomUUID(),owner,1,
            List.of(new RoadControlPoint(point(a),yaw),new RoadControlPoint(point(b),yaw)),LANE,nodes);
    }
    private static V3 point(BlockPos pos){return new V3(pos.getX()+.5,pos.getY(),pos.getZ()+.5);}
}
