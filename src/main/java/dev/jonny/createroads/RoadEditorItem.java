package dev.jonny.createroads;

import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Input carrier for the retained Wand and Axe; no inventory control tooltip. */
public final class RoadEditorItem extends Item {
  public RoadEditorItem(Properties properties) {
    super(properties);
  }

  @Override
  public InteractionResult useOn(UseOnContext c) {
    return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
    return InteractionResultHolder.sidedSuccess(p.getItemInHand(h), l.isClientSide);
  }
}
