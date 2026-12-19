package dev.jonny.createroads.road;

/** Independent approach-paint switches, inherited by every junction on this road. */
public record RoadMarkings(boolean arrows, boolean stopLines, boolean crosswalks) {
  public static RoadMarkings defaults() {
    return new RoadMarkings(true, true, true);
  }
}
