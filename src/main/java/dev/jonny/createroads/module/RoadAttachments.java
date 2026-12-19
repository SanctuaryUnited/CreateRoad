package dev.jonny.createroads.module;

import dev.jonny.createroads.road.*;
import java.util.*;

/** One authoritative transaction for all non-ramp attachments on a road. */
public final class RoadAttachments {
  public static void validateWorld(RoadModule module, RoadSpline road, int min, int max) {
    for (var pier : module.piers())
      if (pier.base() < min || pier.top() >= max)
        throw new IllegalArgumentException("Support is outside this world's build height.");
    if (module.type().equals(MagneticTruss.TYPE)) return;
    var path = new RoadPath(road);
    // Include end samples even when a short span lies between cached stations.
    var samples = new ArrayList<>(path.samples);
    samples.add(path.at(module.from() * path.length));
    samples.add(path.at(module.to() * path.length));
    for (var s : samples) {
      if (s.distance() < module.from() * path.length - 1e-7
          || s.distance() > module.to() * path.length + 1e-7) continue;
      double bankRise =
          Math.abs(Math.tan(Math.toRadians(s.bank()))) * (path.half(s) + module.deckExtra() + 2);
      double top = s.position().y() + RoadMeshBuilder.SURFACE_OFFSET + bankRise;
      if (TunnelProfile.modern(module) && !TunnelProfile.retained(module)
          && top+TunnelProfile.clearance(module,path.half(s),0)+1.5>=max)
        throw new IllegalArgumentException("Tunnel exceeds this world's build height.");
      if (module.type().equals("street_light") && top + module.height() + .6 >= max)
        throw new IllegalArgumentException("Streetlight exceeds this world's build height.");
      if (module.type().equals("overpass")) {
        double bottom =
            s.position().y()
                + RoadMeshBuilder.SURFACE_OFFSET
                - bankRise
                - module.deckThickness()
                - .08;
        if (bottom < min
            || top >= max
            || !module.autoSupports() && !module.stackedSupports() && bottom - module.supportLength() < min)
          throw new IllegalArgumentException(
              "Bridge or manual support extends outside this world's build height.");
      }
    }
  }

  /** Per-road attachment limits shared by the editors and by blueprint paste. */
  public static void validateCounts(Collection<RoadModule> attachments) {
    if (attachments.size() > 72)
      throw new IllegalArgumentException("Use at most 72 attachments per road.");
    if (attachments.stream().filter(RoadModule::lighting).count() > 8)
      throw new IllegalArgumentException(
          "Use at most eight independent lighting modules per road.");
    var structural = new HashSet<String>();
    for (var module : attachments)
      if ((module.type().equals("tunnel") || module.type().equals("overpass") || module.type().equals(MagneticTruss.TYPE))
          && !structural.add(module.type()))
        throw new IllegalArgumentException("Use at most one tunnel, overpass or structural support layer of each type per road.");
  }

  public static List<RoadModule> validate(
      UUID road,
      Collection<RoadModule> requested,
      Map<UUID, RoadModule> existing,
      Set<UUID> reserved) {
    validateCounts(requested);
    var ids = new HashSet<UUID>();
    var layerIds = new HashSet<UUID>();
    var result = new ArrayList<RoadModule>();
    for (var module : requested) {
      module.validate();
      if (!layerIds.add(module.id()) || !layerIds.add(emissionId(module.id())))
        throw new IllegalArgumentException("Attachment layers overlap another identity.");
      if (!module.attachment()
          || !module.roads().equals(List.of(road))
          || !ids.add(module.id())
          || reserved.contains(module.id())
          || reserved.contains(emissionId(module.id())))
        throw new IllegalArgumentException("Invalid attachment reference or identity.");
      if (existing.values().stream()
          .anyMatch(
              m ->
                  emissionId(m.id()).equals(module.id()) || m.id().equals(emissionId(module.id()))))
        throw new IllegalArgumentException("Attachment identity conflicts with an emission layer.");
      var previous = existing.get(module.id());
      if (previous != null && (!previous.attachment() || !previous.roads().equals(module.roads())))
        throw new IllegalArgumentException("Attachment identity belongs to another road.");
      boolean unchanged =
          previous != null
              && previous.type().equals(module.type())
              && previous.parameters().equals(module.parameters());
      var accepted = module.withPiers(unchanged ? previous.piers() : List.of()).withCutWall(List.of());
      if (TunnelProfile.retained(accepted) && previous!=null && TunnelProfile.retained(previous)
          && previous.from()==accepted.from() && previous.to()==accepted.to())
        accepted=accepted.withCutWall(previous.cutWall());
      result.add(accepted);
      // Reuse server-owned supports only; client-provided pier geometry is never trusted.
    }
    return List.copyOf(result);
  }

  public static UUID emissionId(UUID module) {
    return RoadModule.identity(module, "light-emission");
  }

  public static List<RoadModule> remap(Collection<RoadModule> templates, UUID road) {
    return templates.stream()
        .map(
            m ->
                new RoadModule(
                    RoadModule.identity(road, "preset:" + m.id()),
                    m.type(),
                    List.of(road),
                    m.parameters()))
        .toList();
  }
}
