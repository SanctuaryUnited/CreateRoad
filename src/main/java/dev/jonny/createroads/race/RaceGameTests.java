package dev.jonny.createroads.race;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class RaceGameTests {
  @GameTest(template="empty",batch="sanctuary_racing")
  public static void branchLayoutsRespectDedicatedTrackAndStreetRouteDirection(GameTestHelper helper) {
    var level=helper.getLevel();
    var network=RoadNetwork.get(level);
    var origin=helper.absolutePos(new BlockPos(4,57,4));
    var start=anchor(origin);
    var fork=anchor(origin.south(18));
    var asphalt=anchor(origin.south(36));
    var dirt=anchor(origin.south(36).east(19));
    var street=anchor(origin.south(58));
    var owner=UUID.randomUUID();
    var first=road(owner,start,fork,RoadSettings.Surface.RACETRACK_ASPHALT);
    var left=road(owner,fork,asphalt,RoadSettings.Surface.RACETRACK_ASPHALT);
    var right=road(owner,fork,dirt,RoadSettings.Surface.RACETRACK_DIRT);
    var streetRoad=road(owner,dirt,street,RoadSettings.Surface.ASPHALT);
    var roads=List.of(first,left,right,streetRoad);
    for(var road:roads)network.put(road);
    try {
      var route=RaceRoute.resolve(level,new RaceCourse("Rally",owner,List.of(start,fork,dirt,street),false,new CompoundTag()));
      helper.assertTrue(route.gates().size()==4 && route.roads().contains(right.id()) && !route.roads().contains(left.id()),
          "The saved branch selects only its own three segments");
      helper.assertTrue(route.samples().stream().anyMatch(f->f.junction() && f.surface()==RaceCourse.DIRT),
          "Route arrows begin at the selected junction opening");
      var reverse=RaceRoute.resolve(level,new RaceCourse("Reverse street",owner,List.of(street,dirt),false,new CompoundTag()));
      helper.assertTrue(reverse.gates().getFirst().forward().dot(route.gates().getLast().forward())<-.9,
          "A regular street follows the race order in both directions");
      boolean rejected=false;
      try {RaceRoute.resolve(level,new RaceCourse("Wrong way",owner,List.of(fork,start),false,new CompoundTag()));}
      catch(IllegalArgumentException expected) { rejected=true; }
      helper.assertTrue(rejected,"A dedicated track rejects reverse layouts");
    } finally {
      for(var road:roads)network.removeRoad(road.id());
    }
    helper.succeed();
  }

  private static RaceCourse.Anchor anchor(BlockPos pos){return new RaceCourse.Anchor(UUID.randomUUID(),pos);}

  private static RoadSpline road(UUID owner,RaceCourse.Anchor a,RaceCourse.Anchor b,RoadSettings.Surface surface) {
    var point=new V3(a.pos().getX()+.5,a.pos().getY(),a.pos().getZ()+.5);
    var end=new V3(b.pos().getX()+.5,b.pos().getY(),b.pos().getZ()+.5);
    double yaw=Math.toDegrees(Math.atan2(end.x()-point.x(),end.z()-point.z()));
    var settings=new RoadSettings(2,3.5,.5,surface,true,true,1,15,1,0,60);
    return new RoadSpline(UUID.randomUUID(),owner,0,List.of(
        new RoadControlPoint(point,yaw,0,0,1,12,a.id()),new RoadControlPoint(end,yaw,0,0,1,12,b.id())),
        settings,List.of());
  }
}
