package dev.jonny.createroads.client;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.magnetic.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid = "create_roads", value = Dist.CLIENT)
public final class HammerClientQA {
  private static int stage, ticks, frames;
  private static boolean done;
  private static String pending;
  private static MagneticTrack first;
  private static int nightTicks;
  private static double eyeY;
  private static final List<String> TABS = List.of("Road Shape","Road Customization","Roadside Décor");

  private static Path output() { return Path.of(System.getProperty("create_roads.qa.hammer.output")); }

  @SubscribeEvent public static void tick(ClientTickEvent.Post ignored) {
    if (System.getProperty("create_roads.qa.hammer.output") == null || done) return;
    var mc=Minecraft.getInstance();
    try {
      Files.createDirectories(output());
      if (++ticks>3600) throw new IllegalStateException("Timed out at "+stage);
      if (pending!=null || mc.getOverlay()!=null) return;
      if (stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
        mc.options.onboardingAccessibilityFinished();
        mc.setScreen(new TitleScreen());
      }
      if (stage==0 && mc.screen instanceof TitleScreen) {
        stage=1;
        mc.options.guiScale().set(2);
        mc.options.renderDistance().set(4);
        mc.options.framerateLimit().set(35);
        mc.resizeDisplay();
        mc.createWorldOpenFlows().createFreshLevel("Hammer-QA-"+System.currentTimeMillis(),
            new LevelSettings("Hammer QA",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),
                WorldDataConfiguration.DEFAULT),new WorldOptions(307L,false,false),
            reg->reg.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                .value().createWorldDimensions(),mc.screen);
        return;
      }
      if (stage==1 && mc.player!=null && mc.level!=null && mc.screen==null) {
        mc.player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CreateRoads.TOOL.get()));
        var origin=mc.player.blockPosition();
        seed(mc,origin);
        mc.player.setYRot(25);
        mc.player.setXRot(14);
        var owner=mc.player.getUUID();
        var road=new RoadSpline(UUID.randomUUID(),owner,0,List.of(
            new RoadControlPoint(new V3(origin.getX()-.5,origin.getY(),origin.getZ()+6.5),0),
            new RoadControlPoint(new V3(origin.getX()+8.5,origin.getY()+.5,origin.getZ()+23.5),315)),
            RoadSettings.defaults(),List.of());
        mc.setScreen(new HammerScreen(road));
        take("01-Road-Shape.png");
        stage=2;
        return;
      }
      if (stage == 2) {
        click(TABS.get(1));
        click(TABS.get(2));
        click("Add layer");
        checkLayerControls();
        click("Layer 1 / 1 · Guardrail");
        take("Conventional-Roadside-Decor.png");
        stage = 3;
        return;
      }
      if (stage == 3) {
        mc.screen.onClose();
        mc.setScreen(HammerScreen.forMagnetic(new MagneticTools.Pick(first,.65,0)));
        if (mc.screen.getClass() != HammerScreen.class) throw new IllegalStateException("Separate Hammer screen");
        click(TABS.get(1));
        click(TABS.get(2));
        click("Add layer");
        checkLayerControls();
        click("Layer 1 / 1 · Guardrail");
        take("Magnetic-Roadside-Decor.png");
        stage = 4;
        return;
      }
      if (stage == 4) {
        mc.screen.onClose();
        mc.options.hideGui = true;
        var base = mc.player.blockPosition();
        var a = port(base.offset(0,6,4),Direction.UP);
        var b = port(base.offset(0,6,34),Direction.UP);
        var track = new MagneticTrack(new UUID(0,91),mc.player.getUUID(),a,b,7,
            new MagneticTrack.Style(2,-1,true,null,false),null,null,0,0,1);
        var tag = new CompoundTag();
        tag.putBoolean("magnetic",true);
        tag.putBoolean("reset",true);
        tag.putString("dimension",mc.level.dimension().location().toString());
        var links = new ListTag();
        links.add(track.save());
        tag.put("links",links);
        MagneticNetwork.receive(mc.level,tag);
        eyeY = base.getY() + 14;
        UUID id = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
          var player = server.getPlayerList().getPlayer(id);
          player.serverLevel().setDayTime(18000);
          player.getAbilities().flying = true;
          player.onUpdateAbilities();
          player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
          player.connection.teleport(base.getX()+5.5,eyeY,base.getZ()-3.5,20,21);
        });
        stage = 5;
        return;
      }
      if (stage == 5 && Math.abs(mc.player.getY()-eyeY) < .5 && ++nightTicks >= 45) {
        take("Magnetic-Lane-Glow.png");
        stage = 6;
        return;
      }
      if (stage == 6) {
        Files.writeString(output().resolve("hammer.status"),
            "PASS: unified Hammer tabs, guardrail controls and palette on both road types; night fixture rendered with no shader pack.\n");
        done=true;
        mc.stop();
      }
    } catch(Exception e) {
      try { Files.writeString(output().resolve("hammer.status"),"FAIL: "+e+"\n"); } catch(Exception ignored2) {}
      CreateRoads.LOGGER.error("Hammer native QA failed",e);
      done=true;
      mc.stop();
    }
  }

  private static void checkLayerControls() {
    var screen = Minecraft.getInstance().screen;
    var controls = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
        .map(button -> button.getMessage().getString()).toList();
    for (var prefix : List.of("Apply preset to layer","Edge: BOTH","Coverage from","Coverage to","Primary color:")) {
      if (controls.stream().noneMatch(label -> label.startsWith(prefix)))
        throw new IllegalStateException("Missing shared control: " + prefix);
    }
    click(controls.stream().filter(label -> label.startsWith("Primary color:")).findFirst().orElseThrow());
    if (!(Minecraft.getInstance().screen instanceof RoadPaletteScreen))
      throw new IllegalStateException("The decoration did not open the shared palette");
    click("Cancel");
    if (Minecraft.getInstance().screen != screen)
      throw new IllegalStateException("The palette did not return to the same Hammer");
  }

  private static void click(String name) {
    var screen=Minecraft.getInstance().screen;
    var button=screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
        .filter(b->b.getMessage().getString().equals(name)).findFirst().orElseThrow();
    if (!screen.mouseClicked(button.getX()+3,button.getY()+3,0))
      throw new IllegalStateException("Tab click was ignored: "+name);
  }

  private static void seed(Minecraft mc,BlockPos origin) {
    var a=port(origin.offset(23,17,3),Direction.DOWN);
    var b=port(origin.offset(13,10,14),Direction.EAST);
    var c=port(origin.offset(23,0,25),Direction.UP);
    var d=port(origin.offset(25,19,24),Direction.DOWN);
    var e=port(origin.offset(13,24,14),Direction.EAST);
    var style=new MagneticTrack.Style(1,-1,false,null,false);
    var rows=new ListTag();
    var owner=mc.player.getUUID();
    int index=1;
    for (var ports:List.of(List.of(a,b),List.of(b,c),List.of(b,d),List.of(b,e))) {
      var track=new MagneticTrack(new UUID(0,index++),owner,ports.getFirst(),ports.getLast(),5,
          style,null,null,0,0,1);
      rows.add(track.save());
    }
    var tag=new CompoundTag();
    tag.putBoolean("magnetic",true);
    tag.putBoolean("reset",true);
    tag.putString("dimension",mc.level.dimension().location().toString());
    tag.put("links",rows);
    MagneticNetwork.receive(mc.level,tag);
    first=MagneticNetwork.tracks(mc.level).iterator().next();
  }

  private static MagneticTrack.Port port(BlockPos p,Direction d) {
    return new MagneticTrack.Port(p,d,0,0,0,true);
  }

  private static void take(String filename) { pending=filename; frames=0; }

  @SubscribeEvent public static void capture(RenderFrameEvent.Post ignored) {
    if (pending==null || ++frames<12) return;
    try(var image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
      image.writeToFile(output().resolve(pending));
      pending=null;
    } catch(Exception e) {
      throw new IllegalStateException("Screenshot failed",e);
    }
  }
}
