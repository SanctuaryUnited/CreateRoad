package dev.jonny.createroads.road;

/** Integrated smooth grade ramps: exact endpoint heights/grades and a steady central climb. */
public final class SlopeProfile {
  private static double ramp(double t, double a) {
    double u = t / a;
    return a * (u * u * u - .5 * u * u * u * u);
  }

  public static double progress(double t, double a) {
    if (t < a) return ramp(t, a) / (1 - a);
    if (t > 1 - a) return 1 - ramp(1 - t, a) / (1 - a);
    return (t - a / 2) / (1 - a);
  }

  public static double rate(double t, double a) {
    double u = t < a ? t / a : t > 1 - a ? (1 - t) / a : 1;
    return u * u * (3 - 2 * u) / (1 - a);
  }

  public static double fraction(RoadControlPoint a, RoadControlPoint b) {
    double l = Math.max(.25, b.position().sub(a.position()).horizontal());
    return Math.clamp(
        (a.transition() + b.transition()) * .5 / l * (a.tension() + b.tension()) * .5, .02, .5);
  }

  public static double height(RoadControlPoint a, RoadControlPoint b, double t) {
    double l = b.position().sub(a.position()).horizontal(),
        g0 = a.grade(),
        g1 = b.grade(),
        dy = b.position().y() - a.position().y();
    return a.position().y()
        + l * (g0 * t + (g1 - g0) * t * t / 2)
        + (dy - l * (g0 + g1) / 2) * progress(t, fraction(a, b));
  }

  public static double derivative(RoadControlPoint a, RoadControlPoint b, double t) {
    double l = b.position().sub(a.position()).horizontal(),
        g0 = a.grade(),
        g1 = b.grade(),
        dy = b.position().y() - a.position().y();
    return l * (g0 + (g1 - g0) * t) + (dy - l * (g0 + g1) / 2) * rate(t, fraction(a, b));
  }
}
