package dev.jonny.createroads.module;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.math.MagneticSpline;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadCodec;
import dev.jonny.createroads.road.RoadControlPoint;
import dev.jonny.createroads.road.RoadSettings;
import dev.jonny.createroads.road.RoadSpline;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DynamicSupportsTest {
  private static final V3 UP = new V3(0,1,0);
  private static final V3 FORWARD = new V3(0,0,1);
  private static final int UNDER = 0x883311, OVER = 0x2266bb;

  @Test
  void roundTripsIndependentSidesAndMatchingWithoutLosingTheSecondProfile() {
    var module = module(false);
    module.validate();
    var loaded = RoadCodec.module(RoadCodec.module(module));
    assertEquals(module,loaded);
    assertEquals(128,DynamicSupports.profile(loaded,false).range());
    assertEquals(64,DynamicSupports.profile(loaded,true).range());
    assertEquals(5,DynamicSupports.profile(loaded,false).spacing());
    assertEquals(6,DynamicSupports.profile(loaded,true).spacing());
    var match = module(true);
    assertEquals(DynamicSupports.profile(match,false),DynamicSupports.profile(match,true));
    assertEquals(OVER,DynamicSupports.storedProfile(match,true).primary());
    var id = UUID.randomUUID();
    assertEquals(DynamicSupports.Placement.UNDER_DECK,
        DynamicSupports.placement(DynamicSupports.defaults(id)));
  }

  @Test
  void bankWallInversionAndFullTwistUseOppositeLocalNormals() {
    var module = module(false);
    for (List<MagneticSpline.Node> nodes : List.of(
        List.of(node(0,0,0,FORWARD,26),node(0,0,20,FORWARD,26)),
        List.of(node(0,0,0,FORWARD,90),node(0,0,20,FORWARD,90)),
        List.of(node(0,0,0,FORWARD,180),node(0,0,20,FORWARD,180)),
        List.of(node(0,0,0,FORWARD,0),node(0,4,22,FORWARD,360)),
        List.of(node(0,0,0,FORWARD,0),node(4,8,18,UP,175),node(8,18,11,FORWARD.mul(-1),360)),
        List.of(node(0,0,0,FORWARD,0),node(0,10,10,UP,0),node(0,20,0,FORWARD.mul(-1),0),
            node(0,10,-10,UP.mul(-1),0),node(0,0,0,FORWARD,0)))) {
      var frames = MagneticSpline.sample(nodes,UP,.4);
      var path = path(frames);
      var mounts = DynamicSupports.survey(path,module,0,path.length(),(from,direction,range) ->
          new MagneticTruss.Hit(from.add(direction.mul(12)),direction.mul(-1)));
      assertFalse(mounts.isEmpty());
      assertTrue(mounts.stream().anyMatch(MagneticTruss.Mount::overhead));
      for (var mount : mounts) {
        var frame = path.frame().apply(mount.station());
        var extension = mount.face().position().sub(mount.start()).normalized();
        assertEquals(mount.overhead() ? 1 : -1,frame.up().dot(extension),1e-9);
        double lateral = Math.abs(mount.start().sub(frame.position()).dot(frame.right()));
        assertTrue(mount.overhead() ? lateral > 4.5 : lateral < 4);
      }
      var geometry = DynamicSupports.conventionalSections(path,module,mounts);
      assertTrue(geometry.stream().flatMap(section -> section.quads().stream())
          .allMatch(q -> q.normal().finite() && q.a().finite()));
    }
  }

  @Test
  void standardRoadFollowsItsSlopeAndBankAndKeepsOverheadTrussClearOfTraffic() {
    var module = module(false);
    var road = new RoadSpline(module.roads().getFirst(),UUID.randomUUID(),1,
        List.of(new RoadControlPoint(new V3(0,10,0),0,9),new RoadControlPoint(new V3(0,10,24),0,9)),
        RoadSettings.defaults(),List.of());
    var path = DynamicSupports.conventional(road,List.of(),.0625);
    var frame = path.frame().apply(0d);
    assertTrue(frame.up().y() < 1 && frame.up().y() > .97);
    var mounts = DynamicSupports.surveyConventional(path,module,(from,direction,range) ->
        new MagneticTruss.Hit(from.add(direction.mul(12)),direction.mul(-1)));
    assertFalse(mounts.isEmpty());
    var sections = DynamicSupports.conventionalSections(path,module,mounts);
    assertFalse(sections.isEmpty());
    for (var section : sections)
      for (var q : section.quads())
        for (var v : List.of(q.a(),q.b(),q.c(),q.d())) {
          var local = v.sub(frame.position());
          double y = local.dot(frame.up());
          double x = local.dot(frame.right());
          assertFalse(y > .01 && y < DynamicSupports.CLEARANCE && Math.abs(x) < path.half().applyAsDouble(0),
              "Structural mesh entered the vehicle clearance envelope");
        }
  }

  @Test
  void rejectsMissingTerrainAndObstructedColumnCorners() {
    var path = path(MagneticSpline.sample(List.of(node(0,0,0,FORWARD,0),node(0,0,18,FORWARD,0)),UP,.5));
    var module = module(false);
    assertTrue(DynamicSupports.survey(path,module,0,path.length(),(a,b,c) -> null).isEmpty());
    var blocked = new MagneticTruss.Survey() {
      public MagneticTruss.Hit find(V3 start,V3 direction,double range) {
        return new MagneticTruss.Hit(start.add(direction.mul(8)),direction.mul(-1));
      }
      public boolean clear(V3 start,V3 end) { return start.distance(end) < 7; }
    };
    assertTrue(DynamicSupports.survey(path,module,0,path.length(),blocked).isEmpty());
  }

  private static DynamicSupports.Path path(List<MagneticSpline.Frame> frames) {
    var length = frames.getLast().distance();
    return new DynamicSupports.Path(length,.42,frames.stream().map(MagneticSpline.Frame::distance).toList(),
        d -> {
          var f = frames.stream().min(java.util.Comparator.comparingDouble(frame -> Math.abs(frame.distance()-d))).orElseThrow();
          return new MagneticSpline.Frame(f.position(),f.forward(),f.right(),f.up(),d);
        }, d -> 4, d -> false);
  }

  private static MagneticSpline.Node node(double x,double y,double z,V3 direction,double roll) {
    return new MagneticSpline.Node(new V3(x,y,z),direction,roll);
  }

  private static RoadModule module(boolean match) {
    var id = UUID.randomUUID();
    var under = new DynamicSupports.Profile(DynamicSupports.Style.BOX,5,128,.32,
        DynamicSupports.MountStyle.FLANGE,UNDER,0x476651,15);
    var over = new DynamicSupports.Profile(DynamicSupports.Style.TWIN,6,64,.24,
        DynamicSupports.MountStyle.SOCKET,OVER,0xccaa33,15);
    var params = new HashMap<>(DynamicSupports.defaults(id).parameters());
    params.put("supportPlacement","BOTH");
    params.put("matchSupports",Boolean.toString(match));
    params.put(DynamicSupports.key(false),under.encode());
    params.put(DynamicSupports.key(true),over.encode());
    return new RoadModule(RoadModule.identity(id,MagneticTruss.TYPE),MagneticTruss.TYPE,List.of(id),params);
  }
}
