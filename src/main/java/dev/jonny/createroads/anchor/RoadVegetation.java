package dev.jonny.createroads.anchor;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.collision.RoadCollisionRaster;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.module.TunnelProfile;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Immutable footprint preparation on a worker, bounded world reads/removal on server ticks. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class RoadVegetation {
  public enum Mode {
    DECORATION, EXCAVATE, RETAIN, LINING, BUILD;
    boolean excavates() { return this==EXCAVATE||this==RETAIN; }
  }

  private static final class Work {
    final ServerPlayer player;
    final ServerLevel level;
    final CompoundTag command;
    final Future<Footprint> future;
    final long expiry;
    final Mode mode;
    final RoadSpline road;
    final RoadModule tunnel;
    final List<?> geometry;
    UUID previewId;
    long embankmentEpoch = -1;
    BlockState fillMaterial;
    Iterator<BlockPos> fillColumns;
    final Map<BlockPos, TerrainDelta.Change> fill = new LinkedHashMap<>();
    final Map<BlockPos, BlockState> foundations = new LinkedHashMap<>();
    Iterator<BlockPos> scan;
    Map<BlockPos, List<V3>> deck;
    Set<BlockPos> cells;
    List<RoadCollisionRaster.Box> shellClaims;
    final Set<BlockPos> blocked = new LinkedHashSet<>();
    final Set<BlockPos> denied = new LinkedHashSet<>();
    final Map<BlockPos, BlockState> found = new LinkedHashMap<>();

    Work(ServerPlayer p, CompoundTag c, Future<Footprint> f, long e, Mode mode,RoadSpline road,
        RoadModule tunnel,List<?> geometry) {
      this.mode=mode;
      this.road=road;
      this.tunnel=tunnel;
      this.geometry=geometry;
      player = p;
      level = p.serverLevel();
      command = c;
      future = f;
      expiry = e;
    }
  }

  private record Confirmation(
      UUID player,
      ResourceKey<Level> dimension,
      CompoundTag command,
      Map<BlockPos, BlockState> plants,
      List<TunnelProfile.WallSpan> walls,
      Set<BlockPos> cells,
      BlockPos obstruction,
      Mode mode,
      List<?> geometry,
      Map<BlockPos, TerrainDelta.Change> fill,
      Map<BlockPos, BlockState> foundations,
      long embankmentEpoch,
      long expiry) {}

  private static final Map<UUID, Work> WORK = new HashMap<>();
  private static final Map<UUID, Confirmation> TOKENS = new HashMap<>();

  private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> CLEARABLE_VEGETATION =
      net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
          net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "clearable_vegetation"));

  public static boolean removable(BlockState state) {
    return state.is(CLEARABLE_VEGETATION)
        || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
        || state.getBlock() instanceof net.minecraft.world.level.block.FlowerBlock
        || state.getBlock() instanceof net.minecraft.world.level.block.TallFlowerBlock;
  }

  private record Footprint(Set<BlockPos> cells, Map<BlockPos, List<V3>> deck,
      List<RoadCollisionRaster.Box> shellClaims, List<BlockPos> fillColumns) {
    Footprint(Set<BlockPos> cells,Map<BlockPos,List<V3>> deck){this(cells,deck,List.of());}
    Footprint(Set<BlockPos> cells,Map<BlockPos,List<V3>> deck,List<RoadCollisionRaster.Box> claims){
      this(cells,deck,claims,List.of());
    }
  }

  public static Set<BlockPos> footprint(RoadSpline road) {
    return prepare(road).cells;
  }

  private static Footprint prepare(RoadSpline road) {
    return prepare(road, RoadCollisionRaster.build(road));
  }

  private static Footprint prepare(RoadSpline road, List<RoadCollisionRaster.Box> boxes) {
    var cells = new LinkedHashSet<BlockPos>();
    var deck = new HashMap<BlockPos, List<V3>>();
    for (var b : boxes) {
      double cx = (b.x0() + b.x1()) / 2, cz = (b.z0() + b.z1()) / 2;
      int x = (int) Math.floor(cx), z = (int) Math.floor(cz);
      var pos = BlockPos.containing(cx, b.y1(), cz);
      deck.computeIfAbsent(pos, k -> new ArrayList<>()).add(new V3(cx, b.y1(), cz));
      for (int y = (int) Math.floor(b.y1() - .12); y <= (int) Math.floor(b.y1() + 1.8); y++)
        cells.add(new BlockPos(x, y, z));
    }
    if (cells.size() > 65536)
      throw new IllegalArgumentException("Vegetation preview is too large; use a shorter section.");
    return new Footprint(Set.copyOf(cells), deck);
  }

  private static CompoundTag canonical(CompoundTag t) {
    var c = t.copy();
    c.remove("requestId");
    c.remove("vegetationToken");
    return c;
  }

  public static void preview(ServerPlayer p, CompoundTag request) {
    try {
      var command = request.getCompound("command").copy();
      Mode mode=request.contains("mode")?Mode.valueOf(request.getString("mode")):Mode.DECORATION;
      boolean magnetic=command.getString("op").startsWith("MAGNETIC_");
      var track=magnetic?MagneticNetwork.buildPreview(p,command):null;
      boolean paste=command.getString("op").equals("TOOL_EDIT") && command.getString("action").equals("PASTE");
      boolean fill=command.getBoolean("roadEmbankment");
      if(fill && !canFill(command)) throw new IllegalArgumentException("Embankments require a regular road.");
      var r=magnetic || paste ? null : RoadEditQueue.previewRoad(p,command);
      var network=RoadNetwork.get(p.serverLevel());
      var before=network.input();
      var imported=paste ? RoadEditQueue.previewPaste(p,command,before) : null;
      var tunnel=r==null ? null : tunnel(p,command,r);
      var draftModules=new LinkedHashMap<>(before.modules());
      if(r!=null && command.getBoolean("replaceAttachments"))
        draftModules.values().removeIf(m->m.attachment() && m.roads().contains(r.id()));
      for(var value:command.getList("modules",10)){
        var m=RoadCodec.module((CompoundTag)value);
        draftModules.put(m.id(),m);
      }
      var fillInput=imported!=null ? imported : r==null ? null
          : GeometryState.input(List.of(r),List.of(),draftModules.values().stream()
              .filter(m->m.roads().contains(r.id())).toList());
      int slope=Math.clamp(command.getInt("embankmentWidth"),0,12);
      boolean plots=PlotClaims.access(p)!=null;
      if(paste && (mode==Mode.LINING || mode==Mode.RETAIN))
        throw new IllegalArgumentException("Use the regular terrain cut for a blueprint.");
      if(mode==Mode.LINING && !TunnelProfile.retained(tunnel))
        throw new IllegalArgumentException("Select the Wall Retained profile first.");
      if (mode==Mode.RETAIN && (magnetic || tunnel!=null&&!TunnelProfile.retained(tunnel)))
        throw new IllegalArgumentException("Retaining walls are available for an open regular road cut.");
      if(mode.excavates()&&command.getString("op").startsWith("PARKING_"))
        throw new IllegalArgumentException("Parking lots support decoration clearing.");
      List<?> geometry=magnetic?track.frameKey():paste?List.of():List.of(r.points(),r.settings());
      var parkingPlan =
          command.getInt("layout") == 2 && command.getString("op").startsWith("PARKING_")
              ? dev.jonny.createroads.parking.ParkingPlan.command(
                  command,
                  p.getUUID(),
                  dev.jonny.createroads.parking.ParkingAnchors.resolve(
                          p, command.getCompound("frontA"))
                      .point(),
                  dev.jonny.createroads.parking.ParkingAnchors.resolve(
                          p, command.getCompound("frontB"))
                      .point())
              : null;
      if (parkingPlan != null
          && (parkingPlan.total() > 256
              || parkingPlan.length() * parkingPlan.spec().depth() > 8192))
        throw new IllegalArgumentException(
            "Large lot: use Build Without Clearing. Grass clearing supports loaded small"
                + " sections.");
      var previous=WORK.remove(p.getUUID());
      if(previous!=null)previous.future.cancel(true);
      TOKENS.values().removeIf(t->t.player.equals(p.getUUID()));
      WORK.put(
          p.getUUID(),
          new Work(
              p,
              command,
              GeometryWorkers.SERVER.submit(
                  () -> {
                    var columns=fill?RoadEmbankment.columns(fillInput,before,slope):List.<BlockPos>of();
                    if(paste) {
                      var cells=new LinkedHashSet<BlockPos>();
                      for(var road:imported.roads().values()){
                        var importedTunnel=imported.modules().values().stream()
                            .filter(m->m.roads().contains(road.id()) && m.type().equals("tunnel"))
                            .findFirst().orElse(null);
                        if(mode.excavates()) cells.addAll(ConstructionFootprint.conventional(road,importedTunnel));
                        else if(mode==Mode.DECORATION || plots) cells.addAll(prepare(road).cells);
                        if(cells.size()>65536)
                          throw new IllegalArgumentException("Blueprint terrain cut is too large. Clear it in sections.");
                      }
                      return new Footprint(cells,Map.of(),List.of(),columns);
                    }
                    var shellClaims=plots&&tunnel!=null&&!TunnelProfile.retained(tunnel)
                        ?dev.jonny.createroads.module.ModuleMeshBuilder.build(tunnel,r).collision()
                        :List.<RoadCollisionRaster.Box>of();
                    if(mode==Mode.LINING||mode==Mode.BUILD) {
                      if(!plots)return new Footprint(Set.of(),Map.of(),List.of(),columns);
                      if(magnetic)return new Footprint(ConstructionFootprint.magnetic(track,false),Map.of());
                      var roadbed=prepare(r);
                      return new Footprint(roadbed.cells,roadbed.deck,shellClaims,columns);
                    }
                    if(magnetic)return new Footprint(ConstructionFootprint.magnetic(track,mode.excavates()),Map.of());
                    if(mode.excavates())return new Footprint(ConstructionFootprint.conventional(r,tunnel),Map.of(),shellClaims,columns);
                    if (parkingPlan != null) {
                      var boxes = new ArrayList<RoadCollisionRaster.Box>();
                      var roads = new HashMap<java.util.UUID, RoadSpline>();
                      for (long i = 0; i < parkingPlan.total(); i++) {
                        var unit = parkingPlan.unit(i);
                        if (unit.road() != null) {
                          roads.put(unit.road().id(), unit.road());
                          boxes.addAll(RoadCollisionRaster.build(unit.road()));
                        }
                        for (var m : unit.modules())
                          boxes.addAll(
                              dev.jonny.createroads.parking.ParkingMesh.build(
                                      m, roads.get(m.roads().getFirst()), List.of())
                                  .collision());
                      }
                      return prepare(r, boxes);
                    }
                    if (!Set.of("PARKING_CREATE", "PARKING_UPDATE")
                        .contains(command.getString("op"))) {
                      var roadbed=prepare(r);
                      return new Footprint(roadbed.cells,roadbed.deck,shellClaims,columns);
                    }
                    var params =
                        Map.of(
                            "depth",
                            Double.toString(command.getDouble("depth")),
                            "spaceWidth",
                            Double.toString(command.getDouble("spaceWidth")),
                            "anchorA",
                            command.getCompound("frontA").getUUID("id").toString(),
                            "anchorB",
                            command.getCompound("frontB").getUUID("id").toString(),
                            "flipped",
                            Boolean.toString(command.getBoolean("flipped")));
                    var module =
                        new dev.jonny.createroads.module.RoadModule(
                            dev.jonny.createroads.module.RoadModule.identity(r.id(), "parking"),
                            "parking",
                            List.of(r.id()),
                            params);
                    var boxes = new ArrayList<>(RoadCollisionRaster.build(r));
                    boxes.addAll(
                        dev.jonny.createroads.parking.ParkingMesh.build(module, r, List.of())
                            .collision());
                    return prepare(r, boxes);
                  }),
              p.serverLevel().getGameTime() + 1200,mode,r,tunnel,geometry));
      var work=WORK.get(p.getUUID());
      if(request.hasUUID("previewId"))work.previewId=request.getUUID("previewId");
      if(fill) {
        work.embankmentEpoch=network.epoch();
        work.fillMaterial=Blocks.STONE.defaultBlockState();
        if(p.getOffhandItem().getItem() instanceof net.minecraft.world.item.BlockItem item) {
          var candidate=item.getBlock().defaultBlockState();
          if(RoadEmbankment.solid(p.serverLevel(),p.blockPosition(),candidate)
              && !(candidate.getBlock() instanceof FallingBlock) && !candidate.is(Blocks.BEDROCK))
            work.fillMaterial=candidate;
        }
      }
    } catch (RuntimeException ex) {
      send(p, request.hasUUID("previewId")?request.getUUID("previewId"):null, null, List.of(), List.of(), List.of(), ex.getMessage());
    }
  }

  public static boolean canFill(CompoundTag command) {
    return Set.of("CREATE","UPDATE","BRANCH","RAMP_UPDATE").contains(command.getString("op"))
        || command.getString("op").equals("TOOL_EDIT") && command.getString("action").equals("PASTE");
  }

  private static void send(
      ServerPlayer p,
      UUID previewId, UUID token,
      Collection<BlockPos> plants,
      Collection<BlockPos> blocked,
      Collection<BlockPos> walls, String message) {
    send(p,previewId,token,plants,blocked,walls,message,Map.of());
  }

  private static void send(ServerPlayer p, UUID previewId, UUID token, Collection<BlockPos> plants,
      Collection<BlockPos> blocked, Collection<BlockPos> walls, String message,
      Map<BlockPos,TerrainDelta.Change> fill) {
    var t = new CompoundTag();
    t.putString("op", "vegetation");
    if (token != null) t.putUUID("token", token);
    if (previewId != null)t.putUUID("previewId",previewId);
    var positions = new ListTag();
    for (var pos : plants) {
      var a = new CompoundTag();
      a.putLong("pos", pos.asLong());
      positions.add(a);
    }
    t.put("plants", positions);
    var solids = new ListTag();
    for (var pos : blocked) {
      var a = new CompoundTag();
      a.putLong("pos", pos.asLong());
      solids.add(a);
    }
    t.put("blocked", solids);
    t.putLongArray("walls",walls.stream().mapToLong(BlockPos::asLong).toArray());
    if(!fill.isEmpty()) {
      t.putLongArray("fill",fill.keySet().stream().mapToLong(BlockPos::asLong).toArray());
      t.putIntArray("fillStates",fill.values().stream().mapToInt(c->Block.getId(c.after())).toArray());
    }
    t.putString("message", message == null ? "Preview failed" : message);
    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new RoadPackets.Sync(t));
  }

  public static void validate(ServerPlayer p, CompoundTag command) {
    if (!command.hasUUID("vegetationToken")) {
      if(command.getBoolean("roadEmbankment"))
        throw new IllegalArgumentException("Preview the embankment before building.");
      return;
    }
    var c = TOKENS.get(command.getUUID("vegetationToken"));
    if (c == null
        || !c.player.equals(p.getUUID())
        || c.dimension != p.level().dimension()
        || c.expiry < p.serverLevel().getGameTime()
        || c.embankmentEpoch>=0 && c.embankmentEpoch!=RoadNetwork.get(p.serverLevel()).epoch()
        || !canonical(c.command).equals(canonical(command)))
      throw new IllegalArgumentException(
          "Vegetation confirmation expired or road changed. Preview it again.");
  }

  private static RoadModule tunnel(ServerPlayer p,CompoundTag command,RoadSpline road) {
    if(command.contains("modules")){
      for(var tag:command.getList("modules",10)){
        var m=RoadCodec.module((CompoundTag)tag);
        if(m.type().equals("tunnel"))return m;
      }
      if(command.getBoolean("replaceAttachments"))return null;
    }
    return RoadNetwork.get(p.serverLevel()).modules().stream()
        .filter(m->m.type().equals("tunnel")&&m.roads().contains(road.id())).findFirst().orElse(null);
  }

  public static RoadModule retaining(ServerPlayer player,CompoundTag command,RoadSpline road,RoadModule existing){
    var c=confirmation(command);
    if (c==null || !wantsRetaining(command)
        || existing!=null && !TunnelProfile.retained(existing)) return existing;
    if(!c.geometry.equals(List.of(road.points(),road.settings())))
      throw new IllegalArgumentException("Road geometry changed. Preview the cut again.");
    if(existing==null) existing=new RoadModule(RoadModule.identity(road.id(),"retaining-cut"),"tunnel",
        List.of(road.id()),Map.of("style","WALL_RETAINED"));
    return existing.withCutWall(c.walls);
  }

  public static boolean wantsRetaining(CompoundTag command){
    var c=confirmation(command);
    return c!=null&&(c.mode==Mode.RETAIN||c.mode==Mode.LINING||!c.walls.isEmpty());
  }

  private static Confirmation confirmation(CompoundTag command){
    return command.hasUUID("vegetationToken")?TOKENS.get(command.getUUID("vegetationToken")):null;
  }

  public static void validateMagnetic(ServerPlayer player,CompoundTag command,List<?> geometry){
    validate(player,command);
    var c=confirmation(command);
    if(c!=null&&!c.geometry.equals(geometry))
      throw new IllegalArgumentException("The magnetic anchors changed. Preview the cut again.");
  }

  public static TerrainDelta committed(ServerPlayer p, CompoundTag command) {
    var c=confirmation(command);
    if(c==null)return TerrainDelta.EMPTY;
    var level=p.serverLevel();
    var claims=PlotClaims.access(p);
    if(claims!=null) {
      for(var pos:c.cells)claims.require(pos,false);
      for(var pos:c.plants.keySet())claims.require(pos,true);
    }
    if(c.mode.excavates()){
      if(c.obstruction!=null)throw new IllegalArgumentException("Cut obstructed at "+c.obstruction.toShortString()
          +" by "+level.getBlockState(c.obstruction).getBlock().getName().getString()+".");
      for(var pos:c.cells){
        if(c.plants.containsKey(pos)||level.isOutsideBuildHeight(pos))continue;
        if(!level.hasChunkAt(pos))throw new IllegalArgumentException("Load the entire cut before building.");
        var state=level.getBlockState(pos);
        if(!state.isAir() && !state.getCollisionShape(level,pos).isEmpty()
            && !(level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity))
          throw new IllegalArgumentException("The terrain changed after preview. Scan the cut again.");
      }
    }
    validate(p,command);
    var changes=new LinkedHashMap<BlockPos,TerrainDelta.Change>();
    for(var entry:c.foundations.entrySet()) {
      var pos=entry.getKey();
      if(!level.hasChunkAt(pos) || !entry.getValue().equals(level.getBlockState(pos)))
        throw new IllegalArgumentException("The embankment foundation changed. Preview it again.");
    }
    for(var entry:c.fill.entrySet()) {
      var pos=entry.getKey();
      var change=entry.getValue();
      if(claims!=null)claims.require(pos,false);
      if(!level.hasChunkAt(pos)||!change.before().equals(level.getBlockState(pos))
          || !TerrainDelta.canEdit(p,pos,change.before()))
        throw new IllegalArgumentException("Embankment blocked at "+pos.toShortString()+". Preview it again.");
    }
    for(var entry:c.plants.entrySet()){
      var pos=entry.getKey();
      var previous=entry.getValue();
      if(!level.hasChunkAt(pos)||!level.getBlockState(pos).equals(previous)){
        if(c.mode.excavates())throw new IllegalArgumentException("Terrain changed since preview. Scan the cut again.");
        continue;
      }
      if(!TerrainDelta.allowed(p,pos,previous,true)){
        if(c.mode.excavates())throw new IllegalArgumentException("The cut intersects protected terrain.");
        continue;
      }
      if(previous.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)){
        var other=pos.relative(previous.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER
            ?net.minecraft.core.Direction.DOWN:net.minecraft.core.Direction.UP);
        if(!c.plants.containsKey(other)||!TerrainDelta.allowed(p,other,c.plants.get(other),true))continue;
      }
      changes.put(pos,new TerrainDelta.Change(previous,Blocks.AIR.defaultBlockState()));
    }
    c.fill.entrySet().stream().sorted(Map.Entry.comparingByKey(
        Comparator.comparingInt(BlockPos::getY))).forEach(e->changes.put(e.getKey(),e.getValue()));
    var written=new LinkedHashMap<BlockPos,TerrainDelta.Change>();
    var snapshots=new HashMap<BlockPos, net.neoforged.neoforge.common.util.BlockSnapshot>();
    for(var pos:c.fill.keySet())snapshots.put(pos,
        net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(),level,pos));
    try {
      for(var entry:changes.entrySet()){
        var pos=entry.getKey(); var change=entry.getValue();
        if(!level.setBlock(pos,change.after(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS))
          throw new IllegalArgumentException("Terrain changed during construction. Cut rolled back.");
        written.put(pos,change);
        if(c.fill.containsKey(pos) && net.neoforged.neoforge.event.EventHooks.onBlockPlace(p,
            snapshots.get(pos),net.minecraft.core.Direction.UP))
          throw new IllegalArgumentException("Embankment placement denied at "+pos.toShortString()+".");
      }
    } catch(RuntimeException failure){
      written.forEach((pos,change)->level.setBlock(pos,change.before(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE));
      throw failure;
    }
    TOKENS.remove(command.getUUID("vegetationToken"));
    return new TerrainDelta(written);
  }

  private static boolean excavatable(BlockState state){
    return removable(state)||state.is(BlockTags.DIRT)||state.is(BlockTags.BASE_STONE_OVERWORLD)
        ||state.is(BlockTags.BASE_STONE_NETHER)||state.is(BlockTags.SAND)||state.is(Blocks.GRAVEL)
        ||state.is(Blocks.SNOW)||state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.CLAY)
        ||state.is(BlockTags.TERRACOTTA);
  }

  private static List<BlockPos> wallPreview(Work w,List<TunnelProfile.WallSpan> spans){
    if(spans.isEmpty())return List.of();
    var path=new RoadPath(w.road);
    var blocks=new LinkedHashSet<BlockPos>();
    for(var span:spans){
      int count=Math.max(1,(int)Math.ceil((span.to()-span.from())*path.length));
      for(int i=0;i<count;i++){
        var station=path.at((span.from()+(span.to()-span.from())*(i+.5)/count)*path.length);
        for(int side:new int[]{-1,1}){
          int top=side>0?span.left():span.right();
          if(top==TunnelProfile.OPEN)continue;
          var edge=RoadMeshBuilder.edge(station,side*path.half(station),0);
          blocks.add(BlockPos.containing(edge.x(),top-1,edge.z()));
        }
      }
    }
    return List.copyOf(blocks);
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post event) {
    TOKENS
        .values()
        .removeIf(
            c -> {
              var level = event.getServer().getLevel(c.dimension);
              return level == null || level.getGameTime() > c.expiry;
            });
    int readBudget = 512;
    var iter = WORK.entrySet().iterator();
    while (iter.hasNext() && readBudget > 0) {
      var w = iter.next().getValue();
      var p = w.player;
      try {
        if (p.isRemoved() || p.level() != w.level || w.expiry < w.level.getGameTime()) {
          w.future.cancel(true);
          iter.remove();
          continue;
        }
        if (!w.future.isDone()) continue;
        if (w.scan == null) {
          var prepared = w.future.get();
          w.cells=prepared.cells;
          w.shellClaims=prepared.shellClaims;
          w.scan = prepared.cells.iterator();
          w.deck = prepared.deck;
          w.fillColumns=prepared.fillColumns.iterator();
        }
        var claims=PlotClaims.access(p);
        for (int count = 0;
            count < 256 && w.scan.hasNext() && readBudget > 0;
            count++, readBudget--) {
          var pos = w.scan.next();
          if (!w.level.hasChunkAt(pos))
            throw new IllegalArgumentException(
                "Load the whole section before clearing vegetation.");
          if(w.level.isOutsideBuildHeight(pos))continue;
          var state = w.level.getBlockState(pos);
          boolean clear=w.mode.excavates()?excavatable(state):w.mode==Mode.DECORATION&&removable(state);
          if(claims!=null&&(!claims.allows(pos,false)||clear&&!claims.allows(pos,true))) {
            w.denied.add(pos);
            continue;
          }
          if(clear && !state.hasBlockEntity()){
            w.found.put(pos,state);
            if(state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)){
              var adjacent=pos.relative(state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER
                  ?net.minecraft.core.Direction.DOWN:net.minecraft.core.Direction.UP);
              var matching=w.level.getBlockState(adjacent);
              if(matching.is(state.getBlock()))w.found.put(adjacent,matching);
            }
            if(w.found.size()>16384)throw new IllegalArgumentException("Split cuts over 16,384 removed blocks into shorter sections.");
          }
          if(w.mode.excavates()&&!clear&&!state.isAir()&&!state.getCollisionShape(w.level,pos).isEmpty()
              && !(w.level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity) && w.blocked.size()<8192)
            w.blocked.add(pos);
          if (w.mode!=Mode.BUILD&&w.mode!=Mode.LINING&&w.deck.containsKey(pos) && !state.isAir() && !removable(state)) {
            var shape = state.getCollisionShape(w.level, pos);
            if (!shape.isEmpty()
                && w.deck.get(pos).stream()
                    .anyMatch(
                        v ->
                            shape.toAabbs().stream()
                                .anyMatch(
                                    box ->
                                        box.contains(
                                            v.x() - pos.getX(),
                                            v.y() - pos.getY(),
                                            v.z() - pos.getZ())))) w.blocked.add(pos);
          }
        }
        if (w.scan.hasNext()) continue;
        for(int i=0;i<32 && readBudget>=16 && w.fillColumns.hasNext();i++,readBudget-=16)
          RoadEmbankment.sample(w.level,w.fillColumns.next(),w.command.getBoolean("surfaceLayers"),
              w.fillMaterial,w.found.keySet(),w.fill,w.foundations);
        if(w.fillColumns.hasNext())continue;
        if(claims!=null)for(var pos:w.fill.keySet())if(!claims.allows(pos,false))w.denied.add(pos);
        iter.remove();
        UUID id = UUID.randomUUID();
        TOKENS.values().removeIf(t -> t.player.equals(p.getUUID()));
        List<TunnelProfile.WallSpan> walls=List.of();
        if(w.mode==Mode.RETAIN || TunnelProfile.retained(w.tunnel))
          walls=TunnelProfile.survey(w.level,w.road,w.tunnel==null?0:w.tunnel.from(),
              w.tunnel==null?1:w.tunnel.to(),w.found.keySet());
        var wallPositions=wallPreview(w,walls);
        if(claims!=null) {
          for(var pos:wallPositions)if(!claims.allows(pos,false))w.denied.add(pos);
          var shellDenied=claims.firstDenied(w.shellClaims,false);
          if(shellDenied!=null)w.denied.add(shellDenied);
        }
        if(!w.denied.isEmpty()){
          send(p,w.previewId,null,List.of(),w.denied,wallPositions,"PlotSquared denied part of the road footprint.");
          continue;
        }
        TOKENS.put(
            id,
            new Confirmation(
                p.getUUID(),
                p.level().dimension(),
                w.command,
                Map.copyOf(w.found),walls,w.cells,w.blocked.isEmpty()?null:w.blocked.iterator().next(),w.mode,w.geometry,
                Map.copyOf(w.fill),Map.copyOf(w.foundations),w.embankmentEpoch,w.level.getGameTime() + 1200));
        send(
            p,
            w.previewId,id,
            w.found.keySet(),w.blocked,wallPositions,
            w.embankmentEpoch>=0 ? w.fill.size()+" fill blocks · "+w.found.size()+" blocks to clear."
                : w.mode==Mode.BUILD ? "Build preview ready." : w.mode==Mode.LINING
                    ? "Retaining wall survey ready. No blocks will be cleared."
                    : w.found.size()+(w.mode.excavates()?" terrain / plant blocks to clear.":" decoration blocks to clear."),
            w.fill);
      } catch (Exception ex) {
        iter.remove();
        send(p,w.previewId,null,List.of(),List.of(),List.of(),ex.getMessage());
      }
    }
  }

  @SubscribeEvent
  public static void stopped(ServerStoppedEvent e) {
    WORK.values().forEach(w -> w.future.cancel(true));
    WORK.clear();
    TOKENS.clear();

  }
}
