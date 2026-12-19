package dev.jonny.createroads.race;

import static org.junit.jupiter.api.Assertions.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadSettings;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class RaceCheckpointTest {
  @Test void forwardGateCoversEachLaneAndRejectsTheOppositeDirection() {
    var gate = new RaceCourse.Frame(new V3(10,4,20),new V3(0,0,1),new V3(1,0,0),
        new V3(0,1,0),7,RaceCourse.ASPHALT,false);
    assertTrue(gate.crossed(new V3(4,4,19),new V3(4,4,21)));
    assertFalse(gate.crossed(new V3(4,4,21),new V3(4,4,19)));
    assertFalse(gate.crossed(new V3(2,4,19),new V3(2,4,21)));
    assertFalse(gate.crossed(new V3(4,10,19),new V3(4,10,21)));
  }

  @Test void wallGateUsesTheTrackFrameInsteadOfWorldUp() {
    var gate = new RaceCourse.Frame(new V3(10,4,20),new V3(0,1,0),new V3(0,0,1),
        new V3(1,0,0),4,RaceCourse.MAGNETIC,true);
    assertTrue(gate.crossed(new V3(10,3,22),new V3(10,5,22)));
    assertFalse(gate.crossed(new V3(13,3,22),new V3(13,5,22)));
    assertEquals(gate,RaceCourse.sample(RaceCourse.sampleTag(gate)));
  }

  @Test void courseRoundTripPreservesAnchorOrderAndOptions() {
    var tag=new CompoundTag();
    tag.putInt("laps",5);
    tag.putInt("sky",13500);
    tag.putDouble("skySpeed",4);
    tag.putBoolean("boost",false);
    tag.putString("grid","single");
    var course=new RaceCourse("High Line",UUID.randomUUID(),List.of(
        new RaceCourse.Anchor(UUID.randomUUID(),new BlockPos(0,0,3)),
        new RaceCourse.Anchor(UUID.randomUUID(),new BlockPos(0,3,3)),
        new RaceCourse.Anchor(UUID.randomUUID(),new BlockPos(0,3,1))),true,tag);
    var stored=RaceCourse.load(course.save());
    assertEquals(course.anchors(),stored.anchors());
    assertEquals(5,stored.laps());
    assertEquals(13500,stored.sky());
    assertEquals(4,stored.skySpeed());
    assertFalse(stored.boost());
    assertEquals(0,stored.slot(0).side());
  }

  @Test void dedicatedRaceSurfacesAreOneWayAndLooseDirtUsesTheRallyHandlingFlag() {
    for(var surface:List.of(RoadSettings.Surface.RACETRACK_ASPHALT,RoadSettings.Surface.RACETRACK_DIRT)) {
      var settings=new RoadSettings(4,3.5,.5,surface,true,true,1,15,1,0,50);
      assertEquals(1,settings.flow());
      assertFalse(settings.centerMarkings());
      assertTrue(surface.racetrack());
    }
    assertTrue(RoadSettings.Surface.RACETRACK_DIRT.loose());
  }
}
