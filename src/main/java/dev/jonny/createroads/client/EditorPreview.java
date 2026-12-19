package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Non-interactive preview service for retained section/intersection editors. No Roller inputs. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class EditorPreview {
  public static UUID hiddenPaintRoad, hiddenDecorationRoad, hiddenAttachmentRoad;
  public static Set<UUID> hiddenAttachmentRoads = Set.of();
  public static RoadSpline preview;
  public static List<RoadMeshBuilder.Quad> previewQuads = List.of();
  private static Object previewKey;

  private record Preview(List<RoadMeshBuilder.Quad> quads, boolean valid) {}

  private static final LatestGeometry<Preview> WORK = new LatestGeometry<>(GeometryWorkers.PREVIEW);

  public static boolean editing() {
    var screen = Minecraft.getInstance().screen;
    return screen instanceof DecorationScreen
        || DecorationPlacement.active()
        || screen instanceof HammerScreen
        || screen instanceof ParkingScreen
        || screen instanceof RoadSectionScreen
        || screen instanceof IntersectionScreen
        || screen instanceof VegetationConfirmScreen
        || screen instanceof PaintWorkbenchScreen
        || PavementRoller.ranging()
        || PavementRoller.placing();
  }

  public static void clearPreview() {
    WORK.clear();
    preview = null;
    previewKey = null;
    previewQuads = List.of();
    hiddenPaintRoad = hiddenDecorationRoad = hiddenAttachmentRoad = null;
    hiddenAttachmentRoads = Set.of();
  }

  public static void intersectionPreview(RoadJunction junction) {
    if (junction.equals(previewKey)) return;
    previewKey = junction;
    var roads = new LinkedHashMap<UUID, RoadSpline>();
    for (var a : junction.attachments()) {
      var road = ClientRoads.ROADS.get(a.road());
      if (road != null) roads.put(road.id(), road);
    }
    if (roads.isEmpty()) return;
    preview = roads.values().iterator().next();
    var modules =
        ClientRoads.MODULES.values().stream()
            .filter(m -> m.roads().stream().anyMatch(roads::containsKey))
            .toList();
    WORK.request(
        () ->
            new Preview(
                JunctionMeshBuilder.build(roads, List.of(junction), List.of()).stream()
                    .flatMap(p -> p.quads().stream())
                    .toList(),
                true));
  }

  public static void attachmentPreview(
      RoadSpline road, List<RoadModule> attachments, boolean built) {
    if (road == null) return;
    var key = List.of("attachments", road, List.copyOf(attachments));
    if (key.equals(previewKey)) return;
    previewKey = key;
    preview = road;
    hiddenPaintRoad = hiddenDecorationRoad = null;
    hiddenAttachmentRoad = built ? road.id() : null;
    var patches =
        built
            ? List.copyOf(ClientRoads.GEOMETRY.forRoad(road.id()))
            : List.<JunctionMeshBuilder.Patch>of();
    var roads = new LinkedHashMap<>(ClientRoads.ROADS);
    roads.put(road.id(), road);
    var modules = new ArrayList<>(ClientRoads.MODULES.values());
    modules.removeIf(m -> m.attachment() && m.roads().contains(road.id()));
    modules.addAll(attachments);
    WORK.request(
        () -> {
          var faces = new ArrayList<RoadMeshBuilder.Quad>();
          for (var m : attachments) {
            var mesh = ModuleMeshBuilder.build(m, road, patches, modules, roads);
            faces.addAll(mesh.quads());
            faces.addAll(mesh.emissive());
          }
          return new Preview(List.copyOf(faces), true);
        });
  }

  public static void attachmentNetworkPreview(
      RoadSpline source, List<RoadModule> attachments, Set<UUID> selected) {
    var key =
        List.of(
            "decoration-route",
            source,
            List.copyOf(attachments),
            Set.copyOf(selected),
            ClientRoads.generation);
    if (key.equals(previewKey)) return;
    previewKey = key;
    preview = source;
    hiddenAttachmentRoads = Set.copyOf(selected);
    hiddenPaintRoad = hiddenDecorationRoad = hiddenAttachmentRoad = null;
    var roads = new LinkedHashMap<>(ClientRoads.ROADS);
    var modules = new ArrayList<>(ClientRoads.MODULES.values());
    modules.removeIf(m -> m.attachment() && m.roads().stream().anyMatch(selected::contains));
    modules.addAll(attachments);
    var patches = List.copyOf(ClientRoads.GEOMETRY.patches());
    WORK.request(
        () -> {
          var faces = new ArrayList<RoadMeshBuilder.Quad>();
          for (var m : attachments) {
            var road = roads.get(m.roads().getFirst());
            if (road == null) continue;
            var local = patches.stream().filter(p -> p.roads().contains(road.id())).toList();
            var mesh = ModuleMeshBuilder.build(m, road, local, modules, roads);
            faces.addAll(mesh.quads());
            faces.addAll(mesh.emissive());
          }
          return new Preview(List.copyOf(faces), true);
        });
  }

  public static void parkingConnectionPreview(
      RoadSpline connector, List<RoadConnections.Request> links) {
    var parking =
        ClientRoads.MODULES.values().stream()
            .filter(
                m ->
                    m.type().equals("parking")
                        && links.stream().anyMatch(l -> m.roads().contains(l.road())))
            .toList();
    if (parking.isEmpty()) return;
    var key = List.of("parking-entrance", connector, List.copyOf(links), parking);
    if (key.equals(previewKey)) return;
    previewKey = key;
    preview = connector;
    var roads = new LinkedHashMap<>(ClientRoads.ROADS);
    var nodes = List.copyOf(ClientRoads.JUNCTIONS.values());
    WORK.request(
        () -> {
          var plan = RoadConnections.plan(connector, null, roads, nodes, links);
          roads.putAll(plan.roads());
          var patches = JunctionMeshBuilder.build(roads, plan.junctions(), List.of());
          var faces = new ArrayList<RoadMeshBuilder.Quad>();
          patches.forEach(p -> faces.addAll(p.deck()));
          for (var m : parking) {
            var aisle = roads.get(m.roads().getFirst());
            if (aisle == null) continue;
            for (var q :
                dev.jonny.createroads.parking.ParkingMesh.build(m, aisle, List.of()).quads())
              if (q.color() == 0xffeeeeea)
                for (var patch : patches)
                  for (var cut : patch.inside(q))
                    faces.add(
                        new RoadMeshBuilder.Quad(
                            cut.a().add(0, .025, 0),
                            cut.b().add(0, .025, 0),
                            cut.c().add(0, .025, 0),
                            cut.d().add(0, .025, 0),
                            0xffff755f));
          }
          faces.addAll(dev.jonny.createroads.parking.ParkingPorts.arrows(connector));
          return new Preview(List.copyOf(faces), true);
        });
  }

  public static void parkingPreview(dev.jonny.createroads.parking.ParkingPlan plan) {
    if (plan.equals(previewKey)) return;
    previewKey = plan;
    preview = plan.road(0, 0);
    WORK.request(
        () -> {
          var faces = new ArrayList<RoadMeshBuilder.Quad>();
          var a = plan.a().position().add(0, .08, 0);
          var b = plan.b().position().add(0, .08, 0);
          var back = plan.back().mul(plan.spec().depth());
          var q = new RoadMeshBuilder.Quad(a, b, b.add(back), a.add(back), 0xff536472);
          if (q.normal().y() < 0)
            q = new RoadMeshBuilder.Quad(q.d(), q.c(), q.b(), q.a(), q.color());
          faces.add(q);
          for (int row = 0; row < Math.min(plan.rows(), 16); row++)
            for (int col = 0; col < Math.min(plan.columns(), 4); col++) {
              var road = plan.road(row, col);
              RoadMeshBuilder.surface(road, 1, List.of())
                  .forEach(section -> faces.addAll(section.quads()));
              faces.addAll(dev.jonny.createroads.parking.ParkingPorts.arrows(road));
            }
          for (long i = plan.roadCount(); i < Math.min(plan.total(), plan.roadCount() + 128); i++) {
            var m = plan.unit(i).modules().getFirst();
            var road = plan.road((int) m.value("row", 0), (int) m.value("column", 0));
            faces.addAll(
                dev.jonny.createroads.parking.ParkingMesh.build(m, road, List.of()).quads());
          }
          return new Preview(List.copyOf(faces), true);
        });
  }

  public static void parkingPreview(dev.jonny.createroads.parking.ParkingLot.Draft draft) {
    if (draft.equals(previewKey)) return;
    previewKey = draft;
    preview = draft.aisle();
    WORK.request(
        () -> {
          var faces = new ArrayList<RoadMeshBuilder.Quad>();
          RoadMeshBuilder.surface(draft.aisle(), .5, List.of())
              .forEach(s -> faces.addAll(s.quads()));
          faces.addAll(
              dev.jonny.createroads.parking.ParkingMesh.build(
                      draft.module(), draft.aisle(), List.of())
                  .quads());
          return new Preview(List.copyOf(faces), true);
        });
  }

  public static void pavementPreview(RoadSpline road) {
    boolean placing = PavementRoller.placing();
    var key = List.of("pavement", road, placing);
    if (key.equals(previewKey)) return;
    previewKey = key;
    preview = road;
    hiddenPaintRoad = road.id();
    var roads = new LinkedHashMap<>(ClientRoads.ROADS);
    roads.put(road.id(), road);
    var nodes = List.copyOf(ClientRoads.JUNCTIONS.values());
    var geometry = ClientRoads.GEOMETRY.copy();
    WORK.request(
        () -> {
          geometry.invalidate();
          geometry.refresh(roads, nodes);
          var patches = geometry.forRoad(road.id());
          var faces = new ArrayList<RoadMeshBuilder.Quad>();
          RoadMeshBuilder.surface(road, .5, patches).forEach(s -> faces.addAll(s.quads()));
          RoadMeshBuilder.paintLayer(road, patches).forEach(s -> faces.addAll(s.quads()));
          patches.forEach(p -> faces.addAll(p.quads()));
          if (placing)
            for (var d : road.paint().artwork().decals())
              faces.addAll(
                  dev.jonny.createroads.paint.DecalPlacement.outline(
                      road,
                      d,
                      !d.allowClipping()
                              && !dev.jonny.createroads.paint.DecalPlacement.invalid(road, d)
                                  .isBlank()
                          ? 0xffff3838
                          : 0xffffffff));
          return new Preview(List.copyOf(faces), true);
        });
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!editing()) {
      if (preview != null) clearPreview();
      return;
    }
    try {
      var result = WORK.poll();
      if (result != null) previewQuads = result.quads();
    } catch (RuntimeException error) {
      clearPreview();
      CreateRoads.LOGGER.error("Editor preview failed", error);
    }
  }
}
