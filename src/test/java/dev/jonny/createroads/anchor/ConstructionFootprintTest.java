package dev.jonny.createroads.anchor;

import static org.junit.jupiter.api.Assertions.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class ConstructionFootprintTest {
  @Test void flatCurveClearsTheBoreWhileKeepingTheDeckAndShoulderBed() {
    UUID id=UUID.randomUUID();
    var road=new RoadSpline(id,id,0,List.of(
        new RoadControlPoint(new V3(.5,40.5,.5),0),
        new RoadControlPoint(new V3(-15.5,40.5,21.5),90)),RoadSettings.defaults(),List.of());
    var cut=ConstructionFootprint.conventional(road,null);
    assertFalse(cut.isEmpty());
    assertTrue(cut.stream().noneMatch(p->p.getY()<=40));
    var path=new RoadPath(road);
    for(double fraction:new double[]{.1,.5,.9}){
      var station=path.at(path.length*fraction);
      for(double lateral:new double[]{0,path.half(station)-.2}){
        var p=RoadMeshBuilder.edge(station,lateral,0);
        assertTrue(cut.contains(BlockPos.containing(p.x(),42,p.z())));
      }
    }
  }
}
