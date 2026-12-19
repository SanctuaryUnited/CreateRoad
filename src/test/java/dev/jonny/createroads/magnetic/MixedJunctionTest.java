package dev.jonny.createroads.magnetic;

import static dev.jonny.createroads.magnetic.MagneticDeckMesh.Material.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadControlPoint;
import dev.jonny.createroads.road.RoadSettings;
import dev.jonny.createroads.road.RoadSpline;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class MixedJunctionTest {
  private static final MagneticTrack.Style STYLE = new MagneticTrack.Style(2,-1,true,null,false).withShoulder(1);

  @Test
  void shallowSharedAnchorForkStartsItsTransitionAfterTheShouldersClearInEitherBuildDirection() {
    var join = port(0,4,0,0,false);
    var ramp = port(20,4,32,315,true);
    var road = conventional(new V3(.5,4,.5),new V3(.5,4,41.5));
    for (boolean forward : new boolean[]{true,false}) {
      var track = track(forward ? join : ramp,forward ? ramp : join,STYLE);
      var approach = MagneticApproach.resolve(track,List.of(road));
      double clearance = forward ? approach.startClearance() : approach.endClearance();
      assertTrue(clearance > 8 && clearance < track.length - 3,"The overlap must extend beyond the original two blocks");
      var mesh = MagneticDeckMesh.build(track,List.of(),List.of(),approach);
      assertTrue(mesh.stream().anyMatch(f -> f.material() == TRANSITION));
      assertTrue(mesh.stream().anyMatch(f -> f.material() == STEEL));
      for (var face : mesh) {
        var center = face.a().add(face.b()).add(face.c()).add(face.d()).mul(.25);
        double station = track.project(center).frame().distance();
        double fromJoin = forward ? station : track.length - station;
        if (fromJoin < clearance - .5) assertEquals(ASPHALT,face.material());
        if (face.material() == TRANSITION) assertTrue(fromJoin > clearance + .5);
      }
    }
  }

  @Test
  void directContinuationAndSeparateDeckKeepTheShortApproach() {
    var track = track(port(0,4,0,0,false),port(0,4,24,0,true),STYLE);
    var behind = conventional(new V3(.5,4,-31.5),new V3(.5,4,.5));
    var stacked = conventional(new V3(.5,9,.5),new V3(.5,9,30.5));
    var approach = MagneticApproach.resolve(track,List.of(behind,stacked));
    assertEquals(0,approach.startClearance());
    assertEquals(0,approach.endClearance());
    assertEquals(behind.settings().width()*.5-.15,approach.alignedEdge(track,0,1),1e-8);
    assertEquals(track.widthAt(2)*.5-.15,approach.alignedEdge(track,2,1),1e-8);
  }

  @Test
  void markingDefaultsAndExplicitStylesPersistAndGenerateIndependentEmissiveStrokes() {
    var oldTag = STYLE.save();
    oldTag.remove("medianMarking");
    oldTag.remove("dividerMarking");
    assertEquals(MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Style.load(oldTag).medianMarking());
    assertEquals(MagneticTrack.Marking.DASHED,MagneticTrack.Style.load(oldTag).dividerMarking());

    var style = new MagneticTrack.Style(4,-1,true,null,false,4,1,32,List.of(),1,
        MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Marking.SHORT_DASHED);
    assertEquals(style,MagneticTrack.Style.load(style.save()));
    assertEquals(style.medianMarking(),style.withPaint(1,false).medianMarking());
    assertEquals(style.dividerMarking(),style.withShoulder(.5).dividerMarking());
    var track = track(port(0,4,0,0,true),port(0,4,24,0,true),style);
    var paint = MagneticDeckMesh.build(track,List.of(),List.of()).stream().filter(f -> f.material() == PAINT).toList();
    assertFalse(paint.isEmpty());
    assertFalse(PAINT.castsShadow());
    assertTrue(PAINT.luminous());
    assertTrue(STEEL.castsShadow());
    for (double station : new double[]{.3,1.1,1.8}) {
      var lateral = paint.stream().filter(face -> face.a().z() < station+.5 && face.b().z() > station+.5)
          .map(face -> (face.a().x()+face.d().x())*.5-.5).sorted().toList();
      var expected = station == 1.1 ? List.of(-.15,.15) : List.of(-3.5,-.15,.15,3.5);
      assertEquals(expected.size(),lateral.size());
      for (int i=0; i<expected.size(); i++) assertEquals(expected.get(i),lateral.get(i),1e-6);
    }
  }

  @Test
  void oddLaneAssignmentMovesTheMedianAndRoundTrips() {
    var a = port(0,4,0,0,true);
    var b = port(0,4,24,0,true);
    var defaultStyle = new MagneticTrack.Style(3,-1,true,null,false);
    var spareReverse = new MagneticTrack.Style(3,-1,true,null,false,3,1,32,List.of(),0,
        MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Marking.DASHED,false);
    for (var style : List.of(defaultStyle,spareReverse)) {
      var track = track(a,b,style);
      int median = style.extraForward() ? 2 : 1;
      assertEquals(median,style.medianBoundary());
      assertEquals(style,MagneticTrack.Style.load(style.save()));
      assertEquals(median-1,track.directionalLane(3,1,12));
      assertEquals(median,track.directionalLane(0,-1,12));
      double edge = track.laneEdge(median,12);
      assertEquals(edge-.5,track.trafficLateral(20,1,12,1),1e-6);
      assertEquals(edge+.5,track.trafficLateral(-20,-1,12,1),1e-6);
    }
    var single = track(a,b,MagneticTrack.Style.DEFAULT);
    assertFalse(single.hasMedian(12));
    assertEquals(0,single.trafficLateral(0,-1,12,1));
  }

  private static RoadSpline conventional(V3 a,V3 b) {
    return new RoadSpline(UUID.randomUUID(),UUID.randomUUID(),0,List.of(new RoadControlPoint(a,0),
        new RoadControlPoint(b,0)),RoadSettings.defaults(),List.of());
  }

  private static MagneticTrack track(MagneticTrack.Port a,MagneticTrack.Port b,MagneticTrack.Style style) {
    return new MagneticTrack(UUID.randomUUID(),UUID.randomUUID(),a,b,style.lanes()*3.5,style,null,null,0,0,1);
  }

  private static MagneticTrack.Port port(int x,int y,int z,double yaw,boolean magnetic) {
    return new MagneticTrack.Port(new BlockPos(x,y,z),Direction.UP,yaw,0,0,magnetic);
  }
}
