package dev.jonny.createroads.paint;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.*;
import java.util.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

/** Original, continuous arrow outlines. Canvas x is driver-right; canvas y points down. */
public final class PavementArrows {
  private static final GeometryFactory GF = new GeometryFactory();
  private static final Map<RoadArtwork.Symbol, Area> OUTLINES =
      new EnumMap<>(RoadArtwork.Symbol.class);
  private static final Map<RoadArtwork.Symbol, Geometry> GEOMETRY =
      new EnumMap<>(RoadArtwork.Symbol.class);

  static {
    for (var symbol : RoadArtwork.Symbol.values())
      if (symbol.arrow()) {
        var outline = make(symbol);
        OUTLINES.put(symbol, outline);
        GEOMETRY.put(symbol, geometry(outline));
      }
  }

  private PavementArrows() {}

  public static Shape outline(RoadArtwork.Symbol symbol) {
    return new Area(OUTLINES.get(symbol));
  }

  /** Normalized x is driver-right and y is forward. Callers must not mutate the cached geometry. */
  public static Geometry normalized(RoadArtwork.Symbol symbol) {
    return GEOMETRY.get(symbol);
  }

  private static Area head(double x, double y, double dx, double dy, double length, double wing) {
    double n = Math.hypot(dx, dy);
    dx /= n;
    dy /= n;
    double nx = -dy, ny = dx;
    var p = new Path2D.Double();
    p.moveTo(x, y);
    p.lineTo(x - dx * length + nx * wing, y - dy * length + ny * wing);
    p.lineTo(x - dx * length * .8 + nx * 5, y - dy * length * .8 + ny * 5);
    p.lineTo(x - dx * length * .8 - nx * 5, y - dy * length * .8 - ny * 5);
    p.lineTo(x - dx * length - nx * wing, y - dy * length - ny * wing);
    p.closePath();
    return new Area(p);
  }

  private static Area stroke(Path2D path) {
    return new Area(
        new BasicStroke(10, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND).createStrokedShape(path));
  }

  private static Area straight() {
    var a = new Area(new Rectangle2D.Double(27, 29, 10, 93));
    a.add(head(32, 6, 0, -1, 30, 21));
    return a;
  }

  private static Area turn(boolean combined, boolean fork) {
    var p = new Path2D.Double();
    p.moveTo(combined || fork ? 32 : 38, 122);
    if (combined || fork) {
      p.lineTo(32, 90);
      p.curveTo(32, 69, 29, 59, 20, 59);
      p.lineTo(15, 59);
    } else {
      p.lineTo(38, 60);
      p.curveTo(38, 43, 33, 36, 24, 36);
      p.lineTo(17, 36);
    }
    var a = stroke(p);
    a.add(head(3, combined || fork ? 59 : 36, -1, 0, combined || fork ? 16 : 18, 14));
    return a;
  }

  private static Area mirror(Area a) {
    return a.createTransformedArea(new AffineTransform(-1, 0, 0, 1, 64, 0));
  }

  private static Area make(RoadArtwork.Symbol symbol) {
    var a =
        switch (symbol) {
          case STRAIGHT -> straight();
          case LEFT, RIGHT -> turn(false, false);
          case STRAIGHT_LEFT, STRAIGHT_RIGHT -> {
            var s = straight();
            s.add(turn(true, false));
            yield s;
          }
          case LEFT_RIGHT -> {
            var s = turn(false, true);
            s.add(mirror(s));
            yield s;
          }
          case MERGE_LEFT, MERGE_RIGHT -> {
            var p = new Path2D.Double();
            p.moveTo(43, 122);
            p.lineTo(43, 91);
            p.curveTo(43, 71, 34, 57, 20, 36);
            var s = stroke(p);
            s.add(head(8, 18, -2, -3, 30, 20));
            yield s;
          }
          default -> throw new IllegalArgumentException("Not an arrow");
        };
    return symbol == RoadArtwork.Symbol.RIGHT
            || symbol == RoadArtwork.Symbol.STRAIGHT_RIGHT
            || symbol == RoadArtwork.Symbol.MERGE_RIGHT
        ? mirror(a)
        : a;
  }

  private static Geometry geometry(Shape outline) {
    var rings = new ArrayList<Geometry>();
    var points = new ArrayList<Coordinate>();
    var it = outline.getPathIterator(null, .12);
    var c = new double[6];
    while (!it.isDone()) {
      int type = it.currentSegment(c);
      if (type == PathIterator.SEG_MOVETO) points = new ArrayList<>();
      if (type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO)
        points.add(
            new Coordinate(
                Math.rint((c[0] / 64 - .5) * 1e8) / 1e8, Math.rint((.5 - c[1] / 128) * 1e8) / 1e8));
      if (type == PathIterator.SEG_CLOSE && points.size() >= 3) {
        if (!points.getFirst().equals2D(points.getLast())) points.add(points.getFirst().copy());
        rings.add(GeometryFixer.fix(GF.createPolygon(points.toArray(Coordinate[]::new))));
      }
      it.next();
    }
    return OverlayNGRobust.union(rings, GF);
  }
}
