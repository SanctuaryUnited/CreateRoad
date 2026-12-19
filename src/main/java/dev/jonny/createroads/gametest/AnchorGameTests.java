package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class AnchorGameTests {
  private static ServerPlayer player(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "AnchorQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var pos = h.absolutePos(BlockPos.ZERO);
    p.setPos(pos.getX() + 8, pos.getY() + 6, pos.getZ() + 8);
    return p;
  }

  private static RoadAnchorBlockEntity anchor(
      GameTestHelper h, ServerPlayer p, int x, int y, int z) {
    var pos = h.absolutePos(new BlockPos(x, y, z));
    h.getLevel().setBlockAndUpdate(pos, CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
    var be = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(pos);
    be.placed(p.getUUID(), 0);
    return be;
  }

  private static RoadSpline road(ServerPlayer p, List<RoadControlPoint> pts) {
    return new RoadSpline(
        UUID.randomUUID(), p.getUUID(), 0, pts, RoadSettings.defaults(), List.of());
  }

  private static CompoundTag command(RoadSpline r) {
    var t = new CompoundTag();
    t.putString("op", "CREATE");
    t.put("road", RoadCodec.road(r));
    t.putBoolean("autoCrossings", true);
    return t;
  }

  @GameTest(batch = "anchor_create_slope", template = "empty", timeoutTicks = 6000)
  public static void anchorSectionsKeepNeighborsFlatAndPersist(GameTestHelper h) {
    var p = player(h);
    var a = anchor(h, p, 6, 4, 2);
    var b = anchor(h, p, 6, 4, 18);
    var c = anchor(h, p, 6, 12, 42);
    var flat = road(p, List.of(a.point(), b.point()));
    var slope = road(p, List.of(b.point(), c.point()));
    var n = RoadNetwork.get(h.getLevel());
    RoadEditQueue.submit(p, command(flat));
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for anchor construction");
          if (stage.get() == 0) {
            h.assertTrue(n.road(flat.id()) != null, "Anchor blocks must create a section");
            var t = command(slope);
            t.put(
                "connections",
                RoadCodec.connections(
                    List.of(
                        new RoadConnections.Request(
                            0, flat.id(), n.road(flat.id()).revision(), 0, 1, -1))));
            RoadEditQueue.submit(p, t);
            stage.set(1);
            h.assertTrue(false, "Waiting for connected slope");
          }
          var built = n.road(slope.id());
          h.assertTrue(built != null, "Connected slope must commit");
          h.assertTrue(built.junctions().size() == 1, "Shared anchor must have topology");
          for (var s : n.road(flat.id()).samples(.2))
            h.assertTrue(
                Math.abs(s.position().y() - a.point().position().y()) < 1e-8,
                "Slope must not pull flat neighbor into ground");
          h.assertTrue(
              Math.abs(built.tangent(0, 0).y()) < 1e-8 && Math.abs(built.tangent(0, 1).y()) < 1e-8,
              "Level slope ends must survive snapping");
          var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(
              loaded.road(built.id()).equals(built),
              "Slope/anchor settings must survive save/load");
          n.removeRoad(flat.id());
          n.removeRoad(slope.id());
          for (var j : new ArrayList<>(n.junctions()))
            if (j.attachments().stream()
                .anyMatch(at -> at.road().equals(flat.id()) || at.road().equals(slope.id())))
              n.removeJunction(j.id());
          n.refreshGeometry();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void forgedOrForeignAnchorReferencesAreRejected(GameTestHelper h) {
    var p = player(h);
    var a = anchor(h, p, 4, 4, 4);
    var b = anchor(h, p, 4, 4, 20);
    var foreign = road(p, List.of(a.point(), b.point()));
    a.placed(UUID.randomUUID(), 0);
    boolean rejected = false;
    try {
      RoadEditQueue.validateOnly(p, command(foreign));
    } catch (IllegalArgumentException ex) {
      rejected = true;
    }
    h.assertTrue(rejected, "Foreign marker ownership must be checked");
    h.succeed();
  }

  @GameTest(batch = "anchor_convert", template = "empty", timeoutTicks = 6000)
  public static void explicitLegacyConversionBuildsEditableSections(GameTestHelper h) {
    var p = player(h);
    var o = h.absolutePos(BlockPos.ZERO);
    var a = new V3(o.getX() + 6.5, o.getY() + 4, o.getZ() + 2.5);
    var r =
        road(
            p,
            List.of(
                new RoadControlPoint(a, 0),
                new RoadControlPoint(a.add(0, 3, 16), 0),
                new RoadControlPoint(a.add(4, 4, 32), 345)));
    var n = RoadNetwork.get(h.getLevel());
    n.put(r);
    n.refreshGeometry();
    var t = new CompoundTag();
    t.putString("op", "CONVERT_ANCHORS");
    t.putUUID("id", r.id());
    t.putLong("revision", r.revision());
    RoadEditQueue.submit(p, t);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for conversion");
          var segments = n.roads().stream().filter(v -> v.owner().equals(p.getUUID())).toList();
          h.assertTrue(segments.size() == 2, "Legacy curve must split into two editable sections");
          for (var s : segments) {
            int i = s.id().equals(r.id()) ? 0 : 1;
            for (double u : new double[] {0, .2, .5, .8, 1})
              h.assertTrue(
                  s.at(0, u).distance(r.at(i, u)) < 1e-7, "Conversion must preserve exact cubic");
          }
          segments.forEach(v -> n.removeRoad(v.id()));
          for (var node : new ArrayList<>(n.junctions()))
            if (node.attachments().stream()
                .anyMatch(at -> segments.stream().anyMatch(s -> s.id().equals(at.road()))))
              n.removeJunction(node.id());
          n.refreshGeometry();
        });
  }

  @GameTest(batch = "anchor_junction_markings", template = "empty", timeoutTicks = 6000)
  public static void intersectionMarkingsCommitWithoutChangingPavement(GameTestHelper h) {
    var p = player(h);
    var o = h.absolutePos(BlockPos.ZERO);
    var center = new V3(o.getX() + 8.5, o.getY() + 4, o.getZ() + 8.5);
    var a =
        road(
            p,
            List.of(
                new RoadControlPoint(center.add(0, 0, -24), 0),
                new RoadControlPoint(center.add(0, 0, 24), 0)));
    var b =
        road(
            p,
            List.of(
                new RoadControlPoint(center.add(-24, 0, 0), 270),
                new RoadControlPoint(center.add(24, 0, 0), 270)));
    var node =
        new RoadJunction(
            UUID.randomUUID(),
            center,
            List.of(
                new RoadJunction.Attachment(a.id(), 0, .5),
                new RoadJunction.Attachment(b.id(), 0, .5)),
            "CROSSING",
            Set.of(),
            "");
    var n = RoadNetwork.get(h.getLevel());
    n.put(a);
    n.put(b);
    n.put(node);
    n.refreshGeometry();
    var deck = n.geometry.forRoad(a.id()).getFirst().deck();
    var next =
        node.withLaneGuides(false).withMarkings(
            Map.of(
                JunctionApproachStyle.key(a.id(), 1),
                new JunctionApproachStyle(14, 18, 3, .5, .45, true, true, 20.25)));
    var t = new CompoundTag();
    t.putString("op", "JUNCTION_MARKINGS");
    t.putUUID("id", node.id());
    t.put("expected", RoadCodec.junction(node));
    t.put("junction", RoadCodec.junction(next));
    RoadEditQueue.submit(p, t);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for intersection customization");
          h.assertTrue(n.junction(node.id()).equals(next), "Custom offsets must commit");
          h.assertTrue(
              n.geometry.forRoad(a.id()).getFirst().deck().equals(deck),
              "Moving paint must preserve physical pavement");
          var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(
              loaded.junction(node.id()).equals(next),
              "Manual markings must survive saved network reload");
          n.removeRoad(a.id());
          n.removeRoad(b.id());
          n.removeJunction(node.id());
          n.refreshGeometry();
        });
  }

  @GameTest(batch = "anchor_vegetation", template = "empty", timeoutTicks = 6000)
  public static void confirmedVegetationClearingUsesRealPlayerProtection(GameTestHelper h)
      throws Exception {
    var p = player(h);
    var a = anchor(h, p, 6, 4, 2);
    var b = anchor(h, p, 6, 4, 18);
    var r = road(p, List.of(a.point(), b.point()));
    var flower = h.absolutePos(new BlockPos(6, 4, 9));
    var protectedFlower = h.absolutePos(new BlockPos(6, 4, 11));
    var crop = h.absolutePos(new BlockPos(7, 4, 10));
    for (var pos : List.of(flower, protectedFlower, crop))
      h.getLevel().setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
    h.getLevel().setBlockAndUpdate(flower, Blocks.DANDELION.defaultBlockState());
    h.getLevel().setBlockAndUpdate(protectedFlower, Blocks.POPPY.defaultBlockState());
    h.getLevel().setBlockAndUpdate(crop, Blocks.OAK_PLANKS.defaultBlockState());
    java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.BreakEvent>
        protection =
            e -> {
              if (e.getPos().equals(protectedFlower)) e.setCanceled(true);
            };
    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(protection);
    var preview = new CompoundTag();
    preview.putString("op", "VEGETATION_PREVIEW");
    var build = command(r);
    preview.put("command", build);
    RoadEditQueue.submit(p, preview);
    var field = RoadVegetation.class.getDeclaredField("TOKENS");
    field.setAccessible(true);
    var stage = new AtomicInteger();
    var n = RoadNetwork.get(h.getLevel());
    h.succeedWhen(
        () -> {
          if (stage.get() == 0) {
            Map<?, ?> tokens;
            try {
              tokens = (Map<?, ?>) field.get(null);
            } catch (IllegalAccessException ex) {
              throw new RuntimeException(ex);
            }
            h.assertTrue(!tokens.isEmpty(), "Waiting for vegetation scan");
            var entry =
                tokens.entrySet().stream()
                    .filter(
                        e -> {
                          try {
                            var method = e.getValue().getClass().getDeclaredMethod("player");
                            method.setAccessible(true);
                            return method.invoke(e.getValue()).equals(p.getUUID());
                          } catch (Exception ex) {
                            throw new RuntimeException(ex);
                          }
                        })
                    .findFirst();
            h.assertTrue(entry.isPresent(), "Waiting for this player's confirmation");
            h.assertTrue(
                h.getLevel().getBlockState(flower).is(Blocks.DANDELION),
                "Preview must never clear plants");
            var next = build.copy();
            next.putUUID("vegetationToken", (UUID) entry.get().getKey());
            RoadEditQueue.submit(p, next);
            stage.set(1);
            h.assertTrue(false, "Waiting for confirmed build");
          }
          h.assertTrue(
              !RoadEditQueue.busy(p) && n.road(r.id()) != null, "Confirmed road must build");
          h.assertTrue(
              h.getLevel().getBlockState(flower).isAir(),
              "Confirmed unprotected flower must clear");
          h.assertTrue(
              h.getLevel().getBlockState(protectedFlower).is(Blocks.POPPY),
              "Real breaking cancellation must protect flower");
          h.assertTrue(
              h.getLevel().getBlockState(crop).is(Blocks.OAK_PLANKS), "Structures must remain");
          net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(protection);
          n.removeRoad(r.id());
          n.refreshGeometry();
        });
  }
  @GameTest(batch="excavation_history",template="empty",timeoutTicks=6000)
  public static void retainedCutAndTerrainReplayTogether(GameTestHelper h) throws Exception {
    var p=player(h);
    var level=h.getLevel();
    var a=anchor(h,p,7,80,3);
    var b=anchor(h,p,7,80,20);
    p.setPos(a.getBlockPos().getX()+.5,a.getBlockPos().getY()+1,a.getBlockPos().getZ()+.5);
    var settings=new RoadSettings(2,3.5,.5,RoadSettings.Surface.ASPHALT,true,true,1,15,1,0,50);
    var road=new RoadSpline(UUID.randomUUID(),p.getUUID(),0,List.of(a.point(),b.point()),settings,List.of());
    var dirt=h.absolutePos(new BlockPos(7,81,9));
    var stone=h.absolutePos(new BlockPos(8,82,9));
    var handEdit=h.absolutePos(new BlockPos(8,81,10));
    var outside=h.absolutePos(new BlockPos(12,80,9));
    var bed=h.absolutePos(new BlockPos(7,79,9));
    level.setBlock(bed,Blocks.STONE.defaultBlockState(),2);
    for(var pos:BlockPos.betweenClosed(outside.north(6),outside.above(19).south(11)))
      level.setBlock(pos,Blocks.STONE.defaultBlockState(),2);
    level.setBlock(dirt,Blocks.DIRT.defaultBlockState(),2);
    level.setBlock(stone,Blocks.ANDESITE.defaultBlockState(),2);
    level.setBlock(handEdit,Blocks.GRAVEL.defaultBlockState(),2);
    var build=command(road);
    var scan=new CompoundTag();
    scan.putString("op","VEGETATION_PREVIEW");
    scan.putString("mode","RETAIN");
    scan.put("command",build);
    RoadEditQueue.submit(p,scan);
    var tokens=RoadVegetation.class.getDeclaredField("TOKENS");
    tokens.setAccessible(true);
    var network=RoadNetwork.get(level);
    var stage=new AtomicInteger();
    h.succeedWhen(()->{
      if(stage.get()==0){
        UUID token=confirmedToken(tokens,p);
        h.assertTrue(token!=null,"Waiting for retaining cut preview");
        h.assertTrue(level.getBlockState(dirt).is(Blocks.DIRT),"Scanning does not clear terrain");
        build.putUUID("vegetationToken",token);
        RoadEditQueue.submit(p,build);
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for cut commit");
      }
      h.assertTrue(!RoadEditQueue.busy(p),"Waiting for queued terrain edit");
      if(stage.get()==1){
        h.assertTrue(network.road(road.id())!=null,"Excavated spline is installed");
        h.assertTrue(level.getBlockState(dirt).isAir()&&level.getBlockState(stone).isAir(),"Cut clears the exact terrain");
        h.assertTrue(level.getBlockState(outside).is(Blocks.STONE),"Cut leaves adjacent retaining terrain");
        h.assertTrue(level.getBlockState(bed).is(Blocks.STONE),"Cut leaves the roadbed solid");
        var wall=network.modules().stream().filter(m->m.roads().contains(road.id())
            &&dev.jonny.createroads.module.TunnelProfile.retained(m)).findFirst().orElseThrow();
        h.assertTrue(wall.cutWall().stream().anyMatch(span->span.left()==outside.getY()+20),
            "Retaining profile reaches a 20-block uphill cut");
        h.assertTrue(wall.cutWall().getFirst().from()==0 && wall.cutWall().getLast().to()==1,
            "Continuous terrain is surveyed from the first anchor through the last");
        h.assertTrue(RoadCodec.module(RoadCodec.module(wall)).equals(wall),"Wall heights survive serialization");
        var reloaded=RoadNetwork.load(network.save(new CompoundTag(),null),null);
        h.assertTrue(reloaded.modules().contains(wall),"Full retaining coverage survives world-data reload");
        level.setBlock(handEdit,Blocks.GOLD_BLOCK.defaultBlockState(),2);
        terrainHistory(p,"UNDO");
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for excavation undo");
      }
      if(stage.get()==2){
        h.assertTrue(network.road(road.id())==null,"Undo removes the road and its wall");
        h.assertTrue(level.getBlockState(dirt).is(Blocks.DIRT)&&level.getBlockState(stone).is(Blocks.ANDESITE),
            "Undo restores original states");
        h.assertTrue(level.getBlockState(handEdit).is(Blocks.GOLD_BLOCK),"Undo preserves later block changes");
        terrainHistory(p,"REDO");
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for excavation redo");
      }
      h.assertTrue(network.road(road.id())!=null&&level.getBlockState(stone).isAir(),"Redo repeats the original cut");
      h.assertTrue(level.getBlockState(handEdit).is(Blocks.GOLD_BLOCK),"Redo also preserves the conflicting block");
      network.removeRoad(road.id());
    });
  }

  private static void terrainHistory(ServerPlayer p,String action){
    var request=new CompoundTag();
    request.putString("op","TOOL_EDIT");
    request.putString("action",action);
    RoadEditQueue.submit(p,request);
  }

  private static UUID confirmedToken(java.lang.reflect.Field tokens,ServerPlayer player){
    try{
      for(var entry:((Map<?,?>)tokens.get(null)).entrySet()){
        var owner=entry.getValue().getClass().getDeclaredMethod("player");
        owner.setAccessible(true);
        if(owner.invoke(entry.getValue()).equals(player.getUUID()))return (UUID)entry.getKey();
      }
      return null;
    }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
  }
}
