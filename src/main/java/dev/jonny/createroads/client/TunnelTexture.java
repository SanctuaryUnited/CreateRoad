package dev.jonny.createroads.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jonny.createroads.math.BlockTextureTiles;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder.Quad;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** World-grid tiles on vertical, sloping and horizontal faces of a baked tunnel. */
final class TunnelTexture {
  private TunnelTexture() {}

  enum Projection {
    FLOOR, EAST, NORTH;
    V3 toUV(V3 p){
      return switch(this){
        case FLOOR -> p;
        case EAST -> new V3(p.z(),p.x(),-p.y());
        case NORTH -> new V3(p.x(),p.z(),-p.y());
      };
    }
    V3 fromUV(V3 p){
      return switch(this){
        case FLOOR -> p;
        case EAST -> new V3(p.y(),-p.z(),p.x());
        case NORTH -> new V3(p.x(),-p.z(),p.y());
      };
    }
  }

  static TextureAtlasSprite sprite(String id){
    var mc=Minecraft.getInstance();
    try{
      var sprite=SplineSurfaceLayers.resolveMaterial(mc,id);
      if(sprite!=null)return sprite;
    }catch(RuntimeException unsupported){
      // Custom or animated models fall through to the known static concrete sprite.
    }
    return mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
        .apply(ResourceLocation.withDefaultNamespace("block/white_concrete"));
  }

  static Map<V3,List<V3>> normals(List<Quad> faces) {
    var map=new HashMap<V3,List<V3>>();
    for(var face:faces) {
      var normal=face.normal();
      for(var point:List.of(face.a(),face.b(),face.c(),face.d()))
        map.computeIfAbsent(point,key->new ArrayList<>()).add(normal);
    }
    return map;
  }

  private static V3 smooth(Map<V3,List<V3>> normals,V3 point,V3 base) {
    if(normals.isEmpty())return base;
    V3 sum=base;
    for(var normal:normals.getOrDefault(point,List.of()))
      if(base.dot(normal)>.94)sum=sum.add(normal);
    return sum.normalized();
  }

  static void emit(VertexConsumer out,Quad face,TextureAtlasSprite sprite,int x,int z,int[] lights,int index,
      Map<V3,List<V3>> normals){
    var n=face.normal();
    var projection=Math.abs(n.y())>=Math.max(Math.abs(n.x()),Math.abs(n.z()))?Projection.FLOOR
        :Math.abs(n.x())>Math.abs(n.z())?Projection.EAST:Projection.NORTH;
    var a=projection.toUV(face.a());
    var b=projection.toUV(face.b());
    var c=projection.toUV(face.c());
    var d=projection.toUV(face.d());
    var na=smooth(normals,face.a(),n);
    var nb=smooth(normals,face.b(),n);
    var nc=smooth(normals,face.c(),n);
    triangle(out,face,sprite,x,z,projection,na,nb,nc,a,b,c,lights[index],lights[index+1],lights[index+2]);
    if(!c.equals(d))
      triangle(out,face,sprite,x,z,projection,na,nc,smooth(normals,face.d(),n),a,c,d,
          lights[index],lights[index+2],lights[index+3]);
  }

  private static void triangle(VertexConsumer out,Quad face,TextureAtlasSprite sprite,int x,int z,
      Projection projection,V3 na,V3 nb,V3 nc,V3 a,V3 b,V3 c,int lightA,int lightB,int lightC){
    double bx=b.x()-a.x(), bz=b.z()-a.z(), cx=c.x()-a.x(), cz=c.z()-a.z();
    double area=bx*cz-bz*cx;
    if(Math.abs(area)<1e-9)return;
    BlockTextureTiles.split(a,b,c,tile->{
      var v=tile.vertices();
      for(int i=1;i+1<v.size();i++){
        for(var point:List.of(v.getFirst(),v.get(i),v.get(i+1),v.get(i+1))){
          var world=projection.fromUV(point);
          double px=point.x()-a.x(), pz=point.z()-a.z();
          double wb=(px*cz-pz*cx)/area, wc=(bx*pz-bz*px)/area, wa=1-wb-wc;
          var normal=na.mul(wa).add(nb.mul(wb)).add(nc.mul(wc)).normalized();
          int light=LightTexture.pack(
              interpolate(LightTexture.block(lightA),LightTexture.block(lightB),LightTexture.block(lightC),wa,wb,wc),
              interpolate(LightTexture.sky(lightA),LightTexture.sky(lightB),LightTexture.sky(lightC),wa,wb,wc));
          out.addVertex((float)(world.x()-x),(float)world.y(),(float)(world.z()-z))
              .setColor(face.color()).setUv(sprite.getU(tile.u(point)),sprite.getV(tile.v(point)))
              .setNormal((float)normal.x(),(float)normal.y(),(float)normal.z())
              .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
        }
      }
    });
  }

  private static int interpolate(int a,int b,int c,double wa,double wb,double wc){
    return Math.clamp((int)Math.round(a*wa+b*wb+c*wc),0,15);
  }
}
