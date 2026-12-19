package dev.jonny.createroads.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import dev.jonny.createroads.magnetic.MagneticDeckMesh;
import dev.jonny.createroads.magnetic.MagneticDeckMesh.Face;
import dev.jonny.createroads.magnetic.MagneticDeckMesh.Material;
import static dev.jonny.createroads.magnetic.MagneticDeckMesh.face;
import dev.jonny.createroads.magnetic.MagneticDeckOverlap;
import dev.jonny.createroads.magnetic.MagneticJunctionDeck;
import dev.jonny.createroads.magnetic.MagneticJunctions.Exit;
import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.MagneticTruss;
import dev.jonny.createroads.module.DynamicSupports;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import net.minecraft.world.phys.AABB;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Deck, bands and rails share the oriented frames used by magnetic motion. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class MagneticRenderer {
  private record Bucket(List<Face> faces, List<Face> emissive, List<Face> shadow,
      List<Face> pavement, List<Face> pavementShadow, AABB bounds) {}
  private record Mesh(List<Exit> exits, List<MagneticJunctionDeck> decks, MagneticApproach approach,
      List<MagneticTruss.Mount> mounts, List<Bucket> buckets) {}
  private record VoxelView(Mesh original, java.util.concurrent.CompletableFuture<List<Bucket>> work) {}
  private static final Map<MagneticTrack, VoxelView> VOXEL = new WeakHashMap<>();
  private record Survey(long tick,List<MagneticTruss.Mount> mounts) {}
  private static final Map<MagneticTrack, Survey> SURVEYS = new WeakHashMap<>();
  private static final Map<MagneticTrack, List<Face>> BUILD_PREVIEWS = new WeakHashMap<>();
  private static final Map<MagneticTrack, Mesh> MESH = new WeakHashMap<>();
  private static final Map<MagneticTrack, List<Frame>> PICK_FRAMES = new WeakHashMap<>();
  private static Level cachedLevel;
  private static long cachedRevision = -1;
  private static long approachRevision = -1;
  private static final Map<MagneticTrack, MagneticApproach> APPROACHES = new WeakHashMap<>();

  private static final RenderType SURFACE = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS,false);
  private static final RenderType GLOW = RenderType.eyes(TextureAtlas.LOCATION_BLOCKS);

  private static final ResourceLocation STEEL = ResourceLocation.fromNamespaceAndPath(
      CreateRoads.MOD_ID, "block/magnetic_steel");
  private static final ResourceLocation ASPHALT = ResourceLocation.fromNamespaceAndPath(
      CreateRoads.MOD_ID, "block/asphalt");
  private static final ResourceLocation CLASSIC_ASPHALT = ResourceLocation.fromNamespaceAndPath(
      CreateRoads.MOD_ID, "block/asphalt_classic");
  private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("block/white_concrete");

  @SubscribeEvent
  public static void render(RenderLevelStageEvent event) {
    boolean surfacePass = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS;
    if (!surfacePass && event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
    var mc = Minecraft.getInstance();
    if (mc.level == null) return;
    long revision = MagneticNetwork.clientRevision(mc.level);
    if (cachedLevel != mc.level) {
      cachedLevel = mc.level;
      MESH.clear();
      VOXEL.clear();
      SURVEYS.clear();
      BUILD_PREVIEWS.clear();
      PICK_FRAMES.clear();
    } else if (cachedRevision != revision) {
      MESH.keySet().removeIf(track -> !MagneticNetwork.live(mc.level,track));
      VOXEL.keySet().retainAll(MESH.keySet());
      BUILD_PREVIEWS.clear();
    }
    cachedRevision = revision;
    var atlas = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
    var steel = atlas.apply(STEEL);
    var asphalt = atlas.apply(dev.jonny.createroads.hybrid.client.HybridSettings.cleanAsphalt ? ASPHALT : CLASSIC_ASPHALT);
    var white = atlas.apply(WHITE);
    var buffers = mc.renderBuffers().bufferSource();
    var tool = MagneticTools.held();
    var draft = tool == null ? null : MagneticTools.preview();
    if (draft == null && tool == MagneticTools.Tool.HAMMER) draft = MagneticBuild.preview();
    boolean newLink = draft != null && draft.id.getMostSignificantBits() == 0 && draft.id.getLeastSignificantBits() == 0;
    drawTrackPass(event,mc,draft,newLink,steel,asphalt,white,surfacePass);
    if (surfacePass) return;
    if (tool == null) return;
    MagneticTools.aim();
    var overlay = buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
    var highlight = MagneticTools.highlighted();
    if (highlight != null && draft != null && highlight.id.equals(draft.id)) highlight = draft;
    if (highlight != null) {
      int color = switch (tool) {
        case HAMMER -> 0x54d6ff;
        case WAND -> 0x54d6ff;
        case AXE -> 0xff9253;
        case ROLLER -> 0xffffff;
      };
      draw(event, highlight, overlay, steel, asphalt, white, color, outline(highlight));
    }
    if (newLink) {
      draw(event,draft,overlay,steel,asphalt,white,-1,BUILD_PREVIEWS.computeIfAbsent(draft,
          tr -> MagneticNetwork.previewFaces(mc.level,tr,MagneticRenderer::approach,false)));
      var faces = new ArrayList<Face>();
      for (var face : outline(draft))
        if (face.a().distance(face.d()) < .15) faces.add(face);
      if (draft == MagneticBuild.preview())
        for (var deck : MagneticBuild.junctions()) {
          var lift = deck.up.mul(.06);
          for (var triangle : java.util.stream.Stream.concat(deck.triangles.stream(),deck.shoulders.stream()).toList()) {
            var a = triangle.a().add(lift);
            var b = triangle.b().add(lift);
            var c = triangle.c().add(lift);
            face(faces, a, b, c, c, 0xffffff, Material.INLAY);
          }
        }
      draw(event, draft, overlay, steel, asphalt, white, 0x50ffb6, faces);
    }
  }

  /** Submit the shadow-casting shell in terrain, with a separate unlit color pass for lights. */
  private static void drawTrackPass(RenderLevelStageEvent event, Minecraft mc, MagneticTrack draft,
      boolean newLink, TextureAtlasSprite steel, TextureAtlasSprite asphalt, TextureAtlasSprite white,
      boolean surfacePass) {
    var camera = event.getCamera().getPosition();
    boolean shadowPass = com.sanctuary.roads.client.IrisShader.shadowPass();
    if (shadowPass && !surfacePass) return;
    var visible = new ArrayList<Bucket>();
    double range = mc.options.getEffectiveRenderDistance() * 16.0 + 32;
    for (var track : MagneticNetwork.tracks(mc.level)) {
      if (draft != null && !newLink && draft.id.equals(track.id)) continue;
      collect(event,track,visible,range,camera,shadowPass);
    }
    if (draft != null && !newLink) collect(event,draft,visible,range,camera,shadowPass);
    if (!surfacePass) visible.removeIf(bucket -> bucket.emissive.isEmpty());
    if (visible.isEmpty()) return;
    var origin = new V3(camera.x,camera.y,camera.z);
    var pose = new PoseStack().last();
    var lightCache = new java.util.HashMap<BlockPos,Integer>();
    var type = surfacePass ? SURFACE : GLOW;
    try (var state = new RoadRenderer.RenderState()) {
      type.setupRenderState();
      try {
        var shader = RenderSystem.getShader();
        if (shader == null) return;
        RenderSystem.setShaderColor(1,1,1,1);
        var builder = Tesselator.getInstance().begin(type.mode(),shader.getVertexFormat());
        for (var bucket : visible) {
          var faces = shadowPass ? bucket.shadow : surfacePass ? bucket.faces : bucket.emissive;
          emit(builder,pose,origin,mc.level,steel,asphalt,white,0,faces,lightCache,!surfacePass);
        }
        drawImmediate(event,builder,shader);
        if (surfacePass && visible.stream().anyMatch(bucket -> !bucket.pavement.isEmpty())) {
          var terrain = RoadRenderer.terrainShader(shader);
          var paved = Tesselator.getInstance().begin(type.mode(),terrain.getVertexFormat());
          for (var bucket : visible)
            emit(paved,pose,origin,mc.level,steel,asphalt,white,0,
                shadowPass ? bucket.pavementShadow : bucket.pavement,lightCache,false);
          drawImmediate(event,paved,terrain);
        }
      } finally {
        type.clearRenderState();
      }
    }
  }

  private static void drawImmediate(RenderLevelStageEvent event, BufferBuilder builder,
      net.minecraft.client.renderer.ShaderInstance shader) {
    var mesh = builder.build();
    if (mesh == null) return;
    var buffer = mesh.drawState().format().getImmediateDrawVertexBuffer();
    BufferUploader.invalidate();
    buffer.bind();
    buffer.upload(mesh);
    buffer.drawWithShader(event.getModelViewMatrix(),event.getProjectionMatrix(),shader);
  }

  private static void collect(RenderLevelStageEvent event, MagneticTrack track,
      List<Bucket> visible, double range, Vec3 camera,boolean shadowPass) {
    double supportRange = track.style.decorations().stream()
        .filter(layer -> layer.type().equals(MagneticTruss.TYPE))
        .mapToDouble(layer -> DynamicSupports.configured(layer) ? DynamicSupports.range(layer)
            : MagneticTruss.mode(layer) == MagneticTruss.Mode.NONE ? 0 : MagneticTruss.range(layer)).max().orElse(0);
    double drawRange=shadowPass?Math.max(range*2,256):range;
    if (track.bounds.inflate(supportRange).distanceToSqr(camera)>drawRange*drawRange) return;
    for (var bucket : cached(Minecraft.getInstance().level,track))
      if (bucket.bounds().distanceToSqr(camera)<=drawRange*drawRange
          && (shadowPass || !com.sanctuary.roads.client.RoadClientSettings.enabled("road_culling")
              || event.getFrustum()==null || event.getFrustum().isVisible(bucket.bounds())))
        visible.add(bucket);
  }

  private static List<Bucket> cached(Level level, MagneticTrack track) {
    var exits = MagneticNetwork.exits(level, track);
    var decks = MagneticNetwork.live(level, track) ? MagneticNetwork.junctionDecks(level, track)
        : List.<MagneticJunctionDeck>of();
    var previous = MESH.get(track);
    var approach = approach(track);
    boolean same = previous != null && previous.exits.equals(exits) && previous.decks.equals(decks)
        && previous.approach.equals(approach);
    var survey = SURVEYS.get(track);
    List<MagneticTruss.Mount> mounts = List.of();
    if (track.style.decorations().stream().anyMatch(layer -> layer.type().equals(MagneticTruss.TYPE))) {
      long tick = level.getGameTime();
      if (!same || survey == null || tick < survey.tick || tick - survey.tick >= 40) {
        survey = new Survey(tick,MagneticTruss.survey(track,decks,approach,MagneticTruss.roadTerrain(level,track.id)));
        SURVEYS.put(track,survey);
      }
      mounts = survey.mounts;
    }
    if (same && previous.mounts.equals(mounts)) return view(track, previous);
    var faces = MagneticDeckMesh.networkMesh(track, exits, decks,
        MagneticNetwork.live(level, track)
            ? (direction, exit) -> MagneticNetwork.turnout(level, track, direction, exit)
            : (direction, exit) -> null, approach,mounts);
    var result = new Mesh(exits, decks, approach, mounts, buckets(faces));
    MESH.put(track, result);
    return view(track, result);
  }

  private static List<Bucket> view(MagneticTrack track, Mesh mesh) {
    if (!com.sanctuary.roads.client.RoadClientSettings.enabled("road_voxel")) return mesh.buckets;
    var view = VOXEL.get(track);
    if (view == null || view.original != mesh) {
      try {
        var work = java.util.concurrent.CompletableFuture.supplyAsync(() -> voxelBuckets(mesh.buckets),
            dev.jonny.createroads.road.GeometryWorkers.MESH);
        view = new VoxelView(mesh, work);
        VOXEL.put(track, view);
      } catch (java.util.concurrent.RejectedExecutionException busy) {
        return mesh.buckets;
      }
    }
    return view.work.isCompletedExceptionally() ? mesh.buckets : view.work.getNow(mesh.buckets);
  }

  private static List<Bucket> voxelBuckets(List<Bucket> smooth) {
    var groups = new java.util.EnumMap<Material, List<dev.jonny.createroads.road.RoadMeshBuilder.Quad>>(Material.class);
    var out = new ArrayList<Face>();
    for (var bucket : smooth) {
      for (var face : java.util.stream.Stream.concat(bucket.faces.stream(), bucket.pavement.stream()).toList()) {
        var material = face.material();
        var q = new dev.jonny.createroads.road.RoadMeshBuilder.Quad(
            face.a(), face.b(), face.c(), face.d(), 0xff000000 | face.rgb())
            .textured(material==Material.ASPHALT?1:0);
        if(material==Material.ROAD_PAINT) q=q.raised(.015);
        groups.computeIfAbsent(material, key -> new ArrayList<>()).add(q);
      }
    }
    try {
      for (var group : groups.entrySet()) {
        var input = dev.jonny.createroads.road.RoadMeshBuilder.sections(group.getValue());
        var material=group.getKey();
        var converted=switch(material) {
          case ASPHALT, ROAD_PAINT -> dev.jonny.createroads.voxel.VoxelMesher.convert(input,.5);
          case PAINT, INLAY, TRANSITION, BOOST, STREETLIGHT ->
              dev.jonny.createroads.voxel.VoxelMesher.details(input,.0625,.25);
          default -> dev.jonny.createroads.voxel.VoxelMesher.structures(input,.25);
        };
        for (var section : converted)
          for (var q : section.quads()) face(out, q.a(), q.b(), q.c(), q.d(), q.color() & 0xffffff, group.getKey());
      }
      return buckets(out);
    } catch (IllegalArgumentException exceedsBudget) {
      return smooth;
    }
  }

  private static List<Bucket> buckets(List<Face> faces) {
    var bySection = new LinkedHashMap<Long,List<Face>>();
    for (var face : faces) {
      var pos = BlockPos.containing(face.a().x(),face.a().y(),face.a().z());
      long section = net.minecraft.core.SectionPos.of(pos).asLong();
      bySection.computeIfAbsent(section,key -> new ArrayList<>()).add(face);
    }
    var buckets = new ArrayList<Bucket>();
    for (var group : bySection.values()) {
      var first = group.getFirst().a();
      var box = new AABB(first.x(),first.y(),first.z(),first.x(),first.y(),first.z());
      for (var face : group)
        for (var v : new V3[] {face.a(),face.b(),face.c(),face.d()})
          box = box.minmax(new AABB(v.x(),v.y(),v.z(),v.x(),v.y(),v.z()));
      var pavement = group.stream().filter(face -> face.material().conventional()).toList();
      buckets.add(new Bucket(group.stream().filter(face -> !face.material().conventional()).toList(),
          group.stream().filter(face -> face.material().luminous()).toList(),
          group.stream().filter(face -> !face.material().conventional() && face.material().castsShadow()).toList(),
          pavement,pavement.stream().filter(face -> face.material().castsShadow()).toList(),
          box.inflate(.01)));
    }
    return List.copyOf(buckets);
  }

  static MagneticApproach approach(MagneticTrack track) {
    if (approachRevision != ClientRoads.visibleRevision) {
      APPROACHES.clear();
      approachRevision = ClientRoads.visibleRevision;
    }
    return APPROACHES.computeIfAbsent(track, item -> MagneticApproach.resolve(item,ClientRoads.VISIBLE_ROADS.values(),ClientRoads.MODULES.values()));
  }

  private static List<Face> outline(MagneticTrack track) {
    var faces = new ArrayList<Face>();
    for (int i = 1; i < track.frames.size(); i++) {
      var a = track.frames.get(i - 1);
      var b = track.frames.get(i);
      double wa = track.widthAt(a.distance()) / 2, wb = track.widthAt(b.distance()) / 2;
      for (int side : new int[] {-1, 1}) {
        double xa = side < 0 ? -wa : wa - .1, xb = side < 0 ? -wb : wb - .1;
        strip(faces, a, b, xa, xa + .1, xb, xb + .1, .055, 0xffffff, Material.INLAY);
        strip(faces, a, b, xa + .1, xa, xb + .1, xb, -.24, 0xffffff, Material.INLAY);
      }
      strip(faces, a, b, -wa, wa, -wb, wb, .04, 0xffffff, Material.INLAY);
    }
    return faces;
  }

  private static void draw(RenderLevelStageEvent event, MagneticTrack track, VertexConsumer out,
      TextureAtlasSprite steel, TextureAtlasSprite asphalt, TextureAtlasSprite white,
      int tint, List<Face> faces) {
    var camera = event.getCamera().getPosition();
    var poses = event.getPoseStack();
    var origin = track.frames.getFirst().position();
    var level = Minecraft.getInstance().level;
    double range = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0 + 32;
    if (track.bounds.distanceToSqr(camera) > range * range) return;
    poses.pushPose();
    poses.translate(origin.x() - camera.x, origin.y() - camera.y, origin.z() - camera.z);
    emit(out,poses.last(),origin,level,steel,asphalt,white,tint,faces,new java.util.HashMap<>(),false);
    poses.popPose();
  }

  private static void emit(VertexConsumer out, PoseStack.Pose pose, V3 origin, Level level,
      TextureAtlasSprite steel, TextureAtlasSprite asphalt, TextureAtlasSprite white,
      int tint, List<Face> faces, Map<BlockPos,Integer> lightCache, boolean glowPass) {
    boolean preview = tint != 0;
    boolean streetlightsOn = preview || dev.jonny.createroads.module.StreetlightSchedule.illuminated(level);
    for (var face : faces) {
      boolean dimmed = face.material() == Material.STREETLIGHT && !streetlightsOn;
      if (dimmed && glowPass) continue;
      var sprite = switch (face.material()) {
        case STEEL -> steel;
        case ASPHALT -> asphalt;
        default -> white;
      };
      boolean lamp = face.material().luminous() && !dimmed;
      int light = LightTexture.FULL_BRIGHT;
      if (!preview && !lamp) {
        var sample = face.a().add(face.normal().mul(.08));
        var cell = BlockPos.containing(sample.x(), sample.y(), sample.z());
        light = lightCache.computeIfAbsent(cell, p -> net.minecraft.client.renderer.LevelRenderer.getLightColor(level, p));
      }
      int rgb = tint > 0 ? tint : face.material() == Material.TRANSITION
          && level.getGameTime() % 20 >= 10 ? 0xa54e24 : face.rgb();
      if (dimmed) rgb = ((rgb & 0xfcfcfc) >> 2) + 0x202020;
      if (!preview && face.material() == Material.BOOST && level.getGameTime() % 24 >= 15)
        rgb = 0xe4a744;
      var points = new V3[] {face.a(), face.b(), face.c(), face.d()};
      for (int i = 0; i < points.length; i++) {
        var v = points[i].sub(origin);
        out.addVertex(pose, (float) v.x(), (float) v.y(), (float) v.z())
            .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, tint == -1 ? 172 : preview ? 100 : 255)
            .setUv(sprite.getU(face.uv().get(i).u()), sprite.getV(face.uv().get(i).v()))
            .setLight(light).setOverlay(OverlayTexture.NO_OVERLAY)
            .setNormal(pose, (float) face.normal().x(), (float) face.normal().y(), (float) face.normal().z());
      }
    }
  }

  private static void strip(List<Face> out, Frame a, Frame b, double leftA, double rightA,
      double leftB, double rightB, double height, int rgb, Material material) {
    face(out, a.point(leftA, height), b.point(leftB, height), b.point(rightB, height),
        a.point(rightA, height), rgb, material);
  }

  /** The same sampled deck stops the chase camera on the near side of an inverted track. */
  public static double clipCamera(Level level, Vec3 start, Vec3 direction, double distance) {
    if (distance < .02) return distance;
    for (var track : MagneticNetwork.tracks(level)) {
      double hit = pick(track, start, direction, distance);
      if (Double.isFinite(hit)) distance = Math.min(distance, Math.max(0, hit - .12));
    }
    return distance;
  }

  static double pick(MagneticTrack track, Vec3 start, Vec3 direction, double distance) {
    if (!track.bounds.contains(start) && track.bounds.clip(start, start.add(direction.scale(distance))).isEmpty())
      return Double.POSITIVE_INFINITY;
    var ray = new V3(direction.x, direction.y, direction.z);
    var origin = new V3(start.x, start.y, start.z);
    var frames = PICK_FRAMES.computeIfAbsent(track,t -> MagneticDeckOverlap.deckFrames(t,List.of()));
    double nearest = Double.POSITIVE_INFINITY;
    for (int i = 1; i < frames.size(); i++) {
      var a = frames.get(i - 1);
      var b = frames.get(i);
      double wa = track.widthAt(a.distance()) / 2, wb = track.widthAt(b.distance()) / 2;
      for (double y : new double[] {0, -MagneticDeckMesh.THICKNESS}) {
        var left = a.point(-wa, y);
        var right = b.point(wb, y);
        nearest = Math.min(nearest, rayTriangle(origin, ray, left, b.point(-wb, y), right));
        nearest = Math.min(nearest, rayTriangle(origin, ray, left, right, a.point(wa, y)));
      }
      for (int side : new int[] {-1, 1}) {
        double xa = side * wa, xb = side * wb;
        var from = a.point(xa, 0);
        var to = b.point(xb, -MagneticDeckMesh.THICKNESS);
        nearest = Math.min(nearest, rayTriangle(origin, ray, from, b.point(xb, 0), to));
        nearest = Math.min(nearest, rayTriangle(origin, ray, from, to, a.point(xa, -MagneticDeckMesh.THICKNESS)));
      }
    }
    return nearest <= distance ? nearest : Double.POSITIVE_INFINITY;
  }

  private static double rayTriangle(V3 origin, V3 ray, V3 a, V3 b, V3 c) {
    var e1 = b.sub(a);
    var e2 = c.sub(a);
    var p = MagneticTrack.cross(ray, e2);
    double determinant = e1.dot(p);
    if (Math.abs(determinant) < 1e-8) return Double.POSITIVE_INFINITY;
    var offset = origin.sub(a);
    double u = offset.dot(p) / determinant;
    if (u < 0 || u > 1) return Double.POSITIVE_INFINITY;
    var q = MagneticTrack.cross(offset, e1);
    double v = ray.dot(q) / determinant;
    double distance = e2.dot(q) / determinant;
    return v >= 0 && u + v <= 1 && distance > .015 ? distance : Double.POSITIVE_INFINITY;
  }
}
