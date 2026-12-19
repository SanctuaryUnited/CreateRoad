package dev.jonny.createroads.gametest;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import dev.jonny.createroads.voxel.VoxelMesher;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class StackedBridgeGameTests {
  private static RoadSpline road(BlockPos anchor,double height,boolean parallel) {
    var start=new V3(anchor.getX()+.5,anchor.getY()+height,anchor.getZ()+.5);
    double yaw=parallel?0:270;
    var end=start.add(parallel?0:23,0,parallel?23:0);
    return new RoadSpline(UUID.randomUUID(),UUID.randomUUID(),0,
        List.of(new RoadControlPoint(start,yaw),new RoadControlPoint(end,yaw)),
        RoadSettings.defaults(),List.of());
  }

  private static RoadModule deck(RoadSpline road,Map<String,String> settings) {
    return new RoadModule(RoadModule.identity(road.id(),"overpass"),"overpass",
        List.of(road.id()),settings);
  }

  @GameTest(template="empty",batch="bridge_pier_stacking",timeoutTicks=200)
  public static void bridgeSupportsLandInPairsBeyondTheGuardrail(GameTestHelper h) {
    var at=h.absolutePos(new BlockPos(8,8,3));
    var lower=road(at,0,true);
    var upper=road(at,8,true);
    var ledge=deck(lower,Map.of("deckExtra","3.5","railSetback","2.5"));
    var bridge=deck(upper,Map.of("deckExtra","3","spacing","8","supportMode","STACKED"));
    var guardrail=new RoadModule(UUID.randomUUID(),"guardrail",List.of(lower.id()),Map.of());
    var view=new RoadNetwork();
    view.put(lower);
    view.put(upper);
    view.put(ledge);
    view.put(guardrail);
    view.refreshGeometry();
    var result=ModuleSupportPlanner.plan(bridge,upper,view,h.getLevel());
    h.assertTrue(result.piers().size()==6,"Each of the three stations gets a complete pair");
    var path=new RoadPath(lower);
    double rail=BridgeDeck.railEdge(path,path.at(3),List.of(ledge));
    double y=RoadMeshBuilder.edge(path.at(3),0,0).y();
    for(var pier:result.piers()) {
      double lateral=Math.abs(pier.center().x()-at.getX()-.5);
      h.assertTrue(Math.abs(pier.base()-y)<1e-6 && lateral-pier.width()/2>rail+.17,
          "The full pier lands beyond the lower rail and on the deck");
    }
    var restored=RoadCodec.module(RoadCodec.module(result));
    h.assertTrue(restored.equals(result),"Saved supports and mode round-trip");

    view.put(deck(lower,Map.of("deckExtra","3.5")));
    view.refreshGeometry();
    h.assertTrue(ModuleSupportPlanner.plan(bridge,upper,view,h.getLevel()).piers().isEmpty(),
        "Guardrails at the outside edge leave no landing room");
    view.removeModule(ledge.id());
    view.refreshGeometry();
    h.assertTrue(ModuleSupportPlanner.plan(bridge,upper,view,h.getLevel()).piers().isEmpty(),
        "Stacked supports disappear when their landing deck is absent");
    var cross=road(at.offset(-11,0,11),0,false);
    view.put(cross);
    view.put(deck(cross,Map.of("deckExtra","3.5","railSetback","2.5")));
    view.refreshGeometry();
    h.assertTrue(ModuleSupportPlanner.plan(bridge,upper,view,h.getLevel()).piers().isEmpty(),
        "A perpendicular bridge is not a landing deck");
    h.succeed();
  }

  @GameTest(template="empty",batch="bridge_under_deck_lighting",timeoutTicks=200)
  public static void bridgeLightingWorksInBothViewsAndCleansUp(GameTestHelper h) {
    var level=h.getLevel();
    var road=road(h.absolutePos(new BlockPos(8,10,3)),0,true);
    var deck=deck(road,Map.of("deckLights","true","deckLightSpacing","8","brightness","12"));
    var mesh=ModuleMeshBuilder.build(deck,road);
    h.assertTrue(!mesh.lights().isEmpty() && !mesh.emissive().isEmpty(),
        "Deck lights have fixture panels and world emission nodes");
    h.assertTrue(mesh.emissive().stream().allMatch(q->q.normal().y()<-.9),
        "Panels face down into the roadway");
    var voxel=VoxelMesher.structures(RoadMeshBuilder.sections(mesh.quads()),.25);
    var glow=VoxelMesher.details(RoadMeshBuilder.sections(mesh.emissive()),.0625,.25);
    h.assertTrue(!voxel.isEmpty() && !glow.isEmpty()
        && glow.stream().flatMap(section->section.quads().stream()).allMatch(q->q.normal().y()<-.99),
        "Voxel deck retains a separate, downward-facing light layer");

    var network=RoadNetwork.get(level);
    var v=mesh.lights().getFirst().position();
    var pos=BlockPos.containing(v.x(),v.y(),v.z());
    network.put(road);
    network.put(deck);
    network.refreshGeometry();
    h.startSequence().thenWaitUntil(()->h.assertTrue(level.getBlockState(pos).is(Blocks.LIGHT)
        && level.getBlockState(pos).getLightEmission(level,pos)==12,"Bridge light emits level 12"))
        .thenExecute(()->{network.removeModule(deck.id());network.removeRoad(road.id());network.refreshGeometry();})
        .thenWaitUntil(()->h.assertTrue(level.getBlockState(pos).isAir(),"Removing the deck removes owned lights"))
        .thenSucceed();
  }
}
