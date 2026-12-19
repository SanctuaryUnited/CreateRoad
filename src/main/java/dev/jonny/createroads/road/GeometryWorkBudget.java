package dev.jonny.createroads.road;

/** One shared budget across all render passes/categories in a frame; individual work is bounded. */
public final class GeometryWorkBudget {
  private final int limit;
  private final long nanoseconds;
  private long frame = Long.MIN_VALUE, spent;
  private int used;

  public GeometryWorkBudget(int limit, long nanoseconds) {
    this.limit = limit;
    this.nanoseconds = nanoseconds;
  }

  public void begin(long frame) {
    if (this.frame != frame) {
      this.frame = frame;
      spent = 0;
      used = 0;
    }
  }

  public boolean allows(int quads) {
    return used + quads <= limit && spent < nanoseconds;
  }

  public void record(int quads, long elapsed) {
    used += quads;
    spent += Math.max(0, elapsed);
  }
}
