package dev.jonny.createroads.crossing;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Optional, signature-checked server adapter. No Create class appears in a common signature. */
public final class CreateTrackBridge {
  private static boolean checked, available;
  private static Object manager, standard;
  private static Field networks, trackType, graphId;
  private static Method getNodes,
      locate,
      connections,
      location,
      dimension,
      netId,
      position,
      length,
      isTurn,
      interDim,
      normal,
      material;

  private CreateTrackBridge() {}

  public static boolean present() {
    return ModList.get().isLoaded("create");
  }

  public static boolean available() {
    if (checked) return available;
    checked = true;
    if (!present()) return false;
    try {
      var loader = CreateTrackBridge.class.getClassLoader();
      Class<?> create = Class.forName("com.simibubi.create.Create", false, loader),
          graph =
              Class.forName("com.simibubi.create.content.trains.graph.TrackGraph", false, loader),
          node = Class.forName("com.simibubi.create.content.trains.graph.TrackNode", false, loader),
          loc =
              Class.forName(
                  "com.simibubi.create.content.trains.graph.TrackNodeLocation", false, loader),
          edge = Class.forName("com.simibubi.create.content.trains.graph.TrackEdge", false, loader),
          mat =
              Class.forName(
                  "com.simibubi.create.content.trains.track.TrackMaterial", false, loader),
          type =
              Class.forName(
                  "com.simibubi.create.content.trains.track.TrackMaterial$TrackType",
                  false,
                  loader);
      manager = create.getField("RAILWAYS").get(null);
      networks = manager.getClass().getField("trackNetworks");
      graphId = graph.getField("id");
      getNodes = graph.getMethod("getNodes");
      locate = graph.getMethod("locateNode", loc);
      connections = graph.getMethod("getConnectionsFrom", node);
      location = node.getMethod("getLocation");
      dimension = loc.getMethod("getDimension");
      netId = node.getMethod("getNetId");
      position = edge.getMethod("getPosition", graph, double.class);
      length = edge.getMethod("getLength");
      normal = edge.getMethod("getNormal", graph, double.class);
      isTurn = edge.getMethod("isTurn");
      interDim = edge.getMethod("isInterDimensional");
      material = edge.getMethod("getTrackMaterial");
      trackType = mat.getField("trackType");
      standard = type.getField("STANDARD").get(null);
      available = true;
      CreateRoads.LOGGER.info(
          "Automatic level crossings: Create standard-track graph adapter enabled.");
    } catch (ReflectiveOperationException | LinkageError e) {
      CreateRoads.LOGGER.warn(
          "Automatic level crossings disabled: incompatible Create track signatures.", e);
    }
    return available;
  }

  public static long stamp() throws ReflectiveOperationException {
    var map = (Map<?, ?>) networks.get(manager);
    return ((long) System.identityHashCode(map) << 32) ^ map.size();
  }

  public static Capture capture() throws ReflectiveOperationException {
    return new Capture();
  }

  private record Edge(
      Object graph,
      Object edge,
      String id,
      String dimension,
      int steps,
      String startNode,
      String endNode) {}

  public static final class Capture {
    private final Iterator<?> graphs;
    private Iterator<?> nodes = List.of().iterator();
    private Object graph;
    private final Deque<Edge> edges = new ArrayDeque<>();
    private Edge active;
    private int sample;
    private final List<V3> points = new ArrayList<>();
    private final List<RailPath> result = new ArrayList<>();

    private Capture() throws ReflectiveOperationException {
      graphs = new ArrayList<>(((Map<?, ?>) networks.get(manager)).values()).iterator();
    }

    /** Bounded main-thread sampling, never handed live graph objects to workers. */
    public boolean step() throws ReflectiveOperationException {
      int samples = 0, visited = 0;
      while (samples < 512 && visited < 64) {
        if (active != null) {
          double t = (double) sample / active.steps;
          var p = (Vec3) position.invoke(active.edge, active.graph, t);
          var n = (Vec3) normal.invoke(active.edge, active.graph, t);
          if (!Double.isFinite(p.x) || n.y < .98) {
            active = null;
            points.clear();
            continue;
          }
          points.add(new V3(p.x, p.y, p.z));
          samples++;
          if (++sample > active.steps) {
            result.add(
                new RailPath(
                    active.id,
                    active.dimension,
                    List.copyOf(points),
                    active.startNode,
                    active.endNode));
            active = null;
            points.clear();
          }
          continue;
        }
        if (!edges.isEmpty()) {
          active = edges.removeFirst();
          sample = 0;
          continue;
        }
        if (nodes.hasNext()) {
          visited++;
          var loc = nodes.next();
          var from = locate.invoke(graph, loc);
          if (from == null) continue;
          var dimensionKey = (ResourceKey<?>) dimension.invoke(loc);
          var map = (Map<?, ?>) connections.invoke(graph, from);
          if (map == null) continue;
          for (var entry : new ArrayList<>(map.entrySet())) {
            var to = entry.getKey();
            var edge = entry.getValue();
            if ((int) netId.invoke(from) >= (int) netId.invoke(to)
                || (boolean) interDim.invoke(edge)) continue;
            if (trackType.get(material.invoke(edge)) != standard) continue;
            double distance = (double) length.invoke(edge);
            if (!Double.isFinite(distance) || distance < 1e-4 || distance > 2048) continue;
            int steps =
                (boolean) isTurn.invoke(edge) ? Math.max(2, (int) Math.ceil(distance / .5)) : 1;
            if (steps > 4095) continue;
            // Identity is only sorting metadata; generated modules use stable road identities.
            String id = dimensionKey.location() + ":" + netId.invoke(from) + ":" + netId.invoke(to);
            String graphKey = graphId.get(graph).toString();
            edges.add(
                new Edge(
                    graph,
                    edge,
                    id,
                    dimensionKey.location().toString(),
                    steps,
                    graphKey + ":" + netId.invoke(from),
                    graphKey + ":" + netId.invoke(to)));
          }
          continue;
        }
        if (!graphs.hasNext()) return true;
        graph = graphs.next();
        nodes = new ArrayList<>((Collection<?>) getNodes.invoke(graph)).iterator();
      }
      return false;
    }

    public List<RailPath> result() {
      return result.stream().sorted(Comparator.comparing(RailPath::id)).toList();
    }
  }
}
