package com.sanctuary.roads.traffic;

import net.minecraft.util.StringUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public final class StopNameMenu extends AbstractContainerMenu {
    public static final int MAX_NAME_LENGTH = 36;

    private final Player owner;
    private final TrafficMarker marker;
    private final String initialName;

    static void open(ServerPlayer player, TrafficMarker marker) {
        String name = marker.customName();
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> new StopNameMenu(id, inventory, marker, name),
            Component.literal("Name Vehicle Stop")), buffer -> buffer.writeUtf(name, MAX_NAME_LENGTH));
    }

    static StopNameMenu client(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        return new StopNameMenu(id, inventory, null, buffer.readUtf(MAX_NAME_LENGTH));
    }

    StopNameMenu(int id, Inventory inventory, TrafficMarker marker, String initialName) {
        super(TrafficMenu.STOP_NAME.get(), id);
        this.owner = inventory.player;
        this.marker = marker;
        this.initialName = initialName;
    }

    public String initialName() { return initialName; }

    @Override public boolean stillValid(Player player) {
        return player == owner && (marker == null || !marker.isRemoved()
            && marker.kind() == TrafficBlock.Kind.STOP
            && player.level().getBlockEntity(marker.getBlockPos()) == marker
            && player.distanceToSqr(marker.getBlockPos().getCenter()) <= 64
            && player.level().mayInteract(player, marker.getBlockPos()));
    }

    boolean rename(Player player, String name) {
        if (marker == null || player.level().isClientSide || !stillValid(player)
                || name.length() > MAX_NAME_LENGTH) return false;
        marker.rename(StringUtil.filterText(name).strip());
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
