package dev.jonny.createroads.client;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import dev.jonny.createroads.magnetic.MagneticGeometry;
import dev.jonny.createroads.magnetic.MagneticInversion;
import dev.jonny.createroads.magnetic.MagneticJunctionDeck;
import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.network.RoadPackets;
import dev.jonny.createroads.road.RoadSettings;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/** Uses the same Hammer held-item flow as the normal anchor controller. */
final class MagneticBuild {
  private static BlockPos start, end;
  private static long previewRevision;
  private static RoadSettings previewSettings;
  private static MagneticTrack preview;
  private static List<MagneticJunctionDeck> junctions = List.of();
  private MagneticBuild() {}

  static void sync() {
    send("MAGNETIC_SYNC", t -> {});
  }

  static void cancel() {
    start = end = null;
    preview = null;
    junctions = List.of();
  }

  static MagneticTrack preview() {
    return RoadController.holding() && AnchorController.enabled ? preview : null;
  }

  static List<MagneticJunctionDeck> junctions() { return junctions; }

  static RoadAnchorBlockEntity target() {
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.level == null) return null;
    var eye = mc.player.getEyePosition();
    var hit = mc.level.clip(new ClipContext(eye, eye.add(mc.player.getLookAngle().scale(96)),
        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
    return hit.getType() == HitResult.Type.BLOCK
        && mc.level.getBlockEntity(hit.getBlockPos()) instanceof RoadAnchorBlockEntity a
        && MagneticNetwork.anchor(a) ? a : null;
  }

  private static boolean magnetic(RoadAnchorBlockEntity a) {
    return a != null && dev.jonny.createroads.magnetic.MagneticAnchorBlock.magnetic(a.getBlockState());
  }

  static boolean openAnchor(RoadAnchorBlockEntity a) {
    var level = Minecraft.getInstance().level;
    return magnetic(a) && level != null && level.getBlockEntity(a.getBlockPos()) == a
        && MagneticNetwork.canStartInversion(level,a,ClientRoads.ROADS.values());
  }

  static void confirmInversion(RoadAnchorBlockEntity anchor, MagneticInversion draft, RoadSettings settings) {
    if (!openAnchor(anchor))
      throw new IllegalArgumentException("Select an unconnected magnetic Anchor A.");
    if (!settings.valid()) throw new IllegalArgumentException("Invalid road settings.");
    var first = MagneticTrack.Port.of(anchor);
    var exit = draft.suggestedEnd(first);
    var nominal = inversionPreview(first,exit,draft,settings);
    var command = buildCommand(nominal);
    command.put("inversion",draft.save());
    command.putUUID("inversionAnchor",anchor.id());
    AnchorController.cancel();
    MagneticTools.clear();
    cancel();
    preview = nominal;
    confirm(command);
  }

  static boolean tick() {
    var mc = Minecraft.getInstance();
    if (mc.level == null || mc.player == null) return false;
    var a = target();
    if ((start == null || a != null && start.equals(a.getBlockPos())) && AnchorController.start == null
        && !MagneticTools.awaiting() && openAnchor(a) && RoadClient.SETTINGS.consumeClick()) {
      mc.setScreen(HammerScreen.forOpenMagnetic(a));
      return true;
    }
    if (magnetic(a)) {
      if (RoadClient.YAW.consumeClick()) orient(a, 15, 0, 0);
      if (RoadClient.UP.consumeClick()) orient(a, 0, 15, 0);
      if (RoadClient.DOWN.consumeClick()) orient(a, 0, -15, 0);
      if (RoadClient.MAGNETIC_ROLL_LEFT.consumeClick()) orient(a, 0, 0, -15);
      if (RoadClient.MAGNETIC_ROLL_RIGHT.consumeClick()) orient(a, 0, 0, 15);
    } else {
      RoadClient.MAGNETIC_ROLL_LEFT.consumeClick();
      RoadClient.MAGNETIC_ROLL_RIGHT.consumeClick();
    }
    if (start == null) {
      var ordinary = magnetic(a) && !MagneticTools.awaiting() ? ordinaryStart() : null;
      if (ordinary != null) updatePreview(ordinary, a);
      else cancel();
      return false;
    }
    if (RoadClient.CANCEL.consumeClick()) {
      cancel();
      RoadController.status = "Magnetic link canceled.";
      return true;
    }
    updatePreview(start, a);
    if (RoadClient.SETTINGS.consumeClick() && preview != null && end != null)
      mc.setScreen(HammerScreen.forMagnetic(new MagneticTools.Pick(preview, .5, 0)));
    RoadClient.UNDO.consumeClick();
    RoadClient.REDO.consumeClick();
    return true;
  }

  static boolean use() {
    var mc = Minecraft.getInstance();
    var a = target();
    if (start == null && MagneticTools.awaiting())
      return MagneticTools.use(MagneticTools.Tool.HAMMER, true, a);
    if (start == null && a == null && AnchorController.start == null
        && MagneticTools.use(MagneticTools.Tool.HAMMER, true, null)) return true;
    if (start == null && !magnetic(a)) return false;
    if (mc.player.isShiftKeyDown()) {
      cancel();
      return true;
    }
    if (a == null) return true;
    if (start == null) {
      var ordinaryPos = ordinaryStart();
      AnchorController.cancel();
      if (ordinaryPos != null) start = ordinaryPos;
      else {
        start = a.getBlockPos();
        int links = MagneticNetwork.armsAt(mc.level, start);
        RoadController.status = links == 0 ? "Magnetic A selected. Aim at the next anchor, then click to build."
            : "Shared anchor selected. Aim at the next branch or approach anchor.";
        return true;
      }
    }

    updatePreview(start, a);
    if (preview != null && end != null) apply(preview);
    return true;
  }

  private static BlockPos ordinaryStart() {
    var ordinary = AnchorController.start;
    if (ordinary == null) return null;
    var point = ordinary.position();
    var pos = BlockPos.containing(point.x(), point.y(), point.z());
    var level = Minecraft.getInstance().level;
    return level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity anchor
        && anchor.getBlockState().is(CreateRoads.ROAD_ANCHOR.get()) && !magnetic(anchor) ? pos : null;
  }

  private static void updatePreview(BlockPos source, RoadAnchorBlockEntity a) {
    var mc = Minecraft.getInstance();
    if (a == null || a.getBlockPos().equals(source)) {
      end = null;
      preview = null;
      junctions = List.of();
      return;
    }
    if (!(mc.level.getBlockEntity(source) instanceof RoadAnchorBlockEntity from)) {
      cancel();
      RoadController.status = "Magnetic A is no longer loaded.";
      return;
    }
    var position = a.getBlockPos();
    var settings = RoadController.settings;
    var startPort = MagneticTrack.Port.of(from);
    var endPort = MagneticTrack.Port.of(a);
    long revision = MagneticNetwork.clientRevision(mc.level);
    if (preview != null && revision == previewRevision
        && startPort.equals(preview.start) && endPort.equals(preview.end)
        && settings.equals(previewSettings)) return;
    previewRevision = revision;
    previewSettings = settings;
    try {
      preview = inversionPreview(startPort,endPort,null,settings);
      end = position;
      junctions = MagneticNetwork.previewJunctions(mc.level, preview);
      RoadController.status = junctions.isEmpty() ? "Click to build. R opens the Road Hammer settings."
          : "Click to connect the magnetic junction. R opens the Road Hammer settings.";
    } catch (IllegalArgumentException invalid) {
      preview = null;
      junctions = List.of();
      end = null;
      RoadController.status = invalid.getMessage();
    }
  }

  static MagneticTrack inversionPreview(MagneticTrack.Port first, MagneticTrack.Port last,
      MagneticInversion draft, RoadSettings settings) {
    var mc = Minecraft.getInstance();
    var tracks = MagneticNetwork.tracks(mc.level);
    settings=RoadPreferences.magneticSettings(settings);
    var profile = MagneticGeometry.continuation(first,last,tracks,
        settings.lanes(),settings.endLanes(),settings.laneWidth());
    double width = Math.max(2,profile.first()*profile.laneWidth());
    double shoulder = MagneticGeometry.connectedShoulder(first,last,tracks,.5);
    var id = new UUID(0,0);
    var style = new MagneticTrack.Style(profile.first(),-1,profile.first() > 1 || profile.last() > 1,
        null,false,profile.last(),settings.transitionSide() == 0 ? 1 : settings.transitionSide(),
        settings.transitionLength(),List.of()).withShoulder(shoulder).withDefaultRails(id);
    style=RoadPreferences.magneticStyle(style,id);
    var track = new MagneticTrack(id,mc.player.getUUID(),first,last,width,style,null,null,0,0,1,draft);
    MagneticGeometry.validateSpan(track);
    return track;
  }

  static void apply(MagneticTrack staged) {
    if (start == null || end == null) throw new IllegalArgumentException("Choose two anchors first.");
    confirm(buildCommand(staged));
  }

  private static CompoundTag buildCommand(MagneticTrack staged) {
    var command = new CompoundTag();
    command.putString("op","MAGNETIC_BUILD");
    command.putLong("a",staged.start.anchor().asLong());
    command.putLong("b",staged.end.anchor().asLong());
    command.putDouble("width",staged.width);
    command.put("style",staged.style.save());
    command.put("start",MagneticTools.angles(staged.start));
    command.put("end",MagneticTools.angles(staged.end));
    return command;
  }

  private static void confirm(CompoundTag command) {
    var mc=Minecraft.getInstance();
    mc.setScreen(VegetationConfirmScreen.magnetic(mc.screen,command,()->{
      cancel();
      MagneticTools.preview(null);
    }));
  }

  private static void orient(RoadAnchorBlockEntity a, int yaw, int pitch, int roll) {
    send("MAGNETIC_ORIENT", t -> {
      t.putLong("a", a.getBlockPos().asLong());
      t.putInt("yaw", yaw);
      t.putInt("pitch", pitch);
      t.putInt("roll", roll);
    });
  }

  private static void send(String operation, java.util.function.Consumer<CompoundTag> write) {
    if (Minecraft.getInstance().getConnection() == null) return;
    var tag = new CompoundTag();
    tag.putString("op", operation);
    write.accept(tag);
    PacketDistributor.sendToServer(new RoadPackets.Edit(tag));
  }
}
