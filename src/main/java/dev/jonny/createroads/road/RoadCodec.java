package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import java.util.*;
import net.minecraft.nbt.*;

public final class RoadCodec {
  private RoadCodec() {}

  public static CompoundTag vector(V3 p) {
    CompoundTag t = new CompoundTag();
    t.putDouble("x", p.x());
    t.putDouble("y", p.y());
    t.putDouble("z", p.z());
    return t;
  }

  public static V3 vector(CompoundTag t) {
    return new V3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
  }

  public static CompoundTag settings(RoadSettings s) {
    CompoundTag t = new CompoundTag();
    t.putInt("lanes", s.lanes());
    t.putInt("flow", s.flow());
    t.putInt("forwardLanes", s.forwardLanes());
    t.putInt("transitionSide", s.transitionSide());
    t.putInt("endLanes", s.endLanes());
    t.putDouble("transitionLength", s.transitionLength());
    t.putString("trafficSide", s.trafficSide().name());
    t.putDouble("laneWidth", s.laneWidth());
    t.putDouble("shoulder", s.shoulder());
    t.putString("surface", s.surface().name());
    t.putBoolean("markings", s.centerMarkings());
    t.putBoolean("edges", s.edgeMarkings());
    t.putDouble("grid", s.grid());
    t.putInt("yaw", s.yawStep());
    t.putDouble("vertical", s.verticalGrid());
    t.putDouble("elevation", s.elevation());
    t.putDouble("speed", s.speedLimit());
    CompoundTag markings = new CompoundTag();
    markings.putBoolean("arrows", s.junctionMarkings().arrows());
    markings.putBoolean("stops", s.junctionMarkings().stopLines());
    markings.putBoolean("crosswalks", s.junctionMarkings().crosswalks());
    t.put("junctionPaint", markings);
    return t;
  }

  public static RoadSettings settings(CompoundTag t) {
    return new RoadSettings(
        t.getInt("lanes"),
        t.getDouble("laneWidth"),
        t.getDouble("shoulder"),
        RoadSettings.Surface.valueOf(t.getString("surface")),
        t.getBoolean("markings"),
        t.getBoolean("edges"),
        t.getDouble("grid"),
        t.getInt("yaw"),
        t.getDouble("vertical"),
        t.getDouble("elevation"),
        t.getDouble("speed"),
        t.contains("junctionPaint")
            ? new RoadMarkings(
                t.getCompound("junctionPaint").getBoolean("arrows"),
                t.getCompound("junctionPaint").getBoolean("stops"),
                t.getCompound("junctionPaint").getBoolean("crosswalks"))
            : RoadMarkings.defaults(),
        t.contains("trafficSide")
            ? RoadSettings.TrafficSide.valueOf(t.getString("trafficSide"))
            : RoadSettings.TrafficSide.LEFT,
        t.getInt("flow"),
        t.contains("endLanes") ? t.getInt("endLanes") : t.getInt("lanes"),
        t.contains("transitionLength") ? t.getDouble("transitionLength") : 32,
        t.contains("forwardLanes") ? t.getInt("forwardLanes") : -1,
        t.getInt("transitionSide"));
  }

  public static CompoundTag road(RoadSpline r) {
    CompoundTag t = new CompoundTag();
    t.putUUID("id", r.id());
    t.putUUID("owner", r.owner());
    t.putLong("revision", r.revision());
    t.putInt("oneWay", r.oneWayDirection());
    t.put("settings", settings(r.settings()));
    t.put("paint", paint(r.paint()));
    ListTag pts = new ListTag();
    for (var p : r.points()) {
      CompoundTag v = vector(p.position());
      v.putDouble("yaw", p.yaw());
      v.putDouble("bank", p.bank());
      if (!Double.isNaN(p.grade())) v.putDouble("grade", p.grade());
      v.putDouble("tension", p.tension());
      v.putDouble("transition", p.transition());
      if (p.anchor() != null) v.putUUID("anchor", p.anchor());
      pts.add(v);
    }
    t.put("points", pts);
    ListTag js = new ListTag();
    for (UUID id : r.junctions()) js.add(StringTag.valueOf(id.toString()));
    t.put("junctions", js);
    return t;
  }

  public static RoadSpline road(CompoundTag t) {
    ListTag ps = t.getList("points", Tag.TAG_COMPOUND);
    if (ps.size() > 64) throw new IllegalArgumentException("Too many points");
    List<RoadControlPoint> points = new ArrayList<>();
    for (Tag tag : ps) {
      CompoundTag p = (CompoundTag) tag;
      points.add(
          new RoadControlPoint(
              vector(p),
              p.getDouble("yaw"),
              p.getDouble("bank"),
              p.contains("grade") ? p.getDouble("grade") : Double.NaN,
              p.contains("tension") ? p.getDouble("tension") : 1,
              p.contains("transition") ? p.getDouble("transition") : 12,
              p.hasUUID("anchor") ? p.getUUID("anchor") : null));
    }
    List<UUID> js = new ArrayList<>();
    for (Tag j : t.getList("junctions", Tag.TAG_STRING)) js.add(UUID.fromString(j.getAsString()));
    return new RoadSpline(
        t.getUUID("id"),
        t.getUUID("owner"),
        t.getLong("revision"),
        points,
        settings(t.getCompound("settings")),
        js,
        t.contains("paint") ? paint(t.getCompound("paint")) : RoadPaint.defaults(),
        t.contains("oneWay") ? t.getInt("oneWay") : 1);
  }

  public static CompoundTag paint(RoadPaint p) {
    var t = new CompoundTag();
    t.putInt("asphalt", p.asphalt());
    if (!p.asphaltMaterial().isEmpty()) t.putString("asphaltMaterial", p.asphaltMaterial());
    t.putInt("shoulder", p.shoulder());
    t.putInt("marking", p.marking());
    t.putDouble("strength", p.strength());
    t.putString("stripe", p.stripe().name());
    t.putBoolean("guides", p.guides());
    t.putBoolean("chevrons", p.chevrons());
    var list = new ListTag();
    for (var s : p.stencils()) {
      var v = new CompoundTag();
      v.putUUID("id", s.id());
      v.putString("kind", s.kind().name());
      v.putInt("lane", s.lane());
      v.putInt("segment", s.segment());
      v.putDouble("t", s.t());
      v.putDouble("size", s.size());
      v.putBoolean("reverse", s.reverse());
      v.putInt("color", s.color());
      v.putString("text", s.text());
      v.putDouble("rotation", s.rotation());
      v.putDouble("lateral", s.lateral());
      v.putDouble("longitudinal", s.longitudinal());
      v.putDouble("spacing", s.spacing());
      list.add(v);
    }
    t.put("stencils", list);
    var boundaries = new ListTag();
    p.boundaries()
        .forEach(
            (id, b) -> {
              var v = new CompoundTag();
              v.putInt("boundary", id);
              v.putString("pattern", b.pattern().name());
              v.putInt("rgb", b.rgb());
              v.putDouble("width", b.width());
              v.putDouble("dash", b.dash());
              v.putDouble("gap", b.gap());
              v.putDouble("separation", b.separation());
              v.putBoolean("reverse", b.reverse());
              v.putBoolean("visible", b.visible());
              boundaries.add(v);
            });
    t.put("boundaries", boundaries);
    var colors = new CompoundTag();
    p.laneColors().forEach((lane, dye) -> colors.putInt(Integer.toString(lane), dye));
    t.put("laneColors", colors);
    t.putInt("leftShoulder", p.leftShoulder());
    t.putInt("rightShoulder", p.rightShoulder());
    t.put("artworkV1", dev.jonny.createroads.paint.ArtworkCodec.write(p.artwork()));
    return t;
  }

  public static RoadPaint paint(CompoundTag t) {
    // Ignore even malformed old sticker payloads; retain all other appearance fields.
    List<RoadPaint.Stencil> list = List.of();
    var boundaries = new LinkedHashMap<Integer, RoadPaint.Boundary>();
    var entries = t.getList("boundaries", 10);
    if (entries.size() > LaneLayout.MAX_LANES + 1) throw new IllegalArgumentException("Too many marking boundaries.");
    for (var tag : entries) {
      var b = (CompoundTag) tag;
      if (boundaries.put(
              b.getInt("boundary"),
              new RoadPaint.Boundary(
                  RoadPaint.Pattern.valueOf(b.getString("pattern")),
                  b.getInt("rgb"),
                  b.getDouble("width"),
                  b.getDouble("dash"),
                  b.getDouble("gap"),
                  b.getDouble("separation"),
                  b.getBoolean("reverse"),
                  b.getBoolean("visible")))
          != null) throw new IllegalArgumentException("Duplicate boundary.");
    }
    var laneColors = new LinkedHashMap<Integer, Integer>();
    var colors = t.getCompound("laneColors");
    if (colors.size() > LaneLayout.MAX_LANES) throw new IllegalArgumentException("Too many lane colors");
    for (String key : colors.getAllKeys())
      laneColors.put(Integer.parseInt(key), colors.getInt(key));
    return new RoadPaint(
        t.getInt("asphalt"),
        t.getInt("shoulder"),
        t.getInt("marking"),
        t.getDouble("strength"),
        RoadPaint.Stripe.valueOf(t.getString("stripe")),
        t.getBoolean("guides"),
        t.getBoolean("chevrons"),
        list,
        boundaries,
        laneColors,
        t.contains("leftShoulder") ? t.getInt("leftShoulder") : -1,
        t.contains("rightShoulder") ? t.getInt("rightShoulder") : -1,
        dev.jonny.createroads.paint.ArtworkCodec.read(t.getCompound("artworkV1")),
        t.getString("asphaltMaterial"));
  }

  public static CompoundTag junction(RoadJunction j) {
    CompoundTag t = vector(j.position());
    t.putUUID("id", j.id());
    t.putString("kind", j.kind());
    t.putString("signal", j.signalMetadata());
    ListTag list = new ListTag();
    for (var a : j.attachments()) {
      CompoundTag x = new CompoundTag();
      x.putUUID("road", a.road());
      x.putInt("segment", a.segment());
      x.putDouble("t", a.t());
      x.putInt("lane", a.lane());
      x.put("offset", vector(a.offset()));
      list.add(x);
    }
    t.put("attachments", list);
    ListTag rules = new ListTag();
    j.turningRestrictions().forEach(s -> rules.add(StringTag.valueOf(s)));
    t.put("restrictions", rules);
    var markings = new CompoundTag();
    j.markingOverrides()
        .forEach(
            (key, m) -> {
              var v = new CompoundTag();
              v.putDouble("crosswalk", m.crosswalk());
              if (m.arrow() >= 0) v.putDouble("arrow", m.arrow());
              v.putDouble("stop", m.stop());
              v.putDouble("depth", m.depth());
              v.putDouble("stripe", m.stripe());
              v.putDouble("gap", m.gap());
              v.putBoolean("crosswalkVisible", m.crosswalkVisible());
              v.putBoolean("stopVisible", m.stopVisible());
              markings.put(key, v);
            });
    t.put("markingOverrides", markings);
    return t;
  }

  public static RoadJunction junction(CompoundTag t) {
    List<RoadJunction.Attachment> list = new ArrayList<>();
    for (Tag a : t.getList("attachments", Tag.TAG_COMPOUND)) {
      var x = (CompoundTag) a;
      list.add(
          new RoadJunction.Attachment(
              x.getUUID("road"),
              x.getInt("segment"),
              x.getDouble("t"),
              vector(x.getCompound("offset")),
              x.contains("lane") ? x.getInt("lane") : -1));
    }
    Set<String> rules = new HashSet<>();
    for (Tag s : t.getList("restrictions", Tag.TAG_STRING)) rules.add(s.getAsString());
    var styles = new LinkedHashMap<String, JunctionApproachStyle>();
    var markings = t.getCompound("markingOverrides");
    if (markings.size() > 32) throw new IllegalArgumentException("Too many marking overrides.");
    for (String key : markings.getAllKeys()) {
      var v = markings.getCompound(key);
      styles.put(
          key,
          new JunctionApproachStyle(
              v.getDouble("crosswalk"),
              v.getDouble("stop"),
              v.getDouble("depth"),
              v.getDouble("stripe"),
              v.getDouble("gap"),
              v.getBoolean("crosswalkVisible"),
              v.getBoolean("stopVisible"),
              v.contains("arrow") ? v.getDouble("arrow") : -1));
    }
    return new RoadJunction(
        t.getUUID("id"),
        vector(t),
        list,
        t.getString("kind"),
        rules,
        t.getString("signal"),
        styles);
  }

  public static ListTag connections(List<RoadConnections.Request> requests) {
    ListTag list = new ListTag();
    for (var r : requests) {
      CompoundTag t = new CompoundTag();
      t.putInt("point", r.point());
      t.putUUID("road", r.road());
      t.putLong("revision", r.revision());
      t.putInt("segment", r.segment());
      t.putDouble("t", r.t());
      t.putInt("lane", r.lane());
      list.add(t);
    }
    return list;
  }

  public static List<RoadConnections.Request> connections(ListTag tags) {
    if (tags.size() > 64) throw new IllegalArgumentException("Too many connections.");
    List<RoadConnections.Request> requests = new ArrayList<>();
    for (Tag value : tags) {
      CompoundTag t = (CompoundTag) value;
      requests.add(
          new RoadConnections.Request(
              t.getInt("point"),
              t.getUUID("road"),
              t.getLong("revision"),
              t.getInt("segment"),
              t.getDouble("t"),
              t.contains("lane") ? t.getInt("lane") : -1));
    }
    return List.copyOf(requests);
  }

  public static CompoundTag module(RoadModule m) {
    CompoundTag t = new CompoundTag();
    t.putUUID("id", m.id());
    t.putString("type", m.type());
    ListTag roads = new ListTag();
    m.roads().forEach(id -> roads.add(StringTag.valueOf(id.toString())));
    t.put("roads", roads);
    CompoundTag params = new CompoundTag();
    m.parameters().forEach(params::putString);
    t.put("parameters", params);
    ListTag piers = new ListTag();
    for (var pier : m.piers()) {
      var p = vector(pier.center());
      p.putDouble("base", pier.base());
      p.putDouble("top", pier.top());
      p.putDouble("width", pier.width());
      piers.add(p);
    }
    t.put("piers", piers);
    if (!m.cutWall().isEmpty()) {
      var wall = new ListTag();
      for (var span : m.cutWall()) {
        var record = new CompoundTag();
        record.putDouble("from",span.from());
        record.putDouble("to",span.to());
        record.putInt("left",span.left());
        record.putInt("right",span.right());
        wall.add(record);
      }
      t.put("cutWall",wall);
    }
    return t;
  }

  public static RoadModule module(CompoundTag t) {
    List<UUID> roads = new ArrayList<>();
    for (Tag id : t.getList("roads", Tag.TAG_STRING)) roads.add(UUID.fromString(id.getAsString()));
    Map<String, String> p = new HashMap<>();
    var params = t.getCompound("parameters");
    params.getAllKeys().forEach(k -> p.put(k, params.getString(k)));
    var tags = t.getList("piers", 10);
    if (tags.size() > 256) throw new IllegalArgumentException("Too many piers");
    List<RoadModule.Pier> piers = new ArrayList<>();
    for (Tag tag : tags) {
      var x = (CompoundTag) tag;
      piers.add(
          new RoadModule.Pier(
              vector(x), x.getDouble("base"), x.getDouble("top"), x.getDouble("width")));
    }
    var wall = t.getList("cutWall",10);
    if (wall.size() > 2048) throw new IllegalArgumentException("Too many retaining wall spans.");
    var spans = new ArrayList<dev.jonny.createroads.module.TunnelProfile.WallSpan>();
    for (var value : wall) {
      var span = (CompoundTag)value;
      spans.add(new dev.jonny.createroads.module.TunnelProfile.WallSpan(
          span.getDouble("from"),span.getDouble("to"),span.getInt("left"),span.getInt("right")));
    }
    return new RoadModule(t.getUUID("id"), t.getString("type"), roads, p, piers,spans);
  }
}
