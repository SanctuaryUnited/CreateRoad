package dev.jonny.createroads.crossing;

import static org.junit.jupiter.api.Assertions.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class StreetRunningTest {
  private static final String DIM="minecraft:overworld";
  private static final double Y=64+RoadMeshBuilder.SURFACE_OFFSET;

  @Test
  void parallelAtGradeTracksProduceEmbeddedMeshRatherThanGateZones() {
    var road=new RoadSpline(UUID.randomUUID(),UUID.randomUUID(),0,
        List.of(new RoadControlPoint(new V3(0,64,-24),0),
            new RoadControlPoint(new V3(0,64,24),0)),RoadSettings.defaults(),List.of());
    var rail=new RailPath("median",DIM,List.of(new V3(.23,Y,-22),new V3(.23,Y,22)));
    var transverse=new RailPath("crossing",DIM,List.of(new V3(-18,Y,0),new V3(18,Y,0)));
    var upper=new RailPath("bridge",DIM,List.of(new V3(.23,Y+8,-22),new V3(.23,Y+8,22)));
    var side=new RailPath("separate",DIM,List.of(new V3(10,Y,-22),new V3(10,Y,22)));
    var candidates=new CrossingBuilder.Index(List.of(rail,upper,side,transverse));
    var module=CrossingBuilder.streetRunning(road,candidates);
    assertNotNull(module);
    assertTrue(CrossingData.street(module));
    assertEquals(1,CrossingData.paths(module).size());
    assertTrue(CrossingData.paths(module).getFirst().stream().allMatch(p->Math.abs(p.x()-.23)<1e-8 && Math.abs(p.y()-Y)<1e-8));
    var mesh=CrossingMesh.build(module,road,List.of(),List.of(module));
    assertTrue(!mesh.quads().isEmpty() && !mesh.collision().isEmpty());
    assertEquals(CrossingData.TYPE,CrossingBuilder.plan(road,candidates).type());
    assertNull(CrossingBuilder.plan(road,new CrossingBuilder.Index(List.of(rail))));
    assertNull(CrossingBuilder.streetRunning(road,new CrossingBuilder.Index(List.of(upper,side,transverse))));
  }
}
