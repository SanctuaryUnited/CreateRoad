package dev.jonny.createroads.anchor;

import dev.jonny.createroads.road.GeometryState;
import dev.jonny.createroads.road.RoadMeshBuilder;
import dev.jonny.createroads.road.RoadPath;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Bounded grading footprint and terrain sampling for ordinary spline construction. */
public final class RoadEmbankment {
  private static final int MAX_DEPTH = 32;
  static final int MAX_BLOCKS = 32768;
  private record Column(int x, int z) {}

  private RoadEmbankment() {}

  public static List<BlockPos> columns(GeometryState.Input pending, GeometryState.Input existing,
      int width) {
    var deck = new HashMap<Column, Integer>();
    var protectedColumns = new HashSet<Column>();
    for (var road : pending.roads().values()) {
      var path = new RoadPath(road);
      var exclusions = pending.modules().values().stream()
          .filter(m -> m.roads().contains(road.id())
              && (m.type().equals("overpass") || m.type().equals("tunnel"))).toList();
      int stations = Math.max(1, (int) Math.ceil(path.length / .45));
      for (int i = 0; i <= stations; i++) {
        double fraction = (double) i / stations;
        var sample = path.at(fraction * path.length);
        double half = path.half(sample);
        double excludedHalf = exclusions.stream()
            .filter(m -> fraction >= m.from() && fraction <= m.to())
            .mapToDouble(m -> half + Math.max(.65, m.deckExtra())).max().orElse(0);
        sampleRow(sample, Math.max(half, excludedHalf), (column, top) -> {
          if (excludedHalf > 0) protectedColumns.add(column);
          else deck.merge(column, top, Math::min);
        });
      }
    }
    if (deck.isEmpty()) return List.of();
    if(deck.size()>65536)throw new IllegalArgumentException("Embankment footprint exceeds 65,536 columns.");
    int minX=deck.keySet().stream().mapToInt(Column::x).min().orElseThrow()-width;
    int maxX=deck.keySet().stream().mapToInt(Column::x).max().orElseThrow()+width;
    int minZ=deck.keySet().stream().mapToInt(Column::z).min().orElseThrow()-width;
    int maxZ=deck.keySet().stream().mapToInt(Column::z).max().orElseThrow()+width;

    var heights = new HashMap<>(deck);
    // Each successive row of full blocks loses elevation away from the shoulder.
    for (var entry : deck.entrySet()) {
      var start = entry.getKey();
      if (protectedColumns.contains(start)) continue;
      if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
      for (int dx = -width; dx <= width; dx++) {
        for (int dz = -width; dz <= width; dz++) {
          double distance = Math.hypot(dx, dz);
          if (distance == 0 || distance > width) continue;
          var next = new Column(start.x + dx, start.z + dz);
          if (!deck.containsKey(next))
            heights.merge(next, entry.getValue() - (int) Math.ceil(distance), Math::max);
        }
      }
    }
    if (heights.size() > 65536)
      throw new IllegalArgumentException("Embankment is too wide or long. Use a shorter road section.");

    for (var road : existing.roads().values()) {
      if (pending.roads().containsKey(road.id())) continue;
      boolean near=road.points().stream().anyMatch(p->p.position().x()>=minX-180
          && p.position().x()<=maxX+180 && p.position().z()>=minZ-180 && p.position().z()<=maxZ+180);
      if(!near)continue;
      var path = new RoadPath(road);
      int stations = Math.max(1, (int) Math.ceil(path.length / .7));
      for (int i = 0; i <= stations; i++) {
        var sample = path.at(path.length * i / stations);
        sampleRow(sample, path.half(sample) + .35, (column, top) -> {
          if (heights.containsKey(column)) protectedColumns.add(column);
        });
      }
    }
    protectedColumns.forEach(heights::remove);
    return heights.entrySet().stream()
        .map(e -> new BlockPos(e.getKey().x, e.getValue(), e.getKey().z))
        .sorted(Comparator.comparingInt((BlockPos p) -> p.getX()).thenComparingInt(BlockPos::getZ)).toList();
  }

  private static void sampleRow(dev.jonny.createroads.road.RoadSpline.Sample sample, double half,
      java.util.function.BiConsumer<Column, Integer> consume) {
    int steps = Math.max(1, (int) Math.ceil(2 * half / .45));
    for (int i = 0; i <= steps; i++) {
      var edge = RoadMeshBuilder.edge(sample, -half + 2 * half * i / steps, 0);
      var cell = BlockPos.containing(edge.x(), edge.y() + 1e-6, edge.z());
      consume.accept(new Column(cell.getX(), cell.getZ()), cell.getY() - 1);
    }
  }

  static void sample(ServerLevel level, BlockPos top, boolean layers, BlockState fallback,
      Set<BlockPos> clear, Map<BlockPos, TerrainDelta.Change> output,
      Map<BlockPos, BlockState> foundations) {
    var gap = new ArrayList<BlockPos>();
    BlockPos base = top;
    for (int depth = 0; depth <= MAX_DEPTH; depth++, base = base.below()) {
      if (level.isOutsideBuildHeight(base)) return;
      if (!level.hasChunkAt(base))
        throw new IllegalArgumentException("Load the entire embankment before building.");
      var state = level.getBlockState(base);
      if (clear.contains(base)) return;
      if (!state.isAir()) {
        if (!solid(level, base, state) || gap.isEmpty()) return;
        var surface = layers ? state.getBlock().defaultBlockState() : fallback;
        if (!solid(level, base, surface) || surface.is(Blocks.BEDROCK)) surface = fallback;
        var subsoil = layers ? lowerLayer(level, base, fallback) : fallback;
        var deep = layers ? lowerLayer(level, base.below(), subsoil) : fallback;
        // A falling surface can rest on the sampled foundation or on non-falling fill.
        if (surface.getBlock() instanceof FallingBlock && state.getBlock() instanceof FallingBlock
            && gap.size() == 1) surface = subsoil;
        if (output.size() + gap.size() > MAX_BLOCKS)
          throw new IllegalArgumentException("Embankments over 32,768 blocks must be built in sections.");
        foundations.put(base, state);
        for (int i = gap.size() - 1; i >= 0; i--) {
          var place = gap.get(i);
          var material = i == 0 ? surface : i <= 2 ? subsoil : deep;
          output.put(place, new TerrainDelta.Change(level.getBlockState(place), material));
        }
        return;
      }
      if (depth == MAX_DEPTH) return;
      gap.add(base);
    }
  }

  static boolean solid(ServerLevel level, BlockPos pos, BlockState state) {
    return !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty()
        && state.isCollisionShapeFullBlock(level, pos);
  }

  private static BlockState lowerLayer(ServerLevel level, BlockPos from, BlockState fallback) {
    var below = from.below();
    if (level.isOutsideBuildHeight(below)) return fallback;
    var material = level.getBlockState(below).getBlock().defaultBlockState();
    return solid(level, below, material) && !(material.getBlock() instanceof FallingBlock)
        && !material.is(Blocks.BEDROCK) ? material : fallback;
  }
}
