package dev.jonny.createroads.gametest;

import com.sanctuary.roads.traffic.TrafficBlock;
import com.sanctuary.roads.traffic.TrafficMarker;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadControlPoint;
import dev.jonny.createroads.road.RoadNetwork;
import dev.jonny.createroads.road.RoadSettings;
import dev.jonny.createroads.road.RoadSpline;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class FreightGameTests {
    @GameTest(template="empty",timeoutTicks=250,batch="road_freight")
    public static void freightBuffersRespectTheLoggingTrailerLoadType(GameTestHelper h){
        var level=h.getLevel();
        var base=h.absolutePos(BlockPos.ZERO).above(132);
        var spawn=base.offset(0,0,22);
        var bay=spawn.offset(0,-1,-8);
        for(int z=-16;z<=48;z+=16)level.getChunkAt(base.offset(0,0,z));
        var lane=new RoadSettings(1,5,.5,RoadSettings.Surface.ASPHALT,false,true,1,15,1,0,35);
        var road=new RoadSpline(UUID.randomUUID(),UUID.randomUUID(),1,List.of(
            new RoadControlPoint(new V3(base.getX()+.5,base.getY(),base.getZ()+.5),0),
            new RoadControlPoint(new V3(base.getX()+.5,base.getY(),base.getZ()+55.5),0)),lane,List.of());
        var network=RoadNetwork.get(level);
        network.put(road);network.refreshGeometry();
        level.setBlockAndUpdate(spawn,TrafficBlock.SPAWN.get().defaultBlockState());
        level.setBlockAndUpdate(bay,TrafficBlock.LOADER.get().defaultBlockState());
        var marker=(TrafficMarker)level.getBlockEntity(spawn);
        marker.select(VehicleModel.SPEAR);
        marker.selectTrailer(VehicleModel.LOGGING_TRAILER);
        // Keep the test truck parked by giving it an unreachable schedule after dispatch.
        var truck=marker.dispatch(level);
        h.assertTrue(truck!=null&&truck.freightTrailer()!=null,"Spawner assembles a hitched freight rig");
        truck.beginTraffic(spawn,List.of(spawn.offset(12,0,4)),"Log haul",false);
        var trailer=truck.freightTrailer();
        var input=level.getCapability(Capabilities.ItemHandler.BLOCK,bay,Direction.NORTH);
        h.assertTrue(input!=null,"Loader exposes the block item handler used by automation");
        h.assertTrue(input.insertItem(0,new ItemStack(Items.OAK_LOG,48),false).isEmpty(),"Loading buffer accepts oak");
        h.assertTrue(input.insertItem(1,new ItemStack(Items.STRIPPED_OAK_LOG,16),false).isEmpty(),"Buffer accepts a second delivery");
        h.startSequence()
            .thenWaitUntil(()->h.assertTrue(trailer.cargoCount()==48,"Loader transfers only matching timber to the parked trailer"))
            .thenExecute(()->{
                h.assertTrue(trailer.visibleCargo().is(Items.OAK_LOG),"Rendered cargo uses the loaded block ID");
                h.assertTrue(input.getStackInSlot(1).getCount()==16,"Different wood product stays in the buffer");
                h.assertTrue(!trailer.cargoInventory().isItemValid(5,new ItemStack(Items.BIRCH_LOG)),"Different species is rejected");
                var save=trailer.saveWithoutId(new CompoundTag());
                h.assertTrue(save.contains("TrailerCargo"),"Cargo is saved on the trailer");
                level.setBlockAndUpdate(bay,TrafficBlock.UNLOADER.get().defaultBlockState());
            })
            .thenWaitUntil(()->h.assertTrue(trailer.cargoCount()==0,"Unloader clears the trailer"))
            .thenExecute(()->{
                var output=level.getCapability(Capabilities.ItemHandler.BLOCK,bay,Direction.NORTH);
                h.assertTrue(output.extractItem(0,64,false).getCount()==48,"Output preserves the full item count");
                h.assertTrue(trailer.cargoInventory().isItemValid(0,new ItemStack(Items.SPRUCE_PLANKS)),
                    "An empty trailer can switch to a new product");
                truck.discard();trailer.discard();network.removeRoad(road.id());
            }).thenSucceed();
    }
}
