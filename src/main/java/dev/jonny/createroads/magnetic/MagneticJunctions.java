package dev.jonny.createroads.magnetic;

import java.util.*;
import dev.jonny.createroads.math.V3;
import net.minecraft.core.BlockPos;

/** Discovers shared anchors and follows saved deck attachments. */
public final class MagneticJunctions {
  public record Exit(double station, MagneticTrack track, double entry, int direction) {}

  private record Node(BlockPos anchor, UUID track, long station) {}
  public record Arm(MagneticTrack track, double station) {
    public boolean atStart() { return station == 0; }
    public double away(double distance) { return station + (atStart() ? distance : -distance); }
  }

  public record Hub(BlockPos anchor, List<Arm> arms) {}

  private record TurnKey(UUID track, int direction, Exit exit) {}
  private final Map<UUID, List<Exit>> exits = new HashMap<>();
  private final Map<BlockPos, List<Arm>> anchors = new HashMap<>();
  private final Map<BlockPos, Optional<MagneticJunctionDeck>> decks = new HashMap<>();
  private final Map<UUID, List<Hub>> hubs = new HashMap<>();
  private final Map<TurnKey, Optional<MagneticTurnout>> turns = new HashMap<>();

  MagneticJunctions(Map<UUID, MagneticTrack> tracks) {
    var nodes = new LinkedHashMap<Node, Set<Arm>>();
    for (var t : tracks.values()) {
      attach(tracks, nodes, t, true);
      attach(tracks, nodes, t, false);
    }
    for (var entry : nodes.entrySet()) {
      var arms = entry.getValue();
      var anchor = entry.getKey().anchor;
      if (anchor != null) {
        var attached = List.copyOf(arms);
        anchors.put(anchor, attached);
        boolean magnetic = attached.stream().anyMatch(arm ->
            arm.atStart() ? arm.track.startMagnetic() : arm.track.endMagnetic());
        if (magnetic && (attached.size() >= 3 || startsFork(attached))) {
          var hub = new Hub(anchor, attached);
          for (var arm : arms) hubs.computeIfAbsent(arm.track.id, ignored -> new ArrayList<>()).add(hub);
        }
      }
      for (var from : arms) {
        var routes = exits.computeIfAbsent(from.track.id, ignored -> new ArrayList<>());
        for (var to : arms) {
          if (from.track == to.track) continue;
          if (to.station > .05) routes.add(new Exit(from.station, to.track, to.station, -1));
          if (to.station < to.track.length - .05) routes.add(new Exit(from.station, to.track, to.station, 1));
        }
      }
    }
    exits.replaceAll((id, value) -> List.copyOf(value));
    hubs.replaceAll((id, value) -> List.copyOf(value));
  }

  int armsAt(BlockPos anchor) {
    return anchors.getOrDefault(anchor, List.of()).size();
  }

  private static boolean startsFork(List<Arm> arms) {
    if (arms.size() != 2) return false;
    var first = arms.getFirst();
    var second = arms.getLast();
    // Both arms leave the anchor in the same direction, then diverge.
    // Opposing tangents at an ordinary shared section remain a through connection.
    var a = first.track.at(first.station).forward().mul(first.atStart() ? 1 : -1);
    var b = second.track.at(second.station).forward().mul(second.atStart() ? 1 : -1);
    return a.dot(b) > .65;
  }

  boolean hasHub(MagneticTrack track, BlockPos anchor) {
    return hubs.getOrDefault(track.id, List.of()).stream().anyMatch(hub -> hub.anchor.equals(anchor));
  }

  List<MagneticJunctionDeck> decks(MagneticTrack track) {
    var found = new ArrayList<MagneticJunctionDeck>();
    for (var hub : hubs.getOrDefault(track.id, List.of()))
      decks.computeIfAbsent(hub.anchor, ignored -> Optional.ofNullable(MagneticJunctionDeck.build(hub)))
          .ifPresent(found::add);
    return List.copyOf(found);
  }

  /** Looks along the arm, where branches sharing the same anchor heading start to diverge. */
  static V3 outward(MagneticTrack track, double station, int direction) {
    double room = direction > 0 ? track.length - station : station;
    double look = Math.min(6, Math.max(.25, room * .55));
    var near = track.at(station);
    var far = track.at(station + direction * look);
    var chord = far.position().sub(near.position());
    return chord.length() < .001 ? near.forward().mul(direction) : chord.normalized();
  }

  private static void attach(Map<UUID, MagneticTrack> tracks, Map<Node, Set<Arm>> nodes,
      MagneticTrack from, boolean first) {
    var dock = first ? from.startDock : from.endDock;
    if (dock == null && !from.anchored(first)) return;
    var node = node(tracks, from, first);
    if (node == null) return;
    var arms = nodes.computeIfAbsent(node, ignored -> new LinkedHashSet<>());
    arms.add(new Arm(from, first ? 0 : from.length));
    if (node.track != null) {
      var parent = tracks.get(node.track);
      if (parent != null) arms.add(new Arm(parent, node.station / 4096d * parent.length));
    }
  }

  private static Node node(Map<UUID, MagneticTrack> tracks, MagneticTrack track, boolean first) {
    var seen = new HashSet<UUID>();
    while (seen.add(track.id)) {
      var dock = first ? track.startDock : track.endDock;
      if (dock == null) {
        if (!track.anchored(first))
          return new Node(null, track.id, first ? 0 : 4096);
        return new Node((first ? track.start : track.end).anchor(), null, 0);
      }
      if (dock.unit() > 0 && dock.unit() < 1)
        return new Node(null, dock.track(), Math.round(dock.unit() * 4096));
      track = tracks.get(dock.track());
      if (track == null) return null;
      first = dock.unit() == 0;
    }
    return null;
  }

  public List<Exit> from(MagneticTrack track) {
    return exits.getOrDefault(track.id, List.of());
  }

  /** A two-arm join with coincident deck edges, regardless of curvature away from the join. */
  static boolean directContinuation(MagneticTrack track, Exit exit, List<Exit> exits) {
    boolean fromStart = exit.station == 0;
    boolean toStart = exit.entry == 0;
    if ((!fromStart && exit.station != track.length)
        || (!toStart && exit.entry != exit.track.length)
        || exits.stream().anyMatch(other -> other != exit && other.station == exit.station))
      return false;
    var a = track.at(exit.station);
    var b = exit.track.at(exit.entry);
    double outwardDot = a.forward().dot(b.forward()) * (fromStart == toStart ? 1 : -1);
    return outwardDot < -1 + 1e-8
        && a.up().dot(b.up()) > 1 - 1e-8
        && a.position().distance(b.position()) < 1e-6
        && Math.abs(track.widthAt(exit.station) - exit.track.widthAt(exit.entry)) < 1e-6;
  }

  MagneticTurnout turnout(MagneticTrack source, int direction, Exit exit) {
    return turns.computeIfAbsent(new TurnKey(source.id, direction, exit),
        ignored -> Optional.ofNullable(MagneticTurnout.connect(source, direction, exit))).orElse(null);
  }

  public static double snap(MagneticTrack track, double unit, List<Exit> current) {
    if (!Double.isFinite(unit) || unit < 0 || unit > 1)
      throw new IllegalArgumentException("Choose a station on the magnetic deck.");
    double at = unit * track.length;
    if (at < .75) return 0;
    if (track.length - at < .75) return 1;
    for (var exit : current)
      if (Math.abs(exit.station - at) < .75) return exit.station / track.length;
    return Math.round(unit * 4096) / 4096d;
  }
}
