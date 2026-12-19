import dev.jonny.createroads.math.BlockTextureTiles;
import dev.jonny.createroads.math.MagneticSpline;
import dev.jonny.createroads.math.V3;
import java.util.ArrayList;
import java.util.List;

public final class GeometryCheck {
  private static final V3 UP = new V3(0, 1, 0);
  private static final V3 FORWARD = new V3(0, 0, 1);

  public static void main(String[] args) {
    checkTiling(0);
    checkTiling(-23_000_000);
    var roll = MagneticSpline.sample(List.of(
        new MagneticSpline.Node(new V3(0, 0, 0), FORWARD, 0),
        new MagneticSpline.Node(new V3(0, 0, 24), FORWARD, 360)), UP, .25);
    checkFrames(roll);
    require(roll.get(roll.size() / 2).up().dot(UP) < -.999, "Half roll is inverted");
    require(roll.getLast().up().dot(UP) > .999, "Full roll returns upright");

    var loop = MagneticSpline.sample(List.of(
        new MagneticSpline.Node(new V3(0, 0, 0), FORWARD, 0),
        new MagneticSpline.Node(new V3(0, 8, 8), UP, 0),
        new MagneticSpline.Node(new V3(0, 16, 0), FORWARD.mul(-1), 0),
        new MagneticSpline.Node(new V3(0, 8, -8), UP.mul(-1), 0),
        new MagneticSpline.Node(new V3(0, 0, 0), FORWARD, 0)), UP, .2);
    checkFrames(loop);
    require(loop.get(loop.size() / 2).up().dot(UP) < -.999, "Loop top is inverted");
    require(loop.getLast().up().dot(UP) > .999, "Loop exit returns upright");
    require(loop.stream().anyMatch(frame -> frame.forward().dot(UP) > .999), "Vertical climb exists");

    var corkscrew = MagneticSpline.sample(List.of(
        new MagneticSpline.Node(new V3(0, 0, 0), new V3(0, .3, 1), 0),
        new MagneticSpline.Node(new V3(2, 5, 12), new V3(.3, 0, 1), 180),
        new MagneticSpline.Node(new V3(0, 3, 24), new V3(0, -.3, 1), 360)), UP, .2);
    checkFrames(corkscrew);
    System.out.println("PASS: world-grid UV clipping, barrel roll, climb, vertical loop, corkscrew.");
  }

  private static void checkTiling(int origin) {
    var tiles = new ArrayList<BlockTextureTiles.Tile>();
    BlockTextureTiles.split(new V3(origin - .5, 0, -.5), new V3(origin + 2.5, 3, -.5),
        new V3(origin - .5, 0, 2.5), tiles::add);
    double area = 0;
    for (var tile : tiles) {
      var a = tile.vertices().getFirst();
      for (var v : tile.vertices()) {
        require(tile.u(v) >= 0 && tile.u(v) <= 1 && tile.v(v) >= 0 && tile.v(v) <= 1,
            "UV lies inside its block tile");
        require(Math.abs(v.y() - (v.x() - origin + .5)) < 1e-7, "Slope survives clipping");
      }
      for (int i = 1; i + 1 < tile.vertices().size(); i++) {
        var b = tile.vertices().get(i).sub(a);
        var c = tile.vertices().get(i + 1).sub(a);
        area += Math.abs(b.x() * c.z() - b.z() * c.x()) / 2;
      }
    }
    require(tiles.size() > 4 && Math.abs(area - 4.5) < 1e-7, "Tiles cover the exact deck area");
  }

  private static void checkFrames(List<MagneticSpline.Frame> frames) {
    for (int i = 1; i < frames.size(); i++) {
      var a = frames.get(i - 1);
      var b = frames.get(i);
      require(b.distance() > a.distance(), "Arc distance is strictly increasing");
      require(a.up().dot(b.up()) > .98, "Deck up changes smoothly");
      require(Math.abs(b.up().dot(b.forward())) < 1e-8, "Up is perpendicular to travel");
      require(Math.abs(b.right().dot(b.forward())) < 1e-8, "Right is perpendicular to travel");
      require(Math.abs(b.point(2, 0).distance(b.position()) - 2) < 1e-8, "Track width stays constant");
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
