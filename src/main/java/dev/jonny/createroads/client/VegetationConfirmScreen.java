package dev.jonny.createroads.client;

import dev.jonny.createroads.anchor.RoadVegetation.Mode;
import dev.jonny.createroads.module.TunnelProfile;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

/** Common confirmation for authored spline construction and terrain changes. */
public final class VegetationConfirmScreen extends Screen {
  public static List<BlockPos> highlighted=List.of(), blocked=List.of(), walls=List.of();
  private final Screen back;
  private final RoadSpline road;
  private final CompoundTag command;
  private final Runnable finish;
  private final boolean parking, wallProfile, fillAllowed;
  private int blueprintSize;
  private boolean roadEmbankment, surfaceLayers=true;
  private int slopeWidth=8;
  public static Map<BlockPos,BlockState> fillPreview=Map.of();
  private static List<Block> materials=List.of();
  private Checkbox useLayers;
  private Button slope;
  private UUID previewId, token;
  private Mode mode;
  private String status="Choose how to prepare the road footprint.";
  private Button confirm;

  public VegetationConfirmScreen(Screen back,RoadSpline road,CompoundTag command) {
    this(back,road,command,()->{
      RoadController.pending=true;
      RoadController.selected=road.id();
      RoadController.settings=road.settings();
      AnchorController.cancel();
      EditorPreview.clearPreview();
    });
  }

  private VegetationConfirmScreen(Screen back,RoadSpline road,CompoundTag command,Runnable finish) {
    super(Component.literal("Build confirmation"));
    this.back=back;
    this.road=road;
    this.command=command.copy();
    this.finish=finish;
    parking=command.getString("op").startsWith("PARKING_");
    fillAllowed=dev.jonny.createroads.anchor.RoadVegetation.canFill(command);
    boolean retained=false;
    for(var value:command.getList("modules",10)){
      var module=RoadCodec.module((CompoundTag)value);
      retained|=TunnelProfile.retained(module);
    }
    if(road!=null && !command.getBoolean("replaceAttachments")) {
      retained|=ClientRoads.MODULES.values().stream().anyMatch(m->m.roads().contains(road.id())
          &&TunnelProfile.retained(m));
    }
    wallProfile=retained;
    clearPreview();
  }

  static VegetationConfirmScreen magnetic(Screen back,CompoundTag command,Runnable finish){
    return new VegetationConfirmScreen(back,null,command,finish);
  }

  static VegetationConfirmScreen blueprint(Screen back,CompoundTag command,int size,Runnable finish){
    var screen=new VegetationConfirmScreen(back,null,command,finish);
    screen.blueprintSize=size;
    return screen;
  }

  public static void receive(CompoundTag t) {
    var mc=net.minecraft.client.Minecraft.getInstance();
    if(!(mc.screen instanceof VegetationConfirmScreen screen) || screen.previewId==null
        || !screen.previewId.equals(t.hasUUID("previewId")?t.getUUID("previewId"):null))return;
    highlighted=positions(t,"plants");
    blocked=positions(t,"blocked");
    walls=Arrays.stream(t.getLongArray("walls")).mapToObj(BlockPos::of).toList();
    long[] fill=t.getLongArray("fill");
    int[] states=t.getIntArray("fillStates");
    var blocks=new LinkedHashMap<BlockPos,BlockState>();
    for(int i=0;i<Math.min(fill.length,states.length);i++)
      blocks.put(BlockPos.of(fill[i]),Block.stateById(states[i]));
    fillPreview=Collections.unmodifiableMap(blocks);
    materials=blocks.values().stream().map(BlockState::getBlock).distinct().limit(3).toList();
    screen.token=t.hasUUID("token")?t.getUUID("token"):null;
    screen.status=t.getString("message");
    if(screen.token!=null&&(screen.mode==Mode.EXCAVATE||screen.mode==Mode.RETAIN)&&!blocked.isEmpty()){
      screen.status="Cut blocked by "+blocked.size()+" protected or non-terrain block(s).";
      screen.token=null;
    }
    screen.confirm.active=screen.token!=null;
  }

  private static List<BlockPos> positions(CompoundTag tag,String key){
    return tag.getList(key,10).stream().map(n->BlockPos.of(((CompoundTag)n).getLong("pos"))).toList();
  }

  @Override protected void init() {
    int panel = Math.min(322, width - 24), x = (width - panel) / 2, y = top();
    int extra=fillAllowed?38:0;
    if(fillAllowed){
      addRenderableWidget(Checkbox.builder(Component.literal("Road Embankment"),font)
          .pos(x,y+42).selected(roadEmbankment)
          .onValueChange((box,value)->{
            roadEmbankment=value;
            useLayers.active=value;
            slope.active=value;
            preview(mode==null?Mode.BUILD:mode);
          }).build());
      useLayers=addRenderableWidget(Checkbox.builder(Component.literal("Use Surface Layers"),font)
          .pos(x+10,y+60).selected(surfaceLayers)
          .tooltip(Tooltip.create(Component.literal("Match local layers, or use the solid block in your offhand. Defaults to stone.")))
          .onValueChange((box,value)->{
            surfaceLayers=value;
            preview(mode==null?Mode.BUILD:mode);
          }).build());
      useLayers.active=roadEmbankment;
      slope=button(x+panel-70,y+58,70,"Slope "+slopeWidth,()->{
        slopeWidth=switch(slopeWidth){case 0->4;case 4->8;case 8->12;default->0;};
        slope.setMessage(Component.literal("Slope "+slopeWidth));
        preview(mode==null?Mode.BUILD:mode);
      });
      slope.active=roadEmbankment;
      slope.setTooltip(Tooltip.create(Component.literal("Maximum slope width beyond the shoulder, in blocks. 0 fills under the deck only.")));
    }
    button(x, y + 46+extra, panel, "Build Only", () -> {
      if (wallProfile) preview(Mode.LINING);
      else if (parking) submit(false);
      else preview(Mode.BUILD);
    });
    button(x, y + 70+extra, panel, "Clear Grass and Vegetation", () -> preview(Mode.DECORATION));
    var cut = button(x, y + 94+extra, panel, "Clear Terrain and Build",
        () -> preview(wallProfile ? Mode.RETAIN : Mode.EXCAVATE));
    cut.active = !parking;
    confirm = button(x, y + 122+extra, panel - 78, "Confirm Preview & Build", () -> submit(true));
    confirm.active = token != null;
    button(x + panel - 72, y + 122+extra, 72, "Cancel", this::onClose);
  }

  private int top() { return Math.max(4, height - (fillAllowed ? 193 : 159)); }

  private Button button(int x, int y, int width, String name, Runnable action) {
    return addRenderableWidget(new HammerTheme.Control(x, y, width, 20, name,
        name.equals("Confirm Preview & Build"), action));
  }

  private void preview(Mode selected) {
    clearPreview();
    mode=selected;
    token=null;
    confirm.active=false;
    status="Scanning loaded terrain…";
    previewId=UUID.randomUUID();
    var tag=new CompoundTag();
    tag.putString("op","VEGETATION_PREVIEW");
    tag.putUUID("previewId",previewId);
    tag.putString("mode",mode.name());
    tag.put("command",configuredCommand());
    RoadController.request(tag);
  }

  private CompoundTag configuredCommand() {
    var data=command.copy();
    if(roadEmbankment) {
      data.putBoolean("roadEmbankment",true);
      data.putBoolean("surfaceLayers",surfaceLayers);
      data.putInt("embankmentWidth",slopeWidth);
    }
    return data;
  }

  private void submit(boolean usePreview) {
    if(usePreview&&token==null)return;
    var data=configuredCommand();
    if(usePreview)data.putUUID("vegetationToken",token);
    RoadController.request(data);
    finish.run();
    clearPreview();
    minecraft.setScreen(null);
  }

  static void clearPreview() {
    highlighted=List.of();
    blocked=List.of();
    walls=List.of();
    fillPreview=Map.of();
    materials=List.of();
  }

  @Override public void onClose() {
    clearPreview();
    minecraft.setScreen(back);
  }

  @Override public boolean isPauseScreen(){return false;}
  @Override public void renderBackground(GuiGraphics g,int x,int y,float pt){}

  @Override public void render(GuiGraphics g,int mx,int my,float pt) {
    int panel = Math.min(322, width - 24), x = (width - panel) / 2, y = top();
    HammerTheme.frame(g, x - 6, y - 4, panel + 12, fillAllowed ? 188 : 150, 0xf21e1e1c);
    g.drawString(font, title, x, y + 3, HammerTheme.GOLD);
    String summary = command.contains("inversion",10) ? "Magnetic inversion · Anchor B placed automatically"
        : blueprintSize>0 ? blueprintSize+" regular road sections"
        : road == null ? "Magnetic spline" : road.settings().lanes() + " lanes · "
            + road.settings().laneWidth() + " blocks per lane";
    g.drawString(font, font.plainSubstrByWidth(summary,panel-materials.size()*17), x, y + 16,
        HammerTheme.TEXT);
    for(int i=0;i<materials.size();i++) {
      var item=new net.minecraft.world.item.ItemStack(materials.get(i));
      int left=x+panel-17*(materials.size()-i);
      g.renderItem(item,left,y+10);
      if(mx>=left && mx<left+16 && my>=y+10 && my<y+26)
        g.renderTooltip(font,item,mx,my);
    }
    g.drawString(font, font.plainSubstrByWidth(status, panel), x, y + 30,
        blocked.isEmpty() ? HammerTheme.MUTED : 0xffff9a81);
    super.render(g,mx,my,pt);
  }
}
