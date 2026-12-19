package dev.jonny.createroads.anchor;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Exact before/after states owned by one road edit. Replays never replace a conflicting block. */
public record TerrainDelta(Map<BlockPos, Change> blocks) {
  public record Change(BlockState before,BlockState after) {}
  public static final TerrainDelta EMPTY=new TerrainDelta(Map.of());

  public TerrainDelta { blocks=Map.copyOf(blocks); }

  public static boolean allowed(ServerPlayer player,BlockPos pos, BlockState old, boolean breaking) {
    if(!canEdit(player,pos,old))return false;
    var level=player.serverLevel();
    return breaking
        ? !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level,pos,old,player)).isCanceled()
        : !EventHooks.onBlockPlace(player,BlockSnapshot.create(level.dimension(),level,pos),Direction.UP);
  }

  static boolean canEdit(ServerPlayer player,BlockPos pos,BlockState old) {
    var level=player.serverLevel();
    return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos)
        && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player,pos)
        && player.mayUseItemAt(pos,Direction.UP,player.getMainHandItem())
        && level.getBlockEntity(pos)==null && !old.hasBlockEntity();
  }

  public TerrainDelta replay(ServerPlayer player,boolean reverse) {
    if (blocks.isEmpty()) return this;
    var level=player.serverLevel();
    var changed=new LinkedHashMap<BlockPos,Change>();
    var claims=PlotClaims.access(player);
    var ordered=blocks.entrySet().stream()
        .sorted(Map.Entry.comparingByKey(java.util.Comparator.comparingInt(BlockPos::getY)))
        .toList();
    for(var entry : ordered){
      var pos=entry.getKey(); var change=entry.getValue();
      var expected=reverse?change.after:change.before;
      var target=reverse?change.before:change.after;
      if(!level.hasChunkAt(pos) || !level.getBlockState(pos).equals(expected)
          || claims!=null&&!claims.allows(pos,target.isAir())
          || !canEdit(player,pos,expected))continue;
      if(target.isAir() && !allowed(player,pos,expected,true))continue;
      var snapshot=target.isAir()?null:BlockSnapshot.create(level.dimension(),level,pos);
      int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
      if (!level.setBlock(pos,target,flags))continue;
      if(snapshot!=null && EventHooks.onBlockPlace(player,snapshot,Direction.UP)){
        level.setBlock(pos,expected,flags);
        continue;
      }
      changed.put(pos,change);
    }
    if(changed.size()!=blocks.size())player.sendSystemMessage(Component.literal(
        "Road terrain history left "+(blocks.size()-changed.size())+" changed, protected, or unloaded block(s) in place."));
    return new TerrainDelta(changed);
  }

  public void verifyClaims(ServerPlayer player,boolean reverse) {
    if(blocks.isEmpty())return;
    var claims=PlotClaims.access(player);
    if(claims!=null)blocks.forEach((pos,change)->claims.require(pos,
        (reverse?change.before:change.after).isAir()));
  }
}
