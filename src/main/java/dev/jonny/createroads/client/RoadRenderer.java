package dev.jonny.createroads.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.magnetic.MagneticDeckOverlap;
import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.module.DynamicSupports;
import dev.jonny.createroads.module.MagneticTruss;
import dev.jonny.createroads.module.TunnelProfile;
import dev.jonny.createroads.module.ModuleGeometryCache;
import net.minecraft.client.multiplayer.ClientLevel;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class RoadRenderer {
  // Standard NEW_ENTITY vertices let Iris supply its gbuffers program and framebuffer.
  // A private core shader bypasses that pipeline and can disappear during deferred rendering.
  private static final RenderType SURFACE =
      RenderType.entityCutoutNoCull(
          ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "textures/misc/road_atlas.png"),
          false);
  private static final RenderType CLEAN_SURFACE =
      RenderType.entityCutoutNoCull(
          ResourceLocation.fromNamespaceAndPath(
              CreateRoads.MOD_ID, "textures/misc/road_atlas_clean.png"),
          false);
  private static final RenderType FIXTURE_GLOW = RenderType.eyes(
      ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID,"textures/misc/road_atlas.png"));
  private static VertexFormat surfaceFormat;
  private static ShaderInstance vanillaShader;

  public static void setVanillaShader(ShaderInstance shader) {
    vanillaShader = shader;
  }

  static ShaderInstance terrainShader(ShaderInstance shader) {
    return shader.getVertexFormat() == DefaultVertexFormat.NEW_ENTITY && vanillaShader != null ? vanillaShader : shader;
  }

  /** Leave the enclosing terrain/shadow pass's target and texture units intact. */
  static final class RenderState implements AutoCloseable {
    final int framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    final int readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    final int vertexArray = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
    final int arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
    final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    final int[] textures = {
      RenderSystem.getShaderTexture(0),
      RenderSystem.getShaderTexture(1),
      RenderSystem.getShaderTexture(2)
    };
    final ShaderInstance shader = RenderSystem.getShader();
    final float[] color = RenderSystem.getShaderColor().clone();

    @Override
    public void close() {
      for (int i = 0; i < textures.length; i++) {
        RenderSystem.setShaderTexture(i, textures[i]);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
        GlStateManager._bindTexture(textures[i]);
      }
      GlStateManager._activeTexture(activeTexture);
      GlStateManager._glBindVertexArray(vertexArray);
      GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
      GlStateManager._glUseProgram(program);
      GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
      GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
      RenderSystem.setShader(() -> shader);
      RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
    }
  }

  /** Retain the enclosing shader pass's polygon-offset state. */
  private static final class ShadowBias implements AutoCloseable {
    private final boolean enabled = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
    private final float factor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
    private final float units = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);

    ShadowBias(float slopeBias, float depthBias) {
      RenderSystem.polygonOffset(factor + slopeBias, units + depthBias);
      RenderSystem.enablePolygonOffset();
    }

    @Override public void close() {
      RenderSystem.polygonOffset(factor,units);
      if (!enabled) RenderSystem.disablePolygonOffset();
    }
  }

  private static double textureCoordinate(RoadMeshBuilder.Quad q, V3 p, boolean u) {
    var n = q.normal();
    if (Math.abs(n.y()) >= Math.abs(n.x()) && Math.abs(n.y()) >= Math.abs(n.z()))
      return u ? p.x() : p.z();
    if (Math.abs(n.x()) > Math.abs(n.z())) return u ? p.z() : p.y();
    return u ? p.x() : p.y();
  }

  private static float textureAxis(RoadMeshBuilder.Quad q, V3 p, boolean u) {
    double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
    for (var v : new V3[] {q.a(), q.b(), q.c(), q.d()}) {
      double coordinate = textureCoordinate(q, v, u);
      min = Math.min(min, coordinate);
      max = Math.max(max, coordinate);
    }
    double coordinate = textureCoordinate(q, p, u);
    return (float)
        Math.clamp(
            max - min > 1 ? (coordinate - min) / (max - min) : coordinate - Math.floor(min),
            0,
            .9999);
  }

  private static float atlasU(RoadMeshBuilder.Quad q, V3 p, int corner) {
    if (q.texture() == 0) return (corner >= 2 ? .249f : .001f);
    return (q.texture() + textureAxis(q, p, true)) / 4;
  }

  private static float atlasV(RoadMeshBuilder.Quad q, V3 p, int corner) {
    if (q.texture() == 0) return corner == 1 || corner == 2 ? .999f : .001f;
    return textureAxis(q, p, false);
  }

  private static final class GPU implements AutoCloseable {
    final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
    final AABB bounds;
    final int x, z;
    final List<RoadMeshBuilder.Quad> quads;
    int[] lights;
    long nextLightCheck;
    final boolean emissive;
    final String wallTexture;
    final Map<V3,List<V3>> tunnelNormals;
    net.minecraft.client.renderer.texture.TextureAtlasSprite wallSprite;
    SplineSurfaceLayers splineLayers;
    String layerMaterial = "";

    GPU(RoadMeshBuilder.Section section) {
      this(section, false,"");
    }

    GPU(RoadMeshBuilder.Section section, boolean emissive,String wallTexture) {
      this(section,emissive,wallTexture,false);
    }

    GPU(RoadMeshBuilder.Section section, boolean emissive,String wallTexture,boolean smoothArch) {
      this.wallTexture=wallTexture;
      this.emissive = emissive;
      x = (int) section.originX();
      z = (int) section.originZ();
      quads = section.quads();
      tunnelNormals = smoothArch ? TunnelTexture.normals(quads) : Map.of();
      bounds =
          new AABB(
              section.min().x(),
              section.min().y(),
              section.min().z(),
              section.max().x(),
              section.max().y(),
              section.max().z());
      refreshLight();
    }

    void refreshLight() {
      var level = Minecraft.getInstance().level;
      if (level == null) return;
      nextLightCheck = level.getGameTime() + 20;
      int[] sampled = new int[quads.size() * 4];
      Map<BlockPos, Integer> cells = new HashMap<>();
      int i = 0;
      for (var q : quads) {
        V3 lightOffset = wallTexture.isEmpty() ? new V3(0, .05, 0) : q.normal().mul(.18);
        for (V3 v : List.of(q.a(), q.b(), q.c(), q.d())) {
          V3 outside = v.add(lightOffset);
          BlockPos pos = BlockPos.containing(outside.x(), outside.y(), outside.z());
          sampled[i++] =
              emissive
                  ? LightTexture.FULL_BRIGHT
                  : cells.computeIfAbsent(
                      pos,
                      p -> wallTexture.isEmpty()
                          ? net.minecraft.client.renderer.LevelRenderer.getLightColor(level,p)
                          : tunnelLight(level,p));
        }
      }
      var sprite=wallTexture.isEmpty()?null:TunnelTexture.sprite(wallTexture);
      if (Arrays.equals(lights, sampled)&&sprite==wallSprite) return;
      wallSprite=sprite;
      lights = sampled;
      BufferBuilder b =
          Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
      i = 0;
      for (var q : quads) {
        if (wallSprite!=null) {
          TunnelTexture.emit(b,q,wallSprite,x,z,sampled,i,tunnelNormals);
          i+=4;
          continue;
        }
        V3 normal = q.normal();
        int corner = 0;
        for (V3 v : List.of(q.a(), q.b(), q.c(), q.d())) {
          b.addVertex((float) (v.x() - x), (float) v.y(), (float) (v.z() - z))
              .setColor(q.color())
              .setUv(atlasU(q, v, corner), atlasV(q, v, corner))
              .setOverlay(OverlayTexture.NO_OVERLAY)
              .setLight(sampled[i++])
              .setNormal((float) normal.x(), (float) normal.y(), (float) normal.z());
          corner++;
        }
      }
      buffer.bind();
      var built=b.build();
      if(built!=null)buffer.upload(built);
      VertexBuffer.unbind();
    }

    private static int tunnelLight(net.minecraft.client.multiplayer.ClientLevel level,BlockPos pos) {
      int block=level.getBrightness(LightLayer.BLOCK,pos);
      int sky=level.getBrightness(LightLayer.SKY,pos);
      for(var direction:net.minecraft.core.Direction.values()) {
        var adjacent=pos.relative(direction);
        if(!level.getBlockState(adjacent).isCollisionShapeFullBlock(level,adjacent))
          block=Math.max(block,level.getBrightness(LightLayer.BLOCK,adjacent)-1);
      }
      return LightTexture.pack(block,sky);
    }

    public void close() {
      if (splineLayers != null) splineLayers.close();
      buffer.close();
    }
  }

  private record Mesh(List<List<GPU>> lod) implements AutoCloseable {
    public void close() {
      lod.forEach(list -> list.forEach(GPU::close));
    }
  }

  private static final Map<UUID, Mesh> CACHE = new HashMap<>();
  private static final Map<UUID, List<List<RoadMeshBuilder.Section>>> CPU_DATA = new HashMap<>();
  private static final Map<UUID, PendingMesh> PENDING = new LinkedHashMap<>();
  private static Publication publication;
  public static long completedPublications;

  /** A join's old roads and patch remain one scene until every replacement is uploaded. */
  private static final class Publication implements AutoCloseable {
    final Map<UUID, java.util.function.Supplier<List<List<RoadMeshBuilder.Section>>>> builders =
        new LinkedHashMap<>();
    final Map<UUID, Mesh> meshes = new HashMap<>();
    final Map<UUID, List<List<RoadMeshBuilder.Section>>> data = new HashMap<>();
    final Set<UUID> retainedPatches = new HashSet<>();
    boolean failed;

    public void close() {
      meshes.values().forEach(Mesh::close);
      for (UUID id : builders.keySet()) {
        var pending = PENDING.remove(id);
        if (pending != null) pending.close();
      }
    }
  }

  public static boolean updating() {
    return publication != null;
  }

  public static void geometryUpdate(GeometryState.Ready ready, RoadGeometryCache previous) {
    var old = previous.patches();
    var next = ready.geometry().patches();
    boolean changed = old.size() != next.size();
    if (!changed)
      for (int i = 0; i < old.size(); i++)
        if (!old.get(i).sameBoundary(next.get(i))) {
          changed = true;
          break;
        }
    if (publication == null
        && (!changed
            || ready.affected().stream()
                .noneMatch(id -> CACHE.containsKey(id) || CACHE.containsKey(paintId(id))))) return;
    var update = new Publication();
    var ids = new HashSet<>(ready.affected());
    if (publication != null) {
      ids.addAll(publication.builders.keySet());
      update.retainedPatches.addAll(publication.retainedPatches);
      publication.close();
    }
    for (var patch : old)
      if (ids.contains(patch.id()) && CACHE.containsKey(patch.id()))
        update.retainedPatches.add(patch.id());
    for (var road : ready.input().roads().values()) {
      if (!ids.contains(road.id()) && !ids.contains(paintId(road.id()))) continue;
      var patches = ready.geometry().forRoad(road.id());
      update.builders.put(road.id(), () -> prepareMesh(road, patches));
      update.builders.put(
          paintId(road.id()), () -> List.of(viewSections(RoadMeshBuilder.paintLayer(road, patches), .5)));
    }
    for (var patch : next)
      if (ids.contains(patch.id()) || update.retainedPatches.contains(patch.id()))
        update.builders.put(patch.id(), () -> List.of(viewSections(patch.sections(), .5)));
    publication = update;
    for (UUID id : update.builders.keySet()) invalidate(id);
  }

  private static void advancePublication() {
    var update = publication;
    if (update == null) return;
    if (update.failed) return;
    // Publish only at a frame boundary, never halfway through drawing the road/patch loops.
    if (update.meshes.keySet().containsAll(update.builders.keySet())) {
      publication = null;
      for (UUID id : update.retainedPatches) if (!update.builders.containsKey(id)) remove(id);
      update.meshes.forEach(
          (id, mesh) -> {
            var previous = CACHE.put(id, mesh);
            if (previous != null) previous.close();
            CPU_DATA.put(id, update.data.get(id));
            DIRTY.remove(id);
          });
      completedPublications++;
      return;
    }
    update.builders.forEach((id, builder) -> obtain(id, builder));
  }

  private static final Set<UUID> DIRTY = new HashSet<>();
  private static final Map<UUID, AABB> ROAD_BOUNDS = new HashMap<>();
  private static long magneticRevision = -1;
  private static long mixedRoadRevision = -1;
  private static ClientLevel magneticLevel;
  private static Map<UUID, MagneticTrack> magneticTracks = Map.of();
  private static Map<UUID, MagneticApproach> magneticApproaches = Map.of();
  private record SupportMesh(net.minecraft.world.level.Level level,
      ModuleGeometryCache.Entry entry,
      DynamicSupports.Path path,long tick,
      List<MagneticTruss.Mount> mounts) {}
  private static final Map<UUID,SupportMesh> SUPPORTS = new HashMap<>();
  private static long supportSurveyTick = Long.MIN_VALUE;
  private static int supportSurveys;

  private static Mesh supportMesh(net.minecraft.world.level.Level level,
      ModuleGeometryCache.Entry entry) {
    var previous = SUPPORTS.get(entry.module().id());
    boolean same = previous != null && previous.entry == entry && previous.level == level;
    long tick = level.getGameTime();
    if (supportSurveyTick != tick) {
      supportSurveyTick = tick;
      supportSurveys = 2;
    }
    if (!same || tick < previous.tick || tick - previous.tick >= 40) {
      if (supportSurveys == 0) return same ? CACHE.get(entry.module().id()) : null;
      supportSurveys--;
      double thickness = ClientRoads.MODULES.values().stream().filter(m -> m.type().equals("overpass")
          && m.roads().contains(entry.road().id())).mapToDouble(m -> m.deckThickness()+.08)
          .findFirst().orElse(.0625);
      var path = same && previous.path.thickness() == thickness ? previous.path
          : DynamicSupports.conventional(entry.road(),entry.patches(),thickness);
      var mounts = DynamicSupports.surveyConventional(path,entry.module(),
          MagneticTruss.roadTerrain(level,entry.road().id()));
      if (!same || previous.path != path || !mounts.equals(previous.mounts)) invalidate(entry.module().id());
      previous = new SupportMesh(level,entry,path,tick,mounts);
      SUPPORTS.put(entry.module().id(),previous);
    }
    var ready = previous;
    return obtain(entry.module().id(),() -> List.of(
        structureSections(DynamicSupports.conventionalSections(ready.path,entry.module(),ready.mounts))),
        false,false);
  }

  private static MagneticDeckOverlap deckOverlap = MagneticDeckOverlap.EMPTY;

  private static final GeometryWorkBudget BUDGET = new GeometryWorkBudget(2048, 2_000_000);
  private static long frameNumber;
  private static int relightRemaining = 2;
  private static int layerRefreshRemaining = 2;
  private static final LatestGeometry<List<RoadMeshBuilder.Section>> PREVIEW_WORK =
      new LatestGeometry<>(GeometryWorkers.PREVIEW);

  @SubscribeEvent
  public static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
    BUDGET.begin(++frameNumber);
    relightRemaining = 2;
    layerRefreshRemaining = 2;
  }

  private static void refreshMagneticOverlap(ClientLevel level) {
    long revision = MagneticNetwork.clientRevision(level);
    if (magneticLevel == level && magneticRevision == revision && mixedRoadRevision == ClientRoads.visibleRevision) return;
    magneticLevel = level;
    magneticRevision = revision;
    mixedRoadRevision = ClientRoads.visibleRevision;
    var current = new LinkedHashMap<UUID, MagneticTrack>();
    var approaches = new HashMap<UUID, MagneticApproach>();
    for (var track : MagneticNetwork.tracks(level)) current.put(track.id, track);
    var affected = new ArrayList<AABB>();
    magneticTracks.forEach((id, old) -> {
      if (current.get(id) != old) affected.add(old.bounds);
    });
    current.forEach((id, track) -> {
      var approach = MagneticRenderer.approach(track);
      approaches.put(id,approach);
      if (magneticTracks.get(id) != track || !approach.equals(magneticApproaches.get(id))) affected.add(track.bounds);
    });
    magneticTracks = current;
    magneticApproaches = approaches;
    if (affected.isEmpty()) return;
    deckOverlap = current.isEmpty() ? MagneticDeckOverlap.EMPTY
        : new MagneticDeckOverlap(current.values(), track -> MagneticNetwork.exits(level, track),
            track -> approaches.get(track.id));
    for (var road : ClientRoads.VISIBLE_ROADS.values()) {
      if (affected.stream().noneMatch(bounds -> bounds.intersects(roadBounds(road)))) continue;
      invalidateDeck(road.id());
      invalidateDeck(paintId(road.id()));
    }
    for (var patch : ClientRoads.GEOMETRY.patches()) {
      boolean overlaps = patch.sections().stream().anyMatch(section -> {
        var a = section.min();
        var b = section.max();
        var box = new AABB(a.x(), a.y(), a.z(), b.x(), b.y(), b.z());
        return affected.stream().anyMatch(bounds -> bounds.intersects(box));
      });
      if (overlaps) invalidateDeck(patch.id());
    }
  }

  private static void invalidateDeck(UUID id) {
    if (publication != null) {
      var staged = publication.meshes.remove(id);
      if (staged != null) staged.close();
      publication.data.remove(id);
    }
    invalidate(id);
  }

  private static final class PendingMesh implements AutoCloseable {
    final LatestGeometry<List<List<RoadMeshBuilder.Section>>> work =
        new LatestGeometry<>(GeometryWorkers.MESH);
    List<List<RoadMeshBuilder.Section>> data;
    final List<List<GPU>> gpu = new ArrayList<>();
    int level, section;

    PendingMesh(
        List<List<RoadMeshBuilder.Section>> data,
        java.util.function.Supplier<List<List<RoadMeshBuilder.Section>>> builder,
        MagneticDeckOverlap overlap) {
      this.data = data;
      if (data == null) work.request(() -> overlap.clipLevels(builder.get()));
    }

    @Override
    public void close() {
      work.clear();
      gpu.forEach(v -> v.forEach(GPU::close));
    }
  }

  private static Mesh obtain(
      UUID id, java.util.function.Supplier<List<List<RoadMeshBuilder.Section>>> builder) {
    return obtain(id, builder, false, true);
  }

  private static Mesh obtain(
      UUID id,
      java.util.function.Supplier<List<List<RoadMeshBuilder.Section>>> builder,
      boolean emissive, boolean clipOverlap) {
    return obtain(id,builder,emissive,clipOverlap,"");
  }

  private static Mesh obtain(UUID id,java.util.function.Supplier<List<List<RoadMeshBuilder.Section>>> builder,
      boolean emissive,boolean clipOverlap,String wallTexture){
    return obtain(id,builder,emissive,clipOverlap,wallTexture,false);
  }

  private static Mesh obtain(UUID id,java.util.function.Supplier<List<List<RoadMeshBuilder.Section>>> builder,
      boolean emissive,boolean clipOverlap,String wallTexture,boolean smoothArch){
    Mesh previous = CACHE.get(id);
    if (publication != null && publication.failed && publication.builders.containsKey(id))
      return previous;
    if (publication != null && publication.meshes.containsKey(id)) return previous;
    if (previous != null && !DIRTY.contains(id)) return previous;
    PendingMesh pending =
        PENDING.computeIfAbsent(id, k -> new PendingMesh(CPU_DATA.get(id), builder,
            clipOverlap ? deckOverlap : MagneticDeckOverlap.EMPTY));
    try {
      if (pending.data == null) pending.data = pending.work.poll();
      if (pending.data == null) return previous;
      while (pending.level < pending.data.size()) {
        if (pending.gpu.size() <= pending.level) pending.gpu.add(new ArrayList<>());
        var sections = pending.data.get(pending.level);
        if (pending.section >= sections.size()) {
          pending.level++;
          pending.section = 0;
          continue;
        }
        var section = sections.get(pending.section);
        if (!BUDGET.allows(section.quads().size())) return previous;
        long started = System.nanoTime();
        pending.gpu.get(pending.level).add(new GPU(section, emissive,wallTexture,smoothArch));
        BUDGET.record(section.quads().size(), System.nanoTime() - started);
        pending.section++;
      }
      var ready = new Mesh(pending.gpu.stream().map(List::copyOf).toList());
      if (publication != null && publication.builders.containsKey(id)) {
        publication.meshes.put(id, ready);
        publication.data.put(id, pending.data);
        PENDING.remove(id);
        return previous;
      }
      CPU_DATA.put(id, pending.data);
      PENDING.remove(id);
      DIRTY.remove(id);
      CACHE.put(id, ready);
      if (previous != null) previous.close();
      return ready;
    } catch (RuntimeException failure) {
      if (publication != null && publication.builders.containsKey(id)) {
        publication.failed = true;
        RoadController.status =
            "Connected road buffers failed; previous scene retained. Retry the edit.";
      }
      pending.close();
      PENDING.remove(id);
      DIRTY.remove(id);
      CreateRoads.LOGGER.error("Road buffer preparation failed", failure);
      return previous;
    }
  }

  private static AABB roadBounds(RoadSpline road) {
    return ROAD_BOUNDS.computeIfAbsent(
        road.id(),
        id -> {
          List<V3> points = new ArrayList<>();
          road.points().forEach(p -> points.add(p.position()));
          for (int i = 0; i < road.segments(); i++) {
            points.add(road.handle(i, false));
            points.add(road.handle(i, true));
          }
          double pad = road.settings().maxWidth() / 2 + 1;
          return new AABB(
              points.stream().mapToDouble(V3::x).min().orElse(0) - pad,
              points.stream().mapToDouble(V3::y).min().orElse(0) - pad,
              points.stream().mapToDouble(V3::z).min().orElse(0) - pad,
              points.stream().mapToDouble(V3::x).max().orElse(0) + pad,
              points.stream().mapToDouble(V3::y).max().orElse(0) + pad + 12,
              points.stream().mapToDouble(V3::z).max().orElse(0) + pad);
        });
  }

  private static void relight(GPU section) {
    var level = Minecraft.getInstance().level;
    if (level == null
        || section.emissive
        || relightRemaining <= 0
        || level.getGameTime() < section.nextLightCheck
        || !BUDGET.allows(section.quads.size())) return;
    long started = System.nanoTime();
    section.refreshLight();
    BUDGET.record(section.quads.size(), System.nanoTime() - started);
    relightRemaining--;
  }

  private static List<RoadMeshBuilder.Section> previewSections = List.of();

  private record LaneGuide(List<V3> points, List<V3> handles) {}

  private record Guide(RoadSpline road, List<RoadSpline.Sample> samples, List<LaneGuide> lanes) {}

  private static final Map<UUID, Guide> GUIDES = new HashMap<>();

  public static void clear() {
    if (publication != null) publication.close();
    publication = null;
    CACHE.values().forEach(Mesh::close);
    CACHE.clear();
    surfaceFormat = null;
    GUIDES.clear();
    HIGHLIGHTS.clear();
    PENDING.values().forEach(PendingMesh::close);
    PENDING.clear();
    CPU_DATA.clear();
    DIRTY.clear();
    ROAD_BOUNDS.clear();
    SUPPORTS.clear();
    FIXTURE_VIEWS.clear();
    supportSurveyTick = Long.MIN_VALUE;
    magneticLevel = null;
    magneticRevision = -1;
    mixedRoadRevision = -1;
    magneticTracks = Map.of();
    magneticApproaches = Map.of();
    deckOverlap = MagneticDeckOverlap.EMPTY;
    PREVIEW_WORK.clear();
    previewSections = List.of();
  }

  public static UUID paintId(UUID id) {
    return dev.jonny.createroads.module.RoadModule.identity(id, "paint-layer");
  }

  public static void invalidate(UUID id) {
    SUPPORTS.remove(id);
    FIXTURE_VIEWS.remove(id);
    GUIDES.remove(id);
    ROAD_BOUNDS.remove(id);
    CPU_DATA.remove(id);
    DIRTY.add(id);
    var pending = PENDING.remove(id);
    if (pending != null) pending.close();
  }

  public static void remove(UUID id) {
    if (publication != null && publication.retainedPatches.contains(id)) return;
    invalidate(id);
    DIRTY.remove(id);
    var mesh = CACHE.remove(id);
    if (mesh != null) mesh.close();
  }

  public static void previewChanged() {
    var road = RoadController.preview;
    if (road == null) {
      PREVIEW_WORK.clear();
      previewSections = List.of();
    } else {
      var modules =
          dev.jonny.createroads.module.RoadAttachments.remap(
              AnchorController.enabled ? List.of() : RoadController.attachmentTemplates(),
              road.id());
      PREVIEW_WORK.request(
          () -> {
            var out = new ArrayList<RoadMeshBuilder.Quad>();
            for (var section : RoadMeshBuilder.build(road, .75)) out.addAll(section.quads());
            for (var module : modules) {
              var mesh =
                  dev.jonny.createroads.module.ModuleMeshBuilder.build(
                      module, road, List.of(), modules, Map.of(road.id(), road));
              out.addAll(mesh.quads());
              out.addAll(mesh.emissive());
            }
            return viewSections(RoadMeshBuilder.sections(out),.5);
          });
    }
  }

  private static List<List<RoadMeshBuilder.Section>> prepareMesh(
      RoadSpline road, List<JunctionMeshBuilder.Patch> patches) {
    List<List<RoadMeshBuilder.Section>> lod = new ArrayList<>();
    for (double spacing : patches.isEmpty() ? new double[] {.5, 1.5, 4} : new double[] {.5})
      lod.add(viewSections(RoadMeshBuilder.surface(road, spacing, patches), spacing < 1 ? .5 : 1));
    return List.copyOf(lod);
  }

  private record FixtureView(ModuleGeometryCache.Entry entry,
      java.util.concurrent.CompletableFuture<List<RoadMeshBuilder.Section>> result) {}
  private static final Map<UUID,FixtureView> FIXTURE_VIEWS=new HashMap<>();

  private static List<RoadMeshBuilder.Section> fixtureSections(ModuleGeometryCache.Entry entry) {
    var source=entry.emissiveSections();
    if(source.isEmpty() || !com.sanctuary.roads.client.RoadClientSettings.enabled("road_voxel")) return source;
    var current=FIXTURE_VIEWS.get(entry.module().id());
    if(current==null || current.entry()!=entry) {
      try {
        current=new FixtureView(entry,java.util.concurrent.CompletableFuture.supplyAsync(
            ()->dev.jonny.createroads.voxel.VoxelMesher.details(source,.0625,.25),GeometryWorkers.MESH));
        FIXTURE_VIEWS.put(entry.module().id(),current);
      } catch(java.util.concurrent.RejectedExecutionException full) { return source; }
    }
    return current.result().isCompletedExceptionally()?source:current.result().getNow(source);
  }

  static List<RoadMeshBuilder.Section> structureSections(List<RoadMeshBuilder.Section> source) {
    if (!com.sanctuary.roads.client.RoadClientSettings.enabled("road_voxel")) return source;
    try {
      return dev.jonny.createroads.voxel.VoxelMesher.structures(source,.25);
    } catch (IllegalArgumentException exceedsBudget) {
      try {
        return dev.jonny.createroads.voxel.VoxelMesher.structures(source,.5);
      } catch (IllegalArgumentException stillTooLarge) {
        return source;
      }
    }
  }

  private static List<RoadMeshBuilder.Section> viewSections(List<RoadMeshBuilder.Section> source, double detail) {
    if (!com.sanctuary.roads.client.RoadClientSettings.enabled("road_voxel")) return source;
    try {
      return dev.jonny.createroads.voxel.VoxelMesher.convert(source, detail);
    } catch (IllegalArgumentException exceedsBudget) {
      return source;
    }
  }

  private static GPU uploadSection(RoadMeshBuilder.Section section) {
    return new GPU(section);
  }

  @SubscribeEvent
  public static void render(RenderLevelStageEvent event) {
    var mc = Minecraft.getInstance();
    if (mc.level == null || vanillaShader == null) return;
    if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
      if(!com.sanctuary.roads.client.IrisShader.shadowPass()) drawFixtureGlow(event);
      return;
    }
    // Draw editing overlays after cutout grass and transparent terrain, which otherwise
    // overwrite previews that deliberately do not write the scene's depth buffer.
    if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
      if ((RoadController.holding()
              || FourTools.wand()
              || FourTools.axe()
              || PavementRoller.holding())
          && !mc.options.hideGui) {
        try (var state = new RenderState()) {
          RenderSystem.disableCull();
          RenderSystem.enableDepthTest();
          RenderSystem.setShader(GameRenderer::getPositionColorShader);
          RenderSystem.setShaderColor(1, 1, 1, 1);
          drawGuides(event);
          RenderSystem.enableCull();
        }
      }
      if (EditorPreview.editing() && !mc.options.hideGui && EditorPreview.preview != null) {
        try (var state = new RenderState()) {
          RenderSystem.disableCull();
          RenderSystem.enableDepthTest();
          RenderSystem.enableBlend();
          RenderSystem.defaultBlendFunc();
          RenderSystem.setShader(GameRenderer::getPositionColorShader);
          RenderSystem.setShaderColor(
              1,
              1,
              1,
              mc.screen instanceof PaintWorkbenchScreen || PavementRoller.ranging() ? 1 : .8f);
          var camera = event.getCamera().getPosition();
          var model =
              new Matrix4f(event.getModelViewMatrix())
                  .translate((float) -camera.x, (float) -camera.y, (float) -camera.z);
          var builder =
              Tesselator.getInstance()
                  .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
          for (var q : EditorPreview.previewQuads)
            for (V3 v : List.of(q.a(), q.b(), q.c(), q.d()))
              builder
                  .addVertex((float) v.x(), (float) (v.y() + .02), (float) v.z())
                  .setColor(q.color());
          if (!EditorPreview.previewQuads.isEmpty()) draw(builder, model, event);
        }
      }
      return;
    }
    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) return;
    ClientRoads.refreshGeometry();
    if (ClientRoads.VISIBLE_ROADS.isEmpty()) return;
    refreshMagneticOverlap(mc.level);
    boolean shadowPass = com.sanctuary.roads.client.IrisShader.shadowPass();
    var camera = event.getCamera().getPosition();
    var layers = new ArrayList<LayerDraw>();
    var paths = new HashMap<RoadSpline, RoadPath>();
    var surface =
        dev.jonny.createroads.hybrid.client.HybridSettings.cleanAsphalt ? CLEAN_SURFACE : SURFACE;
    try (var state = new RenderState()) {
      surface.setupRenderState();
      ShaderInstance shader = RenderSystem.getShader();
      if (shader == null) {
        surface.clearRenderState();
        return;
      }
      // Iris extends NEW_ENTITY while a pack is active. Only the vertex layout owns the
      // cache: shadow/main passes use different programs with the SAME layout. Clearing
      // for every program change would exhaust the upload budget on the first two roads.
      // Resolve the current shader afresh on every draw; never retain a reloaded program.
      VertexFormat format = shader.getVertexFormat();
      if (surfaceFormat != format) {
        if (publication != null) publication.close();
        publication = null;
        CACHE.values().forEach(Mesh::close);
        CACHE.clear();
        PENDING.values().forEach(PendingMesh::close);
        PENDING.clear();
        surfaceFormat = format;
      }
      // Vanilla entity fog measures raw Position, assuming camera-relative vertices.
      // Our static sections use local origins instead. The vanilla-only program computes
      // fog after ModelViewMat; Iris's extended format uses the pack's native program,
      // including its framebuffer, normals, shadow passes and deferred lighting.
      shader = terrainShader(shader);
      ShaderInstance terrain = shader;
      RenderSystem.setShader(() -> terrain);
      RenderSystem.setShaderColor(1, 1, 1, 1);
      advancePublication();
      ShadowBias pavementBias = shadowPass ? new ShadowBias(1, 1) : null;
      try {
        double range =
            Math.min(
                dev.jonny.createroads.hybrid.client.HybridSettings.distance,
                mc.options.getEffectiveRenderDistance() * 16d + 16);
        for (RoadSpline road : ClientRoads.VISIBLE_ROADS.values()) {
          if (CACHE.get(road.id()) == null
              && roadBounds(road).distanceToSqr(camera) > (range + 160) * (range + 160)) continue;
          var patches = ClientRoads.GEOMETRY.forRoad(road.id());
          for (int layer = 0; layer < (shadowPass ? 1 : 2); layer++) {
            if (layer == 1 && road.id().equals(EditorPreview.hiddenPaintRoad)) continue;
            Mesh mesh =
                layer == 0
                    ? obtain(road.id(), () -> prepareMesh(road, patches))
                    : obtain(
                        paintId(road.id()),
                        () -> List.of(viewSections(RoadMeshBuilder.paintLayer(road, patches), .5)));
            if (mesh == null) continue;
            double distance = Double.MAX_VALUE;
            for (GPU s : mesh.lod.getFirst())
              distance = Math.min(distance, Math.sqrt(s.bounds.distanceToSqr(camera)));
            if (distance > range) continue;
            int index =
                dev.jonny.createroads.hybrid.client.HybridSettings.lod
                    ? Math.min(mesh.lod.size() - 1, distance > 160 ? 2 : distance > 64 ? 1 : 0)
                    : 0;
            for (GPU section : mesh.lod.get(index)) {
              if (com.sanctuary.roads.client.RoadClientSettings.enabled("road_culling")
                  && !event.getFrustum().isVisible(section.bounds)
                  || section.bounds.distanceToSqr(camera) > range * range) continue;
              Matrix4f model =
                  new Matrix4f(event.getModelViewMatrix())
                      .translate(
                          (float) (section.x - camera.x),
                          (float) -camera.y,
                          (float) (section.z - camera.z));
              relight(section);
              section.buffer.bind();
              section.buffer.drawWithShader(model, event.getProjectionMatrix(), shader);
              if (!shadowPass && layer == 0 && road.settings().surface().asphalt()) {
                prepareLayers(section, road, paths, road.paint().asphaltMaterial(), mc, layers);
              }
            }
          }
        }
        var junctionMeshes = new LinkedHashMap<UUID, Mesh>();
        var junctionMaterials = new HashMap<UUID, String>();
        if (publication != null)
          for (UUID id : publication.retainedPatches)
            if (CACHE.containsKey(id)) junctionMeshes.put(id, CACHE.get(id));
        for (var patch : ClientRoads.GEOMETRY.patches()) {
          if (CACHE.get(patch.id()) == null
              && patch.origin().distance(new V3(camera.x, camera.y, camera.z)) > range + 128)
            continue;
          Mesh mesh = obtain(patch.id(), () -> List.of(viewSections(patch.sections(), .5)));
          if (mesh != null) {
            junctionMeshes.put(patch.id(), mesh);
            var materials = patch.roads().stream()
                .map(ClientRoads.VISIBLE_ROADS::get)
                .filter(Objects::nonNull)
                .map(road -> road.settings().surface().asphalt()
                    ? road.paint().asphaltMaterial() : "")
                .distinct().toList();
            if (materials.size() == 1) junctionMaterials.put(patch.id(), materials.getFirst());
          }
        }
        for (var junction : junctionMeshes.entrySet()) {
          Mesh mesh = junction.getValue();
          if (mesh == null) continue;
          for (GPU section : mesh.lod.getFirst()) {
            if (com.sanctuary.roads.client.RoadClientSettings.enabled("road_culling")
                  && !event.getFrustum().isVisible(section.bounds)
                || section.bounds.distanceToSqr(camera) > range * range) continue;
            Matrix4f model =
                new Matrix4f(event.getModelViewMatrix())
                    .translate(
                        (float) (section.x - camera.x),
                        (float) -camera.y,
                        (float) (section.z - camera.z));
            relight(section);
            section.buffer.bind();
            section.buffer.drawWithShader(model, event.getProjectionMatrix(), shader);
            if (!shadowPass) prepareLayers(section, null, paths,
                junctionMaterials.getOrDefault(junction.getKey(), ""), mc, layers);
          }
        }
        if (pavementBias != null) {
          pavementBias.close();
          pavementBias = null;
        }
        int pavementAtlas=RenderSystem.getShaderTexture(0);
        // Posts, rails and tunnel shells can cast into the visible scene from outside
        // the camera frustum. Use the same bounded caster range as magnetic roads.
        double attachmentRange = shadowPass ? Math.max(range * 2, 256) : range;
        double attachmentRangeSq = attachmentRange * attachmentRange;
        // A smaller offset than the road surface uses keeps thin rails and posts
        // from shadowing themselves without pushing their shadows off the ground.
        try (var attachmentBias = shadowPass ? new ShadowBias(.45f, .75f) : null) {
          for (var entry : ClientRoads.MODULE_GEOMETRY.entries()) {
            if (entry.module().attachment()
                && (entry.road().id().equals(EditorPreview.hiddenAttachmentRoad)
                    || EditorPreview.hiddenAttachmentRoads.contains(entry.road().id()))) continue;
            if (entry.module().decorative()
                && entry.road().id().equals(EditorPreview.hiddenDecorationRoad)) continue;
            UUID id = entry.module().id();
            if (CACHE.get(id) == null
                && roadBounds(entry.road()).distanceToSqr(camera)
                    > (attachmentRange + 160) * (attachmentRange + 160))
              continue;
            boolean structural = entry.module().type().equals(MagneticTruss.TYPE);
            if (structural && DynamicSupports.range(entry.module()) == 0) continue;
            var sections = entry.sections();
            if (!structural && sections.isEmpty()) continue;
            String texture=TunnelProfile.modern(entry.module())?TunnelProfile.texture(entry.module()):"";
            Mesh mesh = structural ? supportMesh(mc.level,entry)
                : obtain(id, () -> List.of(structureSections(sections)), false, false,texture,
                    entry.module().type().equals("tunnel")
                        &&entry.module().style()==dev.jonny.createroads.module.RoadModule.TunnelStyle.STANDARD_TUNNEL);
            if (mesh == null) continue;
            if(texture.isEmpty())RenderSystem.setShaderTexture(0,pavementAtlas);
            else RenderSystem.setShaderTexture(0,net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
            for (var section : mesh.lod.getFirst()) {
              if (section.bounds.distanceToSqr(camera) > attachmentRangeSq
                  || !shadowPass && !event.getFrustum().isVisible(section.bounds)) continue;
              Matrix4f model =
                  new Matrix4f(event.getModelViewMatrix())
                      .translate(
                          (float) (section.x - camera.x),
                          (float) -camera.y,
                          (float) (section.z - camera.z));
              if (!shadowPass) relight(section);
              section.buffer.bind();
              section.buffer.drawWithShader(model, event.getProjectionMatrix(), shader);
            }
          }
        }
      } finally {
        if (pavementBias != null) pavementBias.close();
        VertexBuffer.unbind();
        surface.clearRenderState();
        RenderSystem.setShaderColor(1, 1, 1, 1);
      }
    }
    drawSplineLayers(event, layers);
  }

  private static void drawFixtureGlow(RenderLevelStageEvent event) {
    var camera=event.getCamera().getPosition();
    var mc=Minecraft.getInstance();
    boolean streetlightsOn = dev.jonny.createroads.module.StreetlightSchedule.illuminated(mc.level);
    double range=mc.options.getEffectiveRenderDistance()*16.0+16;
    try(var state=new RenderState()) {
      FIXTURE_GLOW.setupRenderState();
      try {
        var shader=RenderSystem.getShader();
        if(shader==null)return;
        var builder=Tesselator.getInstance().begin(FIXTURE_GLOW.mode(),shader.getVertexFormat());
        for(var entry:ClientRoads.MODULE_GEOMETRY.entries()) {
          if (entry.module().type().equals("street_light")) {
            boolean lit=switch(entry.module().lightMode()){
              case "ALWAYS" -> true;
              case "RACE_SKY" -> dev.jonny.createroads.module.StreetlightSchedule.illuminatedAt(
                  dev.jonny.createroads.race.RaceClient.daylight(mc.level.getDayTime()));
              default -> streetlightsOn;
            };
            if (!lit) continue;
          }
          var road=entry.road().id();
          if(road.equals(EditorPreview.hiddenAttachmentRoad)||EditorPreview.hiddenAttachmentRoads.contains(road)
              ||roadBounds(entry.road()).distanceToSqr(camera)>(range+160)*(range+160))continue;
          for(var section:fixtureSections(entry)) {
            var min=section.min();
            var max=section.max();
            var bounds=new AABB(min.x(),min.y(),min.z(),max.x(),max.y(),max.z());
            if(bounds.distanceToSqr(camera)>range*range||!event.getFrustum().isVisible(bounds))continue;
            for(var q:section.quads()) {
              var n=q.normal();
              int corner=0;
              for(var v:List.of(q.a(),q.b(),q.c(),q.d())) {
                builder.addVertex((float)(v.x()-camera.x),(float)(v.y()-camera.y),(float)(v.z()-camera.z))
                    .setColor(q.color()).setUv(atlasU(q,v,corner),atlasV(q,v,corner))
                    .setLight(LightTexture.FULL_BRIGHT).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setNormal((float)n.x(),(float)n.y(),(float)n.z());
                corner++;
              }
            }
          }
        }
        var mesh=builder.build();
        if(mesh==null)return;
        var buffer=mesh.drawState().format().getImmediateDrawVertexBuffer();
        BufferUploader.invalidate();
        buffer.bind();
        buffer.upload(mesh);
        buffer.drawWithShader(event.getModelViewMatrix(),event.getProjectionMatrix(),shader);
      } finally {
        FIXTURE_GLOW.clearRenderState();
      }
    }
  }

  private record LayerDraw(GPU section, SplineSurfaceLayers layers) {}

  private static void prepareLayers(
      GPU section, RoadSpline road, Map<RoadSpline, RoadPath> paths, String material,
      Minecraft mc, List<LayerDraw> output) {
    if (section.splineLayers == null && layerRefreshRemaining > 0) {
      section.splineLayers = new SplineSurfaceLayers(
          section.quads, road == null ? null : paths.computeIfAbsent(road, RoadPath::new));
    }
    if (section.splineLayers == null) return;
    var layers = section.splineLayers;
    if (layerRefreshRemaining > 0 && layers.update(
        mc, material, section.x, section.z, !material.equals(section.layerMaterial))) {
      section.layerMaterial = material;
      layerRefreshRemaining--;
    }
    if (layers.material() != null || layers.snow() != null) output.add(new LayerDraw(section, layers));
  }

  private static void drawSplineLayers(RenderLevelStageEvent event, List<LayerDraw> layers) {
    if (layers.isEmpty()) return;
    var camera = event.getCamera().getPosition();
    var type = SplineSurfaceLayers.renderType();
    try (var state = new RenderState()) {
      type.setupRenderState();
      try {
        var shader = RenderSystem.getShader();
        if (shader == null) return;
        if (shader.getVertexFormat() == DefaultVertexFormat.NEW_ENTITY) {
          shader = vanillaShader;
          RenderSystem.setShader(() -> vanillaShader);
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        for (int layer = 0; layer < 2; layer++) {
          for (var entry : layers) {
            var buffer = layer == 0 ? entry.layers().material() : entry.layers().snow();
            if (buffer == null) continue;
            var model = new Matrix4f(event.getModelViewMatrix()).translate(
                (float) (entry.section().x - camera.x), (float) -camera.y,
                (float) (entry.section().z - camera.z));
            buffer.bind();
            buffer.drawWithShader(model, event.getProjectionMatrix(), shader);
          }
        }
      } finally {
        VertexBuffer.unbind();
        type.clearRenderState();
      }
    }
  }

  private static void drawGuides(RenderLevelStageEvent event) {
    var mc = Minecraft.getInstance();
    var camera = event.getCamera().getPosition();
    Matrix4f model =
        new Matrix4f(event.getModelViewMatrix())
            .translate((float) -camera.x, (float) -camera.y, (float) -camera.z);
    // Dynamic debug ribbons are recalculated only on relevant point/settings changes.
    try {
      var ready = PREVIEW_WORK.poll();
      if (ready != null) previewSections = ready;
    } catch (RuntimeException failure) {
      CreateRoads.LOGGER.error("Road preview failed", failure);
    }
    if (RoadController.holding() && RoadController.preview != null && !previewSections.isEmpty()) {
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.depthMask(false);
      BufferBuilder b =
          Tesselator.getInstance()
              .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      int color = RoadController.valid ? 0x7061d6c1 : 0x70ff5252;
      for (var section : previewSections)
        for (var q : section.quads())
          for (V3 v : List.of(q.a(), q.b(), q.c(), q.d()))
            b.addVertex((float) v.x(), (float) (v.y() + 0.04), (float) v.z())
                .setColor((q.color() & 0xffffff) | 0x90000000);
      RenderSystem.setShaderColor(
          RoadController.valid ? 0.5f : 1, 1, RoadController.valid ? 0.7f : 0.5f, 0.75f);
      draw(b, model, event);
      RenderSystem.setShaderColor(1, 1, 1, 1);
      RenderSystem.depthMask(true);
      RenderSystem.disableBlend();
    }
    drawHighlights(event, model);
    BufferBuilder lines =
        Tesselator.getInstance()
            .begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
    for (var pos : VegetationConfirmScreen.highlighted) {
      var p = new V3(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
      cross(lines, p, 0xff8df569, .45);
    }
    if(mc.level!=null) {
      int rendered=0;
      for(var entry:VegetationConfirmScreen.fillPreview.entrySet()) {
        var pos=entry.getKey();
        if(!pos.closerToCenterThan(camera,96))continue;
        if(VegetationConfirmScreen.fillPreview.containsKey(pos.above())
            && VegetationConfirmScreen.fillPreview.containsKey(pos.east())
            && VegetationConfirmScreen.fillPreview.containsKey(pos.west())
            && VegetationConfirmScreen.fillPreview.containsKey(pos.north())
            && VegetationConfirmScreen.fillPreview.containsKey(pos.south()))continue;
        int rgb=entry.getValue().getMapColor(mc.level,pos).col;
        int tint=0xff000000 | (((rgb & 0xfefefe) >>> 1) + 0x51585d);
        fillOutline(lines,pos,tint);
        if(++rendered>=8192)break;
      }
    }
    for (var pos : VegetationConfirmScreen.blocked)
      cross(lines, new V3(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5), 0xffff5454, .5);
    for (var pos : VegetationConfirmScreen.walls)
      cross(lines,new V3(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5),0xff66cfff,.48);
    FourTools.worldToClip = new org.joml.Matrix4f(event.getProjectionMatrix()).mul(model);
    for (UUID id : FourTools.selection) {
      var road = ClientRoads.ROADS.get(id);
      if (road != null) indicators(lines, road, 0xff80d8ff);
    }
    for (var road : FourTools.groupPreview) indicators(lines, road, 0xff8adaff);
    if (FourTools.axeAnchor != null) {
      var cp = FourTools.axeAnchor;
      V3 center = cp.position().add(0, .3, 0);
      for (int i = 0; i < 72; i++)
        line(
            lines,
            center.add(Snapping.direction(i * 5).mul(1.4)),
            center.add(Snapping.direction((i + 1) * 5).mul(1.4)),
            0xff62bdff);
      line(lines, center, center.add(Snapping.direction(cp.yaw()).mul(2.5)), 0xffffd47c);
    }
    if (RoadController.holding() && AnchorController.enabled) {
      if (AnchorController.hoveredPort != null)
        anchorBox(
            lines,
            AnchorController.hoveredPort.point().position(),
            RoadController.valid ? 0xff39ff45 : 0xffff5555);
      if (AnchorController.start != null)
        anchorBox(lines, AnchorController.start.position(), 0xffb0ff35);
    }
    RoadSpline selected = RoadController.holding() ? RoadController.selectedRoad() : null,
        preview = RoadController.holding() ? RoadController.preview : null;
    if (RoadController.holding())
      for (var aisle : ClientRoads.VISIBLE_ROADS.values())
        if (ClientRoads.parkingRoad(aisle.id())
            && aisle.points().stream()
                .anyMatch(cp -> cp.position().distance(new V3(camera.x, camera.y, camera.z)) < 80))
          indicators(lines, aisle, 0xff71e6fa);
    if (selected != null) indicators(lines, selected, 0xff80d8ff);
    if (preview != null) indicators(lines, preview, RoadController.valid ? 0xff39ff45 : 0xffff5555);
    for (RoadControlPoint p : RoadController.draft)
      cross(lines, p.position().add(0, 0.15, 0), 0xff67dfcf, 0.3);
    if (RoadController.holding() && RoadController.target != null) {
      V3 p = RoadController.target.add(0, 0.2, 0);
      int color = RoadController.valid ? 0xff39ff45 : 0xffff5050;
      cross(lines, p, color, 0.45);
      line(lines, p, p.add(Snapping.direction(RoadController.targetYaw).mul(4)), 0xffffd66d);
      line(lines, p.add(-1, 0, 0), p.add(1, 0, 0), 0xff9cb6c4);
      line(lines, p.add(0, 0, -1), p.add(0, 0, 1), 0xff9cb6c4);
      if (!RoadController.draft.isEmpty()) {
        V3 last = RoadController.draft.getLast().position();
        line(lines, last.add(0, 0.12, 0), new V3(p.x(), last.y() + 0.12, p.z()), 0xffc6a4ff);
        line(lines, new V3(p.x(), last.y() + 0.12, p.z()), p, 0xffc6a4ff);
      }
    }
    if (RoadController.holding()
        && RoadController.connectionTarget != null
        && RoadController.target != null) {
      V3 attachment = RoadController.connectionTarget.hit().position().add(0, .25, 0);
      cross(lines, attachment, 0xff6bf7dc, .65);
      line(lines, RoadController.target.add(0, .25, 0), attachment, 0xff6bf7dc);
    }
    for (var crossing : RoadController.crossingPreview) {
      V3 p = crossing.position().add(0, .3, 0);
      int color = RoadController.crossingWarning.isEmpty() ? 0xff6bf7dc : 0xffff5555;
      cross(lines, p, color, 1.2);
      line(lines, p.add(-1, 0, -1), p.add(1, 0, -1), color);
      line(lines, p.add(1, 0, -1), p.add(1, 0, 1), color);
      line(lines, p.add(1, 0, 1), p.add(-1, 0, 1), color);
      line(lines, p.add(-1, 0, 1), p.add(-1, 0, -1), color);
    }
    for (var j : ClientRoads.JUNCTIONS.values())
      if (j.position().distance(new V3(camera.x, camera.y, camera.z)) < 96)
        cross(lines, j.position().add(0, 0.25, 0), 0xffffa557, 0.6);
    MeshData data = lines.build();
    if (data != null) {
      RenderSystem.disableDepthTest();
      draw(data, model, event);
      RenderSystem.enableDepthTest();
    }
  }

  private record Highlight(
      RoadSpline road, List<RoadMeshBuilder.Quad> fill, List<RoadMeshBuilder.Quad> border) {}

  private static final Map<UUID, Highlight> HIGHLIGHTS = new HashMap<>();

  private static Highlight highlight(RoadSpline road) {
    var cached = HIGHLIGHTS.get(road.id());
    if (cached != null && cached.road.equals(road)) return cached;
    var samples = road.samples(1);
    double length = samples.getLast().distance();
    var fill = new ArrayList<RoadMeshBuilder.Quad>();
    var border = new ArrayList<RoadMeshBuilder.Quad>();
    for (int i = 1; i < samples.size(); i++) {
      var a = samples.get(i - 1);
      var b = samples.get(i);
      double wa = road.settings().widthAt(a.distance(), length) / 2,
          wb = road.settings().widthAt(b.distance(), length) / 2;
      fill.add(
          new RoadMeshBuilder.Quad(
              RoadMeshBuilder.edge(a, -wa, .065),
              RoadMeshBuilder.edge(b, -wb, .065),
              RoadMeshBuilder.edge(b, wb, .065),
              RoadMeshBuilder.edge(a, wa, .065),
              0));
      for (int sign : new int[] {-1, 1})
        border.add(
            new RoadMeshBuilder.Quad(
                RoadMeshBuilder.edge(a, sign * (wa - .045), .075),
                RoadMeshBuilder.edge(b, sign * (wb - .045), .075),
                RoadMeshBuilder.edge(b, sign * (wb + .045), .075),
                RoadMeshBuilder.edge(a, sign * (wa + .045), .075),
                0));
    }
    var result = new Highlight(road, List.copyOf(fill), List.copyOf(border));
    HIGHLIGHTS.put(road.id(), result);
    return result;
  }

  private static void drawHighlights(RenderLevelStageEvent event, Matrix4f model) {
    if (PavementRoller.holding()) {
      if (PavementRoller.highlight.isEmpty()) return;
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.depthMask(false);
      var builder =
          Tesselator.getInstance()
              .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      for (var q : PavementRoller.highlight)
        for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
          builder.addVertex((float) v.x(), (float) v.y(), (float) v.z()).setColor(q.color());
      draw(builder, model, event);
      RenderSystem.depthMask(true);
      RenderSystem.disableBlend();
      return;
    }
    var roads = new LinkedHashMap<UUID, RoadSpline>();
    boolean wand = FourTools.wand();
    if (wand) {
      for (UUID id : FourTools.selection) {
        var road = ClientRoads.ROADS.get(id);
        if (road != null) roads.put(id, road);
      }
      if (ToolHighlights.hovered != null)
        roads.put(ToolHighlights.hovered.id(), ToolHighlights.hovered);
    } else if (RoadController.holding()) {
      var selected = RoadController.selectedRoad();
      if (selected != null) roads.put(selected.id(), selected);
      if (AnchorController.hovered != null)
        roads.put(AnchorController.hovered.id(), AnchorController.hovered);
    }
    HIGHLIGHTS.keySet().retainAll(roads.keySet());
    if (roads.isEmpty()) return;
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.depthMask(false);
    var builder =
        Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    int rgb = 0x80d8ff;
    for (var road : roads.values()) {
      var mesh = highlight(road);
      for (var q : mesh.fill)
        for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
          builder.addVertex((float) v.x(), (float) v.y(), (float) v.z()).setColor(0x38000000 | rgb);
      for (var q : mesh.border)
        for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
          builder.addVertex((float) v.x(), (float) v.y(), (float) v.z()).setColor(0xf0000000 | rgb);
    }
    draw(builder, model, event);
    RenderSystem.depthMask(true);
    RenderSystem.disableBlend();
  }

  private static void anchorBox(BufferBuilder lines, V3 p, int color) {
    for (double y : new double[] {.12, .7}) {
      var a = p.add(-.48, y, -.48);
      var b = p.add(.48, y, -.48);
      var c = p.add(.48, y, .48);
      var d = p.add(-.48, y, .48);
      line(lines, a, b, color);
      line(lines, b, c, color);
      line(lines, c, d, color);
      line(lines, d, a, color);
    }
    for (int x : new int[] {-1, 1})
      for (int z : new int[] {-1, 1})
        line(lines, p.add(x * .48, .12, z * .48), p.add(x * .48, .7, z * .48), color);
  }

  private static void indicators(BufferBuilder b, RoadSpline road, int color) {
    Guide guide = GUIDES.get(road.id());
    if (guide == null || guide.road != road) {
      List<LaneGuide> lanes = new ArrayList<>();
      for (var child : road.group().children()) {
        List<V3> handles = new ArrayList<>();
        for (int i = 0; i < road.points().size(); i++)
          handles.add(
              child.at(Math.min(i, road.segments() - 1), i == road.points().size() - 1 ? 1 : 0));
        lanes.add(new LaneGuide(child.samples(1), List.copyOf(handles)));
      }
      guide = new Guide(road, road.samples(1), List.copyOf(lanes));
      GUIDES.put(road.id(), guide);
    }
    var samples = guide.samples;
    if (road.settings().maxLanes() >= 1) {
      for (var child : guide.lanes) {
        var points = child.points;
        for (int i = 1; i < points.size(); i++)
          line(b, points.get(i - 1).add(0, .19, 0), points.get(i).add(0, .19, 0), 0xff78bedf);
        for (var p : child.handles) cross(b, p.add(0, .19, 0), 0xff78bedf, .18);
        for (int i = 8; i < points.size(); i += 16) {
          V3 tip = points.get(i).add(0, .23, 0);
          V3 forward = points.get(i).sub(points.get(i - 1)).normalized();
          V3 side = new V3(-forward.z(), 0, forward.x()).mul(.3);
          line(b, tip, tip.sub(forward.mul(.8)).add(side), 0xffa7e8ff);
          line(b, tip, tip.sub(forward.mul(.8)).sub(side), 0xffa7e8ff);
        }
      }
    }
    double total = samples.getLast().distance();
    for (int i = 1; i < samples.size(); i++) {
      var a = samples.get(i - 1);
      var c = samples.get(i);
      line(b, a.position().add(0, 0.15, 0), c.position().add(0, 0.15, 0), color);
      double halfA = road.settings().widthAt(a.distance(), total) / 2,
          halfC = road.settings().widthAt(c.distance(), total) / 2;
      double lanes =
          road.settings().laneCountAt(a.distance(), total) * road.settings().laneWidth() / 2;
      for (int sign : new int[] {-1, 1})
        line(
            b,
            RoadMeshBuilder.edge(a, sign * halfA, 0.1),
            RoadMeshBuilder.edge(c, sign * halfC, 0.1),
            color);
      double countA = road.settings().laneCountAt(a.distance(), total),
          countC = road.settings().laneCountAt(c.distance(), total);
      for (int lane = 1; lane < road.settings().maxLanes(); lane++) {
        if (lane >= countA && lane >= countC) continue;
        double offsetA = road.settings().laneBoundaryAt(lane, a.distance(), total),
            offsetC = road.settings().laneBoundaryAt(lane, c.distance(), total);
        line(
            b,
            RoadMeshBuilder.edge(a, offsetA, 0.1),
            RoadMeshBuilder.edge(c, offsetC, 0.1),
            0xffa3aaba);
      }
    }
    for (int i = 0; i < road.points().size(); i++) {
      var p = road.points().get(i);
      V3 start = p.position().add(0, 0.2, 0);
      cross(b, start, color, 0.35);
      line(b, start, start.add(Snapping.direction(p.yaw()).mul(2.5)), 0xffeebd65);
    }
  }

  private static void cross(BufferBuilder b, V3 p, int color, double size) {
    line(b, p.add(-size, 0, 0), p.add(size, 0, 0), color);
    line(b, p.add(0, 0, -size), p.add(0, 0, size), color);
    line(b, p.add(0, -size, 0), p.add(0, size, 0), color);
  }

  private static void fillOutline(BufferBuilder b,BlockPos pos,int color) {
    double x=pos.getX(), y=pos.getY(), z=pos.getZ();
    V3 a=new V3(x+.04,y+.96,z+.04), c=new V3(x+.96,y+.96,z+.96);
    V3 d=new V3(a.x(),a.y(),c.z()), e=new V3(c.x(),a.y(),a.z());
    line(b,a,d,color);
    line(b,d,c,color);
    line(b,c,e,color);
    line(b,e,a,color);
    for(V3 corner:List.of(a,c))line(b,corner,corner.add(0,-.92,0),color);
  }

  private static void line(BufferBuilder b, V3 a, V3 c, int color) {
    b.addVertex((float) a.x(), (float) a.y(), (float) a.z()).setColor(color);
    b.addVertex((float) c.x(), (float) c.y(), (float) c.z()).setColor(color);
  }

  private static void draw(BufferBuilder b, Matrix4f model, RenderLevelStageEvent e) {
    MeshData data = b.build();
    if (data != null) draw(data, model, e);
  }

  private static void draw(MeshData data, Matrix4f model, RenderLevelStageEvent e) {
    VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    buffer.bind();
    buffer.upload(data);
    buffer.drawWithShader(model, e.getProjectionMatrix(), GameRenderer.getPositionColorShader());
    VertexBuffer.unbind();
    buffer.close();
  }
}
