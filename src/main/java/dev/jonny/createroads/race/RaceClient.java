package dev.jonny.createroads.race;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sanctuary.roads.vehicle.RoadVehicle;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid=CreateRoads.MOD_ID,value=Dist.CLIENT)
public final class RaceClient {
  private static List<RaceCourse.Frame> route=List.of(), grid=List.of(), draft=List.of(), draftGrid=List.of();
  private static RaceCourse.Frame start,draftStart;
  private static String mode="full";
  private static boolean enabled, editing;
  private static int slot, sky=-1, ticks;
  private static long skyTick;
  private static double skySpeed;
  private static ClientLevel world;

  private RaceClient() {}

  public static void receive(CompoundTag value) {
    var mc=Minecraft.getInstance();
    if (mc.level!=world) reset(mc.level);
    switch (value.getString("type")) {
      case "browse" -> mc.setScreen(new RaceBrowser(value.getList("cards",Tag.TAG_COMPOUND)));
      case "joined" -> { if (mc.screen instanceof RaceBrowser) mc.setScreen(null); }
      case "route" -> {
        route=read(value,"route"); grid=read(value,"grid"); enabled=value.getBoolean("line");
        slot=value.getInt("slot");
        start=value.contains("start")?RaceCourse.sample(value.getCompound("start")):null;
      }
      case "draft" -> {
        editing=value.getBoolean("editing"); draft=read(value,"route"); draftGrid=read(value,"grid");
        draftStart=value.contains("start")?RaceCourse.sample(value.getCompound("start")):null;
      }
      case "line" -> mode=value.getString("mode");
      case "sky" -> {
        sky=value.getInt("day"); skySpeed=value.getDouble("speed");
        skyTick=world==null?0:world.getGameTime();
      }
      case "clear" -> { route=grid=List.of(); sky=-1; start=null; }
      default -> {}
    }
  }

  private static List<RaceCourse.Frame> read(CompoundTag data,String name) {
    return data.getList(name,Tag.TAG_COMPOUND).stream().map(tag->RaceCourse.sample((CompoundTag)tag)).toList();
  }

  private static void reset(ClientLevel level) {
    world=level; route=grid=draft=draftGrid=List.of(); sky=-1; ticks=0; editing=false; start=draftStart=null;
  }

  public static boolean pickAnchor() {
    if (!editing) return false;
    var mc=Minecraft.getInstance();
    if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && mc.level!=null
        && mc.level.getBlockEntity(hit.getBlockPos()) instanceof dev.jonny.createroads.anchor.RoadAnchorBlockEntity)
      net.neoforged.neoforge.network.PacketDistributor.sendToServer(new RacePackets.Pick(hit.getBlockPos()));
    return true;
  }

  public static long daylight(long normal) {
    var level=Minecraft.getInstance().level;
    return sky<0 || level!=world || world==null ? normal
        : sky+(long)(Math.max(0,world.getGameTime()-skyTick)*skySpeed);
  }

  @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
    var mc=Minecraft.getInstance();
    if (mc.level!=world) reset(mc.level);
    ticks++;
  }

  @SubscribeEvent public static void render(RenderLevelStageEvent event) {
    if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || world==null) return;
    if(route.isEmpty() && draft.isEmpty()) return;
    var mc=Minecraft.getInstance();
    var cam=event.getCamera().getPosition();
    var eye=new V3(cam.x,cam.y,cam.z);
    var buffers=mc.renderBuffers().bufferSource();
    var type=RenderType.debugQuads();
    var out=buffers.getBuffer(type);
    var matrix=event.getPoseStack().last().pose();
    var user=mc.player;
    if(user!=null) {
      var p=user.getVehicle() !=null ? user.getVehicle().position() : user.position();
      var point=new V3(p.x,p.y,p.z);
      double speed=user.getVehicle() instanceof RoadVehicle car?Math.abs(car.speed()):0;
      int closest=nearest(route,point);
      double grip=user.getVehicle() instanceof RoadVehicle car?switch(car.drivingClass()){
        case TRACK -> .045; case RALLY -> .040; case MOTOCROSS -> .036; default -> .035;
      }:.035;
      drawCourse(route,closest,speed,grip,false,eye,matrix,out);
      drawCourse(draft,nearest(draft,point),speed,grip,true,eye,matrix,out);
    }
    for(int i=0;i<grid.size();i++) gridBox(grid.get(i),i+1==slot?0xff5cffe2:0x705cbbff,eye,matrix,out);
    for(var box:draftGrid) gridBox(box,0x9aeec069,eye,matrix,out);
    buffers.endBatch(type);
  }

  private static int nearest(List<RaceCourse.Frame> route,V3 p) {
    int best=0;
    double distance=Double.POSITIVE_INFINITY;
    for(int i=0;i<route.size();i++){
      var v=route.get(i).pos().sub(p);
      double score=v.dot(v);
      if(score<distance){best=i;distance=score;}
    }
    return best;
  }

  private static void drawCourse(List<RaceCourse.Frame> points,int nearest,double speed,double grip,boolean edit,
      V3 eye,Matrix4f matrix,VertexConsumer out) {
    for (int i=0;i<points.size();i++) {
      var frame=points.get(i);
      double visible=frame.pos().distance(eye);
      if (visible>72) continue;
      if ((edit || frame.junction()) && visible<52) {
        int alpha=104+(int)(118*(.5+.5*Math.sin(i*.86-ticks*.24)));
        arrow(frame,.57,.62,.99,(alpha<<24)|0x59edff,eye,matrix,out);
      }
      if (edit || !enabled || mode.equals("off") || i<nearest-3 || i>nearest+30) continue;
      int color=brakeColor(points,i,speed,grip);
      if (mode.equals("braking") && color==0xa03cf374) continue;
      arrow(frame,.045,.29,.61,color,eye,matrix,out);
    }
  }

  private static int brakeColor(List<RaceCourse.Frame> points,int i,double speed,double grip) {
    double traveled=0, minimum=Double.POSITIVE_INFINITY;
    for (int j=i;j<Math.min(i+10,points.size()-1);j++) {
      var a=points.get(j); var b=points.get(j+1);
      double length=a.pos().distance(b.pos());
      if (length<.08) continue;
      double angle=Math.acos(Math.clamp(a.forward().dot(b.forward()),-1,1));
      double coefficient=switch(b.surface()) {
        case RaceCourse.DIRT -> .65;
        case RaceCourse.MAGNETIC -> 1.25;
        default -> 1;
      };
      double cornerSpeedSquared=grip*coefficient/Math.max(.004,angle/length);
      minimum=Math.min(minimum,Math.sqrt(cornerSpeedSquared+traveled*.050*coefficient));
      traveled+=length;
    }
    return speed>minimum+.09?0xbaff3838:speed>minimum-.065?0xbaf7c642:0xa03cf374;
  }

  private static void arrow(RaceCourse.Frame p,double lift,double width,double depth,int color,V3 eye,
      Matrix4f m,VertexConsumer out) {
    var center=p.pos().add(p.up().mul(lift)).sub(eye);
    var head=center.add(p.forward().mul(depth));
    var left=center.sub(p.right().mul(width));
    var right=center.add(p.right().mul(width));
    var tail=center.sub(p.forward().mul(depth*.19));
    quad(out,m,color,head,right,tail,left);
  }

  private static void startLine(RaceCourse.Frame p,V3 eye,Matrix4f m,VertexConsumer out) {
    if(p==null || p.pos().distance(eye)>90) return;
    var center=p.pos().add(p.up().mul(.04)).sub(eye);
    int tiles=Math.max(1,(int)Math.ceil(p.halfWidth()*4));
    for(int col=0;col<tiles;col++){
      var a=center.add(p.right().mul(p.halfWidth()*(2.0*col/tiles-1)));
      var b=center.add(p.right().mul(p.halfWidth()*(2.0*(col+1)/tiles-1)));
      var offset=p.forward().mul(.25);
      quad(out,m,0xb0faf4dc,a,b,b.add(offset),a.add(offset));
      center=center.add(p.forward().mul(col%2==0?.25:-.25));
    }
  }

  private static void gridBox(RaceCourse.Frame p,int color,V3 eye,Matrix4f m,VertexConsumer out) {
    if(p.pos().distance(eye)>90) return;
    var center=p.pos().add(p.up().mul(.055)).sub(eye);
    var front=center.add(p.forward().mul(2.1));
    var rear=center.sub(p.forward().mul(2.1));
    var edge=p.right().mul(1.51);
    var thick=p.forward().mul(.09);
    quad(out,m,color,front.sub(edge),front.add(edge),front.add(edge).sub(thick),front.sub(edge).sub(thick));
    quad(out,m,color,rear.sub(edge),rear.add(edge),rear.add(edge).add(thick),rear.sub(edge).add(thick));
    var band=p.right().mul(.09);
    quad(out,m,color,rear.sub(edge),front.sub(edge),front.sub(edge).add(band),rear.sub(edge).add(band));
    quad(out,m,color,rear.add(edge),front.add(edge),front.add(edge).sub(band),rear.add(edge).sub(band));
  }

  private static void quad(VertexConsumer out,Matrix4f m,int color,V3... points) {
    for(var p:points) out.addVertex(m,(float)p.x(),(float)p.y(),(float)p.z()).setColor(color);
  }
}
