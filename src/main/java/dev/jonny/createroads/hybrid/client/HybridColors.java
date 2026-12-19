package dev.jonny.createroads.hybrid.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.hybrid.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(
    modid = CreateRoads.MOD_ID,
    bus = EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class HybridColors {
  @SubscribeEvent
  public static void blocks(RegisterColorHandlersEvent.Block e) {
    var list = new java.util.ArrayList<net.minecraft.world.level.block.Block>();
    HybridBlocks.SURFACES.values().forEach(b -> list.add(b.get()));
    list.add(HybridBlocks.MARKING.get());
    e.register(
        (state, level, pos, tint) ->
            0xff000000 | state.getValue(HybridBlocks.COLOR).getTextureDiffuseColor(),
        list.toArray(net.minecraft.world.level.block.Block[]::new));
  }

  @SubscribeEvent
  public static void items(RegisterColorHandlersEvent.Item e) {
    var items = new java.util.ArrayList<Item>();
    HybridBlocks.ITEMS.values().forEach(b -> items.add(b.get()));
    items.add(HybridBlocks.MARKING_ITEM.get());
    e.register(
        (stack, tint) -> {
          var block = ((BlockItem) stack.getItem()).getBlock();
          var state = block.defaultBlockState();
          var data = stack.get(DataComponents.BLOCK_STATE);
          if (data != null) state = data.apply(state);
          return 0xff000000 | state.getValue(HybridBlocks.COLOR).getTextureDiffuseColor();
        },
        items.toArray(Item[]::new));
  }
}
