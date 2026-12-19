package dev.jonny.createroads.client;

import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.module.RoadAttachments;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.neoforged.fml.loading.FMLPaths;

/** Local construction preferences, copied into authoritative road drafts on apply. */
public final class RoadPreferences {
  private static final Path FILE=FMLPaths.CONFIGDIR.get().resolve("create-roads-presets.snbt");
  private static CompoundTag data=load();
  private RoadPreferences() {}

  private static CompoundTag load() {
    try {
      if(Files.isRegularFile(FILE) && Files.size(FILE)<2_000_000)
        return TagParser.parseTag(Files.readString(FILE));
    } catch(Exception failure) {
      dev.jonny.createroads.CreateRoads.LOGGER.warn("Could not read local road presets",failure);
    }
    return new CompoundTag();
  }

  private static void commit(CompoundTag next) {
    Path temp=null;
    try {
      Files.createDirectories(FILE.getParent());
      temp=Files.createTempFile(FILE.getParent(),"roads-presets-",".snbt");
      Files.writeString(temp,next.toString());
      try { Files.move(temp,FILE,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
      catch(AtomicMoveNotSupportedException ex) { Files.move(temp,FILE,StandardCopyOption.REPLACE_EXISTING); }
      data=next;
    } catch(java.io.IOException failure) {
      throw new IllegalArgumentException("Could not save road preferences.",failure);
    } finally {
      if(temp!=null)try{Files.deleteIfExists(temp);}catch(java.io.IOException ignored){}
    }
  }

  private static String key(boolean magnetic) { return magnetic?"magnetic":"regular"; }
  private static CompoundTag profile(boolean magnetic) { return data.getCompound(key(magnetic)); }

  private static void update(boolean magnetic, java.util.function.Consumer<CompoundTag> edit) {
    var next=data.copy();
    var profile=next.getCompound(key(magnetic));
    edit.accept(profile);
    next.put(key(magnetic),profile);
    commit(next);
  }

  static void loadRegularForNewAnchor() {
    var saved=profile(false);
    if(saved.contains("settings",Tag.TAG_COMPOUND)) {
      RoadController.settings=regularSettings();
      RoadController.futurePaint=regularPaint();
    }
    if(!defaultName(false).isEmpty())RoadController.futureAttachments=defaultLayers(false);
  }

  static RoadSettings regularSettings() {
    var p=profile(false);
    try {
      if(p.contains("settings",Tag.TAG_COMPOUND)) {
        var setting=RoadCodec.settings(p.getCompound("settings"));
        if(setting.valid())return setting;
      }
    } catch(RuntimeException invalid) {}
    return RoadSettings.defaults();
  }

  static RoadPaint regularPaint() {
    try {
      if(profile(false).contains("paint",Tag.TAG_COMPOUND))
        return RoadCodec.paint(profile(false).getCompound("paint"));
    } catch(RuntimeException invalid) {}
    return RoadPaint.defaults();
  }

  static void saveRegular(RoadSettings settings,RoadPaint paint) {
    update(false,p->{p.put("settings",RoadCodec.settings(settings));p.put("paint",RoadCodec.paint(paint));});
  }

  static void saveMagnetic(MagneticTrack.Style style,double laneWidth) {
    update(true,p->{
      p.put("style",style.withDecorations(List.of()).save());
      p.putDouble("laneWidth",laneWidth);
    });
  }

  static void saveMagneticSettings(RoadSettings s) {
    saveMagnetic(new MagneticTrack.Style(s.lanes(),-1,s.lanes()>1,null,false,
        s.endLanes(),Math.max(1,s.transitionSide()),s.transitionLength(),List.of()).withShoulder(s.shoulder()),
        s.laneWidth());
  }

  private static MagneticTrack.Style storedStyle() {
    try {
      var p=profile(true);
      return p.contains("style",Tag.TAG_COMPOUND)?MagneticTrack.Style.load(p.getCompound("style")):null;
    } catch(RuntimeException invalid) { return null; }
  }

  static RoadSettings magneticSettings(RoadSettings fallback) {
    var style=storedStyle();
    if(style==null)return fallback;
    double width=profile(true).getDouble("laneWidth");
    if(!Double.isFinite(width)||width<1||width>8)width=fallback.laneWidth();
    return new RoadSettings(style.lanes(),width,Math.clamp(style.shoulder(),0,8),
        fallback.surface(),fallback.centerMarkings(),fallback.edgeMarkings(),fallback.grid(),
        fallback.yawStep(),fallback.verticalGrid(),fallback.elevation(),fallback.speedLimit(),
        fallback.junctionMarkings(),fallback.trafficSide(),0,style.endLanes(),style.taper(),
        style.lanes()/2,style.alignment());
  }

  static MagneticTrack.Style magneticStyle(MagneticTrack.Style draft,UUID id) {
    var selected=defaultName(true);
    var layers=selected.isEmpty()?draft.decorations():RoadAttachments.remap(defaultLayers(true),id);
    var custom=storedStyle();
    if(custom==null)return draft.withDecorations(layers);
    return new MagneticTrack.Style(draft.lanes(),custom.color(),custom.dividers(),draft.boost(),
        draft.legacyBoost(),draft.endLanes(),draft.alignment(),draft.taper(),layers,draft.shoulder(),
        custom.medianMarking(),custom.dividerMarking(),custom.extraForward(),custom.colors(),custom.grated());
  }

  static List<String> names(boolean magnetic) {
    return profile(magnetic).getCompound("presets").getAllKeys().stream().sorted().toList();
  }

  static String defaultName(boolean magnetic) { return profile(magnetic).getString("selected"); }

  static List<RoadModule> defaultLayers(boolean magnetic) { return layers(magnetic,defaultName(magnetic)); }

  static List<RoadModule> layers(boolean magnetic,String name) {
    try {
      var list=profile(magnetic).getCompound("presets").getList(name,Tag.TAG_COMPOUND);
      if(list.size()>(magnetic?16:72))return List.of();
      return list.stream().map(v->RoadCodec.module((CompoundTag)v)).filter(HammerScreen::copyable).toList();
    } catch(RuntimeException invalid) { return List.of(); }
  }

  static void setDefault(boolean magnetic,String name) {
    if(!name.isEmpty() && !names(magnetic).contains(name))throw new IllegalArgumentException("Choose a saved preset.");
    update(magnetic,p->p.putString("selected",name));
    if(!magnetic)RoadController.futureAttachments=defaultLayers(false);
  }

  public static void reset(boolean magnetic) {
    update(magnetic,p->{p.remove("settings");p.remove("paint");p.remove("style");p.remove("laneWidth");p.remove("selected");});
    if(!magnetic) {
      RoadController.settings=regularSettings();
      RoadController.futurePaint=regularPaint();
      RoadController.futureAttachments=defaultLayers(false);
    }
  }

  private static String name(String text) {
    String name=text.trim();
    if(name.isEmpty()||name.length()>40||name.chars().anyMatch(Character::isISOControl))
      throw new IllegalArgumentException("Enter a preset name from 1 to 40 characters.");
    return name;
  }

  static void save(boolean magnetic,String proposed,List<RoadModule> layers) {
    String name=name(proposed);
    if(names(magnetic).size()>=48&&!names(magnetic).contains(name))
      throw new IllegalArgumentException("Delete a preset before saving another.");
    var modules=new ListTag();
    layers.forEach(m->modules.add(RoadCodec.module(m.withPiers(List.of()))));
    update(magnetic,p->{var presets=p.getCompound("presets");presets.put(name,modules);p.put("presets",presets);});
  }

  static String rename(boolean magnetic,String old,String proposed) {
    String name=name(proposed);
    if(old.equals(name))return name;
    if(names(magnetic).contains(name))throw new IllegalArgumentException("That name is already used.");
    update(magnetic,p->{
      var presets=p.getCompound("presets");
      var saved=presets.get(old);
      if(saved==null)throw new IllegalArgumentException("Choose a saved preset.");
      presets.put(name,saved);
      presets.remove(old);
      if(p.getString("selected").equals(old))p.putString("selected",name);
    });
    return name;
  }

  static void delete(boolean magnetic,String name) {
    update(magnetic,p->{
      p.getCompound("presets").remove(name);
      if(p.getString("selected").equals(name))p.remove("selected");
    });
    if(!magnetic)RoadController.futureAttachments=defaultLayers(false);
  }
}
