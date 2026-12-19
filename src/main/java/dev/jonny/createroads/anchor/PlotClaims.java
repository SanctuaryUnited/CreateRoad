package dev.jonny.createroads.anchor;

import dev.jonny.createroads.collision.RoadCollisionRaster;
import dev.jonny.createroads.road.GeometryState;
import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Optional PlotSquared v7 integration for Bukkit hybrids such as Youer. */
public final class PlotClaims {
  private PlotClaims() {}

  private record Api(Object plotApi,Method wrap,Method at,Method area,Method plot,Method height,
      Method owner,Method added,Method uuid,Method bukkitWorld,Method worldName,Method permission) {}

  private static Api cached;
  private static Object cachedPlugin;

  public static Access access(ServerPlayer player) {
    final Class<?> bukkit;
    try { bukkit=Class.forName("org.bukkit.Bukkit"); }
    catch(ClassNotFoundException absent) { return null; }
    try {
      var manager=bukkit.getMethod("getPluginManager").invoke(null);
      var plugin=Class.forName("org.bukkit.plugin.PluginManager")
          .getMethod("getPlugin",String.class).invoke(manager,"PlotSquared");
      if(plugin==null||!Boolean.TRUE.equals(Class.forName("org.bukkit.plugin.Plugin")
          .getMethod("isEnabled").invoke(plugin)))return null;
      if(cachedPlugin!=plugin) {
        cached=resolve(plugin.getClass().getClassLoader());
        cachedPlugin=plugin;
      }
      var bukkitPlayer=player.getClass().getMethod("getBukkitEntity").invoke(player);
      var world=cached.bukkitWorld.invoke(bukkitPlayer);
      String name=(String)cached.worldName.invoke(world);
      var plotPlayer=cached.wrap.invoke(cached.plotApi,player.getGameProfile().getName());
      var id=plotPlayer==null?player.getUUID():(UUID)cached.uuid.invoke(plotPlayer);
      return new Access(cached,bukkitPlayer,name,id);
    } catch (ReflectiveOperationException|LinkageError failure) {
      throw unavailable(failure);
    }
  }

  private static Api resolve(ClassLoader loader) throws ReflectiveOperationException {
    var api=loader.loadClass("com.plotsquared.core.PlotAPI");
    var location=loader.loadClass("com.plotsquared.core.location.Location");
    var plot=loader.loadClass("com.plotsquared.core.plot.Plot");
    var area=loader.loadClass("com.plotsquared.core.plot.PlotArea");
    var entity=Class.forName("org.bukkit.entity.Entity");
    return new Api(api.getConstructor().newInstance(),api.getMethod("wrapPlayer",String.class),
        location.getMethod("at",String.class,int.class,int.class,int.class),location.getMethod("getPlotArea"),
        location.getMethod("getPlot"),area.getMethod("buildRangeContainsY",int.class),plot.getMethod("hasOwner"),
        plot.getMethod("isAdded",UUID.class),loader.loadClass("com.plotsquared.core.player.PlotPlayer").getMethod("getUUID"),
        entity.getMethod("getWorld"),Class.forName("org.bukkit.World").getMethod("getName"),
        Class.forName("org.bukkit.permissions.Permissible").getMethod("hasPermission",String.class));
  }

  public static final class Access {
    private final Api api;
    private final Object player;
    private final String world;
    private final UUID uuid;
    private final Map<Long,Boolean> placement=new HashMap<>(),breaking=new HashMap<>();

    private Access(Api api,Object player,String world,UUID uuid) {
      this.api=api;
      this.player=player;
      this.world=world;
      this.uuid=uuid;
    }

    public boolean allows(BlockPos pos,boolean destroy) {
      return (destroy?breaking:placement).computeIfAbsent(pos.asLong(),key->check(pos,destroy));
    }

    private boolean check(BlockPos pos,boolean destroy) {
      try {
        var location=api.at.invoke(null,world,pos.getX(),pos.getY(),pos.getZ());
        var area=api.area.invoke(location);
        if(area==null)return true;
        if(!(boolean)api.height.invoke(area,pos.getY()))return false;
        var plot=api.plot.invoke(location);
        if(plot!=null&&(boolean)api.owner.invoke(plot)&&(boolean)api.added.invoke(plot,uuid))return true;
        String kind=plot==null?"road":(boolean)api.owner.invoke(plot)?"other":"unowned";
        return (boolean)api.permission.invoke(player,"plots.admin."+(destroy?"destroy.":"build.")+kind);
      } catch (ReflectiveOperationException|LinkageError failure) {
        throw unavailable(failure);
      }
    }

    public void require(BlockPos pos,boolean destroy) {
      if(!allows(pos,destroy))
        throw new IllegalArgumentException("PlotSquared denied road work at "+pos.toShortString()+".");
    }

    public void boxes(List<RoadCollisionRaster.Box> boxes,boolean destroy) {
      var denied=firstDenied(boxes,destroy);
      if(denied!=null)require(denied,destroy);
    }

    public BlockPos firstDenied(List<RoadCollisionRaster.Box> boxes,boolean destroy) {
      for(var b:boxes)
        for(int x=(int)Math.floor(b.x0());x<Math.ceil(b.x1()-1e-7);x++)
          for(int z=(int)Math.floor(b.z0());z<Math.ceil(b.z1()-1e-7);z++)
            for(int y=(int)Math.floor(b.y0());y<Math.ceil(b.y1()-1e-7);y++){
              var pos=new BlockPos(x,y,z);
              if(!allows(pos,destroy))return pos;
            }
      return null;
    }
  }

  public static void verify(ServerPlayer player,GeometryState.Base before,GeometryState.Ready after) {
    var claims=access(player);
    if(claims==null)return;
    var ids=new HashSet<>(before.input().roads().keySet());
    ids.addAll(after.input().roads().keySet());
    for(var id:ids) {
      var old=before.input().roads().get(id);
      var next=after.input().roads().get(id);
      if(Objects.equals(old,next))continue;
      if(old!=null)claims.boxes(RoadCollisionRaster.build(old),true);
      if(next!=null)claims.boxes(RoadCollisionRaster.build(next),false);
    }
    for(var entry:before.modules().entries())
      if(after.affected().contains(entry.module().id()))
        claims.boxes(entry.mesh().collision(),true);
    for(var entry:after.modules().entries())
      if(after.affected().contains(entry.module().id()))
        claims.boxes(entry.mesh().collision(),false);
    for(var patch:after.geometry().patches())
      if(after.affected().contains(patch.id()))
        claims.boxes(RoadCollisionRaster.buildDeckQuads(patch.deck()),false);
    for(var patch:before.geometry().patches())
      if(after.affected().contains(patch.id()))
        claims.boxes(RoadCollisionRaster.buildDeckQuads(patch.deck()),true);
  }

  public static void verifyMagnetic(ServerPlayer player,dev.jonny.createroads.magnetic.MagneticTrack track,
      boolean destroy) {
    var claims=access(player);
    if(claims==null)return;
    if(track.anchored(true))claims.require(track.start.anchor(),destroy);
    if(track.anchored(false))claims.require(track.end.anchor(),destroy);
    for(var pos:ConstructionFootprint.magnetic(track,false))claims.require(pos,destroy);
  }

  private static IllegalArgumentException unavailable(Throwable cause) {
    return new IllegalArgumentException("PlotSquared permissions could not be checked. Road work was stopped.",cause);
  }
}
