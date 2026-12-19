package dev.jonny.createroads.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.network.chat.Component;

final class RoadPresetScreen extends Screen {
  private final HammerScreen parent;
  private final boolean magnetic;
  private String selected="", name="", status="";
  private int x,y,w;

  RoadPresetScreen(HammerScreen parent) {
    super(Component.literal("Road Décor Presets"));
    this.parent=parent;
    magnetic=parent.magneticPreset();
    selected=RoadPreferences.defaultName(magnetic);
  }

  @Override protected void init() {
    w=Math.min(330,width-24);
    x=(width-w)/2;
    y=Math.max(2,(height-191)/2);
    List<String> names=RoadPreferences.names(magnetic);
    if(!names.contains(selected))selected=names.isEmpty()?"":names.getFirst();
    int half=(w-22)/2;
    button(x+8,y+19,w-16,"Preset · "+(selected.isEmpty()?"None":selected),()->{
      if(!names.isEmpty())selected=names.get((names.indexOf(selected)+1)%names.size());
    });
    var edit=new EditBox(font,x+8,y+41,w-16,18,Component.literal("Preset name"));
    edit.setMaxLength(40);
    edit.setValue(name);
    edit.setHint(Component.literal("Name for save, rename or duplicate"));
    edit.setResponder(text->name=text);
    addRenderableWidget(edit);
    button(x+8,y+63,half,"Save Current",()->{
      RoadPreferences.save(magnetic,name,parent.presetLayers());
      selected=name.trim();
    });
    button(x+14+half,y+63,half,"Rename",()->selected=RoadPreferences.rename(magnetic,selected,name));
    button(x+8,y+85,half,"Duplicate",()->{
      requireSelected();
      if(RoadPreferences.names(magnetic).contains(name.trim()))throw new IllegalArgumentException("That name is already used.");
      RoadPreferences.save(magnetic,name,RoadPreferences.layers(magnetic,selected));
      selected=name.trim();
    });
    button(x+14+half,y+85,half,"Delete…",()->{
      requireSelected();
      var deleting=selected;
      minecraft.setScreen(new ConfirmScreen(ok->{
        if(ok)RoadPreferences.delete(magnetic,deleting);
        minecraft.setScreen(this);
      },Component.literal("Delete décor preset?"),Component.literal(deleting)));
    });
    button(x+8,y+107,half,"Replace Décor",()->preview(false));
    button(x+14+half,y+107,half,"Add Layers",()->preview(true));
    button(x+8,y+129,half,"Use as Default",()->{
      requireSelected();
      RoadPreferences.setDefault(magnetic,selected);
      status="Default preset saved.";
    });
    button(x+14+half,y+129,half,"Clear Default",()->{
      RoadPreferences.setDefault(magnetic,"");
      status="Built-in default selected.";
    });
    button(x+8,y+151,w-16,"Back",this::onClose);
  }

  private void button(int x,int y,int width,String name,Runnable run) {
    addRenderableWidget(new HammerTheme.Control(x,y,width,18,name,false,()->{
      try { run.run(); if(minecraft.screen==this)rebuildWidgets(); }
      catch(IllegalArgumentException error){status=error.getMessage();}
    }));
  }

  private void requireSelected() {
    if(selected.isEmpty())throw new IllegalArgumentException("Save or select a preset first.");
  }

  private void preview(boolean add) {
    requireSelected();
    parent.applyPreset(RoadPreferences.layers(magnetic,selected),add);
    minecraft.setScreen(parent);
  }

  @Override public void onClose(){minecraft.setScreen(parent);}
  @Override public boolean isPauseScreen(){return false;}
  @Override public void render(GuiGraphics g,int mx,int my,float dt) {
    renderTransparentBackground(g);
    HammerTheme.frame(g,x,y,w,188,0xff25221d);
    g.drawString(font,(magnetic?"Magnetic":"Regular")+" Road Décor Presets",x+9,y+6,HammerTheme.GOLD);
    String footer=status.isEmpty()?"Default · "+(RoadPreferences.defaultName(magnetic).isEmpty()
        ?"Built-in":RoadPreferences.defaultName(magnetic)):status;
    g.drawString(font,font.plainSubstrByWidth(footer,w-16),x+8,y+175,HammerTheme.MUTED);
    super.render(g,mx,my,dt);
  }
}
