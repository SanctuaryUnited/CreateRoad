package dev.jonny.createroads.client;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import net.minecraft.client.Minecraft;

/** Two clicks stage a spline-aligned section; only the review screen's Apply submits it. */
public final class DecorationPlacement {
  public static DecorationScreen screen;
  private static Double start;
  private static double grid = 1;
  private static UUIDStation last;

  private record UUIDStation(java.util.UUID road, double station) {}

  private DecorationPlacement() {}

  public static boolean active() {
    return screen != null;
  }

  public static void begin(DecorationScreen s, double step) {
    screen = s;
    start = null;
    last = null;
    grid = step;
    RoadController.status = "Decoration: choose Point A on this road. Backspace cancels.";
  }

  public static void clear() {
    screen = null;
    start = null;
    last = null;
  }

  private static UUIDStation station() {
    var r = AnchorController.pick();
    if (r == null || start == null && !screen.accepts(r.id())) return null;
    var hit = RoadController.pickRoad(r);
    if (hit == null) return null;
    var path = new RoadPath(r);
    var s = path.closest(hit.position());
    return new UUIDStation(
        r.id(), Math.clamp(Math.round(s.distance() / grid) * grid / path.length, 0, 1));
  }

  public static void tick() {
    if (!active()) return;
    var mc = Minecraft.getInstance();
    if (!PavementRoller.holding() || mc.level == null) {
      clear();
      EditorPreview.clearPreview();
      return;
    }
    if (mc.screen != null) return;
    while (RoadClient.CANCEL.consumeClick()) {
      var s = screen;
      s.resume();
      return;
    }
    while (RoadClient.DECK.consumeClick()) RoadController.cycleDeck();
    var at = station();
    if (at != null && start != null && !at.equals(last)) {
      last = at;
      try {
        screen.route(start, at.road(), at.station());
        RoadController.status = "Decoration ghost • Click Point B, then review and Apply.";
      } catch (IllegalArgumentException e) {
        RoadController.status = e.getMessage();
      }
    }
  }

  public static void click() {
    if (!active()) return;
    var at = station();
    if (at == null) {
      RoadController.status = "Choose a point on the selected road; K cycles stacked decks.";
      return;
    }
    if (start == null) {
      start = at.station();
      RoadController.status = "Point A selected. Choose Point B; Backspace returns to review.";
    } else
      try {
        screen.route(start, at.road(), at.station());
        screen.resume();
      } catch (IllegalArgumentException e) {
        RoadController.status = e.getMessage();
      }
  }
}
