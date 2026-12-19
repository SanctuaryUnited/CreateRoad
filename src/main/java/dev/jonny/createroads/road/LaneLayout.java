package dev.jonny.createroads.road;

/** Common distance-based lane cross-section. Lane slots are ordered on the lateral axis. */
public final class LaneLayout {
  public static final int MAX_LANES = 16;
  private LaneLayout() {}

  public static double count(int start, int end, double distance, double length, double taper) {
    if (start == end) return start;
    double run = Math.min(taper, length);
    double t = Math.clamp((distance - length + run) / Math.max(1e-9, run), 0, 1);
    return start + (end - start) * t * t * (3 - 2 * t);
  }

  public static int addedOnNegativeEdge(int start, int end, int alignment) {
    int delta = Math.abs(end - start);
    if (alignment == -2) return delta;
    if (alignment == 2) return 0;
    return delta / 2 + (delta % 2 == 1 && alignment < 0 ? 1 : 0);
  }

  public static double laneWidth(
      int start, int end, double width, int alignment, int lane, double count) {
    if (start == end || alignment == 0) return Math.clamp(count - lane, 0, 1) * width;
    int first = addedOnNegativeEdge(start, end, alignment);
    int continuing = Math.min(start, end);
    return lane >= first && lane < first + continuing
        ? width : width * (count - continuing) / Math.abs(start - end);
  }

  public static double boundary(
      int start, int end, double width, int alignment, int boundary, double count) {
    double edge = -count * width / 2;
    for (int slot = 0; slot < boundary; slot++)
      edge += laneWidth(start, end, width, alignment, slot, count);
    return edge;
  }
}
