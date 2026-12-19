package dev.jonny.createroads.race;

import dev.jonny.createroads.math.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

record RaceCourse(String name, UUID owner, List<Anchor> anchors, boolean circuit, CompoundTag options) {
  record Anchor(UUID id, BlockPos pos) {}
  record Slot(double side, double back) {}
  record Frame(V3 pos, V3 forward, V3 right, V3 up, double halfWidth, int surface, boolean junction) {
    Frame junction(boolean value) { return new Frame(pos, forward, right, up, halfWidth, surface, value); }

    /** A signed plane crossing, restricted to the deck width and local vertical clearance. */
    boolean crossed(V3 previous, V3 actual) {
      double before = previous.sub(pos).dot(forward), after = actual.sub(pos).dot(forward);
      if (before >= 0 || after < 0 || after <= before) return false;
      V3 contact = previous.lerp(actual, -before / (after - before)).sub(pos);
      return Math.abs(contact.dot(right)) <= halfWidth + .2
          && Math.abs(contact.dot(up)) <= 2.25;
    }
  }

  static final int ASPHALT = 0, DIRT = 1, MAGNETIC = 2, STREET = 3;
  static final int MAX_ANCHORS = 64;
  static final int MAX_SAMPLES = 2048;

  RaceCourse {
    anchors = List.copyOf(anchors);
    options = options.copy();
  }

  int laps() { return circuit ? integer("laps", 3, 1, 20) : 1; }
  int capacity() { return integer("capacity", 8, 1, 32); }
  String classes() { return options.getString("classes"); }
  String vehicles() { return options.getString("vehicles"); }
  int sky() { return integer("sky", -1, -1, 23999); }
  double skySpeed() { return options.contains("skySpeed") ? options.getDouble("skySpeed") : 1; }
  boolean boost() { return !options.contains("boost") || options.getBoolean("boost"); }
  boolean line() { return !options.contains("line") || options.getBoolean("line"); }
  boolean closed() { return options.getBoolean("closed"); }

  Slot slot(int i) {
    var slots = options.getCompound("slots");
    var key = Integer.toString(i + 1);
    if (slots.contains(key, Tag.TAG_COMPOUND)) {
      var tag = slots.getCompound(key);
      return new Slot(tag.getDouble("side"), tag.getDouble("back"));
    }
    return switch (options.getString("grid")) {
      case "single" -> new Slot(0, 4 + i * 9);
      case "paired" -> new Slot(i % 2 == 0 ? -1.8 : 1.8, 4 + i / 2 * 9);
      default -> new Slot(i % 2 == 0 ? -1.8 : 1.8, 4 + i * 5);
    };
  }

  private int integer(String key, int fallback, int min, int max) {
    return options.contains(key) ? Math.clamp(options.getInt(key), min, max) : fallback;
  }

  static String key(String name) {
    if (name.isBlank() || name.length() > 40) throw new IllegalArgumentException("Use a name of 1–40 characters.");
    return name.toLowerCase(Locale.ROOT);
  }

  CompoundTag save() {
    var tag = new CompoundTag();
    tag.putString("name", name);
    tag.putUUID("owner", owner);
    var points = new ListTag();
    for (var point : anchors) {
      var row = new CompoundTag();
      row.putUUID("id", point.id());
      row.putLong("pos", point.pos().asLong());
      points.add(row);
    }
    tag.put("anchors", points);
    tag.putBoolean("circuit", circuit);
    tag.put("options", options.copy());
    return tag;
  }

  static RaceCourse load(CompoundTag tag) {
    var anchors = new ArrayList<Anchor>();
    for (Tag row : tag.getList("anchors", Tag.TAG_COMPOUND)) {
      var point = (CompoundTag) row;
      anchors.add(new Anchor(point.getUUID("id"), BlockPos.of(point.getLong("pos"))));
    }
    return new RaceCourse(tag.getString("name"), tag.getUUID("owner"), anchors,
        tag.getBoolean("circuit"), tag.getCompound("options"));
  }

  static V3 cross(V3 a, V3 b) {
    return new V3(a.y()*b.z()-a.z()*b.y(), a.z()*b.x()-a.x()*b.z(), a.x()*b.y()-a.y()*b.x());
  }

  static CompoundTag sampleTag(Frame frame) {
    var tag = new CompoundTag();
    put(tag, "p", frame.pos);
    put(tag, "f", frame.forward);
    put(tag, "r", frame.right);
    put(tag, "u", frame.up);
    tag.putDouble("w", frame.halfWidth);
    tag.putInt("s", frame.surface);
    if (frame.junction) tag.putBoolean("j", true);
    return tag;
  }

  static Frame sample(CompoundTag tag) {
    return new Frame(get(tag, "p"), get(tag, "f"), get(tag, "r"), get(tag, "u"),
        tag.getDouble("w"), tag.getInt("s"), tag.getBoolean("j"));
  }

  private static void put(CompoundTag tag, String key, V3 v) {
    tag.putLongArray(key, new long[]{Double.doubleToLongBits(v.x()), Double.doubleToLongBits(v.y()),
        Double.doubleToLongBits(v.z())});
  }

  private static V3 get(CompoundTag tag, String key) {
    var a = tag.getLongArray(key);
    return new V3(Double.longBitsToDouble(a[0]), Double.longBitsToDouble(a[1]), Double.longBitsToDouble(a[2]));
  }
}
