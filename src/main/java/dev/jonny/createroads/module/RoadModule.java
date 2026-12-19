package dev.jonny.createroads.module;

import dev.jonny.createroads.math.V3;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Extensible, immutable spline references; shells never request terrain excavation. */
public record RoadModule(
    UUID id, String type, List<UUID> roads, Map<String, String> parameters, List<Pier> piers, List<TunnelProfile.WallSpan> cutWall) {
  public record Pier(V3 center, double base, double top, double width) {
    public Pier {
      if (center == null
          || !center.finite()
          || !Double.isFinite(base)
          || !Double.isFinite(top)
          || !Double.isFinite(width)
          || width < .25
          || width > 4
          || top <= base
          || top - base > 60000000) throw new IllegalArgumentException("Invalid pier geometry.");
    }
  }

  public RoadModule(UUID id, String type, List<UUID> roads, Map<String, String> parameters) {
    this(id, type, roads, parameters, List.of());
  }

  public RoadModule(UUID id, String type, List<UUID> roads, Map<String, String> parameters, List<Pier> piers) {
    this(id,type,roads,parameters,piers,List.of());
  }

  public RoadModule {
    roads = List.copyOf(roads);
    parameters = Map.copyOf(parameters);
    piers = List.copyOf(piers);
    cutWall = List.copyOf(cutWall);
  }

  public static UUID identity(UUID road, String type) {
    return UUID.nameUUIDFromBytes((road + ":module:" + type).getBytes(StandardCharsets.UTF_8));
  }

  public double value(String key, double fallback) {
    return parameters.containsKey(key) ? Double.parseDouble(parameters.get(key)) : fallback;
  }

  public boolean enabled() { return !"false".equals(parameters.get("enabled")); }

  public String layerName() { return parameters.getOrDefault("layerName",""); }

  public double edgeOffset() { return value("edgeOffset",0); }

  public boolean decorative() {
    return Set.of("guardrail", "barrier", "roadside", "fence", "sidewalk", "curb", "road_sign")
        .contains(type);
  }

  /** Solid road infrastructure such as sidewalks and curbs still supports vehicles. */
  public boolean roadsideObstacle() {
    return decorative() && !type.equals("sidewalk") && !type.equals("curb") || type.equals("street_light");
  }

  public boolean lighting() {
    return type.equals("street_light") || type.equals("tunnel_light");
  }

  public boolean sameStyle(RoadModule o) {
    if (o == null || !type.equals(o.type)) return false;
    if (decorative())
      return enabled()==o.enabled() && decorationStyle().equals(o.decorationStyle())
          && decorationColor() == o.decorationColor() && edgeOffset()==o.edgeOffset();
    if (lighting())
      return lightStyle().equals(o.lightStyle())
          && height() == o.height()
          && spacing() == o.spacing()
          && brightness() == o.brightness();
    if (type.equals("tunnel"))
      return style() == o.style() && height() == o.height() && enclosed() == o.enclosed();
    return type.equals("overpass")
        && deckExtra() == o.deckExtra()
        && deckThickness() == o.deckThickness();
  }

  public boolean attachment() {
    return decorative() || lighting() || type.equals("tunnel") || type.equals("overpass") || type.equals(MagneticTruss.TYPE);
  }

  public String lightMode() {
    return parameters.getOrDefault("lightMode",lightStyle().startsWith("FLOOD")?"RACE_SKY":"DAYLIGHT");
  }

  public String lightStyle() {
    return parameters.getOrDefault(
        "lightStyle", type.equals("street_light") ? "LED" : "WALL_STRIP");
  }

  public int brightness() {
    return (int) value("brightness", 15);
  }

  public String decorationStyle() {
    return parameters.getOrDefault("decorStyle", "SOLID");
  }

  public int decorationColor() {
    return (int) value("color", 0xb1b5b1);
  }

  public double from() {
    return value("from", 0);
  }

  public double to() {
    return value("to", 1);
  }

  public double height() {
    return value("height", 5);
  }

  public double spacing() {
    return value("spacing", 12);
  }

  /** Older decks keep their saved footprint; the new editor explicitly supplies a wider deck. */
  public double deckExtra() {
    return value("deckExtra", 0);
  }

  public double deckThickness() {
    return value("deckThickness", .4);
  }

  public boolean stackedSupports() {
    return type.equals("overpass") && parameters.getOrDefault("supportMode","AUTO").equals("STACKED");
  }

  public double railSetback() {
    return value("railSetback", 0);
  }

  public boolean deckLights() {
    return type.equals("overpass") && parameters.getOrDefault("deckLights","false").equals("true");
  }

  public double deckLightSpacing() {
    return value("deckLightSpacing", 8);
  }

  public double supportLength() {
    return value("supportLength", 8);
  }

  public double supportWidth() {
    return value("supportWidth", 1.1);
  }

  public boolean autoSupports() {
    return parameters.getOrDefault("supportMode", "AUTO").equals("AUTO");
  }

  public boolean woodenPosts() {
    return decorationStyle().equals("WOOD_POST");
  }

  public TunnelStyle style() {
    return TunnelStyle.valueOf(parameters.getOrDefault("style", "ARCHED"));
  }

  public boolean enclosed() {
    return !parameters.getOrDefault("roof", "ENCLOSED").equals("OPEN");
  }

  public String side() {
    return parameters.getOrDefault("side", "BOTH");
  }

  public void validate() {
    if (dev.jonny.createroads.crossing.CrossingData.automatic(this)) {
      dev.jonny.createroads.crossing.CrossingData.paths(this);
      return;
    }
    if (type.equals("parking")) {
      dev.jonny.createroads.parking.ParkingLot.validate(this);
      return;
    }
    if (type.equals("ramp")) {
      if (roads.size() != 2 || roads.get(0).equals(roads.get(1)) || parameters.size() != 7)
        throw new IllegalArgumentException("Invalid ramp module references.");
      new dev.jonny.createroads.road.RampBuilder.Spec(
          (int) value("lane", -1),
          value("taper", -1),
          (int) value("angle", 0),
          Boolean.parseBoolean(parameters.get("entrance")),
          Boolean.parseBoolean(parameters.get("addedLane")));
      if (!Double.isFinite(value("t", -1))
          || value("segment", -1) < 0
          || value("segment", 99) > 62
          || value("t", -1) < 0
          || value("t", 2) > 1) throw new IllegalArgumentException("Invalid ramp attachment.");
      return;
    }
    if (!Set.of("ENCLOSED", "OPEN").contains(parameters.getOrDefault("roof", "ENCLOSED"))
        || !Set.of("LEFT", "RIGHT", "BOTH").contains(side()))
      throw new IllegalArgumentException("Invalid module boundary options.");
    if (!Set.of(
                "tunnel",
                "overpass",
                "guardrail",
                "barrier",
                "roadside",
                "fence",
                "sidewalk",
                "curb",
                "road_sign",
                "street_light",
                "tunnel_light", "magnetic_truss")
            .contains(type)
        || roads.size() != 1
        || parameters.size() > 20
        || !Double.isFinite(from())
        || !Double.isFinite(to())
        || from() < 0
        || to() > 1
        || to() - from() < 1e-7
        || !Double.isFinite(height())
        || height() < (type.equals("street_light") ? 1 : 3)
        || height() > (type.equals("street_light") ? 60000000 : type.equals("tunnel") && TunnelProfile.modern(this) ? 16 : 12)
        || !Double.isFinite(spacing())
        || spacing() < 1
        || spacing() > 4096
        || parameters.entrySet().stream()
            .anyMatch(
                e ->
                    !Set.of(
                                "from",
                                "to",
                                "height",
                                "spacing",
                                "style",
                                "roof",
                                "side",
                                "decorStyle",
                                "color",
                                "secondaryColor",
                                "lightStyle",
                                "lightMode",
                                "brightness",
                                "gallery",
                                "deckExtra",
                                "deckThickness",
                                "supportLength",
                                "supportWidth",
                                "supportMode", "trussMode", "trussDepth", "trussRange", "trussBracing",
                                "supportPlacement", "matchSupports", "underDeckSupport", "overheadSupport", "wallTexture", "cutSides",
                                "roofSupports", "roofSpacing", "roofColor", "railSetback", "deckLights", "deckLightSpacing", "enabled", "layerName", "edgeOffset")
                            .contains(e.getKey())
                        || e.getValue().length() > (e.getKey().equals("wallTexture") ? 192 : 40)))
      throw new IllegalArgumentException("Invalid module settings or span.");
    if (!Set.of("true","false").contains(parameters.getOrDefault("enabled","true"))
        || !Double.isFinite(edgeOffset()) || Math.abs(edgeOffset())>4)
      throw new IllegalArgumentException("Invalid layer settings.");
    if (lighting()
        && ((!Set.of("DAYLIGHT","ALWAYS","RACE_SKY").contains(lightMode()))
            || (!Set.of("LED", "CURVED", "LANTERN", "SINGLE_ARM", "DOUBLE_ARM", "FLOOD", "FLOOD_BANK").contains(lightStyle())
                && type.equals("street_light"))
            || (!RoadLightMeshBuilder.TUNNEL_STYLES.contains(lightStyle())
                && type.equals("tunnel_light"))
            || !Double.isFinite(value("brightness", 15))
            || brightness() < 1
            || brightness() > 15
            || value("brightness", 15) != brightness()))
      throw new IllegalArgumentException("Invalid light style or brightness.");
    double secondary = value("secondaryColor", 0);
    if (!Double.isFinite(secondary) || secondary < 0 || secondary > 0xffffff || secondary != (int) secondary)
      throw new IllegalArgumentException("Invalid secondary decoration color.");
    if (parameters.containsKey("gallery")
        && !Set.of("true", "false").contains(parameters.get("gallery")))
      throw new IllegalArgumentException("Invalid gallery flag.");
    if (type.equals(MagneticTruss.TYPE)) MagneticTruss.validate(this);
    if ((decorative() || type.equals(MagneticTruss.TYPE))
        && (!Set.of("SOLID", "STEEL", "BOLLARD", "WOOD_POST", "RACE_CURB", "RACE_PAINT", "TIRES").contains(decorationStyle())
            || !Double.isFinite(value("color", 0xb1b5b1))
            || value("color", 0xb1b5b1) < 0
            || value("color", 0xb1b5b1) > 0xffffff
            || value("color", 0xb1b5b1) != (int) value("color", 0xb1b5b1)))
      throw new IllegalArgumentException("Invalid decoration style or color.");
    if (type.equals("overpass")
        && (!Double.isFinite(deckExtra())
            || deckExtra() < 0
            || deckExtra() > 16
            || !Double.isFinite(deckThickness())
            || deckThickness() < .2
            || deckThickness() > 4
            || !Double.isFinite(supportLength())
            || supportLength() < 1
            || supportLength() > 60000000
            || !Double.isFinite(supportWidth())
            || supportWidth() < .25
            || supportWidth() > 4
            || !Set.of("AUTO", "MANUAL", "STACKED").contains(parameters.getOrDefault("supportMode", "AUTO"))
            || !Double.isFinite(railSetback()) || railSetback() < 0 || railSetback() > deckExtra()
            || !Set.of("true","false").contains(parameters.getOrDefault("deckLights","false"))
            || !Double.isFinite(deckLightSpacing()) || deckLightSpacing() < 2 || deckLightSpacing() > 64
            || brightness() < 1 || brightness() > 15
            || value("brightness",15) != brightness()))
      throw new IllegalArgumentException("Invalid bridge deck or support settings.");
    if (type.equals("tunnel") && parameters.containsKey("wallTexture")
        && net.minecraft.resources.ResourceLocation.tryParse(parameters.get("wallTexture")) == null)
      throw new IllegalArgumentException("Invalid tunnel wall texture.");
    if (TunnelProfile.modern(this)) TunnelProfile.validate(this);
    if (!cutWall.isEmpty() && (!TunnelProfile.retained(this) || cutWall.size() > 2048))
      throw new IllegalArgumentException("Invalid retaining wall survey.");
    if (type.equals("tunnel")
        && !Set.of(TunnelStyle.CONCRETE_BOX, TunnelStyle.ARCHED, TunnelStyle.CIRCULAR,
                TunnelStyle.STANDARD_TUNNEL, TunnelStyle.CUBED_TUNNEL, TunnelStyle.WALL_CUT, TunnelStyle.WALL_RETAINED)
            .contains(style()))
      throw new IllegalArgumentException(
          "Unsupported tunnel profile.");
  }

  public RoadModule withPiers(List<Pier> supports) {
    return new RoadModule(id, type, roads, parameters, supports,cutWall);
  }

  public RoadModule withCutWall(List<TunnelProfile.WallSpan> spans) {
    return new RoadModule(id,type,roads,parameters,piers,spans);
  }

  public enum TunnelStyle {
    CONCRETE_BOX,
    ARCHED,
    CIRCULAR,
    CUT_AND_COVER,
    MODERN_DECORATIVE,
    TWIN_BORE, STANDARD_TUNNEL, WALL_CUT, WALL_RETAINED, CUBED_TUNNEL
  }

  public RoadModule withTunnelStyle(TunnelStyle style) {
    Map<String, String> p = new HashMap<>(parameters);
    p.put("style", style.name());
    return new RoadModule(id, "tunnel", roads, p,List.of(),
        style == TunnelStyle.WALL_RETAINED ? cutWall : List.of());
  }
}
