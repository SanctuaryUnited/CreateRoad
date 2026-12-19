package dev.jonny.createroads.client;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.module.TunnelProfile;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Listener-side room gain. Sound Physics still supplies the direct filter and natural reflections. */
@EventBusSubscriber(modid=CreateRoads.MOD_ID,value=Dist.CLIENT)
public final class TunnelAcoustics {
  private static final WeakHashMap<RoadSpline,RoadPath> PATHS=new WeakHashMap<>();
  private static volatile float wet;
  private static float target;

  private TunnelAcoustics() {}

  public static float wet() { return wet; }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if(!ModList.get().isLoaded("sound_physics_remastered"))return;
    var mc=Minecraft.getInstance();
    if(mc.level==null||mc.player==null) {
      PATHS.clear();
      wet=target=0;
      return;
    }
    if(mc.level.getGameTime()%4==0) {
      var camera=mc.gameRenderer.getMainCamera().getPosition();
      var point=new V3(camera.x,camera.y,camera.z);
      target=mc.player.isUnderWater()?0:gain(point);
      PATHS.keySet().removeIf(r->ClientRoads.VISIBLE_ROADS.get(r.id())!=r);
    }
    wet+=(target-wet)*.22f;
  }

  private static float gain(V3 point) {
    float result=0;
    var entries=ClientRoads.MODULE_GEOMETRY.entries();
    for(var entry:entries) {
      var shell=entry.module();
      if(!shell.type().equals("tunnel"))continue;
      var road=entry.road();
      double pad=road.settings().maxWidth()*.5+1;
      var path=PATHS.get(road);
      if(path==null) {
        var first=road.points().getFirst().position();
        var nearby=new AABB(first.x(),first.y(),first.z(),first.x(),first.y(),first.z());
        for(var cp:road.points()) {
          var p=cp.position();
          nearby=nearby.minmax(new AABB(p.x(),p.y(),p.z(),p.x(),p.y(),p.z()));
        }
        if(!nearby.inflate(pad*2,24,pad*2).contains(point.x(),point.y(),point.z()))continue;
        path=new RoadPath(road);
        PATHS.put(road,path);
      }
      var s=path.closest(point);
      double d=s.distance(), from=shell.from()*path.length, to=shell.to()*path.length;
      if(d<from||d>to)continue;
      double x=point.sub(s.position()).dot(s.right()), half=path.half(s);
      double y=point.y()-RoadMeshBuilder.edge(s,x,0).y();
      if(Math.abs(x)>half+.7||y<-.5||y>18)continue;
      if(TunnelProfile.retained(shell)) {
        int side=x>0?1:-1;
        double fraction=d/path.length;
        boolean near=Math.abs(x)>half-2.8&&shell.cutWall().stream().anyMatch(span->
            fraction>=span.from()&&fraction<=span.to()&&(side>0?span.left():span.right())>point.y());
        if(near)result=Math.max(result,.09f);
        continue;
      }
      double roof=TunnelProfile.clearance(shell,half,x);
      if(y>roof)continue;
      float strength=profileGain(shell);
      if(!shell.enclosed())strength*=.4f;
      double depth=Math.min(d-from,to-d);
      boolean joined=entry.patches().stream().anyMatch(p->p.contains(point.x(),point.z())
          &&Math.abs(point.y()-p.height(point.x(),point.z()))<roof
          &&p.roads().stream().filter(id->!id.equals(road.id())).anyMatch(id->
              entries.stream().anyMatch(other->other.road().id().equals(id)
                  &&other.module().type().equals("tunnel")&&other.module().from()==0&&other.module().to()==1
                  &&other.module().enclosed()&&!TunnelProfile.retained(other.module()))));
      float fade=(float)Math.clamp(joined?1:depth/5,0,1);
      result=Math.max(result,strength*fade*fade*(3-2*fade));
    }
    return result;
  }

  private static float profileGain(RoadModule shell) {
    return switch(shell.style()) {
      case CUBED_TUNNEL,CONCRETE_BOX -> .56f;
      case WALL_CUT -> TunnelProfile.open(shell,1)&&TunnelProfile.open(shell,-1)?.20f:.32f;
      default -> .46f;
    };
  }
}
