package dev.jonny.createroads.math;

/** Shared Bézier centerline evaluation for road profiles and oriented magnetic spans. */
public final class CubicSpline {
  private CubicSpline() {}

  public static V3 position(V3 a, V3 b, V3 c, V3 d, double t) {
    double u = 1 - t;
    return a.mul(u * u * u).add(b.mul(3 * u * u * t))
        .add(c.mul(3 * u * t * t)).add(d.mul(t * t * t));
  }

  public static V3 tangent(V3 a, V3 b, V3 c, V3 d, double t) {
    double u = 1 - t;
    return b.sub(a).mul(3 * u * u).add(c.sub(b).mul(6 * u * t))
        .add(d.sub(c).mul(3 * t * t));
  }
}
