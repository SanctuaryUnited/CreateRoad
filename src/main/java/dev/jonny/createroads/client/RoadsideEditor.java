package dev.jonny.createroads.client;

import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.module.TunnelProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.jonny.createroads.module.MagneticTruss;
import dev.jonny.createroads.module.DynamicSupports;
import dev.jonny.createroads.module.DynamicSupports.Option;
import java.util.function.IntConsumer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.DyeColor;

/** The common layer editor. Presets carry the parameters understood by each road renderer. */
final class RoadsideEditor {
  private record Preset(String label, String type, Map<String,String> conventional, Map<String,String> magnetic) {
    Map<String,String> parameters(boolean magneticRoad) { return magneticRoad ? magnetic : conventional; }
  }

  private static final List<Preset> CATALOG = List.of(
      new Preset("Guardrail", "guardrail", Map.of("decorStyle","STEEL"), guardrail(0x657b90,0x6ff6e7,12)),
      new Preset("Race crash barrier", "barrier", Map.of("decorStyle","SOLID","color","15385508"), light(0x888e9a,0x60d8fb,12)),
      new Preset("Race tire barrier", "barrier", Map.of("decorStyle","TIRES","color","2631720"), null),
      new Preset("Race rumble curb", "curb", Map.of("decorStyle","RACE_CURB","color","14426931","secondaryColor","15790320","spacing","2"), null),
      new Preset("Race painted curb", "curb", Map.of("decorStyle","RACE_PAINT","color","14426931","secondaryColor","15790320","spacing","2"), null),
      new Preset("Race floodlamp", "street_light", Map.of("lightStyle","FLOOD","height","7","spacing","24"), null),
      new Preset("Race floodlamp bank", "street_light", Map.of("lightStyle","FLOOD_BANK","height","10","spacing","32"), null),
      new Preset("Barrier", "barrier", Map.of("decorStyle","SOLID"), light(0x526271,0x3dcfff,12)),
      new Preset("Streetlight", "street_light", Map.of("lightStyle","SINGLE_ARM","spacing","16"), light(0x5c6b7b,0xc8fdff,16)),
      new Preset("Metal railing", "fence", Map.of("decorStyle","STEEL"), light(0x59648e,0x9c86ff,12)),
      new Preset("Lantern streetlight", "street_light", Map.of("lightStyle","LANTERN"), null),
      new Preset("Tunnel lighting", "tunnel_light", Map.of("lightStyle","CROWN_STRIP","spacing","6"), null),
      new Preset("Wood fence", "fence", Map.of("decorStyle","WOOD_POST"), null),
      new Preset("Reflector posts", "guardrail", Map.of("decorStyle","BOLLARD"), null),
      new Preset("Directional panel", "road_sign", null, light(0x455768,0xffb944,8)),
      new Preset("Bridge Deck", "overpass", Map.of("deckExtra","2","deckThickness","0.75",
          "spacing","16","supportWidth","1.5","supportMode","AUTO"), null),
      new Preset("Structural Truss", MagneticTruss.TYPE, support(false), support(false)),
      new Preset("X Structural Truss", MagneticTruss.TYPE, support(true), support(true)),
      new Preset("Support ribs", "roadside", null, light(0x718599,0x48dee9,3)),
      new Preset("Continuous LED strip", "sidewalk", null, light(0x3b5670,0x44ecff,12)));

  private final HammerScreen screen;
  private final UUID road;
  private final List<RoadModule> layers;
  private final boolean magnetic;
  private final Runnable changed;
  private final List<Preset> presets;
  private int preset;
  private int selected;
  private boolean overhead;

  RoadsideEditor(HammerScreen screen, UUID road, List<RoadModule> layers, boolean magnetic, Runnable changed) {
    this.screen = screen;
    this.road = road;
    this.layers = layers;
    this.magnetic = magnetic;
    this.changed = changed;
    presets = CATALOG.stream().filter(option -> option.parameters(magnetic) != null).toList();
  }

  private static Map<String,String> support(boolean x) {
    return Map.of("spacing","5","supportPlacement","UNDER_DECK","trussBracing",x ? "X" : "REGULAR");
  }

  private static Map<String,String> guardrail(int color,int lens,int spacing) {
    var settings = new HashMap<>(light(color,lens,spacing));
    settings.put("decorStyle","STEEL");
    return Map.copyOf(settings);
  }

  private static Map<String,String> light(int color, int lens, int spacing) {
    return Map.of("color",Integer.toString(color),"secondaryColor",Integer.toString(lens),
        "spacing",Integer.toString(spacing));
  }

  void resetSelection() { selected = 0; }

  private static boolean structural(String type) {
    return type.equals(MagneticTruss.TYPE) || type.equals("tunnel") || type.equals("tunnel_light")
        || type.equals("overpass");
  }

  void contents(boolean structures) {
    var available = presets.stream().filter(p -> structural(p.type) == structures).toList();
    if (!available.contains(presets.get(preset))) preset = presets.indexOf(available.getFirst());
    if(structures && !magnetic)screen.row("Tunnel and Retaining Walls",()->{
      for(int i=0;i<layers.size();i++) if(layers.get(i).type().equals("tunnel")){
        selected=i;
        return;
      }
      add("tunnel",Map.of("style","STANDARD_TUNNEL","height","5"));
      screen.newTunnelRoadDimensions();
    });
    var choice = presets.get(preset);
    int structure = java.util.stream.IntStream.range(0,layers.size())
        .filter(i -> layers.get(i).type().equals(MagneticTruss.TYPE)).findFirst().orElse(-1);
    if (structures) screen.row("Support & Truss", () -> {
      if (structure >= 0) selected = structure;
      else add(MagneticTruss.TYPE,support(false));
    });
    var active = new BitSet();
    for (int i = 0; i < available.size(); i++) {
      var option = available.get(i);
      if (layers.stream().anyMatch(l -> l.type().equals(option.type)
          && (!DynamicSupports.configured(l) || DynamicSupports.range(l) > 0))) active.set(i);
    }
    screen.icons(available.stream().map(option -> icon(option)).toList(),
        available.stream().map(Preset::label).toList(), active, available.indexOf(choice),
        i -> {
          preset = presets.indexOf(available.get(i));
          for (int at = 0; at < layers.size(); at++) {
            if (!layers.get(at).type().equals(available.get(i).type)) continue;
            selected = at;
            break;
          }
        });
    screen.row("Add " + choice.label, () -> {
      if (structure >= 0 && choice.type.equals(MagneticTruss.TYPE)) {
        selected = structure;
        replaceStyle(layers.get(structure),choice);
      } else if (choice.type.equals("tunnel_light")) {
        var styles=tunnelLightStyles();
        if (styles.isEmpty()) throw new IllegalArgumentException("Add an enclosed tunnel or a Wall Cut first.");
        add(choice.type,Map.of("lightStyle",styles.getFirst(),"spacing","6"));
      } else add(choice.type,choice.parameters(magnetic));
    });
    var matching = java.util.stream.IntStream.range(0, layers.size())
        .filter(i -> structural(layers.get(i).type()) == structures).boxed().toList();
    if (matching.isEmpty()) return;
    if (!matching.contains(selected)) selected = matching.getFirst();
    var layer = layers.get(selected);
    int index = matching.indexOf(selected);
    screen.row("Layer " + (index + 1) + " / " + matching.size() + " · "
            + (layer.layerName().isEmpty()?label(layer):layer.layerName()),
        () -> selected = matching.get((index + 1) % matching.size()));
    boolean truss = layer.type().equals(MagneticTruss.TYPE);
    boolean barrier = magnetic && layer.type().equals("barrier");
    if (layer.decorative() || layer.type().equals("street_light") || truss)
      screen.row("Apply preset to layer", () -> replaceStyle(layer,choice));
    if (!truss && !layer.type().equals("tunnel") && !layer.type().equals("overpass")) screen.row("Edge: " + layer.side(), () -> parameter(layer,"side",
        switch (layer.side()) { case "LEFT" -> "RIGHT"; case "RIGHT" -> "BOTH"; default -> "LEFT"; }));
    screen.number("Start %", 100 * layer.from(), 0, Math.max(0, 100 * layer.to() - 1), 5,
        value -> parameter(layer, "from", Double.toString(value / 100)));
    screen.number("End %", 100 * layer.to(), Math.min(100, 100 * layer.from() + 1), 100, 5,
        value -> parameter(layer, "to", Double.toString(value / 100)));
    if (!truss && !barrier && (magnetic || layer.lighting()))
      screen.number("Spacing", layer.spacing(), 1, 128, 1,
          value -> parameter(layer, "spacing", Double.toString(value)));
    if (truss) supportControls(layer);
    if (layer.type().equals("overpass")) bridgeControls(layer);
    if(layer.type().equals("tunnel"))tunnelControls(layer);
    if(layer.type().equals("tunnel_light"))tunnelLightControls(layer);
    if(!magnetic && layer.lightStyle().startsWith("FLOOD")) {
      var modes=List.of("RACE_SKY","DAYLIGHT","ALWAYS");
      screen.row("Floodlamp mode: "+layer.lightMode().replace('_',' '),
          ()->parameter(layer,"lightMode",modes.get((modes.indexOf(layer.lightMode())+1)%modes.size())));
    }
    if(layer.type().equals("street_light"))screen.row("Brightness: "+layer.brightness(),
        ()->parameter(layer,"brightness",Integer.toString((int)ToolPanelScreen.next(layer.brightness(),4,8,12,15))));
    if (!truss && (magnetic || layer.decorative()))
      color(layer,barrier ? "Barrier steel" : "Primary color","color",(int)layer.value("color",magnetic ? 0x617588 : layer.decorationColor()));
    if (layer.decorationStyle().equals("RACE_CURB") || layer.decorationStyle().equals("RACE_PAINT"))
      color(layer,"Alternate curb color","secondaryColor",(int)layer.value("secondaryColor",0xf0f0f0));
    else if (magnetic && !truss)
      color(layer,barrier ? "Barrier LEDs" : "Light color","secondaryColor",(int)layer.value("secondaryColor",0x46e7f3));
    screen.row("Rename layer…",()->net.minecraft.client.Minecraft.getInstance().setScreen(new LayerNameScreen(screen,
        layer.layerName(),name->parameter(layer,"layerName",name))));
    if(HammerScreen.copyable(layer)) {
      screen.row(layer.enabled()?"Disable layer":"Enable layer",
          ()->parameter(layer,"enabled",Boolean.toString(!layer.enabled())));
      if(layer.decorative() || layer.type().equals("street_light"))
        screen.number("Edge offset",layer.edgeOffset(),-4,4,.25,
            value->parameter(layer,"edgeOffset",Double.toString(value)));
      if(!truss)screen.row("Duplicate layer",()->duplicate(layer,layer.side()));
      if(!truss && layer.side().equals("BOTH")
          && (layer.decorative() || layer.type().equals("street_light")))
        screen.row("Split Left / Right",()->{
          assertRoom();
          parameter(layer,"side","LEFT");
          duplicate(layer,"RIGHT");
        });
    }
    if(index>0)screen.row("Move layer up",()->shift(matching.get(index-1)));
    if(index+1<matching.size())screen.row("Move layer down",()->shift(matching.get(index+1)));
    screen.row("Remove layer", () -> {
      layers.remove(selected);
      selected = Math.max(0,selected-1);
      changed.run();
    });
  }

  private void assertRoom() {
    if(layers.size()>=(magnetic?16:72))throw new IllegalArgumentException("This road has reached its layer limit.");
  }

  private void duplicate(RoadModule layer,String side) {
    assertRoom();
    var parameters=new HashMap<>(layer.parameters());
    parameters.put("side",side);
    var copy=new RoadModule(UUID.randomUUID(),layer.type(),List.of(road),parameters,List.of());
    copy.validate();
    layers.add(++selected,copy);
    changed.run();
  }

  private void shift(int index) {
    Collections.swap(layers,selected,index);
    selected=index;
    changed.run();
  }

  private static net.minecraft.world.item.ItemStack icon(Preset preset) {
    var item = switch (preset.label()) {
      case "Streetlight" -> net.minecraft.world.item.Items.END_ROD;
      case "Lantern streetlight" -> net.minecraft.world.item.Items.LANTERN;
      case "Guardrail" -> net.minecraft.world.item.Items.IRON_BARS;
      case "Barrier" -> net.minecraft.world.item.Items.LIGHT_GRAY_CONCRETE;
      case "Bridge Deck" -> net.minecraft.world.item.Items.SMOOTH_STONE_SLAB;
      case "Metal railing" -> net.minecraft.world.item.Items.CHAIN;
      case "Wood fence" -> net.minecraft.world.item.Items.OAK_FENCE;
      case "Reflector posts" -> net.minecraft.world.item.Items.REDSTONE_TORCH;
      case "Directional panel" -> net.minecraft.world.item.Items.GLOW_ITEM_FRAME;
      case "Tunnel lighting" -> net.minecraft.world.item.Items.SEA_LANTERN;
      case "Continuous LED strip" -> net.minecraft.world.item.Items.CYAN_STAINED_GLASS_PANE;
      default -> net.minecraft.world.item.Items.IRON_BLOCK;
    };
    return new net.minecraft.world.item.ItemStack(item);
  }

  private void add(String type, Map<String,String> defaults) {
    if (layers.size() >= (magnetic ? 16 : 72))
      throw new IllegalArgumentException("Attachment limit reached.");
    var parameters = new HashMap<>(defaults);
    parameters.put("side","BOTH");
    var module = new RoadModule(UUID.randomUUID(),type,List.of(road),parameters);
    module.validate();
    layers.add(module);
    selected = layers.size()-1;
    changed.run();
  }

  private void bridgeControls(RoadModule layer) {
    screen.number("Deck extension", layer.deckExtra(), 0, 16, .25,
        value -> parameter(layer,"deckExtra",Double.toString(value)));
    screen.number("Deck thickness", layer.deckThickness(), .2, 4, .1,
        value -> parameter(layer,"deckThickness",Double.toString(value)));
    screen.number("Pier spacing", layer.spacing(), 1, 128, 1,
        value -> parameter(layer,"spacing",Double.toString(value)));
    screen.number("Pier width", layer.supportWidth(), .25, 4, .25,
        value -> parameter(layer,"supportWidth",Double.toString(value)));
    screen.row("Piers · " + (layer.stackedSupports() ? "Stacked" : layer.autoSupports() ? "Find ground" : "Fixed length"),
        () -> parameter(layer,"supportMode",layer.stackedSupports() ? "AUTO"
            : layer.autoSupports() ? "MANUAL" : "STACKED"));
    if (layer.deckExtra() > 0)
      screen.number("Guardrail setback", layer.railSetback(), 0, layer.deckExtra(), .25,
          value -> parameter(layer,"railSetback",Double.toString(value)));
    screen.row("Under-Deck Lights · " + (layer.deckLights() ? "On" : "Off"),
        () -> parameter(layer,"deckLights",Boolean.toString(!layer.deckLights())));
    if (layer.deckLights()) {
      screen.number("Light spacing", layer.deckLightSpacing(), 2, 64, 1,
          value -> parameter(layer,"deckLightSpacing",Double.toString(value)));
      screen.number("Light level", layer.brightness(), 1, 15, 1,
          value -> parameter(layer,"brightness",Integer.toString((int)value)));
    }
    if (!layer.autoSupports() && !layer.stackedSupports())
      screen.number("Pier length", layer.supportLength(), 1, 60000000, 1,
          value -> parameter(layer,"supportLength",Double.toString(value)));
  }

  private void supportControls(RoadModule layer) {
    if (!DynamicSupports.configured(layer)) {
      var legacy = MagneticTruss.mode(layer);
      screen.row("Support Placement: Legacy · " + legacy.label, () -> parameter(layer,"supportPlacement",
          switch (legacy) {
            case NONE -> "NONE";
            case AUTO -> "UNDER_DECK";
            case PREFER_OVERHEAD -> "BOTH";
            case OVERHEAD_ONLY -> "OVERHEAD";
          }));
      screen.row("Truss depth: " + MagneticTruss.depth(layer), () -> parameter(layer,"trussDepth",Double.toString(
          ToolPanelScreen.next(MagneticTruss.depth(layer),.4,.65,.85,1.2,1.6,2,3))));
      screen.row("Mounts: " + legacy.label, () -> parameter(layer,"trussMode",legacy.next().name()));
      screen.row("Search range: " + MagneticTruss.range(layer), () -> parameter(layer,"trussRange",
          Double.toString(ToolPanelScreen.next(MagneticTruss.range(layer),8,16,24,32,48,64,96,128))));
      color(layer,"Beam color","color",(int)layer.value("color",MagneticTruss.BEAM_COLOR));
      color(layer,"Mount color","secondaryColor",(int)layer.value("secondaryColor",MagneticTruss.MOUNT_COLOR));
      return;
    }
    var placement = DynamicSupports.placement(layer);
    screen.row("Support Placement: " + placement.label, () -> parameter(layer,"supportPlacement",placement.next().name()));
    if (placement == DynamicSupports.Placement.NONE) return;
    boolean match = DynamicSupports.match(layer);
    if (placement == DynamicSupports.Placement.BOTH) {
      screen.row("Match Both Sides: " + (match ? "On" : "Off"),
          () -> parameter(layer,"matchSupports",Boolean.toString(!match)));
      if (!match) screen.row(overhead ? "Overhead Support Settings" : "Under-Deck Support Settings",
          () -> overhead = !overhead);
    }
    boolean useOverhead = placement == DynamicSupports.Placement.OVERHEAD
        || placement == DynamicSupports.Placement.BOTH && overhead && !match;
    String key = DynamicSupports.key(useOverhead);
    var profile = DynamicSupports.profile(layer,useOverhead);
    screen.row("Support style: " + profile.style(), () -> profile(layer,key,profile,Option.STYLE,
        (profile.style().ordinal()+1)%DynamicSupports.Style.values().length));
    metric(layer,key,profile,"Support spacing",Option.SPACING,profile.spacing(),3,4,5,6,8,12,16,24,32);
    metric(layer,key,profile,"Maximum extension",Option.RANGE,profile.range(),4,8,16,24,32,48,64,80,96,112,128);
    screen.row("Support thickness: " + profile.thickness(), () -> profile(layer,key,profile,Option.THICKNESS,
        (int)ToolPanelScreen.next(Math.round(profile.thickness()*100),12,18,24,32,40,48,60)));
    screen.row("Mount style: " + profile.mount(), () -> profile(layer,key,profile,Option.MOUNT,
        (profile.mount().ordinal()+1)%DynamicSupports.MountStyle.values().length));
    color("Primary color",profile.primary(),rgb -> profile(layer,key,profile,Option.PRIMARY,rgb));
    color("Secondary color",profile.secondary(),rgb -> profile(layer,key,profile,Option.SECONDARY,rgb));
    toggle(layer,key,profile,"Regular truss beams",Option.BEAMS);
    toggle(layer,key,profile,"X-pattern truss beams",Option.X);
    toggle(layer,key,profile,"Cross-deck reinforcement",Option.CROSS);
    toggle(layer,key,profile,"Side X-bracing",Option.SIDE_X);
  }

  private void metric(RoadModule layer,String key,DynamicSupports.Profile profile,String label,Option option,
      int current,double... values) {
    screen.number(label, current, values[0], values[values.length - 1], 1,
        value -> profile(layer,key,profile,option,(int)Math.round(value)));
  }

  private void toggle(RoadModule layer,String key,DynamicSupports.Profile profile,String label,Option option) {
    screen.row(label + ": " + (profile.enabled(option) ? "On" : "Off"),
        () -> profile(layer,key,profile,option,0));
  }

  private void profile(RoadModule layer,String key,DynamicSupports.Profile profile,Option option,int value) {
    parameter(layer,key,profile.with(option,value).encode());
  }

  private void tunnelControls(RoadModule layer) {
    screen.row("Tunnel Profile: "+tunnelLabel(layer),()->{
      var next=switch(layer.style()){
        case STANDARD_TUNNEL -> RoadModule.TunnelStyle.WALL_CUT;
        case WALL_CUT -> RoadModule.TunnelStyle.CUBED_TUNNEL;
        case CUBED_TUNNEL -> RoadModule.TunnelStyle.WALL_RETAINED;
        default -> RoadModule.TunnelStyle.STANDARD_TUNNEL;
      };
      var parameters=new HashMap<>(layer.parameters());
      parameters.put("style",next.name());
      parameters.put("height",Integer.toString(Math.clamp((int)Math.round(layer.height()),3,16)));
      replace(new RoadModule(layer.id(),layer.type(),layer.roads(),parameters));
    });
    if(TunnelProfile.gallery(layer)){
      var cut=layer.parameters().getOrDefault("cutSides","RIGHT");
      screen.row("Open Sides: "+switch(cut){case "LEFT"->"Left";case "BOTH"->"Both";default->"Right";},
          ()->parameter(layer,"cutSides",switch(cut){case "RIGHT"->"LEFT";case "LEFT"->"BOTH";default->"RIGHT";}));
    }
    if(!TunnelProfile.retained(layer))screen.row("Interior Height: "+layer.height()+" blocks",()->{
      int maximum=TunnelProfile.modern(layer)?16:12;
      parameter(layer,"height",Integer.toString(layer.height()>=maximum?3:(int)layer.height()+1));
    });
    if(TunnelProfile.modern(layer)){
      if(!TunnelProfile.retained(layer)&&layer.enclosed()) {
        boolean enabled=Boolean.parseBoolean(layer.parameters().getOrDefault("roofSupports","false"));
        screen.row("Roof Supports: "+(enabled?"On":"Off"),()->parameter(layer,"roofSupports",Boolean.toString(!enabled)));
        if(enabled) {
          screen.row("Roof Support Spacing: "+layer.value("roofSpacing",8)+" blocks",
              ()->parameter(layer,"roofSpacing",Double.toString(ToolPanelScreen.next(layer.value("roofSpacing",8),4,6,8,12,16,24,32))));
          color(layer,"Roof Support Color","roofColor",(int)layer.value("roofColor",0xaeb2b8));
        }
      }
      String texture=TunnelProfile.texture(layer);
      var minecraft=Minecraft.getInstance();
      screen.row("Copycat Wall Texture: "+texture.replace("minecraft:",""),()->minecraft.setScreen(
          new AsphaltMaterialPicker(screen,item->parameter(layer,"wallTexture",
              BuiltInRegistries.BLOCK.getKey(item.getBlock()).toString()))));
      if(!texture.equals(TunnelProfile.DEFAULT_TEXTURE))
        screen.row("Reset Texture",()->parameter(layer,"wallTexture",TunnelProfile.DEFAULT_TEXTURE));
    }
  }

  private List<String> tunnelLightStyles(){
    for(var shell:layers){
      if(!shell.type().equals("tunnel")||TunnelProfile.retained(shell))continue;
      if(TunnelProfile.gallery(shell))
        return List.of("RECESSED_STRIP","CEILING_PANEL","PIER_LIGHT","WALL_FIXTURE");
      if(TunnelProfile.flat(shell)) return List.of("RECESSED_STRIP","CEILING_PANEL","WALL_FIXTURE");
      if(TunnelProfile.modern(shell)) return List.of("CROWN_STRIP","WALL_FIXTURE");
      return List.of("CEILING_STRIP","WALL_STRIP","BULKHEAD");
    }
    return List.of();
  }

  private void tunnelLightControls(RoadModule layer){
    var styles=tunnelLightStyles();
    if(!styles.isEmpty())screen.row("Fixture: "+fixtureLabel(layer.lightStyle()),()->parameter(layer,"lightStyle",
        styles.get((styles.indexOf(layer.lightStyle())+1)%styles.size())));
    screen.row("Brightness: "+layer.brightness(),()->parameter(layer,"brightness",
        Integer.toString((int)ToolPanelScreen.next(layer.brightness(),4,8,12,15))));
  }

  private static String fixtureLabel(String style){
    return switch(style){
      case "CROWN_STRIP" -> "Crown strip";
      case "WALL_FIXTURE" -> "Compact wall fixture";
      case "RECESSED_STRIP" -> "Recessed ceiling strip";
      case "CEILING_PANEL" -> "Flat ceiling panel";
      case "PIER_LIGHT" -> "Pier-mounted light";
      default -> style.replace('_',' ');
    };
  }

  private static String tunnelLabel(RoadModule layer){
    return switch(layer.style()){
      case STANDARD_TUNNEL -> "Standard Tunnel";
      case WALL_CUT -> "Wall Cut";
      case CUBED_TUNNEL -> "Cubed Tunnel";
      case WALL_RETAINED -> "Wall Retained";
      default -> layer.style().name().replace('_',' ');
    };
  }

  private String label(RoadModule layer) {
    if(layer.type().equals("tunnel"))return tunnelLabel(layer);
    if(layer.type().equals("tunnel_light"))return fixtureLabel(layer.lightStyle());
    if (layer.type().equals(MagneticTruss.TYPE))
      return "Support & Truss";
    for (var option : presets) {
      if (!option.type.equals(layer.type())) continue;
      var parameters = option.parameters(magnetic);
      if (magnetic || parameters.entrySet().stream().allMatch(entry ->
          entry.getValue().equals(layer.parameters().get(entry.getKey())))) return option.label;
    }
    return layer.type().replace('_',' ');
  }

  private void color(RoadModule layer, String name, String key, int rgb) {
    color(name,rgb,value -> parameter(layer,key,Integer.toString(value)));
  }

  private void color(String name,int rgb,IntConsumer apply) {
    int current = -1;
    for (var dye : DyeColor.values()) if (RoadPaletteScreen.rgb(dye) == rgb) current = dye.getId();
    int selectedColor = current;
    screen.row(name + ": #" + String.format(Locale.ROOT,"%06X",rgb), () ->
        Minecraft.getInstance().setScreen(new RoadPaletteScreen(screen,selectedColor,false,
            dye -> apply.accept(RoadPaletteScreen.rgb(DyeColor.byId(dye))))));
  }

  private void replaceStyle(RoadModule old, Preset choice) {
    if (choice.type.equals(MagneticTruss.TYPE) && !old.type().equals(MagneticTruss.TYPE)
        && layers.stream().anyMatch(m -> m.type().equals(MagneticTruss.TYPE)))
      throw new IllegalArgumentException("Select the existing Support & Truss layer.");
    if (old.type().equals(MagneticTruss.TYPE) && choice.type.equals(MagneticTruss.TYPE)) {
      var params = new HashMap<>(old.parameters());
      boolean x = choice.parameters(magnetic).getOrDefault("trussBracing","REGULAR").equals("X");
      params.put("trussBracing",x ? "X" : "REGULAR");
      if (DynamicSupports.configured(old))
        for (boolean upper : new boolean[]{false,true}) {
          var profile = DynamicSupports.storedProfile(old,upper);
          params.put(DynamicSupports.key(upper),new DynamicSupports.Profile(profile.style(),profile.spacing(),
              profile.range(),profile.thickness(),profile.mount(),profile.primary(),profile.secondary(),x ? 15 : 1).encode());
        }
      replace(new RoadModule(old.id(),old.type(),old.roads(),params,old.piers()));
      return;
    }
    var parameters = new HashMap<>(old.parameters());
    parameters.remove("decorStyle");
    parameters.remove("lightStyle");
    parameters.keySet().removeAll(Set.of("trussDepth","trussMode","trussRange","trussBracing","supportPlacement",
        "matchSupports","underDeckSupport","overheadSupport"));
    if (old.type().equals(MagneticTruss.TYPE) != choice.type.equals(MagneticTruss.TYPE)) {
      parameters.remove("color");
      parameters.remove("secondaryColor");
    }
    if (choice.type.equals(MagneticTruss.TYPE)) parameters.put("side","BOTH");
    parameters.putAll(choice.parameters(magnetic));
    replace(new RoadModule(old.id(),choice.type,old.roads(),parameters,old.piers()));
  }

  private void parameter(RoadModule layer, String key, String value) {
    var parameters = new HashMap<>(layer.parameters());
    parameters.put(key,value);
    if(key.equals("deckExtra") && Double.parseDouble(value)<layer.railSetback())
      parameters.put("railSetback",value);
    replace(new RoadModule(layer.id(),layer.type(),layer.roads(),parameters,layer.piers(),
        key.equals("from")||key.equals("to")?List.of():layer.cutWall()));
  }

  private void replace(RoadModule layer) {
    layer.validate();
    layers.set(selected,layer);
    changed.run();
  }
}
