package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.module.BridgeDeck;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.RoadPath;
import dev.jonny.createroads.road.RoadSpline;
import java.util.Collection;
import java.util.List;

/** Conventional footprint and compatible edge stations at a mixed-material end. */
public record MagneticApproach(double startClearance, double endClearance, double startEdge, double endEdge) {
  public static final MagneticApproach NONE = new MagneticApproach(0,0);

  public MagneticApproach(double startClearance,double endClearance) {
    this(startClearance,endClearance,Double.NaN,Double.NaN);
  }

  public static MagneticApproach resolve(MagneticTrack track, Collection<RoadSpline> roads) {
    return resolve(track,roads,List.of());
  }

  public static MagneticApproach resolve(MagneticTrack track, Collection<RoadSpline> roads,
      Collection<RoadModule> modules) {
    var start = connected(track,roads,true);
    var end = connected(track,roads,false);
    return new MagneticApproach(MagneticDeckOverlap.clearance(track,true,start),
        MagneticDeckOverlap.clearance(track,false,end), edge(track, start, modules, true),
        edge(track, end, modules, false));
  }

  private static List<RoadSpline> connected(MagneticTrack track, Collection<RoadSpline> roads, boolean start) {
    if ((start ? track.startMagnetic() : track.endMagnetic()) || !track.anchored(start)) return List.of();
    var anchor = (start ? track.start : track.end).anchor();
    return roads.stream().filter(road -> road.points().stream().anyMatch(point ->
        Math.abs(point.position().x()-anchor.getX()-.5) < .05 &&
        Math.abs(point.position().z()-anchor.getZ()-.5) < .05 &&
        Math.abs(point.position().y()-anchor.getY()) < .15)).toList();
  }

  private static double edge(MagneticTrack track, List<RoadSpline> roads, Collection<RoadModule> modules,
      boolean start) {
    if (roads.isEmpty()) return Double.NaN;
    var end = track.at(start ? 0 : track.length);
    var inward = end.forward().mul(start ? 1 : -1);
    double width = Double.NaN;
    double best = -.94;
    for (var road : roads) {
      var path = new RoadPath(road);
      for (boolean first : new boolean[]{true,false}) {
        var sample = path.at(first ? 0 : path.length);
        if (sample.position().add(0,.0625,0).distance(end.position()) > .16) continue;
        var forward = road.tangent(sample.segment(),sample.t()).normalized().mul(first ? 1 : -1);
        double towards = forward.dot(inward);
        if (towards >= best) continue;
        best = towards;
        width = BridgeDeck.edge(path,sample,modules)-.15;
      }
    }
    return width;
  }

  double fromClearance(MagneticTrack track, double station) {
    double start = track.startMagnetic() ? Double.POSITIVE_INFINITY : station-startClearance;
    double end = track.endMagnetic() ? Double.POSITIVE_INFINITY : track.length-station-endClearance;
    return Math.min(start,end);
  }

  double alignedEdge(MagneticTrack track,double station,int side) {
    double standard = track.widthAt(station)*.5-.15;
    double endDistance = track.length-station;
    double d = station <= endDistance ? station : endDistance;
    double edge = station <= endDistance ? startEdge : endEdge;
    if (d >= 2 || !Double.isFinite(edge)) return side*standard;
    double t = d/2;
    return side*(edge + (standard-edge)*t*t*(3-2*t));
  }
}
