package dev.jonny.createroads.module;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder.Quad;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

public final class DecorationEditing {
  private DecorationEditing() {}

  public static boolean wrench(ItemStack stack) {
    return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:tools/wrench")))
        || stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:tools/wrenches")))
        || stack.getItem().builtInRegistryHolder().key().location().equals(ResourceLocation.parse("create:wrench"));
  }

  public static List<Quad> handle(V3 origin, V3 forward, V3 up, V3 lateral, int end, int color) {
    var tip = origin.add(forward.mul(.58 * end));
    var heel = origin.sub(forward.mul(.37 * end));
    var a = heel.add(lateral.mul(.28));
    var b = heel.sub(lateral.mul(.28));
    var c = heel.add(up.mul(.28));
    var d = heel.sub(up.mul(.28));
    return List.of(new Quad(tip,a,c,c,color), new Quad(tip,c,b,b,color),
        new Quad(tip,b,d,d,color), new Quad(tip,d,a,a,color));
  }

  public static List<RoadModule> stretch(List<RoadModule> layers, UUID id, double from, double to) {
    var module = layers.stream().filter(layer -> layer.id().equals(id)).findFirst().orElseThrow(
        () -> new IllegalArgumentException("Decoration no longer exists."));
    if (!module.decorative() && !module.lighting())
      throw new IllegalArgumentException("Select a roadside decoration.");
    var parameters = new HashMap<>(module.parameters());
    parameters.put("from", Double.toString(from));
    parameters.put("to", Double.toString(to));
    var replacement = new RoadModule(id, module.type(), module.roads(), parameters, module.piers());
    replacement.validate();
    return layers.stream().map(layer -> layer == module ? replacement : layer).toList();
  }
}
