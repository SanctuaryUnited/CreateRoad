package dev.jonny.createroads.road;

import java.util.*;

/**
 * Saved cosmetic layer. Positions are spline parameters and lane references, never world decals.
 */
public record RoadPaint(
    int asphalt,
    int shoulder,
    int marking,
    double strength,
    Stripe stripe,
    boolean guides,
    boolean chevrons,
    List<Stencil> stencils,
    Map<Integer, Boundary> boundaries,
    Map<Integer, Integer> laneColors,
    int leftShoulder,
    int rightShoulder,
    dev.jonny.createroads.paint.RoadArtwork artwork,
    String asphaltMaterial) {
  public RoadPaint(
      int asphalt,
      int shoulder,
      int marking,
      double strength,
      Stripe stripe,
      boolean guides,
      boolean chevrons,
      List<Stencil> stencils,
      Map<Integer, Boundary> boundaries,
      Map<Integer, Integer> laneColors,
      int leftShoulder,
      int rightShoulder) {
    this(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        boundaries,
        laneColors,
        leftShoulder,
        rightShoulder,
        dev.jonny.createroads.paint.RoadArtwork.EMPTY,
        "");
  }

  public RoadPaint withAsphaltMaterial(String material) {
    return new RoadPaint(
        asphalt, shoulder, marking, strength, stripe, guides, chevrons, stencils,
        boundaries, laneColors, leftShoulder, rightShoulder, artwork, material);
  }

  public RoadPaint withArtwork(dev.jonny.createroads.paint.RoadArtwork value) {
    return new RoadPaint(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        boundaries,
        laneColors,
        leftShoulder,
        rightShoulder,
        value,
        asphaltMaterial);
  }

  public int laneColor(int lane, int base, double unit) {
    for (int i = artwork.coats().size() - 1; i >= 0; i--) {
      var c = artwork.coats().get(i);
      if (c.lane() == lane && unit >= c.from() - 1e-8 && unit <= c.to() + 1e-8) return c.argb();
    }
    return laneColor(lane, base);
  }

  public RoadPaint(
      int asphalt,
      int shoulder,
      int marking,
      double strength,
      Stripe stripe,
      boolean guides,
      boolean chevrons,
      List<Stencil> stencils,
      Map<Integer, Boundary> boundaries) {
    this(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        boundaries,
        Map.of(),
        -1,
        -1);
  }

  public RoadPaint withLaneColor(int lane, int dye) {
    var colors = new LinkedHashMap<>(laneColors);
    if (dye < 0) colors.remove(lane);
    else colors.put(lane, dye);
    return new RoadPaint(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        boundaries,
        colors,
        leftShoulder,
        rightShoulder,
        artwork,
        asphaltMaterial);
  }

  public RoadPaint withShoulder(int side, int dye) {
    return new RoadPaint(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        boundaries,
        laneColors,
        side > 0 ? dye : leftShoulder,
        side < 0 ? dye : rightShoulder,
        artwork,
        asphaltMaterial);
  }

  public int laneColor(int lane, int base) {
    return tint(base, laneColors.getOrDefault(lane, asphalt));
  }

  public int shoulderColor(int side, int base) {
    int dye = side > 0 ? leftShoulder : rightShoulder;
    return tint(base, dye == -1 ? shoulder : dye);
  }

  public boolean shoulderVisible(int side) {
    return (side > 0 ? leftShoulder : rightShoulder) != -2;
  }

  public enum Stripe {
    DEFAULT,
    SOLID,
    DASHED,
    DOUBLE,
    NONE
  }

  public enum Kind {
    STRAIGHT,
    LEFT,
    RIGHT,
    STRAIGHT_LEFT,
    STRAIGHT_RIGHT,
    LEFT_RIGHT,
    U_TURN,
    YIELD,
    PARKING,
    BUS,
    BICYCLE,
    CROSSWALK_PARALLEL,
    CROSSWALK_LADDER,
    CROSSWALK_CONTINENTAL,
    STOP,
    NUMBER,
    STOP_LINE,
    CROSSWALK,
    CHEVRONS,
    TEXT
  }

  // Minecraft dye order, independent of client-only rendering classes.
  private static final int[] COLORS = {
    0xfff9fffe,
    0xfff9801d,
    0xffc74ebd,
    0xff3ab3da,
    0xfffed83d,
    0xff80c71f,
    0xfff38baa,
    0xff474f52,
    0xff9d9d97,
    0xff169c9c,
    0xff8932b8,
    0xff3c44aa,
    0xff835432,
    0xff5e7c16,
    0xffb02e26,
    0xff1d1d21
  };

  public record Stencil(
      UUID id,
      Kind kind,
      int lane,
      int segment,
      double t,
      double size,
      boolean reverse,
      int color,
      String text,
      double rotation,
      double lateral,
      double longitudinal,
      double spacing) {
    public Stencil(
        UUID id,
        Kind kind,
        int lane,
        int segment,
        double t,
        double size,
        boolean reverse,
        int color,
        String text) {
      this(id, kind, lane, segment, t, size, reverse, color, text, 0, 0, 0, 0);
    }

    public Stencil {
      Objects.requireNonNull(id);
      Objects.requireNonNull(kind);
      Objects.requireNonNull(text);
      if (lane < 0
          || lane >= LaneLayout.MAX_LANES
          || segment < 0
          || segment > 62
          || !Double.isFinite(t)
          || t < 0
          || t > 1
          || !Double.isFinite(size)
          || size < .5
          || size > 4
          || color < 0
          || color > 15
          || !Double.isFinite(rotation)
          || Math.abs(rotation) > 180
          || !Double.isFinite(lateral)
          || Math.abs(lateral) > 16
          || !Double.isFinite(longitudinal)
          || Math.abs(longitudinal) > 64
          || !Double.isFinite(spacing)
          || spacing < 0
          || spacing > 2
          || text.codePointCount(0, text.length()) > 32
          || (kind == Kind.NUMBER && !text.matches("[0-9]{1,16}"))
          || text.codePoints().anyMatch(Character::isISOControl))
        throw new IllegalArgumentException("Invalid paint stencil or unsupported lettering.");
    }
  }

  /** Boundary IDs are physical left=-1, right=-2, or divider 1..15 from negative basis. */
  public enum Pattern {
    SOLID,
    DASHED,
    DOUBLE_SOLID,
    DOUBLE_DASHED,
    SOLID_DASHED,
    DASHED_SOLID,
    NONE
  }

  public record Boundary(
      Pattern pattern,
      int rgb,
      double width,
      double dash,
      double gap,
      double separation,
      boolean reverse,
      boolean visible) {
    public Boundary {
      Objects.requireNonNull(pattern);
      if (rgb < 0
          || rgb > 0xffffff
          || !Double.isFinite(width)
          || width < .03
          || width > .5
          || !Double.isFinite(dash)
          || dash < .1
          || dash > 32
          || !Double.isFinite(gap)
          || gap < .1
          || gap > 32
          || !Double.isFinite(separation)
          || separation < .03
          || separation > 1)
        throw new IllegalArgumentException("Invalid marking dimensions or color.");
    }
  }

  public RoadPaint(
      int asphalt,
      int shoulder,
      int marking,
      double strength,
      Stripe stripe,
      boolean guides,
      boolean chevrons,
      List<Stencil> stencils) {
    this(asphalt, shoulder, marking, strength, stripe, guides, chevrons, stencils, Map.of());
  }

  public Boundary boundary(int id, RoadSettings settings) {
    var explicit = boundaries.get(id);
    if (explicit != null) return explicit;
    boolean edge = id < 0,
        median = !edge && settings.flow() == 0 && id == settings.medianBoundary();
    Pattern pattern =
        edge
            ? Pattern.SOLID
            : switch (stripe) {
              case NONE -> Pattern.NONE;
              case SOLID -> Pattern.SOLID;
              case DOUBLE -> Pattern.DOUBLE_SOLID;
              case DASHED -> Pattern.DASHED;
              case DEFAULT -> median ? Pattern.DOUBLE_SOLID : Pattern.DASHED;
            };
    return new Boundary(
        pattern,
        line(median ? 0xffffc744 : edge ? 0xffeeeedd : 0xffeeeeee) & 0xffffff,
        .11,
        3,
        3,
        .3,
        false,
        edge ? settings.edgeMarkings() : settings.centerMarkings());
  }

  public RoadPaint withBoundaries(Map<Integer, Boundary> values) {
    return new RoadPaint(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        values,
        laneColors,
        leftShoulder,
        rightShoulder,
        artwork,
        asphaltMaterial);
  }

  public RoadPaint withStyle(
      int a, int s, int m, double strength, Stripe stripe, boolean guides, boolean chevrons) {
    return new RoadPaint(
        a,
        s,
        m,
        strength,
        stripe,
        guides,
        chevrons,
        stencils,
        boundaries,
        laneColors,
        leftShoulder,
        rightShoulder,
        artwork,
        asphaltMaterial);
  }

  public RoadPaint {
    Objects.requireNonNull(stripe);
    Objects.requireNonNull(artwork);
    Objects.requireNonNull(asphaltMaterial);
    if (asphaltMaterial.length() > 256
        || (!asphaltMaterial.isEmpty()
            && net.minecraft.resources.ResourceLocation.tryParse(asphaltMaterial) == null))
      throw new IllegalArgumentException("Invalid asphalt material block ID.");
    // Retired placement data cannot be reintroduced by blueprints or tools.
    stencils = List.of();
    boundaries = Map.copyOf(boundaries);
    laneColors = Map.copyOf(laneColors);
    if (laneColors.size() > LaneLayout.MAX_LANES
        || laneColors.entrySet().stream()
            .anyMatch(
                e -> e.getKey() < 0 || e.getKey() >= LaneLayout.MAX_LANES || e.getValue() < 0 || e.getValue() > 15)
        || leftShoulder < -2
        || leftShoulder > 15
        || rightShoulder < -2
        || rightShoulder > 15)
      throw new IllegalArgumentException("Invalid per-lane surface colors");
    if (asphalt < -1
        || asphalt > 15
        || shoulder < -1
        || shoulder > 15
        || marking < -1
        || marking > 15
        || !Double.isFinite(strength)
        || strength < 0
        || strength > 1
        || boundaries.size() > LaneLayout.MAX_LANES + 1
        || boundaries.keySet().stream().anyMatch(i -> i != -1 && i != -2 && (i < 1 || i >= LaneLayout.MAX_LANES))
        || stencils.size() > 96
        || stencils.stream().map(Stencil::id).distinct().count() != stencils.size())
      throw new IllegalArgumentException("Invalid road paint settings.");
  }

  public static RoadPaint defaults() {
    return new RoadPaint(-1, -1, -1, .65, Stripe.DEFAULT, true, true, List.of());
  }

  public static int color(int dye) {
    return COLORS[Math.clamp(dye, 0, 15)];
  }

  public int tint(int base, int dye) {
    if (dye < 0) return base;
    int c = color(dye), out = 0xff000000;
    for (int shift : new int[] {0, 8, 16})
      out |=
          (int)
                  Math.round(
                      ((base >>> shift) & 255) * (1 - strength) + ((c >>> shift) & 255) * strength)
              << shift;
    return out;
  }

  public int line(int original) {
    return marking < 0 ? original : color(marking);
  }

  public RoadPaint withStencils(List<Stencil> values) {
    return new RoadPaint(
        asphalt,
        shoulder,
        marking,
        strength,
        stripe,
        guides,
        chevrons,
        values,
        boundaries,
        laneColors,
        leftShoulder,
        rightShoulder,
        artwork,
        asphaltMaterial);
  }
}
