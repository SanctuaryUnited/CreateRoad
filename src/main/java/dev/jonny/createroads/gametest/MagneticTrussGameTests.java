package dev.jonny.createroads.gametest;

import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.module.MagneticTruss;
import dev.jonny.createroads.module.RoadModule;
import java.util.List;
import java.util.Map;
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
public final class MagneticTrussGameTests {
  @GameTest(template = "empty", batch = "magnetic_truss_terrain")
  public static void trussFindsLakebedCeilingAndWallAndKeepsIndependentColors(GameTestHelper h) {
    var level = h.getLevel();
    var base = h.absolutePos(new BlockPos(8,50,8));
    // Two pads share a roof above the flat deck. The lower pad is covered with water.
    for (var p : BlockPos.betweenClosed(base.offset(-6,0,-1),base.offset(6,0,15))) {
      level.getChunkAt(p);
      level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
      level.setBlock(p.above(),Blocks.WATER.defaultBlockState(),2);
      level.setBlock(p.above(12),Blocks.STONE.defaultBlockState(),2);
    }
    for (var p : BlockPos.betweenClosed(base.offset(-6,2,-1),base.offset(-6,10,15))) {
      level.getChunkAt(p);
      level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
    }

    var wet = track(base.above(5),Direction.UP,"AUTO");
    var overhead = track(base.above(5),Direction.UP,"PREFER_OVERHEAD");
    var inverted = track(base.above(7),Direction.DOWN,"AUTO");
    var wall = track(base.above(5),Direction.EAST,"AUTO");
    var fromTerrain = MagneticTruss.terrain(level);
    for (var road : List.of(wet,overhead,inverted,wall)) {
      var mounts = MagneticTruss.survey(road,List.of(),MagneticApproach.NONE,fromTerrain);
      h.assertTrue(!mounts.isEmpty(),"Truss found terrain in each road orientation");
      for (var mount : mounts) {
        var face = mount.face();
        if (road == wet)
          h.assertTrue(face.position().y() == base.getY()+1 && face.normal().y() == 1,
              "Water is skipped and the lakebed takes the support");
        if (road == overhead || road == inverted)
          h.assertTrue(face.position().y() == base.getY()+12 && face.normal().y() == -1,
              "Overhead and inverted mounts use the ceiling underside");
        if (road == overhead)
          h.assertTrue(Math.abs(road.project(mount.start()).lateral()) > road.width*.5+.35,
              "An upright track keeps both hangers beyond its rail");
      }
      if (road == wall)
        h.assertTrue(mounts.stream().anyMatch(m -> m.face().normal().x() == 1),
            "A vertical deck can mount to the cliff when the wall is closer than the ground");
      var mesh = MagneticTruss.build(road,List.of(),MagneticApproach.NONE,mounts);
      h.assertTrue(mesh.stream().anyMatch(p -> (p.face().color()&0xffffff) == 0x336622)
              && mesh.stream().anyMatch(p -> (p.face().color()&0xffffff) == 0xaa4311),
          "Both independent steel and mount colors are used by the mesh");
      var loaded = MagneticTrack.Style.load(road.style.save());
      h.assertTrue(loaded.equals(road.style),"Colors, mount mode and truss coverage persist");
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "magnetic_long_truss")
  public static void trussBuildsLongColumnsAndHangers(GameTestHelper h) {
    var level = h.getLevel();
    var center = h.absolutePos(new BlockPos(9,166,8));
    var down = track(center,Direction.UP,"AUTO");
    var up = track(center,Direction.DOWN,"OVERHEAD_ONLY");
    for (var block : BlockPos.betweenClosed(center.offset(-5,-127,0),center.offset(5,-127,13))) {
      level.getChunkAt(block);
      level.setBlock(block,Blocks.STONE.defaultBlockState(),2);
      level.setBlock(block.above(255),Blocks.STONE.defaultBlockState(),2);
    }
    for (var road : List.of(down,up)) {
      var terrain = MagneticTruss.terrain(level);
      h.assertTrue(MagneticTruss.survey(road,List.of(),MagneticApproach.NONE,terrain).isEmpty(),
          "The regular search stops before the distant terrain");
      var extended = withRange(road,MagneticTruss.MAX_RANGE);
      var mounts = MagneticTruss.survey(extended,List.of(),MagneticApproach.NONE,terrain);
      h.assertTrue(!mounts.isEmpty() && mounts.stream().allMatch(m ->
          m.start().distance(m.face().position()) > 124 && m.start().distance(m.face().position()) <= 128
              && m.face().normal().y() == (road == down ? 1 : -1)),
          "Long columns and ceiling hangers reach terrain within 128 blocks");
      var mesh = MagneticTruss.build(extended,List.of(),MagneticApproach.NONE,mounts);
      h.assertTrue(mesh.stream().anyMatch(p -> p.face().a().distance(p.face().d()) > 123
              || p.face().a().distance(p.face().b()) > 123),
          "The generated beam reaches the mount on the distant surface");
      var saved = MagneticTrack.Style.load(extended.style.save());
      h.assertTrue(MagneticTruss.range(saved.decorations().getFirst()) == 128,"Long search range survives save and load");
    }
    h.succeed();
  }

  private static MagneticTrack withRange(MagneticTrack road,int range) {
    var layer = road.style.decorations().getFirst();
    var params = new java.util.HashMap<>(layer.parameters());
    params.put("trussRange",Integer.toString(range));
    var extended = new RoadModule(layer.id(),layer.type(),layer.roads(),params);
    return road.update(road.start,road.end,road.width,road.style.withDecorations(List.of(extended)),0,1);
  }

  private static MagneticTrack track(BlockPos a,Direction mount,String mode) {
    var id = UUID.randomUUID();
    var truss = new RoadModule(UUID.randomUUID(),MagneticTruss.TYPE,List.of(id),
        Map.of("spacing","5","trussMode",mode,"color",Integer.toString(0x336622),
            "secondaryColor",Integer.toString(0xaa4311)));
    var port = new MagneticTrack.Port(a,mount,0,0,0,true);
    var last = new MagneticTrack.Port(a.south(13),mount,0,0,0,true);
    return new MagneticTrack(id,id,port,last,7,new MagneticTrack.Style(2,-1,true,null,false)
        .withDecorations(List.of(truss)),null,null,0,0,1);
  }
}
