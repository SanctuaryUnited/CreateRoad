package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.LaneLayout;
import dev.jonny.createroads.road.RoadCodec;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/** One immutable link. Frame distance is shared by the mesh, tire grip and walking. */
public final class MagneticTrack {
  public record Port(BlockPos anchor, Direction mount, double yaw, int pitch, int roll, boolean magnetic) {
    public Port {
      if (!Double.isFinite(yaw) || Math.abs(pitch) > 90 || Math.abs(roll) > 720)
        throw new IllegalArgumentException("Invalid magnetic anchor rotation.");
    }

    public static Port of(RoadAnchorBlockEntity anchor) {
      boolean magnetic = MagneticAnchorBlock.magnetic(anchor.getBlockState());
      return new Port(anchor.getBlockPos(), magnetic
              ? anchor.getBlockState().getValue(BlockStateProperties.FACING) : Direction.UP,
          anchor.yaw(), magnetic ? anchor.magneticPitch() : 0,
          magnetic ? anchor.magneticRoll() : 0, magnetic);
    }

    V3 point() {
      var up = up();
      return new V3(anchor.getX() + .5, anchor.getY() + .5, anchor.getZ() + .5)
          .add(up.mul(-.4375));
    }

    V3 up() {
      return new V3(mount.getStepX(), mount.getStepY(), mount.getStepZ());
    }

    V3 heading() {
      double p = Math.toRadians(pitch);
      V3 d = Snapping.direction(yaw).mul(Math.cos(p)).add(0, Math.sin(p), 0);
      var world = mount.getRotation().transform((float) d.x(), (float) d.y(), (float) d.z(), new Vector3f());
      return new V3(world.x, world.y, world.z).normalized();
    }

    CompoundTag save() {
      var tag = new CompoundTag();
      tag.putLong("anchor", anchor.asLong());
      tag.putString("mount", mount.getName());
      tag.putDouble("yaw", yaw);
      tag.putInt("pitch", pitch);
      tag.putInt("roll", roll);
      tag.putBoolean("magnetic", magnetic);
      return tag;
    }

    static Port load(CompoundTag tag) {
      var mount = Direction.byName(tag.getString("mount"));
      if (mount == null) throw new IllegalArgumentException("Invalid magnetic mount.");
      return new Port(BlockPos.of(tag.getLong("anchor")), mount, tag.getDouble("yaw"),
          tag.getInt("pitch"), tag.getInt("roll"), tag.getBoolean("magnetic"));
    }
  }

  public record Boost(double from, double to, int lane, int laneMask) {
    public Boost(double from, double to, int lane) {
      this(from,to,lane,0);
    }

    public Boost {
      if (!Double.isFinite(from) || !Double.isFinite(to) || from < 0 || to > 1
          || to <= from || lane < -1 || lane >= LaneLayout.MAX_LANES
          || laneMask < 0 || (laneMask >>> LaneLayout.MAX_LANES) != 0)
        throw new IllegalArgumentException("Choose a boost range and lanes within the segment.");
    }

    public boolean includes(int index) {
      return laneMask != 0 ? (laneMask & (1 << index)) != 0 : lane < 0 || lane == index;
    }
  }

  public enum Marking {
    NONE("None", 0), DASHED("Dashed", 1), SHORT_DASHED("Short dashed", 1), SOLID("Single solid", 1),
    DOUBLE_SOLID("Double solid", 2), SOLID_DASHED("Solid and dashed", 2), DOUBLE_DASHED("Double dashed", 2);

    public final String label;
    final int strokes;

    Marking(String label, int strokes) {
      this.label = label;
      this.strokes = strokes;
    }

    boolean dashed(int stroke) {
      return this == DASHED || this == SHORT_DASHED || this == DOUBLE_DASHED || this == SOLID_DASHED && stroke == 1;
    }

    double cycle() { return this == SHORT_DASHED ? 1.5 : 3; }
    double dash() { return this == SHORT_DASHED ? .64 : 1.64; }

    public Marking next() { return values()[(ordinal() + 1) % values().length]; }

    static Marking load(CompoundTag tag, String name, Marking fallback) {
      for (var marking : values()) if (marking.name().equals(tag.getString(name))) return marking;
      return fallback;
    }
  }

  public record Colors(int edge, int median, int divider, int shoulderEdge, int shoulderSteel, int grating, int markingBands) {
    public Colors(int edge,int median,int divider,int shoulderEdge,int shoulderSteel) {
      this(edge,median,divider,shoulderEdge,shoulderSteel,-1,-1);
    }
    public Colors(int edge,int median,int divider) {
      this(edge,median,divider,edge,-1);
    }

    public static final Colors DEFAULT = new Colors(-1,-1,-1);
    private static final Colors LEGACY = new Colors(-1,net.minecraft.world.item.DyeColor.WHITE.getId(),-1);

    public Colors {
      if (edge < -1 || edge > 15 || median < -1 || median > 15 || divider < -1 || divider > 15
          || shoulderEdge < -1 || shoulderEdge > 15 || shoulderSteel < -1 || shoulderSteel > 15
          || grating < -1 || grating > 15 || markingBands < -1 || markingBands > 15)
        throw new IllegalArgumentException("Invalid magnetic road color.");
    }

    public static int tint(int dye, int fallback) {
      return dye < 0 ? fallback : net.minecraft.world.item.DyeColor.byId(dye).getTextureDiffuseColor();
    }
  }

  public record Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost,
      int endLanes, int alignment, double taper, List<RoadModule> decorations, double shoulder,
      Marking medianMarking, Marking dividerMarking, boolean extraForward, Colors colors, boolean grated) {
    public Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost,
        int endLanes, int alignment, double taper, List<RoadModule> decorations, double shoulder,
        Marking medianMarking, Marking dividerMarking, boolean extraForward, Colors colors) {
      this(lanes,color,dividers,boost,legacyBoost,endLanes,alignment,taper,decorations,shoulder,
          medianMarking,dividerMarking,extraForward,colors,false);
    }
    public Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost,
        int endLanes, int alignment, double taper, List<RoadModule> decorations, double shoulder,
        Marking medianMarking, Marking dividerMarking, boolean extraForward) {
      this(lanes,color,dividers,boost,legacyBoost,endLanes,alignment,taper,decorations,shoulder,
          medianMarking,dividerMarking,extraForward,Colors.DEFAULT);
    }

    public Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost,
        int endLanes, int alignment, double taper, List<RoadModule> decorations, double shoulder,
        Marking medianMarking, Marking dividerMarking) {
      this(lanes,color,dividers,boost,legacyBoost,endLanes,alignment,taper,decorations,shoulder,
          medianMarking,dividerMarking,true);
    }

    public Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost,
        int endLanes, int alignment, double taper, List<RoadModule> decorations, double shoulder) {
      this(lanes,color,dividers,boost,legacyBoost,endLanes,alignment,taper,decorations,shoulder,
          Marking.DOUBLE_SOLID,Marking.DASHED);
    }

    public Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost,
        int endLanes, int alignment, double taper, List<RoadModule> decorations) {
      this(lanes,color,dividers,boost,legacyBoost,endLanes,alignment,taper,decorations,0);
    }

    public Style withShoulder(double width) {
      return new Style(lanes,color,dividers,boost,legacyBoost,endLanes,alignment,taper,decorations,width,
          medianMarking,dividerMarking,extraForward,colors,grated);
    }

    public Style(int lanes, int color, boolean dividers, Boost boost, boolean legacyBoost) {
      this(lanes, color, dividers, boost, legacyBoost, lanes, 1, 32, List.of());
    }

    public int maxLanes() { return Math.max(lanes, endLanes); }

    int medianBoundary() {
      int continuing = Math.min(lanes,endLanes);
      int first = alignment == 0 ? 0 : LaneLayout.addedOnNegativeEdge(lanes,endLanes,alignment);
      if (continuing == 1)
        return Math.clamp(first + (extraForward ? 1 : 0),1,Math.max(1,maxLanes()-1));
      int forward = (continuing + (extraForward ? 1 : 0)) / 2;
      return first + forward;
    }

    public Style withDecorations(List<RoadModule> modules) {
      return new Style(lanes, color, dividers, boost, legacyBoost, endLanes, alignment, taper, modules, shoulder,
          medianMarking,dividerMarking,extraForward,colors,grated);
    }

    public Style withPaint(int shade, boolean lines) {
      return new Style(lanes, shade, lines, boost, legacyBoost, endLanes, alignment, taper, decorations, shoulder,
          medianMarking,dividerMarking,extraForward,colors,grated);
    }

    public Style withDefaultRails(UUID road) {
      return withDecorations(List.of(new RoadModule(RoadModule.identity(road,"default_guardrail_BOTH"),
          "guardrail",List.of(road),java.util.Map.of("side","BOTH","decorStyle","STEEL","spacing","4"))));
    }

    Style onRoad(UUID road) {
      return withDecorations(decorations.stream().map(layer -> {
        var original = layer.roads().getFirst();
        if (original.equals(road)) return layer;
        String key = "default_guardrail_"+layer.side();
        var id = layer.id();
        if (id.equals(RoadModule.identity(original,key))) id = RoadModule.identity(road,key);
        if (id.equals(RoadModule.identity(original,layer.type()))) id = RoadModule.identity(road,layer.type());
        return new RoadModule(id,layer.type(),List.of(road),layer.parameters(),layer.piers());
      }).toList());
    }

    public static final Style DEFAULT = new Style(1, -1, false, null, false);
    public Style {
      decorations = List.copyOf(decorations);
      java.util.Objects.requireNonNull(medianMarking);
      java.util.Objects.requireNonNull(dividerMarking);
      java.util.Objects.requireNonNull(colors);
      if (lanes < 1 || lanes > LaneLayout.MAX_LANES || endLanes < 1 ||
          endLanes > LaneLayout.MAX_LANES || color < -1 || color > 15
          || boost != null && (boost.lane >= Math.max(lanes,endLanes)
              || (boost.laneMask >>> Math.max(lanes,endLanes)) != 0)
          || alignment < -2 || alignment > 2 || !Double.isFinite(taper) || taper < 6 || taper > 256
          || !Double.isFinite(shoulder) || shoulder < 0 || shoulder > 3
          || decorations.size() > 16 || decorations.stream().map(RoadModule::id).distinct().count() != decorations.size())
        throw new IllegalArgumentException("Invalid magnetic lanes or markings.");
      for (var module : decorations) {
        module.validate();
        if (!module.decorative() && !module.type().equals("street_light") && !module.type().equals("magnetic_truss"))
          throw new IllegalArgumentException("Unsupported magnetic decoration.");
        if (module.height() > 12 || !module.piers().isEmpty())
          throw new IllegalArgumentException("Invalid magnetic decoration geometry.");
      }
    }

    public CompoundTag save() {
      var tag = new CompoundTag();
      tag.putInt("lanes", lanes);
      tag.putInt("color", color);
      tag.putBoolean("dividers", dividers);
      var palette = new CompoundTag();
      palette.putInt("edge",colors.edge);
      palette.putInt("median",colors.median);
      palette.putInt("divider",colors.divider);
      palette.putInt("shoulderEdge",colors.shoulderEdge);
      palette.putInt("shoulderSteel",colors.shoulderSteel);
      palette.putInt("grating",colors.grating);
      palette.putInt("markingBands",colors.markingBands);
      tag.put("colors",palette);
      if (grated) tag.putBoolean("gratedDeck",true);
      tag.putString("medianMarking", medianMarking.name());
      tag.putString("dividerMarking", dividerMarking.name());
      if (!extraForward) tag.putBoolean("extraForward", false);
      tag.putBoolean("legacy", legacyBoost);
      tag.putInt("endLanes", endLanes);
      tag.putInt("alignment", alignment);
      tag.putDouble("taper", taper);
      if (shoulder > 0) tag.putDouble("shoulder", shoulder);
      var modules = new net.minecraft.nbt.ListTag();
      decorations.forEach(module -> modules.add(RoadCodec.module(module)));
      if (!modules.isEmpty()) tag.put("decorations", modules);
      if (boost != null) {
        tag.putDouble("boostFrom", boost.from);
        tag.putDouble("boostTo", boost.to);
        tag.putInt("boostLane", boost.lane);
        if (boost.laneMask != 0) tag.putInt("boostMask",boost.laneMask);
      }
      return tag;
    }

    public static Style load(CompoundTag tag) {
      var palette = tag.getCompound("colors");
      return new Style(tag.getInt("lanes"), tag.getInt("color"), tag.getBoolean("dividers"),
          tag.contains("boostTo") ? new Boost(tag.getDouble("boostFrom"), tag.getDouble("boostTo"),
              tag.getInt("boostLane"),tag.getInt("boostMask")) : null, tag.getBoolean("legacy"),
          tag.contains("endLanes") ? tag.getInt("endLanes") : tag.getInt("lanes"),
          tag.contains("alignment") ? tag.getInt("alignment") : 1,
          tag.contains("taper") ? tag.getDouble("taper") : 32,
          tag.getList("decorations", 10).stream().map(
              entry -> RoadCodec.module((CompoundTag) entry)).toList(),tag.getDouble("shoulder"),
          Marking.load(tag,"medianMarking",Marking.DOUBLE_SOLID),Marking.load(tag,"dividerMarking",Marking.DASHED),
          !tag.contains("extraForward") || tag.getBoolean("extraForward"), tag.contains("colors",10)
              ? new Colors(palette.getInt("edge"),palette.getInt("median"),palette.getInt("divider"),
                  palette.contains("shoulderEdge") ? palette.getInt("shoulderEdge") : palette.getInt("edge"),
                  palette.contains("shoulderSteel") ? palette.getInt("shoulderSteel") : -1,
                  palette.contains("grating") ? palette.getInt("grating") : -1,
                  palette.contains("markingBands") ? palette.getInt("markingBands") : -1) : Colors.LEGACY,
          tag.getBoolean("gratedDeck"));
    }
  }

  /** An authored junction attachment to an exact station on a previously built span. */
  public record Dock(UUID track, double unit, V3 point, V3 forward, V3 up) {
    public Dock {
      if (!Double.isFinite(unit) || unit < 0 || unit > 1 || !point.finite()
          || !forward.finite() || !up.finite() || forward.length() < .9 || up.length() < .9)
        throw new IllegalArgumentException("Invalid magnetic junction attachment.");
    }

    public static Dock at(MagneticTrack track, double unit) {
      if (!Double.isFinite(unit) || unit < 0 || unit > 1)
        throw new IllegalArgumentException("Aim at a station on the magnetic deck.");
      var f = track.at(unit * track.length);
      return new Dock(track.id, unit, f.position(), f.forward(), f.up());
    }

    public CompoundTag save() {
      var tag = new CompoundTag();
      tag.putUUID("track", track);
      tag.putDouble("unit", unit);
      tag.put("point", dev.jonny.createroads.road.RoadCodec.vector(point));
      tag.put("forward", dev.jonny.createroads.road.RoadCodec.vector(forward));
      tag.put("up", dev.jonny.createroads.road.RoadCodec.vector(up));
      return tag;
    }

    static Dock load(CompoundTag tag) {
      return new Dock(tag.getUUID("track"), tag.getDouble("unit"),
          dev.jonny.createroads.road.RoadCodec.vector(tag.getCompound("point")),
          dev.jonny.createroads.road.RoadCodec.vector(tag.getCompound("forward")),
          dev.jonny.createroads.road.RoadCodec.vector(tag.getCompound("up")));
    }
  }

  public record Projection(Frame frame, double lateral, double height, double overhang) {}

  public final UUID id;
  public final UUID owner;
  public final Port start, end;
  public final double width;
  public final Style style;
  public final Dock startDock, endDock;
  public final MagneticInversion inversion;
  public final long revision;
  public final double trimFrom, trimTo;
  public final List<Frame> frames;
  public final double length;
  public final AABB bounds;

  public MagneticTrack(UUID id, UUID owner, Port start, Port end, double width) {
    this(id, owner, start, end, width, Style.DEFAULT, null, null, 0, 0, 1);
  }

  public MagneticTrack(UUID id, UUID owner, Port start, Port end, double width,
      Style style, Dock startDock, Dock endDock, long revision, double trimFrom, double trimTo) {
    this(id,owner,start,end,width,style,startDock,endDock,revision,trimFrom,trimTo,null);
  }

  public MagneticTrack(UUID id, UUID owner, Port start, Port end, double width,
      Style style, Dock startDock, Dock endDock, long revision, double trimFrom, double trimTo,
      MagneticInversion inversion) {
    this.id = id;
    this.owner = owner;
    this.start = start;
    this.end = end;
    this.width = width;
    this.style = style;
    this.startDock = startDock;
    this.endDock = endDock;
    this.inversion = inversion;
    this.revision = revision;
    this.trimFrom = trimFrom;
    this.trimTo = trimTo;
    if (!Double.isFinite(trimFrom) || !Double.isFinite(trimTo)
        || trimFrom < 0 || trimTo > 1 || trimTo - trimFrom < .10
        || startDock != null && trimFrom != 0 || endDock != null && trimTo != 1)
      throw new IllegalArgumentException("Invalid trim range for the magnetic link.");
    if ((!start.magnetic && !end.magnetic && startDock == null && endDock == null)
        || !Double.isFinite(width) || width < 2 || width > 96 || width * style.maxLanes() / style.lanes() + 2 * style.shoulder() > 96)
      throw new IllegalArgumentException("Magnetic links need a magnetic anchor and a deck width of 2–96 blocks.");
    var a = startDock == null ? start.point() : startDock.point;
    var b = endDock == null ? end.point() : endDock.point;
    V3 chord = b.sub(a);
    if (inversion == null && (chord.length() < 2.5 || chord.length() > 96))
      throw new IllegalArgumentException("Magnetic anchors must be 2.5–96 blocks apart.");
    if (inversion != null && (startDock != null || endDock != null || chord.length() < 2.5 || chord.length() > 192))
      throw new IllegalArgumentException("Inversions need two separate magnetic anchors within reach.");
    var full = inversion == null ? regularFrames(a,b,chord) : inversion.frames(start,end);
    frames = trimFrom == 0 && trimTo == 1 ? full : slice(full, trimFrom, trimTo);
    length = frames.getLast().distance();
    V3 head = frames.getFirst().position();
    AABB box = new AABB(head.x(), head.y(), head.z(), head.x(), head.y(), head.z());
    for (var frame : frames)
      box = box.minmax(new AABB(frame.position().x(), frame.position().y(), frame.position().z(),
          frame.position().x(), frame.position().y(), frame.position().z()));
    bounds = box.inflate(maxWidth() * .5 + (style.decorations().isEmpty() ? 3 : 14));
  }

  private List<Frame> regularFrames(V3 a, V3 b, V3 chord) {
    V3 first = startDock == null ? along(start.heading(), chord) : dockingHeading(startDock, chord);
    V3 last = endDock == null ? along(end.heading(), chord) : dockingHeading(endDock, chord);
    // A stack of wall-mounted anchors makes a straight vertical climb or drop.
    if (startDock == null && endDock == null && chord.horizontal() < .01 && start.mount == end.mount && start.mount.getAxis().isHorizontal()
        && start.pitch == 0 && end.pitch == 0) first = last = chord.normalized();
    V3 up = startDock == null ? perpendicularUp(start, first) : startDock.up;
    V3 endUp = endDock == null ? perpendicularUp(end, last) : endDock.up;
    var unrolled = MagneticSpline.sample(List.of(new MagneticSpline.Node(a, first, 0),
        new MagneticSpline.Node(b, last, 0)), up, .75);
    var tail = unrolled.getLast();
    double correction = Math.toDegrees(Math.atan2(-endUp.dot(tail.right()), endUp.dot(tail.up())));
    return MagneticSpline.sample(List.of(new MagneticSpline.Node(a, first, startDock == null ? start.roll : 0),
        new MagneticSpline.Node(b, last, (endDock == null ? end.roll : 0) + correction)), up, .75);
  }

  private static V3 dockingHeading(Dock dock, V3 chord) {
    V3 projected = chord.sub(dock.up.mul(chord.dot(dock.up)));
    if (projected.length() < 1e-5) return along(dock.forward, chord);
    var heading = projected.normalized();
    return Math.abs(heading.dot(dock.forward)) > .67 ? along(dock.forward, chord) : heading;
  }

  private static List<Frame> slice(List<Frame> all, double from, double to) {
    double total = all.getLast().distance();
    double start = from * total, end = to * total;
    var result = new java.util.ArrayList<Frame>();
    result.add(shift(interpolate(all, start), start));
    for (var f : all)
      if (f.distance() > start && f.distance() < end) result.add(shift(f,start));
    result.add(shift(interpolate(all, end), start));
    return List.copyOf(result);
  }

  private static Frame shift(Frame f, double start) {
    return new Frame(f.position(), f.forward(), f.right(), f.up(), f.distance() - start);
  }

  public MagneticTrack update(Port first, Port last, double width, Style style,
      double from, double to) {
    return new MagneticTrack(id, owner, first, last, width, style, startDock, endDock,
        revision + 1, from, to, inversion);
  }

  public List<?> frameKey() {
    return List.of(start,end,width,style.lanes(),style.endLanes(),style.alignment(),style.taper(),
        style.shoulder(),java.util.Optional.ofNullable(startDock),java.util.Optional.ofNullable(endDock),trimFrom,trimTo,
        java.util.Optional.ofNullable(inversion));
  }

  public boolean anchored(boolean first) {
    return first ? startDock == null && trimFrom == 0 : endDock == null && trimTo == 1;
  }

  public boolean usesAnchor(BlockPos pos) {
    return startDock == null && start.anchor.equals(pos) || endDock == null && end.anchor.equals(pos);
  }

  public boolean dependsOn(UUID parent) {
    return startDock != null && startDock.track.equals(parent) || endDock != null && endDock.track.equals(parent);
  }

  private static V3 along(V3 tangent, V3 chord) {
    return tangent.dot(chord) < -1e-6 ? tangent.mul(-1) : tangent;
  }

  private static V3 perpendicularUp(Port port, V3 forward) {
    V3 up = port.up();
    if (Math.abs(up.dot(forward)) > .995) {
      var reference = new Port(port.anchor, port.mount, port.yaw, 0, 0, port.magnetic);
      up = reference.heading().mul(-Math.copySign(1, port.pitch));
    }
    return up.sub(forward.mul(up.dot(forward))).normalized();
  }

  public Frame at(double distance) { return interpolate(frames,distance); }

  static Frame interpolate(List<Frame> frames, double distance) {
    if (distance <= 0) return frames.getFirst();
    if (distance >= frames.getLast().distance()) return frames.getLast();
    int lo = 0, hi = frames.size() - 1;
    while (hi - lo > 1) {
      int mid = (lo + hi) / 2;
      if (frames.get(mid).distance() < distance) lo = mid;
      else hi = mid;
    }
    var a = frames.get(lo);
    var b = frames.get(hi);
    double f = (distance - a.distance()) / (b.distance() - a.distance());
    var forward = a.forward().lerp(b.forward(), f).normalized();
    var right = a.right().lerp(b.right(), f);
    right = right.sub(forward.mul(right.dot(forward))).normalized();
    var up = cross(forward, right);
    return new Frame(a.position().lerp(b.position(), f), forward, right, up, distance);
  }

  public Projection project(V3 position) {
    double best = Double.POSITIVE_INFINITY, distance = 0;
    for (int i = 1; i < frames.size(); i++) {
      var a = frames.get(i - 1);
      var b = frames.get(i);
      var vector = b.position().sub(a.position());
      var delta = position.sub(a.position());
      double t = Math.clamp(delta.dot(vector) / Math.max(1e-12, vector.dot(vector)), 0, 1);
      var projected = delta.sub(vector.mul(t));
      double error = projected.dot(projected);
      if (error < best) {
        best = error;
        distance = a.distance() + (b.distance() - a.distance()) * t;
      }
    }
    var frame = at(distance);
    var delta = position.sub(frame.position());
    return new Projection(frame, delta.dot(frame.right()), delta.dot(frame.up()), delta.dot(frame.forward()));
  }

  public static V3 cross(V3 a, V3 b) {
    return new V3(a.y() * b.z() - a.z() * b.y(), a.z() * b.x() - a.x() * b.z(),
        a.x() * b.y() - a.y() * b.x());
  }

  public double maxWidth() { return width * style.maxLanes() / style.lanes() + 2 * style.shoulder(); }

  public double laneCountAt(double distance) {
    return LaneLayout.count(style.lanes(), style.endLanes(), distance, length, style.taper());
  }

  public double widthAt(double distance) { return laneCountAt(distance) * width / style.lanes() + 2 * style.shoulder(); }

  public int laneAt(double lateral) { return laneAt(lateral, 0); }

  public int laneAt(double lateral, double distance) {
    int best = 0;
    double error = Double.POSITIVE_INFINITY;
    for (int lane = 0; lane < style.maxLanes(); lane++) {
      double a = laneEdge(lane, distance), b = laneEdge(lane + 1, distance);
      if (b - a <= .01) continue;
      double gap = Math.abs(lateral - (a + b) * .5);
      if (gap < error) {
        best = lane;
        error = gap;
      }
    }
    return best;
  }

  public double laneEdge(int lane) { return laneEdge(lane, 0); }

  public double laneEdge(int lane, double distance) {
    return LaneLayout.boundary(style.lanes(), style.endLanes(), width / style.lanes(),
        style.alignment(), lane, laneCountAt(distance));
  }

  /** In the transported frame, physical right for A→B is the negative lateral side. */
  boolean hasMedian(double station) {
    int boundary = style.medianBoundary();
    return style.maxLanes() > 1 && laneCountAt(station) > 1.02
        && laneEdge(boundary,station) > laneEdge(0,station) + .01
        && laneEdge(boundary,station) < laneEdge(style.maxLanes(),station) - .01;
  }

  public int directionalLane(int desired, int facing, double station) {
    int first = 0, end = style.maxLanes();
    if (hasMedian(station)) {
      if (facing > 0) end = style.medianBoundary();
      else first = style.medianBoundary();
    }
    int best = first, gap = Integer.MAX_VALUE;
    for (int lane = first; lane < end; lane++) {
      if (laneEdge(lane+1,station)-laneEdge(lane,station) > .01 && Math.abs(lane-desired) < gap) {
        best = lane;
        gap = Math.abs(lane-desired);
      }
    }
    return best;
  }

  double trafficLateral(double lateral, int facing, double station, double vehicleWidth) {
    double half = widthAt(station) * .5;
    double radius = vehicleWidth * .5;
    double min = Math.min(0,-half+radius), max = Math.max(0,half-radius);
    if (hasMedian(station)) {
      double median = laneEdge(style.medianBoundary(),station);
      if (facing > 0) max = Math.max(min, median-radius);
      else min = Math.min(max, median+radius);
    }
    return Math.clamp(lateral,min,max);
  }

  public boolean boostStation(double distance) {
    if (transition(distance)) return false;
    var pad = style.boost;
    double unit = distance / length;
    return pad == null ? style.legacyBoost && distance % 12 >= 6 && distance % 12 < 8
        : unit >= pad.from && unit <= pad.to;
  }

  public boolean boostLane(int lane) {
    return style.boost == null || style.boost.includes(lane);
  }

  public boolean boost(double distance) { return boost(distance,0); }

  public boolean boost(double distance, double lateral) {
    return boostStation(distance) && boostLane(laneAt(lateral,distance));
  }

  public V3 laneCenter(int lane,double distance) {
    return at(distance).point((laneEdge(lane,distance)+laneEdge(lane+1,distance))*.5,0);
  }

  /** Detects a short pad crossed between two physics samples, including its lateral limits. */
  public boolean crossesBoost(double from, double acrossFrom, double to, double acrossTo) {
    var pad = style.boost;
    if (Math.abs(to - from) < 1e-8) return false;
    double low = Math.max(Math.min(from, to), startMagnetic() ? 0 : 2.00001);
    double high = Math.min(Math.max(from, to), endMagnetic() ? length : length - 2.00001);
    if (low > high) return false;
    if (pad == null) {
      if (!style.legacyBoost) return false;
      double start = Math.floor(low / 12) * 12 + 6;
      if (low >= start + 2) start += 12;
      return high >= start;
    }
    low = Math.max(low, pad.from * length);
    high = Math.min(high, pad.to * length);
    if (low > high) return false;
    if (pad.lane < 0 && pad.laneMask == 0) return true;
    for (int lane=0;lane<style.maxLanes();lane++) {
      if (!pad.includes(lane)) continue;
      // Subdivide long physics sweeps to account for curving lane boundaries.
      int steps = Math.max(1,(int)Math.ceil((high-low)/.25));
      for (int i=0;i<=steps;i++) {
        double station = low + (high-low)*i/steps;
        double across = acrossFrom + (acrossTo-acrossFrom)*(station-from)/(to-from);
        double left = laneEdge(lane,station), right = laneEdge(lane+1,station);
        if (right-left > .01 && across >= left && across < right) return true;
        if (i == steps) continue;
        double next = low + (high-low)*(i+1)/steps;
        double end = acrossFrom + (acrossTo-acrossFrom)*(next-from)/(to-from);
        double endLeft = laneEdge(lane,next), endRight = laneEdge(lane+1,next);
        if ((right-left > .01 || endRight-endLeft > .01)
            && Math.max(across-left,end-endLeft) >= 0 && Math.min(across-right,end-endRight) < 0) return true;
      }
    }
    return false;
  }

  public boolean startMagnetic() { return startDock != null || start.magnetic; }
  public boolean endMagnetic() { return endDock != null || end.magnetic; }

  public boolean transition(double distance) {
    return !startMagnetic() && distance <= 2 || !endMagnetic() && distance >= length - 2;
  }

  public CompoundTag save() {
    var tag = new CompoundTag();
    tag.putUUID("id", id);
    tag.putUUID("owner", owner);
    tag.put("start", start.save());
    tag.put("end", end.save());
    tag.putDouble("width", width);
    tag.put("style", style.save());
    tag.putLong("revision", revision);
    tag.putDouble("trimFrom", trimFrom);
    tag.putDouble("trimTo", trimTo);
    if (startDock != null) tag.put("startDock", startDock.save());
    if (endDock != null) tag.put("endDock", endDock.save());
    if (inversion != null) tag.put("inversion", inversion.save());
    return tag;
  }

  public static MagneticTrack load(CompoundTag tag) {
    return new MagneticTrack(tag.getUUID("id"), tag.getUUID("owner"),
        Port.load(tag.getCompound("start")), Port.load(tag.getCompound("end")), tag.getDouble("width"),
        tag.contains("style") ? Style.load(tag.getCompound("style")) : new Style(1, -1, false, null, true),
        tag.contains("startDock") ? Dock.load(tag.getCompound("startDock")) : null,
        tag.contains("endDock") ? Dock.load(tag.getCompound("endDock")) : null,
        tag.getLong("revision"), tag.getDouble("trimFrom"),
        tag.contains("trimTo") ? tag.getDouble("trimTo") : 1,
        tag.contains("inversion",10) ? MagneticInversion.load(tag.getCompound("inversion")) : null);
  }
}
