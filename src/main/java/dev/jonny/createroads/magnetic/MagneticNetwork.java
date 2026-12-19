package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.network.RoadPackets;
import dev.jonny.createroads.road.RoadMeshBuilder;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import dev.jonny.createroads.road.RoadNetwork;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dimension-local saved links. Ordinary road saves do not depend on the mounted geometry. */
public final class MagneticNetwork extends SavedData {
  private static final Map<Level, MagneticNetwork> CLIENT = new WeakHashMap<>();
  /** Same full-resync throttle as RoadServer's SYNC: once per 40 ticks unless the dimension changed. */
  private static final Map<ServerPlayer, Long> LAST_SYNC = new WeakHashMap<>();
  private static final Map<ServerPlayer, String> SYNC_DIMENSION = new WeakHashMap<>();
  private final Map<UUID, MagneticTrack> links = new LinkedHashMap<>();
  private MagneticJunctions junctions;
  private long wallRoadEpoch = Long.MIN_VALUE;
  private final Map<UUID,List<MagneticVehicleCollision.Wall>> walls = new HashMap<>();
  private long clientRevision;
  private final Map<UUID, Deque<Change>> undo = new HashMap<>();
  private final Map<UUID, Deque<Change>> redo = new HashMap<>();

  private record Change(Map<UUID, MagneticTrack> before, Map<UUID, MagneticTrack> after,
      dev.jonny.createroads.anchor.TerrainDelta terrain, InversionExitAnchor exit) {
    Change(Map<UUID, MagneticTrack> before,Map<UUID, MagneticTrack> after) {
      this(before,after,dev.jonny.createroads.anchor.TerrainDelta.EMPTY,null);
    }
  }

  private MagneticJunctions junctions() {
    if (junctions == null) junctions = new MagneticJunctions(links);
    return junctions;
  }

  public static List<MagneticJunctions.Exit> exits(Level level, MagneticTrack track) {
    var n = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    return n == null ? List.of() : n.junctions().from(track);
  }

  public static MagneticTurnout turnout(Level level, MagneticTrack track, int direction, MagneticJunctions.Exit exit) {
    var n = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    return n == null ? null : n.junctions().turnout(track, direction, exit);
  }

  public static int armsAt(Level level, BlockPos anchor) {
    var network = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    return network == null ? 0 : network.junctions().armsAt(anchor);
  }

  public static List<MagneticJunctionDeck> junctionDecks(Level level, MagneticTrack track) {
    var network = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    return network == null ? List.of() : network.junctions().decks(track);
  }

  public static List<MagneticJunctionDeck> previewJunctions(Level level, MagneticTrack draft) {
    var links = new LinkedHashMap<UUID, MagneticTrack>();
    for (var track : tracks(level)) links.put(track.id, track);
    links.put(draft.id, draft);
    return new MagneticJunctions(links).decks(draft);
  }

  public static List<RoadMeshBuilder.Quad> previewMesh(Level level, MagneticTrack draft) {
    return previewMesh(level,draft,track -> MagneticApproach.NONE);
  }

  public static List<RoadMeshBuilder.Quad> previewMesh(Level level, MagneticTrack draft,
      java.util.function.Function<MagneticTrack, MagneticApproach> approaches) {
    return previewFaces(level,draft,approaches,true).stream().map(face ->
        new RoadMeshBuilder.Quad(face.a(),face.b(),face.c(),face.d(),face.rgb())).toList();
  }

  public static List<MagneticDeckMesh.Face> previewFaces(Level level, MagneticTrack draft,
      java.util.function.Function<MagneticTrack, MagneticApproach> approaches, boolean includeArms) {
    var visible = new LinkedHashMap<UUID, MagneticTrack>();
    for (var link : tracks(level)) visible.put(link.id,link);
    visible.put(draft.id,draft);
    var graph = new MagneticJunctions(visible);
    var exits = graph.from(draft);
    var decks = graph.decks(draft);
    var arms = new LinkedHashSet<MagneticTrack>();
    arms.add(draft);
    for (var exit : exits)
      if (includeArms || decks.stream().anyMatch(deck -> deck.owner.equals(exit.track().id))) arms.add(exit.track());
    var faces = new ArrayList<MagneticDeckMesh.Face>();
    for (var arm : arms) {
      var relevant = decks.stream().filter(deck -> deck.joins(arm)).toList();
      var approach = approaches.apply(arm);
      var mounts = dev.jonny.createroads.module.MagneticTruss.survey(arm,relevant,approach,dev.jonny.createroads.module.MagneticTruss.roadTerrain(level,arm.id));
      faces.addAll(MagneticDeckMesh.networkMesh(arm,graph.from(arm),relevant,
          (sign,exit) -> null, approach,mounts));
    }
    return List.copyOf(faces);
  }

  public static MagneticNetwork get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(
        new SavedData.Factory<>(MagneticNetwork::new, MagneticNetwork::load), "create_roads_magnetic");
  }

  public static Collection<MagneticTrack> tracks(Level level) {
    var network = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    return network == null ? List.of() : Collections.unmodifiableCollection(network.links.values());
  }

  public static long routingRevision(ServerLevel level) { return get(level).clientRevision; }

  public static long clientRevision(Level level) {
    var network = CLIENT.get(level);
    return network == null ? 0 : network.clientRevision;
  }

  public static boolean live(Level level, MagneticTrack track) {
    var network = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    return network != null && network.links.get(track.id) == track;
  }

  static List<MagneticVehicleCollision.Wall> walls(Level level,AABB range) {
    var network = level instanceof ServerLevel server ? get(server) : CLIENT.get(level);
    if (network == null) return List.of();
    var conventional = level instanceof ServerLevel server ? RoadNetwork.get(server).roads()
        : dev.jonny.createroads.client.ClientRoads.VISIBLE_ROADS.values();
    var modules = level instanceof ServerLevel server ? RoadNetwork.get(server).modules()
        : dev.jonny.createroads.client.ClientRoads.MODULES.values();
    long epoch = level instanceof ServerLevel server ? RoadNetwork.get(server).epoch()
        : dev.jonny.createroads.client.ClientRoads.visibleRoadRevision();
    var topology = network.junctions();
    if (network.wallRoadEpoch != epoch) {
      network.walls.clear();
      network.wallRoadEpoch = epoch;
    }
    var found = new ArrayList<MagneticVehicleCollision.Wall>();
    for (var track : network.links.values()) {
      if (!track.bounds.intersects(range)) continue;
      for (var wall : network.walls.computeIfAbsent(track.id,id -> {
        var exits = topology.from(track);
        var decks = topology.decks(track);
        boolean hasBarrier = track.style.decorations().stream().anyMatch(layer -> layer.type().equals("barrier"));
        var parts = new ArrayList<dev.jonny.createroads.module.MagneticDecor.Part>();
        if (hasBarrier)
          parts.addAll(MagneticDeckMesh.roadside(track,exits,decks,MagneticApproach.resolve(track,conventional,modules),true));
        for (var deck : decks)
          if (deck.owner.equals(id) && (hasBarrier || exits.stream().anyMatch(exit ->
              deck.joins(exit.track()) && exit.track().style.decorations().stream()
                  .anyMatch(layer -> layer.type().equals("barrier")))))
            parts.addAll(deck.decorations(track,exits));
        return parts.stream().map(dev.jonny.createroads.module.MagneticDecor.Part::wall).filter(Objects::nonNull)
            .map(MagneticVehicleCollision.Wall::new).toList();
      })) if (wall.bounds().intersects(range)) found.add(wall);
    }
    return found;
  }

  public static boolean anchor(RoadAnchorBlockEntity marker) {
    return marker.getBlockState().is(CreateRoads.ROAD_ANCHOR.get())
        || marker.getBlockState().is(CreateRoads.MAGNETIC_ANCHOR.get());
  }

  public static boolean canStartInversion(Level level, RoadAnchorBlockEntity anchor,
      Collection<dev.jonny.createroads.road.RoadSpline> roads) {
    return MagneticAnchorBlock.magnetic(anchor.getBlockState())
        && tracks(level).stream().noneMatch(track -> track.usesAnchor(anchor.getBlockPos()))
        && roads.stream().noneMatch(road -> road.points().stream()
            .anyMatch(point -> anchor.id().equals(point.anchor())));
  }

  public static void edit(ServerPlayer player, CompoundTag tag) {
    var level = player.serverLevel();
    var network = get(level);
    String operation = tag.getString("op");
    if (operation.equals("MAGNETIC_SYNC")) {
      long now = player.server.overworld().getGameTime();
      String dimension = level.dimension().location().toString();
      if (dimension.equals(SYNC_DIMENSION.get(player))
          && now - LAST_SYNC.getOrDefault(player, -100L) < 40) return;
      LAST_SYNC.put(player, now);
      SYNC_DIMENSION.put(player, dimension);
      network.sync(player);
      return;
    }
    try {
      if (!player.isCreative() || !player.mayBuild())
        throw new IllegalArgumentException("Use a magnetic construction tool in Creative mode.");
      var hand = player.getMainHandItem();
      boolean hammer = hand.is(CreateRoads.TOOL.get());
      boolean wand = hand.is(CreateRoads.ROAD_WAND.get());
      boolean axe = hand.is(CreateRoads.ROAD_AXE.get());
      boolean roller = hand.is(CreateRoads.PAINT_BRUSH.get());
      boolean stretching = operation.equals("MAGNETIC_STRETCH_DECOR")
          && dev.jonny.createroads.module.DecorationEditing.wrench(hand);
      if (operation.equals("MAGNETIC_ANCHOR_GIZMO")) {
        if (!dev.jonny.createroads.module.DecorationEditing.wrench(hand) && !(hammer && tag.getBoolean("toggle")))
          throw new IllegalArgumentException("Hold a wrench to edit the anchor.");
        network.editAnchor(player,tag);
        return;
      }
      if (!hammer && !wand && !axe && !roller && !stretching)
        throw new IllegalArgumentException("Hold a magnetic construction tool.");
      switch (operation) {
        case "MAGNETIC_HISTORY" -> {
          network.history(player, tag.getBoolean("redo"));
          return;
        }
        case "MAGNETIC_STRETCH_DECOR" -> {
          if (!stretching) throw new IllegalArgumentException("Hold a wrench.");
          var old = network.target(player, tag, "id", "revision");
          var modules = dev.jonny.createroads.module.DecorationEditing.stretch(
              old.style.decorations(), tag.getUUID("module"), tag.getDouble("from"), tag.getDouble("to"));
          var changed = old.update(old.start, old.end, old.width,
              old.style.withDecorations(modules), old.trimFrom, old.trimTo);
          network.commit(player, new Change(Map.of(old.id, old), Map.of(old.id, changed)));
          message(player, "Decoration coverage updated.");
          return;
        }
        case "MAGNETIC_EDIT", "MAGNETIC_DELETE", "MAGNETIC_COPY_STYLE" -> {
          var old = network.target(player, tag, "id", "revision");
          var after = new LinkedHashMap<UUID, MagneticTrack>();
          if (operation.equals("MAGNETIC_DELETE")) {
            if (!hammer && !axe && !wand) throw new IllegalArgumentException("Use Hammer, Axe, or Wand to remove track.");
            var before = network.dependents(Set.of(old.id));
            if (before.size() > 1)
              throw new IllegalArgumentException("Disconnect docked links before deleting this segment.");
            network.commit(player, new Change(before, Map.of()));
            message(player, "Magnetic segment removed.");
            return;
          }
          var copy = operation.equals("MAGNETIC_COPY_STYLE");
          if (copy && !wand) throw new IllegalArgumentException("Use the Road Wand to paste magnetic style.");
          if (!copy && !hammer && !axe && !roller)
            throw new IllegalArgumentException("Use the Hammer, Axe, or Roller to edit a magnetic link.");
          var settings = MagneticTrack.Style.load(tag.getCompound("style"));
          double width = hammer || copy ? tag.getDouble("width") : old.width;
          var paint = settings.onRoad(old.id);
          if (roller) paint = old.style.withPaint(settings.color(), settings.dividers());
          if (axe) paint = old.style;
          var first = hammer ? rotated(old.start, tag, "start") : old.start;
          var last = hammer ? rotated(old.end, tag, "end") : old.end;
          double trimFrom = axe ? tag.getDouble("from") : old.trimFrom;
          double trimTo = axe ? tag.getDouble("to") : old.trimTo;
          var updated = old.update(first,last,width,paint,trimFrom,trimTo);
          if (!first.equals(old.start) || !last.equals(old.end) || width != old.width
              || paint.lanes() != old.style.lanes() || paint.endLanes() != old.style.endLanes()
              || paint.taper() != old.style.taper() || paint.shoulder() != old.style.shoulder())
            MagneticGeometry.validateSpan(updated);
          var before = network.dependents(Set.of(old.id));
          after.put(old.id, updated);
          // Explicit docks follow edits to the parent without changing link IDs.
          for (var link : before.values()) {
            if (link == old) continue;
            network.authorize(player, link);
            var aDock = movedDock(link.startDock, after);
            var bDock = movedDock(link.endDock, after);
            after.put(link.id, new MagneticTrack(link.id, link.owner, link.start, link.end,
                link.width, link.style, aDock, bDock, link.revision + 1, link.trimFrom, link.trimTo, link.inversion));
          }
          if (paint.shoulder() != old.style.shoulder()) network.validateChangedHubs(before,after);
          network.commit(player, new Change(before, after));
          message(player, "Magnetic link updated.");
          return;
        }
        case "MAGNETIC_BRANCH" -> {
          if (!hammer) throw new IllegalArgumentException("Use the Hammer to add a junction link.");
          var track=buildPreview(player,tag);
          network.commitConstruction(player,tag,track);
          message(player, "Magnetic junction link built.");
          return;
        }
        default -> {}
      }
      if (!hammer) throw new IllegalArgumentException("Use the Road Hammer in Creative mode.");
      var a = marker(player, BlockPos.of(tag.getLong("a")));
      if (operation.equals("MAGNETIC_ORIENT")) {
        if (!MagneticAnchorBlock.magnetic(a.getBlockState()))
          throw new IllegalArgumentException("Aim at a Magnetic Road Anchor.");
        if (network.links.values().stream().anyMatch(link -> link.inversion != null && link.usesAnchor(a.getBlockPos())))
          throw new IllegalArgumentException("This anchor holds an inversion. Its orientation is fixed.");
        int yaw = tag.getInt("yaw"), pitch = tag.getInt("pitch"), roll = tag.getInt("roll");
        if (Math.abs((long) yaw) + Math.abs((long) pitch) + Math.abs((long) roll) != 15)
          throw new IllegalArgumentException("Anchor adjustments use 15-degree steps.");
        if (yaw != 0) a.rotate(a.yaw() + yaw);
        else a.adjustMagnetic(pitch, roll);
        message(player, "Anchor pitch " + a.magneticPitch() + "°, roll " + a.magneticRoll() + "°.");
        return;
      }
      if (!operation.equals("MAGNETIC_BUILD")) return;
      var built=buildPreview(player,tag);
      network.commitConstruction(player,tag,built);
      if (built.inversion != null) {
        message(player, built.inversion.preset().label + " built with Anchor B.");
        return;
      }
      var b = built.end.anchor();
      int arms = Math.max(network.junctions().armsAt(a.getBlockPos()),
          network.junctions().armsAt(b));
      boolean junction = network.junctions().hasHub(built, a.getBlockPos())
          || network.junctions().hasHub(built, b);
      message(player, junction ? "Magnetic junction connected · " + arms + " arms."
          : arms == 2 ? "Magnetic spline connected to the existing track." : "Magnetic spline built.");
    } catch (IllegalArgumentException e) {
      message(player, e.getMessage());
    }
  }

  public static MagneticTrack buildPreview(ServerPlayer player,CompoundTag tag) {
    if(!player.isCreative()||!player.mayBuild()||!player.getMainHandItem().is(CreateRoads.TOOL.get()))
      throw new IllegalArgumentException("Use the Road Hammer in Creative mode.");
    var network=get(player.serverLevel());
    if(tag.getString("op").equals("MAGNETIC_BRANCH")){
      var aDock = network.dock(player, tag, "start");
      var bDock = network.dock(player, tag, "end");
      if (aDock == null && bDock == null)
        throw new IllegalArgumentException("Choose at least one existing deck station.");
      var first = aDock == null ? MagneticTrack.Port.of(marker(player, BlockPos.of(tag.getLong("a"))))
          : virtualPort(aDock);
      var last = bDock == null ? MagneticTrack.Port.of(marker(player, BlockPos.of(tag.getLong("b"))))
          : virtualPort(bDock);
      var id = UUID.randomUUID();
      var track = new MagneticTrack(id, player.getUUID(), first, last, tag.getDouble("width"),
          MagneticTrack.Style.load(tag.getCompound("style")).onRoad(id), aDock, bDock, 0, 0, 1);
      MagneticGeometry.validateSpan(track);
      return track;
    }
    if(!tag.getString("op").equals("MAGNETIC_BUILD"))throw new IllegalArgumentException("Choose a new magnetic spline.");
    var a=marker(player,BlockPos.of(tag.getLong("a")));
    var first = MagneticTrack.Port.of(a);
    var inversion = tag.contains("inversion",10) ? MagneticInversion.load(tag.getCompound("inversion")) : null;
    var destination = BlockPos.of(tag.getLong("b"));
    MagneticTrack.Port last;
    if (inversion == null) last = MagneticTrack.Port.of(marker(player,destination));
    else {
      if (!tag.hasUUID("inversionAnchor") || !a.id().equals(tag.getUUID("inversionAnchor"))
          || !canStartInversion(player.serverLevel(),a,RoadNetwork.get(player.serverLevel()).roads()))
        throw new IllegalArgumentException("Start the inversion from an unconnected magnetic Anchor A.");
      last = inversion.suggestedEnd(first);
      if (!last.anchor().equals(destination))
        throw new IllegalArgumentException("Anchor A changed. Preview the inversion again.");
      InversionExitAnchor.requireSpace(player,last);
    }
    var track=network.create(first,last,player.getUUID(),tag.getDouble("width"),tag.contains("style")
        ? MagneticTrack.Style.load(tag.getCompound("style")):MagneticTrack.Style.DEFAULT,inversion);
    if(inversion == null && (tag.contains("start")||tag.contains("end")))
      track=track.update(rotated(track.start,tag,"start"),rotated(track.end,tag,"end"),track.width,track.style,0,1);
    MagneticGeometry.validateSpan(track);
    network.validateNewHub(track);
    return track;
  }

  private void commitConstruction(ServerPlayer player,CompoundTag tag,MagneticTrack track){
    dev.jonny.createroads.anchor.RoadVegetation.validateMagnetic(player,tag,track.frameKey());
    dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player,track,false);
    var exit = track.inversion == null ? null : InversionExitAnchor.place(player,track.end,null);
    dev.jonny.createroads.anchor.TerrainDelta terrain;
    try {
      terrain = dev.jonny.createroads.anchor.RoadVegetation.committed(player,tag);
    } catch (RuntimeException failure) {
      if (exit != null) exit.remove(player);
      throw failure;
    }
    commit(player,new Change(Map.of(),Map.of(track.id,track),terrain,exit));
  }

  private void validateNewHub(MagneticTrack span) {
    if (junctions().armsAt(span.start.anchor()) == 0 && junctions().armsAt(span.end.anchor()) == 0) return;
    var tracks = new LinkedHashMap<>(links);
    tracks.put(span.id,span);
    var graph = new MagneticJunctions(tracks);
    for (var end : List.of(span.start,span.end))
      if (graph.hasHub(span, end.anchor()) && graph.decks(span).stream()
          .noneMatch(deck -> Math.abs(deck.cut(span) - (end == span.start ? 0 : span.length)) < span.length*.5))
        throw new IllegalArgumentException("Those branches cannot share a clean junction deck. Adjust the anchors.");
  }

  private void editAnchor(ServerPlayer player, CompoundTag tag) {
    var level = player.serverLevel();
    var position = BlockPos.of(tag.getLong("a"));
    if (player.getEyePosition().distanceTo(Vec3.atCenterOf(position)) >= 9)
      throw new IllegalArgumentException("Move closer to the anchor.");
    var anchor = marker(player,position);
    if (!tag.hasUUID("anchor") || !anchor.id().equals(tag.getUUID("anchor"))
        || anchor.yaw() != tag.getDouble("expectedYaw")
        || anchor.magneticPitch() != tag.getInt("expectedPitch")
        || anchor.magneticRoll() != tag.getInt("expectedRoll"))
      throw new IllegalArgumentException("The anchor changed. Aim at it again.");
    var state = anchor.getBlockState();
    boolean conventionalLinks = dev.jonny.createroads.road.RoadNetwork.get(level).input().roads().values().stream()
        .anyMatch(road -> road.points().stream().anyMatch(point -> anchor.id().equals(point.anchor())));
    var ids = new LinkedHashSet<UUID>();
    for (var link : links.values()) if (link.usesAnchor(position)) ids.add(link.id);
    if (tag.getBoolean("toggle")) {
      var claim = dev.jonny.createroads.anchor.PlotClaims.access(player);
      if (claim != null) claim.require(position, false);
      if (!level.mayInteract(player, position)) throw new IllegalArgumentException("This anchor is protected.");
      if (!state.is(CreateRoads.ROAD_ANCHOR.get()) || !ids.isEmpty() || conventionalLinks)
        throw new IllegalArgumentException("Road mode can be changed on an unconnected Universal Road Anchor.");
      if (MagneticAnchorBlock.magnetic(state)
          && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)
              != net.minecraft.core.Direction.UP)
        throw new IllegalArgumentException("Conventional anchors need an upward-facing mount.");
      boolean magnetic = !MagneticAnchorBlock.magnetic(state);
      level.setBlockAndUpdate(position,state.setValue(MagneticAnchorBlock.MAGNETIC,magnetic));
      if (!magnetic) anchor.angles(anchor.yaw(),0,0);
      message(player,magnetic ? "Anchor mode: Magnetic." : "Anchor mode: Conventional.");
      return;
    }

    if ((!MagneticAnchorBlock.magnetic(state) && ids.isEmpty()) || conventionalLinks)
      throw new IllegalArgumentException("This anchor also uses the conventional road rotation workflow.");
    int yaw = tag.getInt("yawStep"), pitch = tag.getInt("pitchStep"), roll = tag.getInt("rollStep");
    if (Math.abs((long) yaw) + Math.abs((long) pitch) + Math.abs((long) roll) != 15)
      throw new IllegalArgumentException("Choose one 15-degree rotation.");
    if (ids.stream().map(links::get).anyMatch(link -> link.inversion != null))
      throw new IllegalArgumentException("This anchor holds an inversion. Its orientation is fixed.");
    var port = MagneticTrack.Port.of(anchor);
    var changed = new MagneticTrack.Port(position,port.mount(),
        dev.jonny.createroads.math.Snapping.yaw(port.yaw() + yaw,15),
        Math.clamp(anchor.magneticPitch()+pitch,-90,90),Math.clamp(anchor.magneticRoll()+roll,-720,720),
        port.magnetic());
    var before = dependents(ids);
    var after = new LinkedHashMap<UUID, MagneticTrack>();
    for (var link : before.values()) {
      authorize(player,link);
      var first = link.startDock == null && link.start.anchor().equals(position) ? changed : link.start;
      var last = link.endDock == null && link.end.anchor().equals(position) ? changed : link.end;
      var variation = new MagneticTrack(link.id,link.owner,first,last,link.width,link.style,
          movedDock(link.startDock,after),movedDock(link.endDock,after),
          link.revision+1,link.trimFrom,link.trimTo,link.inversion);
      MagneticGeometry.validateSpan(variation);
      after.put(link.id,variation);
    }
    validateChangedHubs(before,after);
    for (var track : before.values())
      dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player, track, true);
    for (var track : after.values())
      dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player, track, false);
    anchor.angles(changed.yaw(),changed.pitch(),changed.roll());
    if (!after.isEmpty()) apply(level,before,after);
    message(player,"Anchor orientation updated.");
  }

  private void validateChangedHubs(Map<UUID,MagneticTrack> before, Map<UUID,MagneticTrack> after) {
    if (after.isEmpty()) return;
    var prospective = new LinkedHashMap<>(links);
    prospective.putAll(after);
    var graph = new MagneticJunctions(prospective);
    var previous = junctions();
    for (var link : after.values())
      for (var end : List.of(link.start,link.end)) {
        boolean hub = graph.hasHub(link,end.anchor());
        boolean hadHub = previous.hasHub(before.get(link.id),end.anchor());
        if ((hub || hadHub) && graph.decks(link).stream().noneMatch(deck ->
            Math.abs(deck.cut(link) - (end == link.start ? 0 : link.length)) < link.length*.5))
          throw new IllegalArgumentException("That edit would break a shared junction deck.");
      }
  }

  private static RoadAnchorBlockEntity marker(ServerPlayer player, BlockPos pos) {
    var level = player.serverLevel();
    if (!level.hasChunkAt(pos) || player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > 97
        || !level.mayInteract(player, pos) || !player.mayBuild()
        || !(level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity anchor) || !anchor(anchor)
        || (!anchor.owner().equals(player.getUUID()) && !player.hasPermissions(2)))
      throw new IllegalArgumentException("Use a loaded, owned road anchor within Hammer range.");
    return anchor;
  }

  public static MagneticTrack.Port virtualPort(MagneticTrack.Dock dock) {
    var p = dock.point();
    return new MagneticTrack.Port(BlockPos.containing(p.x(),p.y(),p.z()), net.minecraft.core.Direction.UP,
        0,0,0,true);
  }

  private MagneticTrack target(ServerPlayer player, CompoundTag tag, String id, String revision) {
    var old = links.get(tag.getUUID(id));
    if (old == null || old.revision != tag.getLong(revision))
      throw new IllegalArgumentException("The magnetic link changed. Select it again.");
    authorize(player,old);
    return old;
  }

  private void authorize(ServerPlayer player, MagneticTrack track) {
    if (!track.owner.equals(player.getUUID()) && !player.hasPermissions(2)
        || track.bounds.distanceToSqr(player.getEyePosition()) > 97 * 97)
      throw new IllegalArgumentException("Use a nearby magnetic link you own.");
  }

  private MagneticTrack.Dock dock(ServerPlayer player, CompoundTag tag, String name) {
    if (!tag.contains(name)) return null;
    var t = tag.getCompound(name);
    var track = target(player, t, "track", "revision");
    double unit = MagneticJunctions.snap(track,t.getDouble("unit"),junctions().from(track));
    var dock = MagneticTrack.Dock.at(track,unit);
    var p = dock.point();
    var site = BlockPos.containing(p.x(),p.y(),p.z());
    if (!player.serverLevel().hasChunkAt(site) || !player.serverLevel().mayInteract(player,site)
        || player.getEyePosition().distanceTo(new Vec3(p.x(),p.y(),p.z())) > 97)
      throw new IllegalArgumentException("Choose a loaded deck station within Hammer range.");
    return dock;
  }

  private static MagneticTrack.Port rotated(MagneticTrack.Port port, CompoundTag tag, String name) {
    if (!tag.contains(name) || !port.magnetic()) return port;
    var a = tag.getCompound(name);
    return new MagneticTrack.Port(port.anchor(), port.mount(), a.getDouble("yaw"),
        a.getInt("pitch"),a.getInt("roll"),true);
  }

  private static MagneticTrack.Dock movedDock(MagneticTrack.Dock dock, Map<UUID, MagneticTrack> after) {
    if (dock == null) return null;
    var parent = after.get(dock.track());
    return parent == null ? dock : MagneticTrack.Dock.at(parent,dock.unit());
  }

  private Map<UUID, MagneticTrack> dependents(Set<UUID> ids) {
    var found = new LinkedHashMap<UUID, MagneticTrack>();
    for (var id : ids) if (links.containsKey(id)) found.put(id, links.get(id));
    boolean changed;
    do {
      changed = false;
      for (var link : links.values()) {
        if (found.containsKey(link.id) || !found.keySet().stream().anyMatch(link::dependsOn)) continue;
        found.put(link.id, link);
        changed = true;
      }
    } while (changed);
    // A connector may depend on two edited spans. Order both parents before that connector.
    var sorted = new LinkedHashMap<UUID, MagneticTrack>();
    while (sorted.size() < found.size()) {
      int previous = sorted.size();
      for (var link : found.values())
        if (!sorted.containsKey(link.id) && found.keySet().stream()
            .noneMatch(id -> !sorted.containsKey(id) && link.dependsOn(id))) sorted.put(link.id,link);
      if (sorted.size() == previous) throw new IllegalArgumentException("Cyclic magnetic link data.");
    }
    return sorted;
  }

  private void commit(ServerPlayer player, Change change) {
    // Same plot rules as undo/redo: removed footprints need destroy rights, new ones build rights.
    for (var track : change.before.values())
      dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player, track, true);
    for (var track : change.after.values())
      dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player, track, false);
    apply(player.serverLevel(), change.before, change.after);
    var history = undo.computeIfAbsent(player.getUUID(), ignored -> new ArrayDeque<>());
    history.push(change);
    if (history.size() > 32) history.removeLast();
    redo.remove(player.getUUID());
  }

  private void history(ServerPlayer player, boolean forward) {
    var stack = (forward ? redo : undo).get(player.getUUID());
    if (stack == null || stack.isEmpty()) throw new IllegalArgumentException("No magnetic edit to undo or redo.");
    var edit = stack.peek();
    var before = forward ? edit.before : edit.after;
    var after = forward ? edit.after : edit.before;
    var ids = new HashSet<>(before.keySet());
    ids.addAll(after.keySet());
    for (var id : ids)
      if (links.get(id) != before.get(id))
        throw new IllegalArgumentException("Another edit changed this magnetic link.");
    if (!ids.containsAll(dependents(before.keySet()).keySet()))
      throw new IllegalArgumentException("Remove later magnetic branches before undoing this edit.");
    for (var track : before.values()) authorize(player,track);
    for (var track : after.values()) {
      authorize(player,track);
      for (var dock : new MagneticTrack.Dock[] {track.startDock,track.endDock})
        if (dock != null && !after.containsKey(dock.track()) && !links.containsKey(dock.track()))
          throw new IllegalArgumentException("The original junction deck was removed.");
      for (boolean start : new boolean[] {true,false}) {
        var port = start ? track.start : track.end;
        if ((start ? track.startDock : track.endDock) == null
            && (edit.exit == null || !edit.exit.port().anchor().equals(port.anchor())))
          marker(player,port.anchor());
      }
    }
    for(var track:before.values())dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player,track,true);
    for(var track:after.values())dev.jonny.createroads.anchor.PlotClaims.verifyMagnetic(player,track,false);
    edit.terrain.verifyClaims(player,!forward);
    var exit = edit.exit;
    if (exit != null) {
      var level = player.serverLevel();
      if (forward) {
        var inversion = after.values().iterator().next();
        var first = marker(player,inversion.start.anchor());
        if (!MagneticTrack.Port.of(first).equals(inversion.start)
            || !canStartInversion(level,first,RoadNetwork.get(level).roads()))
          throw new IllegalArgumentException("Anchor A changed after undo.");
        InversionExitAnchor.place(player,exit.port(),exit);
      } else {
        var pos = exit.port().anchor();
        if (links.values().stream().anyMatch(track -> track.usesAnchor(pos) && !before.containsKey(track.id))
            || RoadNetwork.get(level).roads().stream().anyMatch(road -> road.points().stream()
                .anyMatch(point -> exit.data().getUUID("anchorId").equals(point.anchor()))))
          throw new IllegalArgumentException("Disconnect the roads added to Anchor B before undoing.");
        exit.checkRemoval(player);
      }
    }
    apply(player.serverLevel(),before,after);
    if (exit != null && !forward) exit.remove(player);
    stack.pop();
    var terrain=edit.terrain.replay(player,!forward);
    (forward ? undo : redo).computeIfAbsent(player.getUUID(), ignored -> new ArrayDeque<>())
        .push(new Change(edit.before,edit.after,terrain,exit));
    message(player, forward ? "Magnetic edit redone." : "Magnetic edit undone.");
  }

  private void apply(ServerLevel level, Map<UUID, MagneticTrack> before, Map<UUID, MagneticTrack> after) {
    var removed = before.keySet().stream().filter(id -> !after.containsKey(id)).toList();
    removed.forEach(links::remove);
    links.putAll(after);
    clientRevision++;
    junctions = null;
    walls.clear();
    setDirty();
    if (!removed.isEmpty()) PacketDistributor.sendToPlayersInDimension(level, packet(level,false,List.of(),removed));
    var all = new ArrayList<>(after.values());
    for (int i=0; i<all.size(); i+=64)
      PacketDistributor.sendToPlayersInDimension(level, packet(level,false,
          all.subList(i,Math.min(i+64,all.size())),List.of()));
  }

  public MagneticTrack build(RoadAnchorBlockEntity a, RoadAnchorBlockEntity b, UUID owner, double width) {
    var track = create(MagneticTrack.Port.of(a),MagneticTrack.Port.of(b),owner,width,MagneticTrack.Style.DEFAULT,null);
    links.put(track.id,track);
    clientRevision++;
    junctions = null;
    walls.clear();
    setDirty();
    return track;
  }

  private MagneticTrack create(MagneticTrack.Port a, MagneticTrack.Port b, UUID owner,
      double width, MagneticTrack.Style style, MagneticInversion inversion) {
    for (var link : links.values()) {
      if (link.startDock != null || link.endDock != null) continue;
      boolean forward = link.start.anchor().equals(a.anchor()) && link.end.anchor().equals(b.anchor());
      boolean reverse = link.start.anchor().equals(b.anchor()) && link.end.anchor().equals(a.anchor());
      if (forward || reverse)
        throw new IllegalArgumentException("Highlight the existing link and use the Hammer to edit it.");
    }
    var id = UUID.randomUUID();
    return new MagneticTrack(id, owner, a, b,
        width,style.onRoad(id),null,null,0,0,1,inversion);
  }

  /** True when a link at this anchor belongs to someone other than the player (op ignored here). */
  public boolean usedByOthers(BlockPos pos, UUID player) {
    for (var link : links.values())
      if (link.usesAnchor(pos) && !link.owner.equals(player)) return true;
    return false;
  }

  /** Call only for an authorized player break (see AnchorBreaks); other removals keep the links. */
  public void removeAt(ServerLevel level, BlockPos pos) {
    var ids = new HashSet<UUID>();
    for (var link : links.values()) if (link.usesAnchor(pos)) ids.add(link.id);
    if (!ids.isEmpty()) apply(level,dependents(ids),Map.of());
  }

  private void sync(ServerPlayer player) {
    var level = player.serverLevel();
    var batch = new ArrayList<MagneticTrack>(64);
    boolean reset = true;
    for (var track : links.values()) {
      batch.add(track);
      if (batch.size() < 64) continue;
      PacketDistributor.sendToPlayer(player, packet(level, reset, batch, List.of()));
      batch.clear();
      reset = false;
    }
    if (reset || !batch.isEmpty()) PacketDistributor.sendToPlayer(player, packet(level, reset, batch, List.of()));
  }

  private static RoadPackets.Sync packet(Level level, boolean reset,
      Collection<MagneticTrack> tracks, Collection<UUID> removed) {
    var tag = new CompoundTag();
    tag.putBoolean("magnetic", true);
    tag.putString("dimension", level.dimension().location().toString());
    tag.putBoolean("reset", reset);
    var links = new ListTag();
    for (var track : tracks) links.add(track.save());
    tag.put("links", links);
    var deleted = new ListTag();
    for (var id : removed) deleted.add(net.minecraft.nbt.NbtUtils.createUUID(id));
    tag.put("deleted", deleted);
    return new RoadPackets.Sync(tag);
  }

  public static boolean receive(Level level, CompoundTag tag) {
    if (!tag.getBoolean("magnetic")) return false;
    if (level == null || !level.dimension().location().toString().equals(tag.getString("dimension")))
      return true;
    var network = CLIENT.computeIfAbsent(level, ignored -> new MagneticNetwork());
    network.clientRevision++;
    network.junctions = null;
    network.walls.clear();
    if (tag.getBoolean("reset")) network.links.clear();
    for (var deleted : tag.getList("deleted", 11)) network.links.remove(net.minecraft.nbt.NbtUtils.loadUUID(deleted));
    for (var link : tag.getList("links", 10)) network.read((CompoundTag) link);
    return true;
  }

  public static MagneticNetwork load(CompoundTag tag, HolderLookup.Provider lookup) {
    var result = new MagneticNetwork();
    for (var value : tag.getList("links", 10)) result.read((CompoundTag) value);
    return result;
  }

  private void read(CompoundTag tag) {
    try {
      var track = MagneticTrack.load(tag);
      links.put(track.id, track);
    } catch (IllegalArgumentException invalid) {
      CreateRoads.LOGGER.warn("Skipping malformed magnetic link", invalid);
    }
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
    var all = new ListTag();
    for (var track : links.values()) all.add(track.save());
    tag.put("links", all);
    return tag;
  }

  private static void message(ServerPlayer player, String message) {
    player.displayClientMessage(Component.literal(message), true);
  }
}
