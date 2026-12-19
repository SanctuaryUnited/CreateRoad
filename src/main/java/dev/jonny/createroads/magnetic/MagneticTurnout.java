package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.math.MagneticSpline;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.MagneticSpline.Node;
import java.util.List;

/** A turn through a junction, sampled in the same frame space as its two decks. */
public record MagneticTurnout(MagneticTrack source, MagneticTrack target, double approach,
    double departure, int incoming, int outgoing, List<Frame> frames) {
  public double length() { return frames.getLast().distance(); }
  public double width() { return Math.min(source.widthAt(approach), target.widthAt(departure)); }
  public Frame at(double distance) { return MagneticTrack.interpolate(frames, distance); }

  public static MagneticTurnout connect(MagneticTrack track, int direction, MagneticJunctions.Exit exit) {
    var target = exit.track();
    double availableIn = direction > 0 ? exit.station() : track.length - exit.station();
    double availableOut = exit.direction() > 0 ? target.length - exit.entry() : exit.entry();
    if (availableIn < .1 || availableOut < .1) return null;
    var near = track.at(exit.station());
    var far = target.at(exit.entry());
    double alignment = near.forward().dot(far.forward()) * direction * exit.direction();
    double arms = -MagneticJunctions.outward(track, exit.station(), -direction)
        .dot(MagneticJunctions.outward(target, exit.entry(), exit.direction()));
    if (alignment > .997 && arms > .985 && near.up().dot(far.up()) > .997) return null;
    double cut = Math.clamp(Math.min(track.widthAt(exit.station()), target.widthAt(exit.entry())) * .58, 1.6, 5.5);
    double approach = exit.station() - direction * Math.min(availableIn, cut);
    double departure = exit.entry() + exit.direction() * Math.min(availableOut, cut);
    var a = track.at(approach);
    var b = target.at(departure);
    if (a.position().distance(b.position()) < .15) return null;
    var start = new Node(a.position(), a.forward().mul(direction), 0);
    var finish = new Node(b.position(), b.forward().mul(exit.direction()), 0);
    try {
      var unrolled = MagneticSpline.sample(List.of(start, finish), a.up(), .26);
      var end = unrolled.getLast();
      double roll = Math.toDegrees(Math.atan2(-b.up().dot(end.right()), b.up().dot(end.up())));
      var frames = Math.abs(roll) < .01 ? unrolled : MagneticSpline.sample(
          List.of(start, new Node(finish.position(), finish.tangent(), roll)), a.up(), .26);
      return new MagneticTurnout(track, target, approach, departure, direction, exit.direction(), frames);
    } catch (IllegalArgumentException invalidTurn) {
      return null;
    }
  }
}
