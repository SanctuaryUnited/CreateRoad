package dev.jonny.createroads.paint;

import dev.jonny.createroads.road.LaneLayout;

import java.util.*;

/** New paint data. Legacy RoadPaint.stencils remains a deliberately empty tombstone. */
public record RoadArtwork(List<Coat> coats, List<Decal> decals, List<Crossing> crossings) {
  public static final RoadArtwork EMPTY = new RoadArtwork(List.of(), List.of(), List.of());

  public RoadArtwork {
    coats = List.copyOf(coats);
    decals = List.copyOf(decals);
    crossings = List.copyOf(crossings);
    if (coats.size() > 64 || decals.size() > 64 || crossings.size() > 16)
      throw new IllegalArgumentException(
          "Paint limit: 64 lane sections, 64 stickers, 16 crossings.");
    var ids = new HashSet<UUID>();
    for (var c : coats)
      if (!ids.add(c.id())) throw new IllegalArgumentException("Duplicate paint identity.");
    for (var c : decals)
      if (!ids.add(c.id())) throw new IllegalArgumentException("Duplicate paint identity.");
    for (var c : crossings)
      if (!ids.add(c.id())) throw new IllegalArgumentException("Duplicate paint identity.");
  }

  public enum Symbol {
    STRAIGHT,
    LEFT,
    RIGHT,
    STRAIGHT_LEFT,
    STRAIGHT_RIGHT,
    LEFT_RIGHT,
    MERGE_LEFT,
    MERGE_RIGHT,
    STOP,
    ONLY,
    NUMBER,
    TEXT,
    BICYCLE,
    PEDESTRIAN,
    PARKING,
    KEEP_CLEAR;

    public String label() {
      return name().replace('_', ' ');
    }

    public boolean arrow() {
      return ordinal() <= MERGE_RIGHT.ordinal();
    }

    public boolean lettering() {
      return this == STOP || this == ONLY || this == NUMBER || this == TEXT || this == KEEP_CLEAR;
    }
  }

  public enum CrossingStyle {
    CONTINENTAL,
    LADDER,
    TRANSVERSE,
    DIAGONAL_HATCH
  }

  public record Coat(UUID id, int lane, double from, double to, int color, int rgb) {
    public Coat(UUID id, int lane, double from, double to, int color) {
      this(id, lane, from, to, color, -1);
    }

    public int argb() {
      return rgb < 0 ? dev.jonny.createroads.road.RoadPaint.color(color) : 0xff000000 | rgb;
    }

    public Coat {
      Objects.requireNonNull(id);
      RoadArtwork.lane(lane);
      unit(from);
      unit(to);
      dye(color);
      if (rgb < -1 || rgb > 0xffffff) throw new IllegalArgumentException("Invalid lane color.");
      if (from >= to) throw new IllegalArgumentException("Paint end must follow its start.");
    }
  }

  public record Decal(
      UUID id,
      Symbol symbol,
      int lane,
      double station,
      double scale,
      int color,
      double rotation,
      double lateral,
      double spacing,
      boolean reverse,
      String text,
      boolean vertical,
      boolean allowClipping) {
    /** Older callers and saves retain their deliberate clipping behavior. */
    public Decal(
        UUID id,
        Symbol symbol,
        int lane,
        double station,
        double scale,
        int color,
        double rotation,
        double lateral,
        double spacing,
        boolean reverse,
        String text) {
      this(
          id, symbol, lane, station, scale, color, rotation, lateral, spacing, reverse, text, false,
          true);
    }

    public Decal at(UUID identity, int lane, double station) {
      return new Decal(
          identity,
          symbol,
          lane,
          station,
          scale,
          color,
          rotation,
          lateral,
          spacing,
          reverse,
          text,
          vertical,
          allowClipping);
    }

    public Decal {
      Objects.requireNonNull(id);
      Objects.requireNonNull(symbol);
      Objects.requireNonNull(text);
      RoadArtwork.lane(lane);
      unit(station);
      dye(color);
      range(scale, .25, 2, "Sticker scale");
      range(rotation, -180, 180, "Rotation");
      range(lateral, -8, 8, "Side offset");
      range(spacing, 0, 2, "Character spacing");
      if (text.codePointCount(0, text.length()) > 32
          || text.codePoints().anyMatch(Character::isISOControl)
          || symbol == Symbol.NUMBER && !text.matches("[0-9]{1,16}"))
        throw new IllegalArgumentException(
            "Use 1–16 digits for numbers; at most 32 characters for text.");
    }
  }

  public record Crossing(
      UUID id,
      CrossingStyle style,
      double station,
      int firstLane,
      int lastLane,
      double depth,
      double stripe,
      double gap,
      double rotation,
      int color,
      boolean stopLine,
      double setback,
      boolean reverse) {
    public Crossing {
      Objects.requireNonNull(id);
      Objects.requireNonNull(style);
      unit(station);
      lane(firstLane);
      lane(lastLane);
      dye(color);
      if (firstLane > lastLane)
        throw new IllegalArgumentException("Crossing lane range is reversed.");
      range(depth, 1, 8, "Crossing depth");
      range(stripe, .1, 2, "Stripe width");
      range(gap, .1, 3, "Stripe gap");
      range(rotation, -45, 45, "Crossing angle");
      range(setback, .5, 16, "Stop line setback");
    }
  }

  static void lane(int n) {
    if (n < 0 || n >= LaneLayout.MAX_LANES) throw new IllegalArgumentException("Lane must be 1–16.");
  }

  static void dye(int n) {
    if (n < 0 || n > 15) throw new IllegalArgumentException("Choose a Minecraft dye color.");
  }

  static void unit(double v) {
    range(v, 0, 1, "Road position");
  }

  static void range(double v, double lo, double hi, String name) {
    if (!Double.isFinite(v) || v < lo || v > hi)
      throw new IllegalArgumentException(name + " must be " + lo + "–" + hi + ".");
  }

  public RoadArtwork withCoat(Coat value) {
    var a = new ArrayList<>(coats);
    a.removeIf(
        c ->
            c.id().equals(value.id())
                || c.lane() == value.lane() && c.from() >= value.from() && c.to() <= value.to());
    a.add(value);
    return new RoadArtwork(a, decals, crossings);
  }

  public RoadArtwork withDecal(Decal value) {
    var a = new ArrayList<>(decals);
    a.removeIf(c -> c.id().equals(value.id()));
    a.add(value);
    return new RoadArtwork(coats, a, crossings);
  }

  public RoadArtwork withCrossing(Crossing value) {
    var a = new ArrayList<>(crossings);
    a.removeIf(c -> c.id().equals(value.id()));
    a.add(value);
    return new RoadArtwork(coats, decals, a);
  }

  public RoadArtwork without(UUID id) {
    return new RoadArtwork(
        coats.stream().filter(c -> !c.id().equals(id)).toList(),
        decals.stream().filter(c -> !c.id().equals(id)).toList(),
        crossings.stream().filter(c -> !c.id().equals(id)).toList());
  }

  public void fits(int lanes) {
    if (coats.stream().anyMatch(c -> c.lane() >= lanes)
        || decals.stream().anyMatch(c -> c.lane() >= lanes)
        || crossings.stream().anyMatch(c -> c.lastLane() >= lanes))
      throw new IllegalArgumentException(
          "Paint references a lane that does not exist. Remove that paint before reducing lanes.");
  }
}
