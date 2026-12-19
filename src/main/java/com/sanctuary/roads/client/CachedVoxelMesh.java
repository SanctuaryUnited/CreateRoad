package com.sanctuary.roads.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import com.sanctuary.roads.VehicleRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import java.io.*;
import java.util.*;

/** Exposed, greedy-merged voxel faces baked by tools/generate_assets.py. Never remeshes during entity rendering. */
final class CachedVoxelMesh {
    record Quad(float[] vertices,float[] normals,float nx,float ny,float nz,int color,int slot) {}
    record Wheel(double x,double y,double z,boolean steers,List<String> groups) {}
    List<Wheel> wheels=List.of();
    Set<String> stationary=Set.of();
    private final Map<String,List<Quad>> groups=new HashMap<>();
    static CachedVoxelMesh load(String id,boolean smooth){
        CachedVoxelMesh mesh=new CachedVoxelMesh();
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(VehicleRegistration.ID,(smooth?"smooth/":"voxel/")+id+".json"))){
            JsonObject root=JsonParser.parseReader(reader).getAsJsonObject();
            var materials=root.getAsJsonObject("materials");
            var spinGroups=new HashSet<String>();
            if(root.has("wheel_instances")){
                var wheels=new ArrayList<Wheel>();
                for(var e:root.getAsJsonArray("wheel_instances")){
                    var w=e.getAsJsonObject();var pos=w.getAsJsonArray("pivot");
                    var groups=new ArrayList<String>();
                    w.getAsJsonArray("groups").forEach(g->groups.add(g.getAsString()));
                    spinGroups.addAll(groups);
                    wheels.add(new Wheel(pos.get(0).getAsDouble(),pos.get(1).getAsDouble(),pos.get(2).getAsDouble(),
                        w.get("steers").getAsBoolean(),List.copyOf(groups)));
                }
                mesh.wheels=List.copyOf(wheels);
            }
            var staticGroups=new LinkedHashSet<String>();
            for(var group:root.getAsJsonObject("groups").entrySet()){
                List<Quad> quads=new ArrayList<>();
                for(JsonElement entry:group.getValue().getAsJsonArray()){
                    JsonObject q=entry.getAsJsonObject();float[] v=new float[12];for(int i=0;i<12;i++)v[i]=q.getAsJsonArray("v").get(i).getAsFloat();
                    int paint=-1;
                    if(materials!=null&&q.has("m")){
                        var slot=materials.getAsJsonObject(q.get("m").getAsString()).get("paint_slot");
                        if(slot!=null&&!slot.isJsonNull())paint=slot.getAsString().equals("primary")?0:1;
                    }
                    var n=q.getAsJsonArray("n");
                    float[] normals=null;
                    if(q.has("vn")){
                        normals=new float[12];
                        var values=q.getAsJsonArray("vn");
                        for(int i=0;i<12;i++)normals[i]=values.get(i).getAsFloat();
                    }
                    quads.add(new Quad(v,normals,n.get(0).getAsFloat(),n.get(1).getAsFloat(),n.get(2).getAsFloat(),q.get("c").getAsInt(),paint));
                }
                if(!spinGroups.contains(group.getKey()))staticGroups.add(group.getKey());
                mesh.groups.put(group.getKey(),List.copyOf(quads));
            }
            mesh.stationary=Collections.unmodifiableSet(staticGroups);
        }catch(IOException|RuntimeException ex){throw new IllegalStateException("Unable to load Create: Roads vehicle mesh "+id,ex);}
        return mesh;
    }
    void render(String group,PoseStack stack,VertexConsumer out,int light,float alpha){
        render(group,stack,out,light,alpha,-1);
    }
    void render(String group,PoseStack stack,VertexConsumer out,int light,float alpha,int overrideColor){
        render(group,stack,out,light,alpha,overrideColor,-1,-1);
    }
    void render(String group,PoseStack stack,VertexConsumer out,int light,float alpha,int overrideColor,int primary,int secondary){
        render(group,stack,out,light,alpha,overrideColor,primary,secondary,false);
    }
    void render(String group,PoseStack stack,VertexConsumer out,int light,float alpha,int overrideColor,
                int primary,int secondary,boolean mirror){
        render(group,stack,out,light,alpha,overrideColor,primary,secondary,mirror,0);
    }
    void render(String group,PoseStack stack,VertexConsumer out,int light,float alpha,int overrideColor,
                int primary,int secondary,boolean mirror,float flex){
        float sine=(float)Math.sin(flex), cosine=(float)Math.cos(flex);
        for(Quad q:groups.getOrDefault(group,List.of())){
            int paint=q.slot==0?primary:q.slot==1?secondary:-1;
            int c=overrideColor>=0?overrideColor:paint>=0?paint:q.color;
            float r=((c>>16)&255)/255F,g=((c>>8)&255)/255F,b=(c&255)/255F;
            for(int step=0;step<4;step++){
                int i=mirror?3-step:step;
                int vertex=i*3;
                float nx=q.normals==null?q.nx:q.normals[vertex];
                float ny=q.normals==null?q.ny:q.normals[vertex+1];
                float nz=q.normals==null?q.nz:q.normals[vertex+2];
                float x=q.vertices[vertex];
                float z=q.vertices[vertex+2];
                if(flex!=0){
                    float weight=Math.clamp(-z-2.5F,0,1);
                    float dz=z+3;
                    z+=weight*(dz*cosine-x*sine-dz);
                    x+=weight*(x*cosine+dz*sine-x);
                }
                out.addVertex(stack.last(),mirror?-x:x,q.vertices[vertex+1],z)
                    .setColor(r,g,b,alpha).setUv(i==0||i==3?0:1,i<2?0:1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(stack.last(),mirror?-nx:nx,ny,nz);
            }
        }
    }
}
