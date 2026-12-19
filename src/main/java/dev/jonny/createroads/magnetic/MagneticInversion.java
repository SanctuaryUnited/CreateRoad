package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.math.MagneticSpline;
import dev.jonny.createroads.math.V3;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** A dimensioned route template expressed in the starting anchor's local frame. */
public record MagneticInversion(Preset preset, double length, double height, double sideways,
                                boolean mirrored) {
  public enum Preset {
    VERTICAL_LOOP("Vertical Loop", 56, 28, 20, false),
    CORKSCREW("Corkscrew", 94, 22, 26, false),
    BARREL_ROLL("Barrel Roll", 86, 0, 0, false),
    HALF_ROLL("Half Roll", 71, 8, 0, true),
    HALF_LOOP("Half Loop", 39, 28, 0, true),
    HALF_CORKSCREW("Half Corkscrew", 58, 22, 26, true),
    CORKSCREW_TO_HALF_LOOP("Corkscrew → Half Loop", 118, 28, 26, true),
    HALF_LOOP_TO_HALF_ROLL("Half Loop → Half Roll", 75, 28, 0, false);

    public final String label;
    final int length, height, sideways;
    public final boolean invertedExit;

    Preset(String label, int length, int height, int sideways, boolean invertedExit) {
      this.label = label;
      this.length = length;
      this.height = height;
      this.sideways = sideways;
      this.invertedExit = invertedExit;
    }

    public int minimumHeight() { return rolling() ? 0 : 12; }
    public int minimumSideways() { return sideways == 0 ? 0 : 8; }
    private boolean rolling() { return this == BARREL_ROLL || this == HALF_ROLL; }
    public MagneticInversion defaults() { return new MagneticInversion(this, length, height, sideways, false); }
  }

  public static final int MIN_LENGTH = 28, MAX_LENGTH = 160, MAX_HEIGHT = 96, MAX_SIDEWAYS = 72;
  private static final V3 UP = new V3(0,1,0), SOUTH = new V3(0,0,1);
  private static final V3 DOWN = UP.mul(-1), NORTH = SOUTH.mul(-1);

  public MagneticInversion {
    if (preset == null || !within(length, MIN_LENGTH, MAX_LENGTH)
        || !within(height, preset.minimumHeight(), MAX_HEIGHT)
        || !within(sideways, preset.minimumSideways(), MAX_SIDEWAYS))
      throw new IllegalArgumentException("Inversion dimensions are outside the supported range.");
  }

  private static boolean within(double value, double minimum, double maximum) {
    return Double.isFinite(value) && value >= minimum && value <= maximum;
  }

  public CompoundTag save() {
    var tag = new CompoundTag();
    tag.putString("preset", preset.name());
    tag.putDouble("length", length);
    tag.putDouble("height", height);
    tag.putDouble("sideways", sideways);
    tag.putBoolean("mirrored", mirrored);
    return tag;
  }

  public static MagneticInversion load(CompoundTag tag) {
    try {
      return new MagneticInversion(Preset.valueOf(tag.getString("preset")), tag.getDouble("length"),
          tag.getDouble("height"), tag.getDouble("sideways"), tag.getBoolean("mirrored"));
    } catch (IllegalArgumentException invalid) {
      throw new IllegalArgumentException("Invalid magnetic inversion preset or dimensions.", invalid);
    }
  }

  private record Knot(V3 point, V3 tangent, V3 up, double winding) {}
  private record Basis(V3 origin, V3 forward, V3 up, V3 right) {
    Basis(MagneticTrack.Port start) {
      this(start.point(), start.heading(), start.up(), cross(start.up(), start.heading()));
      if (!start.magnetic() || start.pitch() != 0 || start.roll() % 360 != 0)
        throw new IllegalArgumentException("Set Anchor A pitch and roll to zero relative to its mount.");
    }

    V3 direction(V3 v) {
      return right.mul(v.x()).add(up.mul(v.y())).add(forward.mul(v.z()));
    }
  }

  public MagneticTrack.Port suggestedEnd(MagneticTrack.Port start) {
    var basis = new Basis(start);
    var route = localRoute();
    var last = route.getLast();
    Direction mount = preset.invertedExit ? start.mount().getOpposite() : start.mount();
    var anchorCenter = basis.origin.add(basis.direction(last.point))
        .add(basis.up.mul(preset.invertedExit ? -.4375 : .4375));
    var pos = BlockPos.containing(anchorCenter.x(), anchorCenter.y(), anchorCenter.z());
    var forward = basis.direction(last.tangent).normalized();
    double best = -2;
    MagneticTrack.Port result = null;
    for (int yaw = 0; yaw < 360; yaw += 15) {
      var port = new MagneticTrack.Port(pos, mount, yaw, 0, 0, true);
      double dot = port.heading().dot(forward);
      if (dot > best) {
        result = port;
        best = dot;
      }
    }
    return result;
  }

  List<MagneticSpline.Frame> frames(MagneticTrack.Port start, MagneticTrack.Port end) {
    var basis = new Basis(start);
    var suggested = suggestedEnd(start);
    if (!end.magnetic() || end.mount() != suggested.mount() || end.pitch() != 0 || end.roll() % 360 != 0)
      throw new IllegalArgumentException("Use a magnetic Anchor B mounted "
          + suggested.mount().getName() + " with zero pitch and roll.");
    if (end.anchor().distSqr(suggested.anchor()) > 9)
      throw new IllegalArgumentException("Place Anchor B within 3 blocks of the marked exit.");
    var endForward = end.heading();
    if (endForward.dot(suggested.heading()) < 0) endForward = endForward.mul(-1);
    if (endForward.dot(suggested.heading()) < .9658)
      throw new IllegalArgumentException("Rotate Anchor B to match the exit direction in the preview.");

    var outline = localRoute();
    var nodes = new ArrayList<MagneticSpline.Node>(outline.size());
    for (int i = 0; i < outline.size(); i++) {
      var knot = outline.get(i);
      boolean last = i == outline.size() - 1;
      var position = last ? end.point() : basis.origin.add(basis.direction(knot.point));
      var forward = i == 0 ? basis.forward : last ? endForward : basis.direction(knot.tangent);
      nodes.add(new MagneticSpline.Node(position, forward, 0));
    }
    var reference = MagneticSpline.sample(nodes, basis.up, .75);
    int sample = 0;
    for (int i = 0; i < nodes.size(); i++) {
      var node = nodes.get(i);
      while (sample < reference.size() && reference.get(sample).position().distance(node.position()) > 1e-7) sample++;
      if (sample == reference.size()) throw new IllegalArgumentException("The inversion route cannot meet its anchors.");
      var frame = reference.get(sample);
      var knot = outline.get(i);
      var up = i == nodes.size() - 1 ? end.up() : basis.direction(knot.up);
      double angle = Math.toDegrees(Math.atan2(-up.dot(frame.right()), up.dot(frame.up())));
      double expected = mirrored ? -knot.winding : knot.winding;
      angle += Math.rint((expected - angle) / 360) * 360;
      nodes.set(i, new MagneticSpline.Node(node.position(), node.tangent(), angle));
      sample++;
    }
    return MagneticSpline.sample(nodes, basis.up, .75);
  }

  private List<Knot> localRoute() {
    var template = switch (preset) {
      case VERTICAL_LOOP -> List.of(level(-10,0,-28,SOUTH,0), level(-10,0,0,SOUTH,0),
          new Knot(new V3(-5,14,16),UP,NORTH,0), level(0,28,0,NORTH,180,0),
          new Knot(new V3(5,14,-16),DOWN,SOUTH,0),
          level(10,0,0,SOUTH,0), level(10,0,28,SOUTH,0));
      case HALF_LOOP -> halfLoop(false);
      case HALF_LOOP_TO_HALF_ROLL -> halfLoop(true);
      case CORKSCREW, HALF_CORKSCREW, CORKSCREW_TO_HALF_LOOP -> corkscrew();
      case BARREL_ROLL, HALF_ROLL -> roll();
    };
    var origin = template.getFirst().point;
    double x = preset.sideways == 0 ? 1 : sideways / preset.sideways;
    double y = preset.height == 0 ? 1 : height / preset.height;
    double z = length / preset.length;
    double sign = mirrored ? -1 : 1;
    var result = new ArrayList<Knot>(template.size());
    for (int i = 0; i < template.size(); i++) {
      var item = template.get(i);
      var p = item.point.sub(origin);
      double t = p.z() / preset.length;
      double lateral = preset.sideways == 0 ? sideways * t : 0;
      double rise = preset.height == 0 ? height * t : 0;
      var position = new V3((p.x() * x + lateral) * sign, p.y() * y + rise, p.z() * z);
      var tangent = new V3(item.tangent.x() * x * sign, item.tangent.y() * y, item.tangent.z() * z).normalized();
      var up = new V3(item.up.x() * sign / x, item.up.y() / Math.max(y,.01), item.up.z() / z);
      result.add(new Knot(position, tangent, up, item.winding));
    }
    return result;
  }

  private static List<Knot> halfLoop(boolean withRoll) {
    var knots = new ArrayList<Knot>();
    knots.add(level(0,0,-23,SOUTH,0));
    knots.add(level(0,0,0,SOUTH,0));
    knots.add(new Knot(new V3(0,14,16),UP,NORTH,0));
    knots.add(level(0,28,0,NORTH,180,0));
    if (withRoll) {
      knots.add(level(0,28,-46,NORTH,0,180));
      knots.add(level(0,28,-59,NORTH,0,180));
    } else knots.add(level(0,28,-23,NORTH,180,0));
    return knots;
  }

  private List<Knot> corkscrew() {
    int quarters = preset == Preset.HALF_CORKSCREW ? 2 : 4;
    var knots = new ArrayList<Knot>();
    var diagonal = new V3(1,0,1);
    knots.add(level(-10,0,-10,diagonal,0));
    for (int i = 0; i <= quarters; i++) {
      double theta = i * Math.PI / 2;
      var p = new V3(Math.rint(13 * Math.sin(theta)), Math.rint(11 * (1 - Math.cos(theta))), i * 18);
      var tangent = i % 2 == 0 ? new V3(i == 2 ? -1 : 1,0,1)
          : new V3(0,i == 1 ? 1 : -1,1);
      knots.add(new Knot(p, tangent, new V3(-Math.sin(theta),Math.cos(theta),0), i * 90));
    }
    if (preset == Preset.CORKSCREW_TO_HALF_LOOP) {
      knots.add(level(12,0,92,SOUTH,360));
      knots.add(new Knot(new V3(12,14,108),UP,NORTH,360));
      knots.add(level(12,28,92,NORTH,180,360));
      knots.add(level(12,28,70,NORTH,180,360));
    } else if (quarters == 2) knots.add(level(-12,22,48,new V3(-1,0,1),180));
    else knots.add(level(12,0,84,diagonal,360));
    return knots;
  }

  private List<Knot> roll() {
    boolean full = preset == Preset.BARREL_ROLL;
    int end = full ? 86 : 71;
    int rise = full ? 0 : 8;
    int turn = full ? 360 : 180;
    return List.of(level(0,0,0,SOUTH,0), level(0,0,12,SOUTH,0),
        level(0,rise,end-13,SOUTH,turn), level(0,rise,end,SOUTH,turn));
  }

  private static Knot level(int x,int y,int z,V3 tangent,int angle) {
    return level(x,y,z,tangent,angle,angle);
  }

  private static Knot level(int x,int y,int z,V3 tangent,int angle,int winding) {
    return new Knot(new V3(x,y,z), tangent, angle % 360 == 0 ? UP : DOWN, winding);
  }

  private static V3 cross(V3 a, V3 b) {
    return new V3(a.y()*b.z()-a.z()*b.y(), a.z()*b.x()-a.x()*b.z(), a.x()*b.y()-a.y()*b.x());
  }
}
