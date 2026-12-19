package dev.jonny.createroads.gametest;

import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.module.DynamicSupports;
import dev.jonny.createroads.module.MagneticTruss;
import dev.jonny.createroads.module.RoadAttachments;
import dev.jonny.createroads.module.RoadModule;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class DynamicSupportGameTests {
  @GameTest(template = "empty",batch = "dual_support_terrain")
  public static void mountsBothWaysThroughWaterAndReactsWhenAGroundPadIsRemoved(GameTestHelper h) {
    var level = h.getLevel();
    var base = h.absolutePos(new BlockPos(8,55,8));
    for (var p : BlockPos.betweenClosed(base.offset(-6,0,-1),base.offset(6,0,15))) {
      level.getChunkAt(p);
      level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
      level.setBlock(p.above(),Blocks.WATER.defaultBlockState(),2);
      level.setBlock(p.above(15),Blocks.STONE.defaultBlockState(),2);
    }
    var road = track(base.above(6),Direction.UP);
    var mounts = survey(road,h);
    h.assertTrue(mounts.stream().anyMatch(m -> !m.overhead() && m.face().position().y() == base.getY()+1),
        "An under-deck column reaches the lakebed");
    h.assertTrue(mounts.stream().anyMatch(m -> m.overhead() && m.portal() && m.face().position().y() == base.getY()+15),
        "A raised overhead frame terminates against the ceiling");
    var roof = mounts.stream().filter(MagneticTruss.Mount::overhead).count();
    var upsideDown = survey(track(base.above(8),Direction.DOWN),h);
    h.assertTrue(upsideDown.stream().anyMatch(m -> !m.overhead() && m.face().normal().y() == -1),
        "An inverted under-deck column points up");
    h.assertTrue(upsideDown.stream().anyMatch(m -> m.overhead() && m.face().normal().y() == 1),
        "An inverted overhead column points down");

    for (var p : BlockPos.betweenClosed(base.offset(-6,0,-1),base.offset(6,0,15)))
      level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
    var after = survey(road,h);
    h.assertTrue(after.stream().noneMatch(m -> !m.overhead() && m.face().position().y() >= base.getY()),
        "Removing a foundation clears mounts on the old surface");
    h.assertTrue(after.stream().filter(MagneticTruss.Mount::overhead).count() == roof,
        "Removing the lower mount leaves overhead supports alone");
    var profile = road.style.decorations().getFirst();
    h.assertTrue(RoadAttachments.validate(road.id,List.of(profile),Map.of(),Set.of()).equals(List.of(profile)),
        "The conventional attachment transaction accepts the same authored profile");
    h.assertTrue(MagneticTrack.Style.load(road.style.save()).equals(road.style),
        "Both-direction mode and the support profiles survive disk and network serialization");
    h.succeed();
  }

  @GameTest(template = "empty",batch = "dual_support_walls")
  public static void wallRoadFindsSeparateLateralMounts(GameTestHelper h) {
    var level = h.getLevel();
    var base = h.absolutePos(new BlockPos(8,70,8));
    for (var p : BlockPos.betweenClosed(base.offset(-6,-6,-1),base.offset(-6,6,15))) {
      level.getChunkAt(p);
      level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
      level.setBlock(p.east(12),Blocks.STONE.defaultBlockState(),2);
    }
    var wall = survey(track(base,Direction.EAST),h);
    h.assertTrue(wall.stream().anyMatch(m -> !m.overhead() && m.face().normal().x() == 1),
        "Back-side mounts reach the wall behind the road");
    h.assertTrue(wall.stream().anyMatch(m -> m.overhead() && m.face().normal().x() == -1),
        "The other profile reaches a wall on the driving side");
    h.succeed();
  }

  private static List<MagneticTruss.Mount> survey(MagneticTrack track,GameTestHelper h) {
    return MagneticTruss.survey(track,List.of(),MagneticApproach.NONE,MagneticTruss.roadTerrain(h.getLevel(),track.id));
  }

  private static MagneticTrack track(BlockPos a,Direction direction) {
    var id = UUID.randomUUID();
    var parameters = new HashMap<>(DynamicSupports.defaults(id).parameters());
    parameters.put("supportPlacement","BOTH");
    parameters.put("underDeckSupport",new DynamicSupports.Profile(DynamicSupports.Style.BOX,5,48,.24,
        DynamicSupports.MountStyle.PLATE,0x995533,0x774411,15).encode());
    parameters.put("overheadSupport",new DynamicSupports.Profile(DynamicSupports.Style.TWIN,6,24,.32,
        DynamicSupports.MountStyle.FLANGE,0x3388aa,0x4477bb,15).encode());
    var layer = new RoadModule(RoadModule.identity(id,MagneticTruss.TYPE),MagneticTruss.TYPE,List.of(id),parameters);
    var first = new MagneticTrack.Port(a,direction,0,0,0,true);
    var last = new MagneticTrack.Port(a.south(13),direction,0,0,0,true);
    var style = new MagneticTrack.Style(2,-1,true,null,false).withDecorations(List.of(layer));
    return new MagneticTrack(id,id,first,last,7,style,null,null,0,0,1);
  }
}
