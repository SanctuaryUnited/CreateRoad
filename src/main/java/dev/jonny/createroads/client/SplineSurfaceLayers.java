package dev.jonny.createroads.client;

import com.mojang.blaze3d.vertex.*;
import dev.jonny.createroads.math.BlockTextureTiles;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;

/** Material and snow sit on the published deck mesh and share its clipping and LOD. */
final class SplineSurfaceLayers implements AutoCloseable {
  private static final RenderType BLOCK_SURFACE =
      RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS, false);
  private static final ResourceLocation EDGE_SNOW =
      ResourceLocation.fromNamespaceAndPath("create_roads", "block/spline_snow");
  private static final ResourceLocation FULL_SNOW =
      ResourceLocation.withDefaultNamespace("block/snow");

  private record Face(BlockTextureTiles.Tile tile, int color, V3 normal, BlockPos cell) {}
  private record Verge(BlockPos left, BlockPos right, double lateral, double halfWidth) {}
  private record Snow(Face face, boolean solid) {}

  private final List<Face> faces = new ArrayList<>();
  private final Map<BlockPos, Verge> verges = new HashMap<>();
  private final Set<BlockPos> cells = new HashSet<>();
  private VertexBuffer materialBuffer, snowBuffer;
  private TextureAtlasSprite snowSprite, fullSprite;
  private List<Snow> snow = List.of();
  private long nextRefresh = Long.MIN_VALUE;

  SplineSurfaceLayers(List<RoadMeshBuilder.Quad> quads, RoadPath path) {
    for (var face : quads) {
      var normal = face.normal();
      if (face.texture() == 0 || face.offset() != 0 || normal.y() <= .05) continue;
      java.util.function.Consumer<BlockTextureTiles.Tile> add = tile -> {
        double height = tile.vertices().stream().mapToDouble(V3::y).average().orElseThrow();
        BlockPos pos = BlockPos.containing(tile.x() + .5, height + .02, tile.z() + .5);
        faces.add(new Face(tile, face.color(), normal, pos));
        cells.add(pos);
        if (path != null) verges.computeIfAbsent(pos, key -> {
          var point = new V3(key.getX() + .5, height, key.getZ() + .5);
          var sample = path.closest(point);
          double half = path.half(sample);
          return new Verge(
              cell(RoadMeshBuilder.edge(sample, -half - .65, 0)),
              cell(RoadMeshBuilder.edge(sample, half + .65, 0)),
              point.sub(sample.position()).dot(sample.right()),
              half);
        });
      };
      BlockTextureTiles.split(face.a(), face.b(), face.c(), add);
      if (!face.c().equals(face.d())) BlockTextureTiles.split(face.a(), face.c(), face.d(), add);
    }
  }

  private static BlockPos cell(V3 point) {
    return BlockPos.containing(point.x(), point.y() + .025, point.z());
  }

  static TextureAtlasSprite resolveMaterial(Minecraft mc, String id) {
    if (id.isEmpty()) return null;
    var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    if (block == Blocks.AIR) return null;
    var state = block.defaultBlockState();
    if (net.minecraft.client.renderer.ItemBlockRenderTypes.getChunkRenderType(state)
        != RenderType.solid()) return null;
    if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return null;
    var model = mc.getBlockRenderer().getBlockModel(state);
    var top = model.getQuads(state, Direction.UP, RandomSource.create(42));
    if (top.isEmpty())
      top = model.getQuads(state, null, RandomSource.create(42)).stream()
          .filter(q -> q.getDirection() == Direction.UP).toList();
    if (top.isEmpty()) return null;
    var sprite = top.getFirst().getSprite();
    if (sprite.contents().getUniqueFrames().count() != 1
        || sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())
        || top.stream().anyMatch(quad -> quad.getSprite() != sprite)) return null;
    return sprite;
  }

  boolean update(Minecraft mc, String material, int x, int z, boolean rebuild) {
    var level = mc.level;
    if (level == null || faces.isEmpty()) return false;
    var atlas = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
    var edge = atlas.apply(EDGE_SNOW);
    var full = atlas.apply(FULL_SNOW);
    boolean atlasChanged = snowSprite != edge || fullSprite != full;
    if (!rebuild && level.getGameTime() < nextRefresh && !atlasChanged)
      return false;
    nextRefresh = level.getGameTime() + 40;
    if (rebuild || atlasChanged) {
      TextureAtlasSprite selected;
      try {
        selected = resolveMaterial(mc, material);
      } catch (RuntimeException unsupportedModel) {
        selected = null;
      }
      if (materialBuffer != null) materialBuffer.close();
      materialBuffer = null;
      if (selected != null) {
        var builder = begin();
        for (var f : faces) {
          int color = f.color() == RoadMeshBuilder.surfaceColor(RoadSettings.Surface.ASPHALT)
              || f.color() == RoadMeshBuilder.surfaceColor(RoadSettings.Surface.CONCRETE)
              || f.color() == RoadMeshBuilder.surfaceColor(RoadSettings.Surface.DIRT)
              ? 0xffffffff : f.color();
          emit(builder, level, f, selected, color, .001, x, z);
        }
        materialBuffer = upload(builder);
      }
    }
    var known = new HashMap<BlockPos, Boolean>();
    java.util.function.Predicate<BlockPos> covered =
        pos -> known.computeIfAbsent(pos, p -> hasSnow(level, p));
    var snowy = new HashMap<BlockPos, Boolean>();
    for (var cell : cells) {
      var verge = verges.get(cell);
      boolean left = verge != null && covered.test(verge.left());
      boolean right = verge != null && covered.test(verge.right());
      if (left && right) snowy.put(cell, true);
      else if (covered.test(cell)
          || verge != null && ((left && verge.lateral() < -verge.halfWidth() + 1.2)
              || (right && verge.lateral() > verge.halfWidth() - 1.2)))
        snowy.put(cell, false);
    }
    var next = new ArrayList<Snow>();
    if (!snowy.isEmpty()) {
      for (var face : faces) {
        var solid = snowy.get(face.cell());
        if (solid != null) next.add(new Snow(face, solid));
      }
    }
    if (!atlasChanged && snow.equals(next)) return true;
    if (snowBuffer != null) snowBuffer.close();
    snowBuffer = null;
    snow = List.copyOf(next);
    snowSprite = edge;
    fullSprite = full;
    if (!snow.isEmpty()) {
      var builder = begin();
      for (var overlay : snow) emit(
          builder, level, overlay.face(), overlay.solid() ? full : edge, 0xffffffff, .038, x, z);
      snowBuffer = upload(builder);
    }
    return true;
  }

  private static boolean hasSnow(ClientLevel level, BlockPos position) {
    if (!level.hasChunkAt(position)) return false;
    for (var p : List.of(position, position.above(), position.below())) {
      var state = level.getBlockState(p);
      if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW))
        return true;
    }
    return false;
  }

  private static BufferBuilder begin() {
    return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
  }

  private static VertexBuffer upload(BufferBuilder builder) {
    var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
    buffer.bind();
    buffer.upload(builder.buildOrThrow());
    VertexBuffer.unbind();
    return buffer;
  }

  private static void emit(
      BufferBuilder builder, ClientLevel level, Face face, TextureAtlasSprite sprite,
      int color, double lift, int x, int z) {
    int light = LightTexture.pack(
        level.getBrightness(LightLayer.BLOCK, face.cell()),
        level.getBrightness(LightLayer.SKY, face.cell()));
    var vertices = face.tile().vertices();
    var n = face.normal();
    for (int i = 1; i + 1 < vertices.size(); i++) {
      for (var v : List.of(vertices.getFirst(), vertices.get(i), vertices.get(i + 1), vertices.get(i + 1))) {
        builder.addVertex((float) (v.x() - x), (float) (v.y() + lift), (float) (v.z() - z))
            .setColor(color)
            .setUv(sprite.getU(face.tile().u(v)), sprite.getV(face.tile().v(v)))
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light)
            .setNormal((float) n.x(), (float) n.y(), (float) n.z());
      }
    }
  }

  static RenderType renderType() {
    return BLOCK_SURFACE;
  }

  VertexBuffer material() {
    return materialBuffer;
  }

  VertexBuffer snow() {
    return snowBuffer;
  }

  @Override
  public void close() {
    if (materialBuffer != null) materialBuffer.close();
    if (snowBuffer != null) snowBuffer.close();
  }
}
