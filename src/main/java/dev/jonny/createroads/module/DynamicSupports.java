package dev.jonny.createroads.module;

import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.JunctionMeshBuilder;
import dev.jonny.createroads.road.RoadMeshBuilder;
import dev.jonny.createroads.road.RoadPath;
import dev.jonny.createroads.road.RoadSpline;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.IntStream;
import java.util.Map;

/** Structural profiles and geometry shared by both spline renderers. */
public final class DynamicSupports {
  public enum Placement {
    NONE("None"), UNDER_DECK("Under Deck"), OVERHEAD("Overhead"), BOTH("Both");
    public final String label;
    Placement(String label) { this.label = label; }
    public Placement next() { return values()[(ordinal() + 1) % values().length]; }
    public boolean includes(boolean overhead) { return this == BOTH || this == (overhead ? OVERHEAD : UNDER_DECK); }
  }

  public enum Style { STEEL, BOX, TWIN }
  public enum MountStyle { PLATE, FLANGE, SOCKET }
  public enum Option { STYLE, SPACING, RANGE, THICKNESS, MOUNT, PRIMARY, SECONDARY, BEAMS, X, CROSS, SIDE_X }

  public record Profile(Style style, int spacing, int range, double thickness, MountStyle mount,
      int primary, int secondary, int flags) {
    public Profile {
      if (spacing < 3 || spacing > 32 || range < 4 || range > MagneticTruss.MAX_RANGE
          || !Double.isFinite(thickness) || thickness < .12 || thickness > .6
          || primary < 0 || primary > 0xffffff || secondary < 0 || secondary > 0xffffff
          || flags < 0 || flags > 15)
        throw new IllegalArgumentException("Invalid structural support profile.");
    }

    public boolean enabled(Option option) { return (flags & bit(option)) != 0; }

    public String encode() {
      return style.ordinal()+","+spacing+","+range+","+Math.round(thickness*100)+","+mount.ordinal()+","
          +Integer.toHexString(primary)+","+Integer.toHexString(secondary)+","+flags;
    }

    public Profile with(Option option, int value) {
      return new Profile(option == Option.STYLE ? Style.values()[value] : style,
          option == Option.SPACING ? value : spacing,
          option == Option.RANGE ? value : range,
          option == Option.THICKNESS ? value / 100d : thickness,
          option == Option.MOUNT ? MountStyle.values()[value] : mount,
          option == Option.PRIMARY ? value : primary, option == Option.SECONDARY ? value : secondary,
          option.ordinal() >= Option.BEAMS.ordinal() ? flags ^ bit(option) : flags);
    }

    private static int bit(Option option) { return 1 << (option.ordinal() - Option.BEAMS.ordinal()); }

    static Profile decode(String value) {
      var p = value.split(",", -1);
      if (p.length != 8) throw new IllegalArgumentException("Invalid structural support profile.");
      int style = Integer.parseInt(p[0]), mount = Integer.parseInt(p[4]);
      if (style < 0 || style >= Style.values().length || mount < 0 || mount >= MountStyle.values().length)
        throw new IllegalArgumentException("Invalid structural style.");
      return new Profile(Style.values()[style], Integer.parseInt(p[1]), Integer.parseInt(p[2]),
          Integer.parseInt(p[3]) / 100d, MountStyle.values()[mount], Integer.parseInt(p[5],16),
          Integer.parseInt(p[6],16), Integer.parseInt(p[7]));
    }
  }

  public record Path(double length, double thickness, List<Double> stations, DoubleFunction<Frame> frame,
      DoubleUnaryOperator half, DoublePredicate open) {}

  static final double CLEARANCE = 4.5;
  static final double OUTRIGGER = .85;
  static final double PORTAL_DEPTH = .65;
  private DynamicSupports() {}

  public static boolean configured(RoadModule module) { return module.parameters().containsKey("supportPlacement"); }

  public static Placement placement(RoadModule module) {
    return Placement.valueOf(module.parameters().getOrDefault("supportPlacement", "UNDER_DECK"));
  }

  public static boolean match(RoadModule module) {
    return Boolean.parseBoolean(module.parameters().getOrDefault("matchSupports", "false"));
  }

  public static String key(boolean overhead) { return overhead ? "overheadSupport" : "underDeckSupport"; }

  public static Profile profile(RoadModule module, boolean overhead) {
    return storedProfile(module, overhead && (placement(module) != Placement.BOTH || !match(module)));
  }

  public static Profile storedProfile(RoadModule module, boolean overhead) {
    var value = module.parameters().get(key(overhead));
    return value == null ? new Profile(Style.STEEL, (int)module.spacing(), (int)MagneticTruss.range(module),
        .24, MountStyle.PLATE, (int)module.value("color", MagneticTruss.BEAM_COLOR),
        (int)module.value("secondaryColor", MagneticTruss.MOUNT_COLOR),
        MagneticTruss.xBraced(module) ? 15 : 1) : Profile.decode(value);
  }

  public static void validate(RoadModule module) {
    placement(module);
    storedProfile(module, false);
    storedProfile(module, true);
    if (!List.of("true","false").contains(module.parameters().getOrDefault("matchSupports", "false")))
      throw new IllegalArgumentException("Invalid matching option.");
  }

  public static RoadModule defaults(UUID road) {
    return new RoadModule(RoadModule.identity(road, MagneticTruss.TYPE), MagneticTruss.TYPE, List.of(road),
        Map.of("supportPlacement", "UNDER_DECK"));
  }

  public static double range(RoadModule module) {
    var placement = placement(module);
    return Math.max(placement.includes(false) ? profile(module, false).range() : 0,
        placement.includes(true) ? profile(module, true).range() : 0);
  }

  public static Path conventional(RoadSpline road, List<JunctionMeshBuilder.Patch> patches, double thickness) {
    var path = new RoadPath(road);
    return new Path(path.length, thickness, path.samples.stream().map(RoadSpline.Sample::distance).toList(), d -> {
      var sample = path.at(d);
      var forward = road.tangent(sample.segment(), sample.t()).normalized();
      var right = RoadMeshBuilder.edge(sample, 1, 0).sub(RoadMeshBuilder.edge(sample, 0, 0)).normalized();
      var up = MagneticTrack.cross(forward, right).normalized();
      return new Frame(RoadMeshBuilder.edge(sample, 0, 0), forward, right, up, d);
    }, d -> path.half(path.at(d)), d -> patches.stream().anyMatch(patch -> patch.appliesTo(road, path.at(d))));
  }

  public static Path magnetic(MagneticTrack track) {
    return new Path(track.length, dev.jonny.createroads.magnetic.MagneticDeckMesh.THICKNESS,
        track.frames.stream().map(Frame::distance).toList(), track::at, d -> track.widthAt(d)*.5, d -> false);
  }

  /** Keep route transitions and mounts attached in local space even when the road is inverted. */
  static List<MagneticTruss.Mount> survey(Path path, RoadModule module, double from, double to,
      MagneticTruss.Survey terrain) {
    var mounts = new ArrayList<MagneticTruss.Mount>();
    for (boolean overhead : new boolean[]{false, true}) {
      if (!placement(module).includes(overhead)) continue;
      var profile = profile(module, overhead);
      var nodes = stations(from, to, profile.spacing());
      for (int i=0;i<nodes.size();i++) {
        double at = nodes.get(i);
        if (path.open.test(at)) continue;
        var frame = path.frame.apply(at);
        double half = path.half.applyAsDouble(at);
        boolean clear = overhead && portalClear(path, terrain, at, profile.thickness());
        boolean bay = clear && i+1 < nodes.size() && bayClear(path,terrain,at,nodes.get(i+1),profile.thickness());
        for (int side : new int[]{-1, 1}) {
          double x = side * (overhead ? half + OUTRIGGER : inset(half));
          double y = overhead ? .04 : -path.thickness - MagneticTruss.depth(module);
          var start = frame.point(x, y);
          var root = frame.point(side*inset(half), -path.thickness-(overhead ? .36 : .04));
          var elbow = overhead ? frame.point(x, -path.thickness-.36) : start;
          var direction = frame.up().mul(overhead ? 1 : -1);
          var hit = terrain.find(start, direction, profile.range);
          if (hit == null || hit.normal().dot(direction) >= -.15
              || hit.position().distance(start) < profile.thickness
              || !terrain.clear(root, elbow) || !terrain.clear(elbow, start)) continue;
          double radius = profile.thickness * .53;
          if (!clearColumn(terrain, frame, start, direction, hit, radius)) continue;
          boolean portal = clear && start.distance(hit.position()) > CLEARANCE + PORTAL_DEPTH + profile.thickness()*1.5;
          mounts.add(new MagneticTruss.Mount(root, start, hit, profile.secondary,
              elbow, frame.forward(), profile, overhead, at, side,module.id(),portal,portal && bay));
        }
      }
    }
    return List.copyOf(mounts);
  }

  static boolean portalSpan(List<MagneticTruss.Mount> mounts,UUID layer,double from,double to) {
    return mounts.stream().filter(m -> layer.equals(m.layer()) && m.overhead())
        .filter(m -> m.station() == from && m.nextPortal() || m.station() == to && m.portal())
        .count() == 4;
  }

  private static boolean portalClear(Path path,MagneticTruss.Survey terrain,double at,double thickness) {
    var f = path.frame.apply(at);
    double width = path.half.applyAsDouble(at)+OUTRIGGER;
    for (double height : new double[]{CLEARANCE+.10,CLEARANCE+PORTAL_DEPTH+thickness*1.5})
      if (!terrain.clear(f.point(-width,height),f.point(width,height))) return false;
    return true;
  }

  private static boolean bayClear(Path path,MagneticTruss.Survey terrain,double from,double to,double thickness) {
    var stations = new ArrayList<Double>();
    stations.add(from);
    int first = Collections.binarySearch(path.stations,from);
    first = first < 0 ? -first-1 : first+1;
    for (int i=first;i<path.stations.size() && path.stations.get(i)<to;i++)
      stations.add(path.stations.get(i));
    stations.add(to);
    Frame previous = null;
    for (double at : stations) {
      if (path.open.test(at) || !portalClear(path,terrain,at,thickness)) return false;
      var f = path.frame.apply(at);
      if (previous != null)
        for (int side : new int[]{-1,1})
          for (double y : new double[]{CLEARANCE+.10,CLEARANCE+PORTAL_DEPTH+thickness*1.5})
            if (!terrain.clear(previous.point(side*(path.half.applyAsDouble(previous.distance())+OUTRIGGER),y),
                f.point(side*(path.half.applyAsDouble(at)+OUTRIGGER),y))) return false;
      previous = f;
    }
    return true;
  }

  private static boolean clearColumn(MagneticTruss.Survey terrain, Frame frame,
      V3 start, V3 direction,
      MagneticTruss.Hit hit, double radius) {
    double distance = hit.position().distance(start);
    for (int lateral : new int[]{-1, 1})
      for (int along : new int[]{-1, 1}) {
        var offset = frame.right().mul(lateral * radius).add(frame.forward().mul(along * radius));
        // Intersect the actual attachment plane so an angled pillar terminates flush.
        double offsetDistance = -offset.dot(hit.normal()) / direction.dot(hit.normal());
        if (distance + offsetDistance <= .02 || !terrain.clear(start.add(offset),
            start.add(offset).add(direction.mul(distance + offsetDistance - .012)))) return false;
      }
    return true;
  }

  static List<Double> stations(double from, double to, int spacing) {
    if (to - from < .08) return List.of();
    int count = Math.max(1, (int)Math.ceil((to-from)/spacing));
    // Keep mounts inside the module span, even at a continuation between two segments.
    double inset = Math.min(.15,(to-from)*.1);
    return IntStream.rangeClosed(0,count).mapToObj(i -> from+inset+(to-from-2*inset)*i/count).toList();
  }

  static double inset(double half) { return Math.max(.4, half-.64); }

  public static List<MagneticTruss.Mount> surveyConventional(Path path, RoadModule module,
      MagneticTruss.Survey survey) {
    return survey(path, module, module.from()*path.length, module.to()*path.length, survey);
  }

  public static List<RoadMeshBuilder.Section> conventionalSections(Path path, RoadModule module,
      List<MagneticTruss.Mount> mounts) {
    var out = new ArrayList<MagneticDecor.Part>();
    MagneticTruss.dynamic(out,path,module,module.from()*path.length,module.to()*path.length,mounts);
    for (var mount : mounts) MagneticTruss.dynamicMount(out,mount);
    return RoadMeshBuilder.sections(out.stream().map(MagneticDecor.Part::face).toList());
  }
}
