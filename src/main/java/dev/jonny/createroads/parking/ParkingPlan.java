package dev.jonny.createroads.parking;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.CompoundTag;

/** Constant-size layout description. Roads and pavement cells are generated on demand. */
public record ParkingPlan(
    UUID id,
    UUID owner,
    RoadControlPoint a,
    RoadControlPoint b,
    ParkingLot.Spec spec,
    double aisleWidth,
    double spaceDepth,
    double rowSpacing,
    int requestedAisles) {
  public static final double ROAD_LENGTH = 96, CELL = 16;

  public ParkingPlan {
    Objects.requireNonNull(id);
    Objects.requireNonNull(owner);
    if (!a.anchored()
        || !b.anchored()
        || a.anchor().equals(b.anchor())
        || !a.position().finite()
        || !b.position().finite()
        || a.position().sub(b.position()).horizontal() < 1
        || Math.abs(a.position().y() - b.position().y()) > .01)
      throw new IllegalArgumentException(
          "Frontage needs distinct anchors at least 1 block apart at equal elevation.");
    if (!Double.isFinite(aisleWidth)
        || aisleWidth < 1
        || aisleWidth > 12
        || !Double.isFinite(spaceDepth)
        || spaceDepth < 1
        || !Double.isFinite(rowSpacing)
        || rowSpacing < 1
        || requestedAisles < 0)
      throw new IllegalArgumentException(
          "Dimensions start at 1 block; aisle width is 1–12. Aisle count 0 = Auto.");
    if (spec.depth() > 60_000_000 || a.position().distance(b.position()) > 85_000_000)
      throw new IllegalArgumentException("Footprint exceeds Minecraft world bounds.");
    if (requestedAisles > 0
        && requestedAisles > Math.floor(spec.depth() / Math.min(aisleWidth, spec.depth())))
      throw new IllegalArgumentException(
          "Aisles do not fit. Reduce count/width or increase depth.");
  }

  public double length() {
    return a.position().sub(b.position()).horizontal();
  }

  public V3 direction() {
    return b.position().sub(a.position()).normalized();
  }

  public V3 back() {
    var d = direction();
    return new V3(-d.z(), 0, d.x()).mul(spec.flipped() ? -1 : 1);
  }

  public double width() {
    return Math.min(aisleWidth, spec.depth());
  }

  public int rows() {
    return requestedAisles > 0
        ? requestedAisles
        : Math.max(
            1,
            (int)
                Math.floor((spec.depth() - 2 * spaceDepth + rowSpacing) / (width() + rowSpacing)));
  }

  public double gap() {
    return rows() == 1
        ? 0
        : Math.min(rowSpacing, Math.max(0, (spec.depth() - rows() * width()) / (rows() - 1)));
  }

  public double pad() {
    return (spec.depth() - rows() * width() - (rows() - 1) * gap()) / 2;
  }

  public double center(int row) {
    return pad() + width() / 2 + row * (width() + gap());
  }

  public double low(int row) {
    return row == 0 ? 0 : center(row) - (width() + gap()) / 2;
  }

  public double high(int row) {
    return row == rows() - 1 ? spec.depth() : center(row) + (width() + gap()) / 2;
  }

  public int columns() {
    return (int) Math.ceil(length() / ROAD_LENGTH);
  }

  public long roadCount() {
    return (long) rows() * columns();
  }

  private int edgeTiles() {
    return (int) Math.ceil((high(0) - low(0)) / CELL);
  }

  private int middleTiles() {
    return (int) Math.ceil((width() + gap()) / CELL);
  }

  public long depthTiles() {
    return rows() == 1 ? edgeTiles() : 2L * edgeTiles() + (rows() - 2L) * middleTiles();
  }

  public long cellColumns() {
    return (long) Math.ceil(length() / CELL);
  }

  public long total() {
    return Math.addExact(roadCount(), Math.multiplyExact(cellColumns(), depthTiles()));
  }

  public UUID roadId(int row, int col) {
    return row == 0 && col == 0 ? id : uuid(id + ":aisle:" + row + ":" + col);
  }

  private static UUID uuid(String s) {
    return UUID.nameUUIDFromBytes(s.getBytes(StandardCharsets.UTF_8));
  }

  public RoadSpline road(int row, int col) {
    double from = col * ROAD_LENGTH, to = Math.min(length(), from + ROAD_LENGTH);
    int sections = Math.max(1, (int) Math.ceil((to - from) / 24));
    var pts = new ArrayList<RoadControlPoint>();
    double yaw = Snapping.heading(new V3(0, 0, 0), direction());
    for (int i = 0; i <= sections; i++) {
      double at = from + (to - from) * i / sections;
      var port =
          rows() == 1 && columns() == 1
              ? uuid(id + ":aisle:" + i)
              : uuid(id + ":port:" + row + ":" + Double.toHexString(at));
      pts.add(
          new RoadControlPoint(
              a.position().add(direction().mul(at)).add(back().mul(center(row))),
              yaw,
              0,
              0,
              1,
              12,
              port));
    }
    int lanes = width() < 2 ? 1 : 2;
    var settings =
        new RoadSettings(
            lanes,
            width() / lanes,
            0,
            RoadSettings.Surface.ASPHALT,
            false,
            false,
            0,
            15,
            0,
            0,
            15,
            RoadMarkings.defaults(),
            RoadSettings.TrafficSide.RIGHT);
    return new RoadSpline(
        roadId(row, col), owner, 1, pts, settings, List.of(), RoadPaint.defaults());
  }

  public record Unit(RoadSpline road, List<RoadModule> modules) {}

  public Unit unit(long index) {
    if (index < 0 || index >= total())
      throw new IllegalArgumentException("Parking cursor outside layout.");
    if (index < roadCount()) {
      int row = (int) (index / columns()), col = (int) (index % columns());
      var r = road(row, col);
      var p = parameters();
      p.put("row", "" + row);
      p.put("column", "" + col);
      p.put("kind", "root");
      return new Unit(
          r,
          List.of(
              new RoadModule(
                  RoadModule.identity(r.id(), "parking"), "parking", List.of(r.id()), p)));
    }
    long tile = index - roadCount(), d = tile / cellColumns(), x = tile % cellColumns();
    int row, local;
    if (rows() == 1 || d < edgeTiles()) {
      row = 0;
      local = (int) d;
    } else if (d >= depthTiles() - edgeTiles()) {
      row = rows() - 1;
      local = (int) (d - (depthTiles() - edgeTiles()));
    } else {
      long middle = d - edgeTiles();
      row = 1 + (int) (middle / middleTiles());
      local = (int) (middle % middleTiles());
    }
    int col = (int) (x / 6);
    var p = parameters();
    p.put("row", "" + row);
    p.put("column", "" + col);
    p.put("kind", "cell");
    p.put("from", Double.toString(x * CELL - col * ROAD_LENGTH));
    p.put("to", Double.toString(Math.min(length(), (x + 1) * CELL) - col * ROAD_LENGTH));
    double sign = spec.flipped() ? 1 : -1;
    p.put("low", Double.toString(sign * (low(row) + local * CELL - center(row))));
    p.put(
        "high",
        Double.toString(sign * (Math.min(high(row), low(row) + (local + 1) * CELL) - center(row))));
    return new Unit(
        null,
        List.of(
            new RoadModule(
                uuid(id + ":cell:" + d + ":" + x), "parking", List.of(roadId(row, col)), p)));
  }

  public LinkedHashMap<String, String> parameters() {
    var p = new LinkedHashMap<String, String>();
    p.put("layout", "2");
    p.put("lotId", id.toString());
    p.put("depth", "" + spec.depth());
    p.put("spaceWidth", "" + spec.spaceWidth());
    p.put("flipped", "" + spec.flipped());
    p.put("aisleWidth", "" + aisleWidth);
    p.put("spaceDepth", "" + spaceDepth);
    p.put("rowSpacing", "" + rowSpacing);
    p.put("aisles", "" + requestedAisles);
    p.put("anchorA", a.anchor().toString());
    p.put("anchorB", b.anchor().toString());
    p.put("ax", "" + a.position().x());
    p.put("ay", "" + a.position().y());
    p.put("az", "" + a.position().z());
    p.put("bx", "" + b.position().x());
    p.put("by", "" + b.position().y());
    p.put("bz", "" + b.position().z());
    return p;
  }

  public static boolean modern(RoadModule m) {
    return m != null
        && m.type().equals("parking")
        && m.parameters().getOrDefault("layout", "").equals("2");
  }

  public static UUID lotId(RoadModule m) {
    return modern(m) ? UUID.fromString(m.parameters().get("lotId")) : m.roads().getFirst();
  }

  public static ParkingPlan read(RoadModule m, UUID owner) {
    var a =
        new RoadControlPoint(
            new V3(m.value("ax", 0), m.value("ay", 0), m.value("az", 0)),
            0,
            0,
            0,
            1,
            12,
            UUID.fromString(m.parameters().get("anchorA")));
    var b =
        new RoadControlPoint(
            new V3(m.value("bx", 0), m.value("by", 0), m.value("bz", 0)),
            0,
            0,
            0,
            1,
            12,
            UUID.fromString(m.parameters().get("anchorB")));
    return new ParkingPlan(
        lotId(m),
        owner,
        a,
        b,
        ParkingLot.spec(m),
        m.value("aisleWidth", 7),
        m.value("spaceDepth", 5.5),
        m.value("rowSpacing", 11),
        (int) m.value("aisles", 0));
  }

  public static ParkingPlan command(
      CompoundTag t, UUID owner, RoadControlPoint a, RoadControlPoint b) {
    return new ParkingPlan(
        t.getUUID("lotId"),
        owner,
        a,
        b,
        new ParkingLot.Spec(
            t.getDouble("depth"), t.getDouble("spaceWidth"), t.getBoolean("flipped")),
        t.getDouble("aisleWidth"),
        t.getDouble("spaceDepth"),
        t.getDouble("rowSpacing"),
        t.getInt("aisles"));
  }

  public void write(CompoundTag t) {
    t.putInt("layout", 2);
    t.putUUID("lotId", id);
    t.putDouble("depth", spec.depth());
    t.putDouble("spaceWidth", spec.spaceWidth());
    t.putBoolean("flipped", spec.flipped());
    t.putDouble("aisleWidth", aisleWidth);
    t.putDouble("spaceDepth", spaceDepth);
    t.putDouble("rowSpacing", rowSpacing);
    t.putInt("aisles", requestedAisles);
    t.put("aPoint", point(a));
    t.put("bPoint", point(b));
  }

  public static CompoundTag point(RoadControlPoint p) {
    var t = RoadCodec.vector(p.position());
    t.putUUID("anchor", p.anchor());
    return t;
  }

  public static RoadControlPoint point(CompoundTag t) {
    return new RoadControlPoint(RoadCodec.vector(t), 0, 0, 0, 1, 12, t.getUUID("anchor"));
  }

  public long spaces() {
    long count = (long) Math.floor(length() / spec.spaceWidth());
    long sides =
        rows() == 1
            ? (spec.depth() - width() >= 2 ? 2 : 0)
            : (pad() >= 1 ? 2 : 0) + (gap() >= 2 ? 2L * (rows() - 1) : 0);
    return count * sides;
  }

  public static void validate(RoadModule m) {
    if (m.roads().size() != 1 || !m.piers().isEmpty())
      throw new IllegalArgumentException("Invalid parking cell references.");
    var p = read(m, new UUID(0, 0));
    int row = (int) m.value("row", -1), col = (int) m.value("column", -1);
    if (row < 0
        || row >= p.rows()
        || col < 0
        || col >= p.columns()
        || !m.roads().getFirst().equals(p.roadId(row, col)))
      throw new IllegalArgumentException("Invalid parking cell location.");
    var keys = new HashSet<>(p.parameters().keySet());
    keys.addAll(Set.of("row", "column", "kind"));
    if ("cell".equals(m.parameters().get("kind"))) {
      keys.addAll(Set.of("from", "to", "low", "high"));
      double from = m.value("from", Double.NaN),
          to = m.value("to", Double.NaN),
          lo = m.value("low", Double.NaN),
          hi = m.value("high", Double.NaN);
      if (!Double.isFinite(from + to + lo + hi)
          || from < 0
          || to - from <= 0
          || to - from > CELL + .001
          || to > ROAD_LENGTH + .001
          || Math.abs(hi - lo) > CELL + .001
          || Math.abs(hi - lo) < 1e-7)
        throw new IllegalArgumentException("Invalid parking cell bounds.");
    } else if (!"root".equals(m.parameters().get("kind")))
      throw new IllegalArgumentException("Invalid parking part.");
    if (!keys.equals(m.parameters().keySet()))
      throw new IllegalArgumentException("Invalid parking parameters.");
  }
}
