package dev.jonny.createroads.math;

import java.util.ArrayList;
import java.util.List;

/** A cubic centerline with a transported deck frame and authored, unwrapped roll. */
public final class MagneticSpline {
  private MagneticSpline() {}

  public record Node(V3 position, V3 tangent, double rollDegrees) {
    public Node {
      if (!position.finite() || !tangent.finite() || tangent.length() < 1e-8
          || !Double.isFinite(rollDegrees)) throw new IllegalArgumentException("Invalid track node.");
      tangent = tangent.normalized();
    }
  }

  public record Frame(V3 position, V3 forward, V3 right, V3 up, double distance) {
    public V3 point(double lateral, double height) {
      return position.add(right.mul(lateral)).add(up.mul(height));
    }
  }

  public static List<Frame> sample(List<Node> nodes, V3 startUp, double spacing) {
    if (nodes.size() < 2 || !startUp.finite() || !(spacing >= .05))
      throw new IllegalArgumentException("Invalid track sampling settings.");
    var out = new ArrayList<Frame>();
    V3 previousTangent = nodes.getFirst().tangent();
    V3 up = startUp.sub(previousTangent.mul(startUp.dot(previousTangent)));
    if (up.length() < 1e-8) throw new IllegalArgumentException("Track up is parallel to tangent.");
    up = up.normalized();
    V3 previous = nodes.getFirst().position();
    double distance = 0;

    for (int i = 1; i < nodes.size(); i++) {
      var a = nodes.get(i - 1);
      var b = nodes.get(i);
      double chord = a.position().distance(b.position());
      if (chord < 1e-6) throw new IllegalArgumentException("Consecutive track nodes coincide.");
      V3 separation = b.position().sub(a.position());
      double handleA = chord / 3;
      double handleB = handleA;
      // Orthogonal tangents on a planar quarter-turn reproduce the rebuild's circular handles.
      if (Math.abs(a.tangent().dot(b.tangent())) < 1e-6
          && Math.abs(separation.dot(cross(a.tangent(), b.tangent()))) < 1e-6
          && separation.dot(a.tangent()) > 0 && separation.dot(b.tangent()) > 0) {
        double scale = 4 * Math.tan(Math.PI / 8) / 3;
        handleA = scale * separation.dot(a.tangent());
        handleB = scale * separation.dot(b.tangent());
      }
      V3 p0 = a.position(), p1 = p0.add(a.tangent().mul(handleA));
      V3 p3 = b.position(), p2 = p3.sub(b.tangent().mul(handleB));
      double roll = b.rollDegrees() - a.rollDegrees();
      var curve = new Span(p0,p1,p2,p3,roll);
      var stations = new ArrayList<Double>();
      if (i == 1) stations.add(0.0);
      curve.stations(stations,0,1,spacing,0);
      if (out.size()+stations.size() > 131072)
        throw new IllegalArgumentException("Track sampling exceeds geometry budget.");
      for (double t : stations) {
        V3 position = CubicSpline.position(p0, p1, p2, p3, t);
        V3 derivative = CubicSpline.tangent(p0, p1, p2, p3, t);
        if (derivative.length() < 1e-8)
          throw new IllegalArgumentException("Track has a stationary tangent.");
        V3 tangent = derivative.normalized();
        up = transport(up, previousTangent, tangent);
        double radians = Math.toRadians(a.rollDegrees() + roll * eased(t));
        V3 right = cross(up, tangent).normalized();
        V3 rolledRight = right.mul(Math.cos(radians)).add(up.mul(Math.sin(radians)));
        V3 rolledUp = cross(tangent, rolledRight).normalized();
        distance += previous.distance(position);
        out.add(new Frame(position, tangent, rolledRight, rolledUp, distance));
        previous = position;
        previousTangent = tangent;
      }
    }
    return List.copyOf(out);
  }

  private static double eased(double t) {
    return t*t*(3-2*t);
  }

  /** Curvature and unwrapped roll can force closer samples than the straight span spacing. */
  private record Span(V3 a,V3 b,V3 c,V3 d,double roll) {
    void stations(List<Double> out,double from,double to,double spacing,int depth) {
      double mid = (from+to)*.5;
      var p = CubicSpline.position(a,b,c,d,from);
      var q = CubicSpline.position(a,b,c,d,to);
      var center = CubicSpline.position(a,b,c,d,mid);
      var first = CubicSpline.tangent(a,b,c,d,from).normalized();
      var last = CubicSpline.tangent(a,b,c,d,to).normalized();
      var tangent = CubicSpline.tangent(a,b,c,d,mid).normalized();
      boolean split = p.distance(q) > spacing || p.lerp(q,.5).distance(center) > .008
          || first.dot(tangent) < .99939 || tangent.dot(last) < .99939
          || Math.abs(roll*(eased(to)-eased(from))) > 2.5;
      if (!split) {
        out.add(to);
        return;
      }
      if (depth >= 15) throw new IllegalArgumentException("Track has an abrupt turn or exceeds its geometry budget.");
      stations(out,from,mid,spacing,depth+1);
      stations(out,mid,to,spacing,depth+1);
    }
  }

  private static V3 transport(V3 up, V3 oldForward, V3 forward) {
    V3 turn = cross(oldForward, forward);
    double cosine = oldForward.dot(forward);
    if (cosine < -.9999) throw new IllegalArgumentException("Track tangent reverses abruptly.");
    V3 rotated = up.add(cross(turn, up)).add(cross(turn, cross(turn, up)).mul(1 / (1 + cosine)));
    return rotated.sub(forward.mul(rotated.dot(forward))).normalized();
  }

  private static V3 cross(V3 a, V3 b) {
    return new V3(a.y() * b.z() - a.z() * b.y(), a.z() * b.x() - a.x() * b.z(),
        a.x() * b.y() - a.y() * b.x());
  }
}
