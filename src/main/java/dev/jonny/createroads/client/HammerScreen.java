package dev.jonny.createroads.client;

import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.magnetic.MagneticInversion;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import dev.jonny.createroads.magnetic.MagneticTrack;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.DyeColor;

/** Stages geometry, appearance, and attachments as one server-validated road edit. */
public final class HammerScreen extends ConstructionScreen {
  private static final UUID TEMPLATE = new UUID(0, 0);

  private record Appearance(RoadPaint paint, RoadSettings settings, MagneticRoadEditor.Palette magnetic,
      List<RoadModule> layers) {}
  private static Appearance clipboard;
  private boolean addDecor;
  private int pasteMode;

  private final RoadSpline source;
  private final MagneticRoadEditor magnetic;
  private final RoadsideEditor roadside;
  private RoadSettings settings;
  private RoadPaint paint;
  private List<RoadControlPoint> points;
  private final List<RoadModule> attachments;
  private boolean attachmentChanges;
  private boolean advanced;
  private int trafficSelection;
  private List<RoadJunction> trafficSnapshot = List.of();
  private Boolean anchorMode;
  private dev.jonny.createroads.parking.ParkingPorts.Access parkingAccess =
      dev.jonny.createroads.parking.ParkingPorts.Access.TWO_WAY;
  private List<?> previewKey = List.of();
  private int markingTarget;
  private final List<RoadSpline> connected;
  private final RoadAnchorBlockEntity inversionAnchor;
  private MagneticInversion inversion;
  private boolean choosingInversion;
  private List<?> inversionPreviewKey = List.of();

  public HammerScreen(RoadSpline source) {
    this(source,null,null);
  }

  static HammerScreen forMagnetic(MagneticTools.Pick pick) {
    return new HammerScreen(null,pick,null);
  }

  static HammerScreen forOpenMagnetic(RoadAnchorBlockEntity anchor) {
    return new HammerScreen(null,null,anchor);
  }

  private HammerScreen(RoadSpline source, MagneticTools.Pick pick, RoadAnchorBlockEntity anchor) {
    super("ROAD HAMMER");
    inversionAnchor = anchor;
    inversion = anchor == null ? null : MagneticInversion.Preset.VERTICAL_LOOP.defaults();
    magnetic = pick == null ? null : new MagneticRoadEditor(this,MagneticTools.Tool.HAMMER,pick);
    this.source = source;
    settings = source == null ? (anchor==null?RoadController.settings:RoadPreferences.magneticSettings(RoadController.settings))
        : source.settings();
    paint = source == null ? RoadController.futurePaint : source.paint();
    points = source == null ? List.of() : source.points();
    var templates = magnetic != null ? List.<RoadModule>of() : source != null && ClientRoads.ROADS.containsKey(source.id())
        ? ClientRoads.MODULES.values().stream()
            .filter(module -> module.attachment() && module.roads().equals(List.of(source.id()))).toList()
        : RoadAttachments.remap(RoadController.futureAttachments, id());
    attachments = new ArrayList<>(templates);
    roadside = magnetic == null ? new RoadsideEditor(this,id(),attachments,false,() -> attachmentChanges = true)
        : new RoadsideEditor(this,pick.track().id,magnetic.decorations,true,() -> {});
    connected = source == null ? List.of() : ClientRoads.ROADS.values().stream()
        .filter(road -> !road.id().equals(source.id()) && road.points().stream().anyMatch(
            other -> other.anchored() && points.stream().anyMatch(p -> other.anchor().equals(p.anchor()))))
        .sorted(Comparator.comparing(RoadSpline::id)).toList();
  }

  private UUID id() { return source == null ? TEMPLATE : source.id(); }

  @Override protected boolean hasInversions() { return inversionAnchor != null; }

  @Override protected String help() {
    return "Drag the preview to inspect it. Apply saves the selected road.";
  }

  @Override protected String summary() {
    if (tab == 6) return inversion.preset().label + " · " + (inversion.preset().invertedExit ? "Inverted exit" : "Upright exit");
    if (magnetic != null) return magnetic.summary();
    return settings.lanes() + (settings.transitioning() ? " → " + settings.endLanes() : "")
        + " lanes · " + settings.laneWidth() + " blocks per lane";
  }

  private RoadSpline staged() {
    return source == null ? null : new RoadSpline(source.id(), source.owner(), source.revision(),
        points, settings, source.junctions(), paint, source.oneWayDirection());
  }

  @Override protected void init() {
    if (inversionAnchor != null) MagneticBuild.cancel();
    super.init();
    changed();
  }

  @Override protected void changed() {
    if (tab == 6) { updateInversionPreview(); return; }
    if (!inversionPreviewKey.isEmpty()) {
      inversionPreviewKey = List.of();
      geometry(List.of(), List.of());
      notice = "";
    }
    if (magnetic != null) { magnetic.changed(); return; }
    var road = staged();
    if (road == null) return;
    var key = List.of(road, List.copyOf(attachments));
    if (previewKey.equals(key)) return;
    previewKey = key;
    AnchorController.draft = road;
    RoadController.preview = road;
    RoadRenderer.previewChanged();
    if (AnchorController.original == null && !AnchorController.links.isEmpty())
      EditorPreview.parkingConnectionPreview(road, AnchorController.links);
    var faces = new ArrayList<>(RoadMeshBuilder.quads(road, 1.0));
    var level = net.minecraft.client.Minecraft.getInstance().level;
    for (var module : attachments) {
      if (!module.enabled()) continue;
      if (!module.type().equals(MagneticTruss.TYPE)) {
        var previewModule=TunnelProfile.retained(module)&&module.cutWall().isEmpty()&&level!=null
            ? module.withCutWall(TunnelProfile.survey(level,road,module.from(),module.to(),Set.of())) : module;
        if (level!=null && previewModule.stackedSupports()) {
          var network=GeometryState.input(ClientRoads.ROADS.values(),List.of(),ClientRoads.MODULES.values());
          previewModule=ModuleSupportPlanner.preview(previewModule,road,level,network);
        }
        var mesh=previewModule.lighting()
            ? dev.jonny.createroads.module.RoadLightMeshBuilder.build(previewModule,road,List.of(),attachments)
            : ModuleMeshBuilder.build(previewModule,road);
        faces.addAll(mesh.quads());
        faces.addAll(mesh.emissive());
      } else if (level != null) {
        double thickness = attachments.stream().filter(m -> m.type().equals("overpass"))
            .mapToDouble(m -> m.deckThickness()+.08).findFirst().orElse(.0625);
        var path = DynamicSupports.conventional(road,ClientRoads.GEOMETRY.forRoad(road.id()),thickness);
        var supports = DynamicSupports.surveyConventional(path,module,MagneticTruss.roadTerrain(level,road.id()));
        for (var section : DynamicSupports.conventionalSections(path,module,supports))
          faces.addAll(section.quads());
      }
    }
    EditorPreview.attachmentPreview(road, attachments, false);
    geometry(faces, List.of(points.getFirst().position(), points.getLast().position()));
  }

  @Override protected void contents() {
    if (tab == 6) { inversionRows(); return; }
    if (tab == 3 || tab == 4) {
      if(tab==3)row("Named décor presets…",()->minecraft.setScreen(new RoadPresetScreen(this)));
      roadside.contents(tab == 4);
      return;
    }
    if (tab == 5) { traffic(); return; }
    if (magnetic != null) {
      magnetic.contents();
      if (tab == 1) appearanceRows();
      return;
    }
    switch (tab) {
      case 0 -> shape();
      case 1 -> { surface(); appearanceRows(); }
      case 2 -> markings();
      default -> throw new IllegalStateException("Unknown Hammer tab");
    }
  }

  private void shape() {
    var anchor = inversionAnchor != null ? inversionAnchor
        : source == null && minecraft.player != null ? MagneticBuild.target() : null;
    if (anchor != null && anchor.getBlockState().is(dev.jonny.createroads.CreateRoads.ROAD_ANCHOR.get())) {
      boolean isMagnetic = dev.jonny.createroads.magnetic.MagneticAnchorBlock.magnetic(anchor.getBlockState());
      anchorMode = isMagnetic;
      row("Road type · " + (isMagnetic ? "Magnetic" : "Asphalt"), () -> {
        var command = new net.minecraft.nbt.CompoundTag();
        command.putString("op", "MAGNETIC_ANCHOR_GIZMO");
        command.putLong("a", anchor.getBlockPos().asLong());
        command.putUUID("anchor", anchor.id());
        command.putDouble("expectedYaw", anchor.yaw());
        command.putInt("expectedPitch", anchor.magneticPitch());
        command.putInt("expectedRoll", anchor.magneticRoll());
        command.putBoolean("toggle", true);
        RoadController.request(command);
        notice = "Anchor type requested";
      });
    } else row("Road type · Asphalt", () -> notice = "Use an unconnected Universal Road Anchor to change type.");
    number("Lane count", settings.lanes(), 1, LaneLayout.MAX_LANES, 1, value -> {
      int count = (int)Math.round(value);
      set(count, settings.transitioning() ? settings.endLanes() : count, settings.laneWidth(),
          settings.shoulder(), settings.surface(), settings.grid(), settings.yawStep(), settings.verticalGrid());
    });
    number("Lane width", settings.laneWidth(), 1, 6, .25, value ->
        set(settings.lanes(), settings.endLanes(), value, settings.shoulder(), settings.surface(),
            settings.grid(), settings.yawStep(), settings.verticalGrid()));
    trafficSide();
    row(advanced ? "Hide segment tools" : "Segment tools", () -> advanced = !advanced);
    if (!advanced) return;
    number("Shoulder width", settings.shoulder(), 0, 2, .25, value -> set(settings.lanes(), settings.endLanes(),
        settings.laneWidth(), value, settings.surface(), settings.grid(), settings.yawStep(), settings.verticalGrid()));
    number("End lanes", settings.endLanes(), 1, LaneLayout.MAX_LANES, 1, value -> {
      int end = (int)Math.round(value);
      settings = settings.withProfile(settings.flow(), end,
          Math.max(12, Math.abs(end - settings.lanes()) * settings.laneWidth() * 3))
          .withTransitionSide(settings.transitionSide() == 0 ? 1 : settings.transitionSide());
    });
    if (settings.transitioning()) {
      int alignment = settings.transitionSide();
      String alignmentName = switch (alignment) {
        case -2 -> "Left";
        case 2 -> "Right";
        case -1 -> "Centered, extra right";
        default -> "Centered";
      };
      row("Lane alignment: " + alignmentName, () -> settings =
          settings.withTransitionSide(switch (alignment) {
            case 1, 0 -> -2;
            case -2 -> 2;
            case 2 -> -1;
            default -> 1;
          }));
      row("Taper length: " + settings.transitionLength(), () -> settings = settings.withProfile(
          settings.flow(), settings.endLanes(),
          next(settings.transitionLength(), 12, 24, 32, 48, 64, 96, 128, 192, 256)));
    }
    if (source != null) {
      for (int i = 0; i < connected.size(); i++) {
        var neighbor = connected.get(i);
        row("Edit connected section " + (i + 1), () -> AnchorController.edit(neighbor));
      }
      if (ClientRoads.ROADS.containsKey(source.id()))
        row("Delete segment…", () -> FourTools.confirmDelete(Set.of(source.id()), this));
    }
    row("Copy road shape", () -> {
      if (source != null) AnchorController.copiedSettings =
          dev.jonny.createroads.anchor.RoadConstructionPreset.copy(staged());
    });
    if (AnchorController.copiedSettings != null) row("Paste road shape", () -> {
      settings = AnchorController.copiedSettings.settings();
      points = AnchorController.copiedSettings.apply(points);
    });
  }

  private void trafficSide() {
    row(settings.trafficSide() == RoadSettings.TrafficSide.RIGHT ? "Right-hand traffic" : "Left-hand traffic",
        () -> settings = settings.withTrafficSide(settings.trafficSide() == RoadSettings.TrafficSide.RIGHT
            ? RoadSettings.TrafficSide.LEFT : RoadSettings.TrafficSide.RIGHT));
  }

  @Override public void tick() {
    super.tick();
    if (inversionAnchor != null && !MagneticBuild.openAnchor(inversionAnchor)) {
      minecraft.setScreen(new HammerScreen(null));
      return;
    }
    if (tab == 5 && source != null && !trafficSnapshot.equals(junctions())) rebuildWidgets();
    if (tab == 0 && anchorMode != null && minecraft.player != null) {
      var anchor = MagneticBuild.target();
      if (anchor != null && anchorMode != dev.jonny.createroads.magnetic.MagneticAnchorBlock.magnetic(anchor.getBlockState()))
        rebuildWidgets();
    }
  }

  private List<RoadJunction> junctions() {
    return source == null ? List.of() : ClientRoads.ROADS.getOrDefault(source.id(), source).junctions().stream()
        .map(ClientRoads.JUNCTIONS::get).filter(Objects::nonNull).filter(j -> !j.kind().equals("RAMP")).toList();
  }

  private void traffic() {
    if (magnetic != null) {
      magnetic.traffic();
      return;
    }
    var choices = trafficSnapshot = junctions();
    if (!choices.isEmpty()) {
      trafficSelection %= choices.size();
      var junction = choices.get(trafficSelection);
      if (choices.size() > 1) row("Connection " + (trafficSelection + 1) + " / " + choices.size(),
          () -> trafficSelection = (trafficSelection + 1) % choices.size());
      row("Edit intersection markings…", () -> minecraft.setScreen(new IntersectionScreen(junction, this)));
      row("Show lane guides · " + (junction.showLaneGuides() ? "On" : "Off"), () -> {
        var message = new net.minecraft.nbt.CompoundTag();
        message.putString("op", "JUNCTION_MARKINGS");
        message.putUUID("id", junction.id());
        message.put("expected", RoadCodec.junction(junction));
        message.put("junction", RoadCodec.junction(junction.withLaneGuides(!junction.showLaneGuides())));
        RoadController.request(message);
        notice = "Junction guide setting submitted";
      });
    }
    var crossing = source == null ? Optional.<RoadModule>empty() : ClientRoads.MODULES.values().stream()
        .filter(m -> dev.jonny.createroads.crossing.CrossingData.automatic(m) && m.roads().contains(source.id()))
        .findFirst();
    if (crossing.isPresent())
      row("Railway crossing · equipment", () -> notice = "Place gates at both incoming shoulders, facing traffic.");
    row("Travel direction: " + (settings.flow() == 0 ? "Two-way" : settings.flow() > 0 ? "A to B" : "B to A"),
        () -> settings = settings.withProfile(settings.flow() == 0 ? 1 : settings.flow() == 1 ? -1 : 0,
            settings.endLanes(), settings.transitionLength()));
    if (settings.flow() == 0)
      row("Forward lanes: " + settings.forwardCount() + " · Reverse: "
          + (settings.lanes() - settings.forwardCount()), () ->
          settings = settings.withForwardLanes((settings.forwardCount() + 1) % (settings.lanes() + 1)));
    row("Speed limit: " + settings.speedLimit(), () -> settings = new RoadSettings(
        settings.lanes(), settings.laneWidth(), settings.shoulder(), settings.surface(),
        settings.centerMarkings(), settings.edgeMarkings(), settings.grid(), settings.yawStep(),
        settings.verticalGrid(), settings.elevation(), next(settings.speedLimit(), 30, 50, 70, 90, 110, 130),
        settings.junctionMarkings(), settings.trafficSide(), settings.flow(), settings.endLanes(),
        settings.transitionLength(), settings.forwardLanes(), settings.transitionSide()));
    AnchorController.links.stream().filter(link -> ClientRoads.parkingRoad(link.road())).findFirst()
        .ifPresent(link -> row("Parking access: " + parkingAccess, () -> {
          var accessChoices = dev.jonny.createroads.parking.ParkingPorts.Access.values();
          parkingAccess = accessChoices[(parkingAccess.ordinal() + 1) % accessChoices.length];
          settings = dev.jonny.createroads.parking.ParkingPorts.access(settings, parkingAccess, link.point() == 0);
        }));
    row("Background job status", () -> {
      var tag = new net.minecraft.nbt.CompoundTag();
      tag.putString("op", "JOB_STATUS");
      RoadController.request(tag);
    });
    row("Cancel background job", RoadController::cancelQueued);
    row("Redo last edit", () -> FourTools.history("REDO"));
  }

  void newTunnelRoadDimensions(){
    if(source!=null && ClientRoads.ROADS.containsKey(source.id()))return;
    set(settings.lanes(),settings.endLanes(),3.5,.5,settings.surface(),
        settings.grid(),settings.yawStep(),settings.verticalGrid());
  }

  private void set(int count, int end, double width, double shoulder, RoadSettings.Surface surface,
      double grid, int yaw, double vertical) {
    settings = new RoadSettings(count, width, shoulder, surface, settings.centerMarkings(),
        settings.edgeMarkings(), grid, yaw, vertical, settings.elevation(), settings.speedLimit(),
        settings.junctionMarkings(), settings.trafficSide(), settings.flow(), end,
        settings.transitionLength(), Math.min(settings.forwardLanes(), count), settings.transitionSide());
  }

  private void appearanceRows() {
    row("Save as My Road Default",this::saveConstructionDefault);
    row("Copy Appearance", () -> {
      clipboard = new Appearance(paint, settings, magnetic == null ? null : magnetic.palette(),
          List.copyOf(magnetic == null ? attachments : magnetic.decorations));
      notice = "Road appearance copied.";
    });
    if (clipboard == null) return;
    row("Paste: " + new String[]{"Colors and décor","Colors","Décor"}[pasteMode], () -> pasteMode = (pasteMode+1)%3);
    if (pasteMode != 1)
      row(addDecor ? "Décor: Add layers" : "Décor: Replace layers", () -> addDecor = !addDecor);
    row("Preview pasted appearance", this::pasteAppearance);
  }

  boolean magneticPreset() { return magnetic!=null || inversionAnchor!=null; }

  List<RoadModule> presetLayers() {
    return (magnetic==null ? attachments : magnetic.decorations).stream()
        .filter(HammerScreen::copyable).toList();
  }

  void applyPreset(List<RoadModule> modules, boolean append) {
    var layers=magnetic==null?attachments:magnetic.decorations;
    var next=new ArrayList<>(layers.stream().filter(m->append||!copyable(m)).toList());
    UUID roadId=magnetic==null?id():magnetic.roadId();
    for(var module:modules) {
      if(!copyable(module) || module.type().equals(MagneticTruss.TYPE)
          && next.stream().anyMatch(m->m.type().equals(module.type())))continue;
      next.add(new RoadModule(UUID.randomUUID(),module.type(),List.of(roadId),module.parameters()));
    }
    if(next.size()>(magnetic==null?72:16))
      throw new IllegalArgumentException("This would exceed the road's layer limit.");
    layers.clear();
    layers.addAll(next);
    attachmentChanges=true;
    roadside.resetSelection();
    notice="Décor staged. Apply to save the road.";
    rebuildWidgets();
    changed();
  }

  void saveConstructionDefault() {
    if(magnetic!=null)RoadPreferences.saveMagnetic(magnetic.defaultStyle(),magnetic.defaultLaneWidth());
    else if(inversionAnchor!=null) RoadPreferences.saveMagneticSettings(settings);
    else RoadPreferences.saveRegular(settings,paint);
    notice="Saved as your construction default.";
  }

  private void pasteAppearance() {
    int skipped = 0;
    if (pasteMode != 1) {
      var layers = magnetic == null ? attachments : magnetic.decorations;
      var copied = new ArrayList<RoadModule>();
      UUID id = magnetic == null ? id() : magnetic.roadId();
      for (var layer : clipboard.layers) {
        if (!copyable(layer) || magnetic != null && !layer.decorative()
            && !Set.of("street_light", MagneticTruss.TYPE).contains(layer.type())
            || magnetic == null && clipboard.magnetic != null
                && Set.of("roadside","sidewalk","road_sign").contains(layer.type())) {
          skipped++;
          continue;
        }
        if (layer.type().equals(MagneticTruss.TYPE) && (copied.stream().anyMatch(m -> m.type().equals(layer.type()))
            || addDecor && layers.stream().anyMatch(m -> m.type().equals(layer.type())))) {
          skipped++;
          continue;
        }
        copied.add(new RoadModule(UUID.randomUUID(),layer.type(),List.of(id),layer.parameters()));
      }
      var retained = layers.stream().filter(m -> addDecor || !copyable(m)).toList();
      if (retained.size()+copied.size() > (magnetic == null ? 72 : 16))
        throw new IllegalArgumentException("Pasting these layers would exceed the road's attachment limit.");
      layers.clear();
      layers.addAll(retained);
      layers.addAll(copied);
      roadside.resetSelection();
      attachmentChanges = true;
    }
    if (pasteMode != 2) pasteColors();
    notice = skipped == 0 ? "Appearance staged. Apply to save." : "Appearance staged. Skipped " + skipped + " layer(s).";
  }

  static boolean copyable(RoadModule module) {
    return module.decorative() || module.lighting() || module.type().equals(MagneticTruss.TYPE);
  }

  private void pasteColors() {
    var sourcePaint = clipboard.paint;
    var palette = clipboard.magnetic;
    if (magnetic != null) {
      if (palette != null) magnetic.palette(palette);
      else magnetic.regularColors(sourcePaint.asphalt(),sourcePaint.shoulder(),
          dye(sourcePaint.boundary(median(clipboard.settings),clipboard.settings).rgb()),
          sourcePaint.marking(),dye(sourcePaint.boundary(-1,clipboard.settings).rgb()));
      return;
    }
    var boundaries = new HashMap<>(paint.boundaries());
    var colors = new HashMap<>(paint.laneColors());
    if (palette == null) {
      int sourceMedian = median(clipboard.settings), targetMedian = median(settings);
      for (int slot=-2;slot<settings.maxLanes();slot++) {
        if (slot==0) continue;
        int from = slot == targetMedian ? sourceMedian : slot;
        if (from >= clipboard.settings.maxLanes() || slot != targetMedian && slot > 0 && from == sourceMedian)
          continue;
        setBoundaryColor(boundaries,slot,sourcePaint.boundary(from,clipboard.settings).rgb());
      }
      for (int i=0;i<Math.min(settings.maxLanes(),clipboard.settings.maxLanes());i++){
        colors.remove(i);
        if (sourcePaint.laneColors().containsKey(i)) colors.put(i,sourcePaint.laneColors().get(i));
      }
    } else {
      var c = palette.colors();
      for (int slot=-2;slot<settings.maxLanes();slot++) {
        if (slot==0) continue;
        int value = slot < 0 ? c.edge() : slot == median(settings) ? c.median() : c.divider();
        int rgb = value < 0 ? (slot == median(settings) ? 0xffcc46 : 0xe8edf2)
            : RoadPaletteScreen.rgb(DyeColor.byId(value));
        setBoundaryColor(boundaries,slot,rgb);
      }
    }
    int surface = palette == null ? sourcePaint.asphalt() : palette.deck();
    int shoulder = palette == null ? sourcePaint.shoulder() : palette.colors().shoulderSteel();
    paint = new RoadPaint(surface,shoulder,palette == null ? sourcePaint.marking() : palette.colors().divider(),
        palette == null ? sourcePaint.strength() : .78,paint.stripe(),paint.guides(),paint.chevrons(),
        paint.stencils(),boundaries,colors,palette == null ? sourcePaint.leftShoulder() : shoulder,
        palette == null ? sourcePaint.rightShoulder() : shoulder,paint.artwork(),paint.asphaltMaterial());
  }

  private static int median(RoadSettings settings) {
    return Math.clamp(settings.medianBoundary(),1,Math.max(1,settings.maxLanes()-1));
  }

  private void setBoundaryColor(Map<Integer,RoadPaint.Boundary> boundaries,int slot,int rgb) {
    var old = paint.boundary(slot,settings);
    boundaries.put(slot,new RoadPaint.Boundary(old.pattern(),rgb,old.width(),old.dash(),old.gap(),
        old.separation(),old.reverse(),old.visible()));
  }

  private static int dye(int rgb) {
    return Arrays.stream(DyeColor.values()).min(Comparator.comparingInt(color -> {
      int sample = RoadPaletteScreen.rgb(color);
      int r=(sample>>16)-(rgb>>16), g=(sample>>8&255)-(rgb>>8&255), b=(sample&255)-(rgb&255);
      return r*r+g*g+b*b;
    })).orElseThrow().getId();
  }

  private void surface() {
    row("Surface material: " + settings.surface(), () -> {
      var materials = RoadSettings.Surface.values();
      set(settings.lanes(), settings.endLanes(), settings.laneWidth(), settings.shoulder(),
          materials[(settings.surface().ordinal() + 1) % materials.length], settings.grid(),
          settings.yawStep(), settings.verticalGrid());
    });
    row("Copy visual texture…", () -> minecraft.setScreen(new AsphaltMaterialPicker(this, item ->
        paint = paint.withAsphaltMaterial(BuiltInRegistries.BLOCK.getKey(item.getBlock()).toString()))));
    if (!paint.asphaltMaterial().isEmpty())
      row("Reset texture · " + paint.asphaltMaterial(), () -> paint = paint.withAsphaltMaterial(""));
    row("Surface color: " + colorName(paint.asphalt()), () ->
        minecraft.setScreen(new RoadPaletteScreen(this, paint.asphalt(), true, dye ->
            paint = paint.withStyle(dye, paint.shoulder(), paint.marking(), .78, paint.stripe(),
                paint.guides(), paint.chevrons()))));
  }

  private void markings() {
    int maximum = settings.maxLanes();
    markingTarget = Math.min(markingTarget, maximum + 1);
    String marking = switch (markingTarget) {
      case 0 -> "Median";
      case 1 -> "Left edge";
      case 2 -> "Right edge";
      default -> "Divider " + (markingTarget - 2);
    };
    row("Marking target: " + marking, () -> markingTarget = (markingTarget + 1) % (maximum + 2));
    int boundary = switch (markingTarget) {
      case 0 -> Math.clamp(settings.medianBoundary(), 1, Math.max(1, maximum - 1));
      case 1 -> -1;
      case 2 -> -2;
      default -> markingTarget - 2;
    };
    var line = paint.boundary(boundary, settings);
    row("Marking color: #" + String.format(Locale.ROOT, "%06X", line.rgb()), () ->
        minecraft.setScreen(new RoadPaletteScreen(this, selectedPalette(line.rgb()), false, dye ->
            marking(boundary, line.pattern(), RoadPaletteScreen.rgb(DyeColor.byId(dye)),
                line.dash(), line.gap()))));
    var patterns = RoadPaint.Pattern.values();
    markingIcons(patterns, line.pattern(), style -> marking(boundary, style, line.rgb(), line.dash(), line.gap()));
    number("Marking width", line.width(), .03, .5, .025, value ->
        setLine(boundary, new RoadPaint.Boundary(line.pattern(), line.rgb(), value, line.dash(),
            line.gap(), line.separation(), line.reverse(), line.visible())));
    if (line.pattern().name().contains("DASH")) {
      number("Dash length", line.dash(), .25, 24, .25, value ->
          marking(boundary, line.pattern(), line.rgb(), value, line.gap()));
      number("Dash spacing", line.gap(), .25, 24, .25, value ->
          marking(boundary, line.pattern(), line.rgb(), line.dash(), value));
    }
    if (source != null && ClientRoads.ROADS.containsKey(source.id()))
      row("Intersection markings…", () -> IntersectionScreen.open(source));
  }

  private void setLine(int boundary, RoadPaint.Boundary line) {
    var values = new HashMap<>(paint.boundaries());
    values.put(boundary, line);
    paint = paint.withBoundaries(values);
  }

  private void marking(int boundary, RoadPaint.Pattern pattern, int color, double dash, double gap) {
    var values = new HashMap<>(paint.boundaries());
    var old = paint.boundary(boundary, settings);
    values.put(boundary, new RoadPaint.Boundary(pattern, color, old.width(), dash, gap,
        old.separation(), old.reverse(), pattern != RoadPaint.Pattern.NONE));
    paint = paint.withBoundaries(values);
  }

  private void inversionRows() {
    row("Preset · " + inversion.preset().label, () -> choosingInversion = !choosingInversion);
    if (choosingInversion) {
      for (var preset : MagneticInversion.Preset.values())
        choice(preset.label,preset == inversion.preset(),() -> {
          inversion = preset.defaults();
          choosingInversion = false;
        });
      return;
    }
    number("Length",inversion.length(),MagneticInversion.MIN_LENGTH,MagneticInversion.MAX_LENGTH,1,
        value -> inversion = new MagneticInversion(inversion.preset(),value,inversion.height(),
            inversion.sideways(),inversion.mirrored()));
    number("Height",inversion.height(),inversion.preset().minimumHeight(),MagneticInversion.MAX_HEIGHT,1,
        value -> inversion = new MagneticInversion(inversion.preset(),inversion.length(),value,
            inversion.sideways(),inversion.mirrored()));
    number("Sideways span",inversion.sideways(),inversion.preset().minimumSideways(),MagneticInversion.MAX_SIDEWAYS,1,
        value -> inversion = new MagneticInversion(inversion.preset(),inversion.length(),inversion.height(),
            value,inversion.mirrored()));
    row("Mirror · " + (inversion.mirrored() ? "On" : "Off"), () ->
        inversion = new MagneticInversion(inversion.preset(),inversion.length(),inversion.height(),
            inversion.sideways(),!inversion.mirrored()));
    try {
      var exit = inversion.suggestedEnd(MagneticTrack.Port.of(inversionAnchor));
      var pos = exit.anchor();
      row("B · " + pos.toShortString() + " · " + exit.mount().getName(), () ->
          notice = "Anchor B is placed automatically · yaw " + (int)exit.yaw() + "°");
    } catch (IllegalArgumentException invalid) {
      row("Anchor orientation", () -> notice = invalid.getMessage());
    }
  }

  private void updateInversionPreview() {
    var first = MagneticTrack.Port.of(inversionAnchor);
    var key = List.of(first,inversion,settings,MagneticNetwork.clientRevision(minecraft.level));
    if (key.equals(inversionPreviewKey)) return;
    inversionPreviewKey = key;
    try {
      var draft = MagneticBuild.inversionPreview(first,inversion.suggestedEnd(first),inversion,settings);
      geometry(MagneticNetwork.previewMesh(minecraft.level,draft,MagneticRenderer::approach),
          List.of(draft.frames.getFirst().position(),draft.frames.getLast().position()));
      notice = "";
    } catch (IllegalArgumentException invalid) {
      geometry(List.of(),List.of());
      notice = invalid.getMessage();
    }
  }

  private static int selectedPalette(int rgb) {
    for (var color : DyeColor.values())
      if (RoadPaletteScreen.rgb(color) == rgb) return color.getId();
    return -1;
  }
  private static String colorName(int dye) { return dye < 0 ? "Default" : DyeColor.byId(dye).getName(); }

  @Override protected void apply() {
    if (tab == 6) {
      MagneticBuild.confirmInversion(inversionAnchor,inversion,settings);
      return;
    }
    if (magnetic != null) { magnetic.apply(); return; }
    if (!settings.valid()) throw new IllegalArgumentException("Invalid road settings.");
    if (source == null) {
      RoadController.settings = settings;
      RoadController.futurePaint = paint;
      RoadController.futureAttachments = List.copyOf(attachments);
      onClose();
      return;
    }
    var road = staged();
    var problem = LaneTransitions.problem(road);
    if (!problem.isEmpty()) throw new IllegalArgumentException(problem);
    var command = AnchorController.command(road);
    if (ClientRoads.ROADS.containsKey(road.id())) command.putString("op", "UPDATE");
    command.putBoolean("sectionEdit", true);
    if (attachmentChanges || !ClientRoads.ROADS.containsKey(road.id()) && !attachments.isEmpty()) {
      command.putBoolean("replaceAttachments", true);
      var list = new ListTag();
      attachments.forEach(module -> list.add(RoadCodec.module(module)));
      command.put("modules", list);
    }
    minecraft.setScreen(new VegetationConfirmScreen(this, road, command));
  }

  @Override protected void undo() {
    if (magnetic != null) magnetic.undo();
    else super.undo();
  }

  @Override public void onClose() {
    if (magnetic != null) magnetic.close();
    else AnchorController.cancel();
    super.onClose();
  }
}
