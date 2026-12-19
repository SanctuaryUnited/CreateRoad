package dev.jonny.createroads.hybrid;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;

/** Pure, bounded placement plans shared by ghost preview and server validation. */
public final class PrefabPlan {
  public enum Kind {
    STRAIGHT,
    T_JUNCTION,
    CROSSROADS,
    PARKING
  }

  public record Spec(
      Kind kind,
      int lanes,
      int length,
      int rotation,
      boolean concrete,
      boolean sidewalk,
      boolean median,
      boolean oneWay,
      boolean leftHand,
      DyeColor surface,
      DyeColor marking,
      boolean customSurface) {
    public Spec(
        Kind kind,
        int lanes,
        int length,
        int rotation,
        boolean concrete,
        boolean sidewalk,
        boolean median,
        boolean oneWay,
        boolean leftHand,
        DyeColor surface,
        DyeColor marking) {
      this(
          kind,
          lanes,
          length,
          rotation,
          concrete,
          sidewalk,
          median,
          oneWay,
          leftHand,
          surface,
          marking,
          surface != HybridBlocks.defaultColor(concrete ? "concrete" : "asphalt"));
    }

    public Spec {
      if (lanes < 1 || lanes > 10 || length < 1 || length > 512 || rotation < 0 || rotation > 3)
        throw new IllegalArgumentException("Lanes 1–10, length 1–512, rotation 0–3.");
      Objects.requireNonNull(kind);
      Objects.requireNonNull(surface);
      Objects.requireNonNull(marking);
    }

    public int width() {
      return kind == Kind.PARKING
          ? (int) Math.ceil(lanes * 3.5) + 10
          : (int) Math.ceil(lanes * 3.5) + 2 + (sidewalk ? 2 : 0) + (median ? 1 : 0);
    }

    public Direction direction() {
      return Direction.from2DDataValue(rotation);
    }

    public CompoundTag save() {
      var t = new CompoundTag();
      t.putString("kind", kind.name());
      t.putInt("lanes", lanes);
      t.putInt("length", length);
      t.putInt("rotation", rotation);
      t.putBoolean("concrete", concrete);
      t.putBoolean("sidewalk", sidewalk);
      t.putBoolean("median", median);
      t.putBoolean("oneWay", oneWay);
      t.putBoolean("leftHand", leftHand);
      t.putInt("surface", surface.getId());
      t.putBoolean("customSurface", customSurface);
      t.putInt("marking", marking.getId());
      return t;
    }

    public static Spec load(CompoundTag t) {
      boolean c = t.getBoolean("concrete");
      return new Spec(
          Kind.valueOf(t.getString("kind")),
          t.getInt("lanes"),
          t.getInt("length"),
          t.getInt("rotation"),
          c,
          t.getBoolean("sidewalk"),
          t.getBoolean("median"),
          t.getBoolean("oneWay"),
          t.getBoolean("leftHand"),
          DyeColor.byId(
              t.contains("surface")
                  ? t.getInt("surface")
                  : HybridBlocks.defaultColor(c ? "concrete" : "asphalt").getId()),
          DyeColor.byId(t.contains("marking") ? t.getInt("marking") : 0),
          t.getBoolean("customSurface"));
    }
  }

  public record Cell(BlockPos pos, BlockState state) {}

  public static BlockPos position(BlockPos origin, int x, int z, int rotation) {
    return switch (rotation) {
      case 0 -> origin.offset(-x, 0, z);
      case 1 -> origin.offset(-z, 0, -x);
      case 2 -> origin.offset(x, 0, -z);
      default -> origin.offset(z, 0, x);
    };
  }

  public static boolean contains(BlockPos origin, BlockPos world, Spec s) {
    var d = world.subtract(origin);
    int x, z;
    switch (s.rotation()) {
      case 0 -> {
        x = -d.getX();
        z = d.getZ();
      }
      case 1 -> {
        x = -d.getZ();
        z = -d.getX();
      }
      case 2 -> {
        x = d.getX();
        z = -d.getZ();
      }
      default -> {
        x = d.getZ();
        z = d.getX();
      }
    }
    return d.getY() == 0 && x >= 0 && x < s.width() && z >= 0 && z < s.length();
  }

  public static List<Cell> build(BlockPos origin, Spec s) {
    int w = s.width(),
        len =
            s.kind == Kind.STRAIGHT || s.kind == Kind.PARKING
                ? s.length
                : Math.max(s.length, w * 3);
    if ((long) w * len * 4 > 131072)
      throw new IllegalArgumentException("Prefab exceeds bounded development placement size.");
    var cells = new LinkedHashMap<BlockPos, BlockState>();
    for (int z = 0; z < len; z++) for (int x = 0; x < w; x++) put(cells, origin, s, x, z, w, len);
    if (s.kind == Kind.T_JUNCTION || s.kind == Kind.CROSSROADS) {
      int center = len / 2;
      for (int z = center - w / 2; z < center + (w + 1) / 2; z++)
        for (int x = s.kind == Kind.CROSSROADS ? -len / 2 : 0; x < len / 2 + w; x++) {
          var p = position(origin, x, z, s.rotation);
          cells.remove(p.above());
          cells.put(p, base(s, s.concrete ? "concrete" : "asphalt"));
        }
      // Keep intersection interiors clear. Paint crosswalk approaches as independent overlay
      // blocks.
      for (int offset : new int[] {center - w / 2 - 3, center + (w + 1) / 2 + 2})
        if (offset >= 0 && offset < len)
          for (int x = 1; x < w - 1; x++)
            cells.put(
                position(origin, x, offset, s.rotation).above(),
                mark(s, HybridBlocks.Pattern.ZEBRA));
    }
    if (cells.size() > 32768)
      throw new IllegalArgumentException("A prefab is limited to 32768 cells per operation.");
    return cells.entrySet().stream().map(e -> new Cell(e.getKey(), e.getValue())).toList();
  }

  private static BlockState base(Spec s, String family) {
    return HybridBlocks.surface(family)
        .defaultBlockState()
        .setValue(
            HybridBlocks.COLOR, s.customSurface ? s.surface : HybridBlocks.defaultColor(family))
        .setValue(HybridBlocks.CUSTOM, s.customSurface);
  }

  private static BlockState mark(Spec s, HybridBlocks.Pattern pattern) {
    return HybridBlocks.MARKING
        .get()
        .defaultBlockState()
        .setValue(HybridBlocks.COLOR, s.marking)
        .setValue(HybridBlocks.FACING, s.direction())
        .setValue(HybridBlocks.PATTERN, pattern);
  }

  private static void put(
      Map<BlockPos, BlockState> out, BlockPos origin, Spec s, int x, int z, int w, int len) {
    String family = s.concrete ? "concrete" : "asphalt";
    if (s.sidewalk && (x == 0 || x == w - 1)) family = "sidewalk";
    else if (x == (s.sidewalk ? 1 : 0) || x == w - 1 - (s.sidewalk ? 1 : 0)) family = "shoulder";
    if (s.median && x == w / 2) family = "median";
    var p = position(origin, x, z, s.rotation);
    out.put(p, base(s, family));
    if (s.kind == Kind.PARKING) {
      if (z % 3 == 0 && (x < 5 || x >= w - 5))
        out.put(p.above(), mark(s, HybridBlocks.Pattern.PARKING));
      return;
    }
    double left = s.sidewalk ? 2 : 1;
    double laneSpan = s.lanes * 3.5;
    double center = (w - 1) / 2d;
    boolean edge = x == (int) Math.floor(left) || x == (int) Math.floor(left + laneSpan - 1);
    if (edge)
      out.put(
          p.above(),
          mark(
              s,
              x == (int) Math.floor(left)
                  ? HybridBlocks.Pattern.EDGE_LEFT
                  : HybridBlocks.Pattern.EDGE_RIGHT));
    else
      for (int lane = 1; lane < s.lanes; lane++)
        if (x == (int) Math.floor(left + lane * 3.5)) {
          boolean median = !s.oneWay && lane == s.lanes / 2;
          if (median || z % 6 < 3)
            out.put(
                p.above(),
                mark(s, median ? HybridBlocks.Pattern.DOUBLE : HybridBlocks.Pattern.DASHED));
        }
    if (!family.equals("median"))
      for (int lane = 0; lane < s.lanes; lane++)
        if (x == (int) Math.floor(left + (lane + .5) * 3.5)) {
          boolean reverse = !s.oneWay && (s.leftHand ? lane >= s.lanes / 2 : lane < s.lanes / 2);
          // Both pieces stay inside this section. Never leave a head/neck half outside the
          // footprint.
          int neck = (z / 12) * 12 + 6;
          int head = neck + (reverse ? -1 : 1);
          if (neck >= len || head < 0 || head >= len || z != neck && z != head) continue;
          var m =
              mark(
                  s, z == neck ? HybridBlocks.Pattern.ARROW_NECK : HybridBlocks.Pattern.ARROW_HEAD);
          if (reverse) m = m.setValue(HybridBlocks.FACING, s.direction().getOpposite());
          out.put(p.above(), m);
        }
  }
}
