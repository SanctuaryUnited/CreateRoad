package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadEmbankment;
import dev.jonny.createroads.anchor.RoadVegetation;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.network.RoadEditQueue;
import dev.jonny.createroads.network.ToolEdits;
import dev.jonny.createroads.road.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class EmbankmentGameTests {
  private static ServerPlayer player(GameTestHelper h, boolean wand) {
    var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"GradingQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(wand?CreateRoads.ROAD_WAND.get():CreateRoads.TOOL.get()));
    var at=h.absolutePos(new BlockPos(8,8,8));
    p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
    return p;
  }

  private static V3 center(BlockPos p) { return new V3(p.getX()+.5,p.getY(),p.getZ()+.5); }

  private static UUID token(ServerPlayer player) {
    try {
      var field=RoadVegetation.class.getDeclaredField("TOKENS");
      field.setAccessible(true);
      for(var e:((Map<?,?>)field.get(null)).entrySet()){
        var owner=e.getValue().getClass().getDeclaredMethod("player");
        owner.setAccessible(true);
        if(owner.invoke(e.getValue()).equals(player.getUUID()))return (UUID)e.getKey();
      }
      return null;
    } catch(ReflectiveOperationException failure) {
      throw new IllegalStateException(failure);
    }
  }

  @GameTest(template="empty",batch="embankment_history",timeoutTicks=1600)
  public static void layeredFillAndRoadUndoTogether(GameTestHelper h) throws Exception {
    var p=player(h,false);
    var level=h.getLevel();
    var n=RoadNetwork.get(level);
    var start=h.absolutePos(new BlockPos(8,9,2));
    var end=h.absolutePos(new BlockPos(8,9,14));
    var foundation=h.absolutePos(new BlockPos(8,4,8));
    var top=foundation.above(4);
    for(int y=1;y<=4;y++)h.setBlock(8,y,8,y==4?Blocks.RED_SAND:Blocks.RED_SANDSTONE);
    for(int y=5;y<=8;y++)level.setBlockAndUpdate(h.absolutePos(new BlockPos(8,y,8)),Blocks.AIR.defaultBlockState());
    var r=new RoadSpline(UUID.randomUUID(),p.getUUID(),0,
        List.of(new RoadControlPoint(center(start),0),new RoadControlPoint(center(end),0)),
        RoadSettings.defaults(),List.of());
    var command=new CompoundTag();
    command.putString("op","CREATE");
    command.put("road",RoadCodec.road(r));
    command.putBoolean("roadEmbankment",true);
    command.putBoolean("surfaceLayers",true);
    command.putInt("embankmentWidth",4);
    var preview=new CompoundTag();
    preview.putString("op","VEGETATION_PREVIEW");
    preview.putString("mode","BUILD");
    preview.put("command",command);
    RoadEditQueue.submit(p,preview);
    var stage=new AtomicInteger();
    h.succeedWhen(()->{
      if(stage.get()==0){
        UUID token=token(p);
        h.assertTrue(token!=null,"Waiting for an embankment confirmation");
        h.assertTrue(level.getBlockState(top).isAir(),"Preview leaves the world untouched");
        command.putUUID("vegetationToken",token);
        RoadEditQueue.submit(p,command);
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for confirmed grading");
      }
      h.assertTrue(!RoadEditQueue.busy(p),"Waiting for road transaction");
      if(stage.get()==1){
        h.assertTrue(n.road(r.id())!=null,"Road must be installed after confirmed grading");
        h.assertTrue(level.getBlockState(top).is(Blocks.RED_SAND),"Matches the local sand surface");
        h.assertTrue(level.getBlockState(top.below()).is(Blocks.RED_SANDSTONE),"Matches the local subsoil");
        var undo=new CompoundTag();
        undo.putString("op","TOOL_EDIT");
        undo.putString("action","UNDO");
        RoadEditQueue.submit(p,undo);
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for undo");
      }
      if(stage.get()==2){
        h.assertTrue(n.road(r.id())==null && level.getBlockState(top).isAir()
            && level.getBlockState(foundation).is(Blocks.RED_SAND),"Undo removes only the road and its fill");
        var redo=new CompoundTag();
        redo.putString("op","TOOL_EDIT");
        redo.putString("action","REDO");
        RoadEditQueue.submit(p,redo);
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for redo");
      }
      h.assertTrue(n.road(r.id())!=null && level.getBlockState(top).is(Blocks.RED_SAND),
          "Redo restores the road and surface block");
    });
  }

  @GameTest(template="empty",batch="embankment_wand",timeoutTicks=1600)
  public static void wandPasteBuildsWithManualFillAndUndoesBoth(GameTestHelper h) {
    var p=player(h,true);
    var level=h.getLevel();
    var network=RoadNetwork.get(level);
    p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Blocks.POLISHED_DEEPSLATE));
    var foundation=h.absolutePos(new BlockPos(8,4,8));
    var top=foundation.above(3);
    level.setBlockAndUpdate(foundation,Blocks.STONE.defaultBlockState());
    for(int dy=1;dy<=3;dy++)level.setBlockAndUpdate(foundation.above(dy),Blocks.AIR.defaultBlockState());
    var source=new RoadSpline(UUID.randomUUID(),p.getUUID(),0,List.of(
        new RoadControlPoint(new V3(0,0,-5),0),new RoadControlPoint(new V3(0,0,5),0)),
        RoadSettings.defaults(),List.of());
    var command=new CompoundTag();
    command.putString("op","TOOL_EDIT");
    command.putString("action","PASTE");
    command.put("blueprint",ToolEdits.encode(GeometryState.input(List.of(source),List.of(),List.of())));
    command.put("origin",RoadCodec.vector(new V3(0,0,0)));
    command.put("translation",RoadCodec.vector(center(top.above())));
    command.putBoolean("roadEmbankment",true);
    var preview=new CompoundTag();
    preview.putString("op","VEGETATION_PREVIEW");
    preview.putString("mode","BUILD");
    preview.put("command",command);
    RoadEditQueue.submit(p,preview);
    var stage=new AtomicInteger();
    h.succeedWhen(()->{
      if(stage.get()==0){
        var id=token(p);
        h.assertTrue(id!=null && level.getBlockState(top).isAir(),"Wand preview must leave terrain unchanged");
        command.putUUID("vegetationToken",id);
        RoadEditQueue.submit(p,command);
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for the confirmed blueprint");
      }
      h.assertTrue(!RoadEditQueue.busy(p),"Waiting for the Wand transaction");
      long roads=network.input().roads().values().stream().filter(r->r.owner().equals(p.getUUID())).count();
      if(stage.get()==1){
        h.assertTrue(roads==1 && level.getBlockState(top).is(Blocks.POLISHED_DEEPSLATE),
            "Blueprint and chosen solid fill arrive together");
        var undo=new CompoundTag();
        undo.putString("op","TOOL_EDIT");
        undo.putString("action","UNDO");
        RoadEditQueue.submit(p,undo);
        stage.incrementAndGet();
        h.assertTrue(false,"Waiting for Wand undo");
      }
      h.assertTrue(roads==0 && level.getBlockState(top).isAir(),"Wand undo removes road and fill");
    });
  }

  @GameTest(template="empty",batch="embankment_bridge")
  public static void bridgeAndLowerRoadAreExcludedFromFill(GameTestHelper h) {
    var p=player(h,false);
    var upper=new RoadSpline(UUID.randomUUID(),p.getUUID(),0,
        List.of(new RoadControlPoint(new V3(.5,80,-23.5),0),new RoadControlPoint(new V3(.5,80,24.5),0)),
        RoadSettings.defaults(),List.of());
    var lower=new RoadSpline(UUID.randomUUID(),p.getUUID(),0,
        List.of(new RoadControlPoint(new V3(-24.5,69,.5),270),new RoadControlPoint(new V3(25.5,69,.5),270)),
        RoadSettings.defaults(),List.of());
    var deck=new RoadModule(UUID.randomUUID(),"overpass",List.of(upper.id()),Map.of("from",".30","to",".70"));
    var input=GeometryState.input(List.of(upper),List.of(),List.of(deck));
    var columns=RoadEmbankment.columns(input,GeometryState.input(List.of(lower),List.of(),List.of()),8);
    h.assertTrue(columns.stream().anyMatch(p0->p0.getX()==0 && p0.getZ()==19 && p0.getY()==79),
        "Fill reaches the raised approach");
    h.assertTrue(columns.stream().noneMatch(p0->Math.abs(p0.getZ())<=4 && Math.abs(p0.getX())<=6),
        "Bridge and existing lower lanes remain open");
    h.succeed();
  }

  @GameTest(template="empty",batch="highway_blueprint_markings",timeoutTicks=400)
  public static void diamondVariantsKeepCrosswalksAndStopLines(GameTestHelper h) throws Exception {
    var p=player(h,true);
    var empty=GeometryState.input(List.of(),List.of(),List.of());
    var origin=h.absolutePos(new BlockPos(8,76,8));
    var gf=new GeometryFactory();
    for(var family:List.of("diamond","inverted_diamond","cloverleaf"))for(int lanes:new int[]{4,6,8}){
      var file="/data/create_roads/blueprints/"+family+"_"+lanes+".snbt";
      CompoundTag source;
      try(var stream=EmbankmentGameTests.class.getResourceAsStream(file)){
        source=TagParser.parseTag(new String(Objects.requireNonNull(stream).readAllBytes(),StandardCharsets.UTF_8));
      }
      p.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);
      var paste=new CompoundTag();
      paste.putString("op","TOOL_EDIT");
      paste.putString("action","PASTE");
      paste.putDouble("yaw",90);
      paste.put("blueprint",source);
      paste.put("origin",RoadCodec.vector(new V3(0,0,0)));
      paste.put("translation",RoadCodec.vector(center(origin)));
      var input=ToolEdits.prepare(p,paste,empty).operation().apply(empty);
      h.assertTrue(input.roads().values().stream().anyMatch(r->r.settings().lanes()==lanes),"Selected highway width");
      if(family.equals("cloverleaf")){
        h.assertTrue(input.roads().size()==10
            && input.roads().values().stream().filter(r->r.settings().lanes()==lanes).count()==2,
            "The widened cloverleaf retains both highways and eight ramps.");
        continue;
      }
      var terminals=input.junctions().values().stream().filter(j->j.kind().equals("cross")).toList();
      h.assertTrue(terminals.size()==2,"Two grade-separated ramp terminals");
      for(var j:terminals){
        var zone=gf.createPoint(new Coordinate()).buffer(60);
        var core=gf.createPoint(new Coordinate()).buffer(6);
        var paint=JunctionPaintBuilder.build(input.roads(),List.of(j),j.position(),zone,zone,core);
        var stops=paint.approaches().stream().filter(JunctionPaintBuilder.Approach::stopVisible).toList();
        h.assertTrue(paint.approaches().size()==4 && stops.size()==3
            && stops.stream().filter(a->input.roads().get(a.road()).settings().lanes()==2).count()==2,
            "Both crossroad approaches and the arriving off-ramp have stop lines");
        for(var approach:paint.approaches()){
          var a=j.attachments().stream().filter(it->it.road().equals(approach.road())).findFirst().orElseThrow();
          var r=input.roads().get(a.road());
          var path=new RoadPath(r);
          double anchor=path.distance(a.segment(),a.t());
          double first=anchor+approach.sign()*(approach.crosswalkNear()+.15);
          double last=anchor+approach.sign()*(approach.crosswalkFar()-.15);
          double width=r.settings().laneWidth()*r.settings().lanes()/2-.1;
          var crosswalk=markingBand(gf,path,j.position(),first,last,-width,width);
          double stripes=OverlayNGRobust.overlay(paint.white(),crosswalk,OverlayNG.INTERSECTION).getArea();
          h.assertTrue(stripes>width*.6,"Rendered zebra paint on each crossroad and ramp approach");

          if(approach.stopVisible()){
            h.assertTrue(approach.stop()>approach.crosswalkFar() && approach.incoming().size()==1,
                "The stop line sits before the crosswalk and covers only the approaching lane");
            var junctionSample=path.at(anchor);
            int lane=approach.incoming().getFirst();
            double left=path.boundary(lane,junctionSample)+.12;
            double right=path.boundary(lane+1,junctionSample)-.12;
            double near=anchor+approach.sign()*(approach.stop()+.05);
            double far=anchor+approach.sign()*(approach.stop()+.25);
            var stopLine=markingBand(gf,path,j.position(),near,far,left,right);
            double painted=OverlayNGRobust.overlay(paint.white(),stopLine,OverlayNG.INTERSECTION).getArea();
            h.assertTrue(painted>stopLine.getArea()*.9,"Rendered stop paint spans the approaching lane");
          } else h.assertTrue(approach.incoming().isEmpty(),"The outgoing on-ramp has no stop line");
        }
      }
    }
    h.succeed();
  }

  private static Polygon markingBand(GeometryFactory factory, RoadPath path, V3 origin,
      double start, double end, double left, double right) {
    var near=path.at(start);
    var far=path.at(end);
    var corners=new Coordinate[5];
    int index=0;
    for(var v:List.of(RoadMeshBuilder.edge(near,left,0),RoadMeshBuilder.edge(near,right,0),
        RoadMeshBuilder.edge(far,right,0),RoadMeshBuilder.edge(far,left,0)))
      corners[index++]=new Coordinate(v.x()-origin.x(),v.z()-origin.z());
    corners[4]=corners[0];
    return factory.createPolygon(corners);
  }

}
