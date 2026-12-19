package dev.jonny.createroads.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** A read-only view of the player's carried inventory for copying a spline material. */
final class AsphaltMaterialPicker extends Screen {
  private static final int COLS = 9;
  private static final int CELL = 22;
  private static final int PANEL_WIDTH = COLS * CELL + 20;
  private static final int PANEL_HEIGHT = 184;

  private final Screen parent;
  private final java.util.function.Consumer<BlockItem> accept;
  private int left;
  private int top;
  private boolean hasBlocks;
  private String notice = "";

  AsphaltMaterialPicker(PaintWorkbenchScreen parent) {
    this(parent, parent::stageAsphaltMaterial);
  }

  AsphaltMaterialPicker(Screen parent, java.util.function.Consumer<BlockItem> accept) {
    super(Component.literal("Copy Surface Texture"));
    this.parent = parent;
    this.accept = accept;
  }

  @Override
  protected void init() {
    left = (width - PANEL_WIDTH) / 2;
    top = (height - PANEL_HEIGHT) / 2;
    hasBlocks = false;
    for (int slot = COLS; slot < Inventory.INVENTORY_SIZE; slot++)
      slot(slot, left + 11 + (slot % COLS) * CELL, top + 36 + (slot / COLS - 1) * CELL);
    for (int slot = 0; slot < COLS; slot++)
      slot(slot, left + 11 + slot * CELL, top + 107);
    slot(Inventory.SLOT_OFFHAND, left + 11, top + 134);
    addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
        .bounds(left + PANEL_WIDTH - 80, top + 134, 68, 20)
        .build());
  }

  private ItemStack stack(int index) {
    if (minecraft == null || minecraft.player == null) return ItemStack.EMPTY;
    return index == Inventory.SLOT_OFFHAND
        ? minecraft.player.getOffhandItem()
        : minecraft.player.getInventory().getItem(index);
  }

  private void slot(int index, int x, int y) {
    var snapshot = stack(index).copy();
    var slot = new SlotButton(x, y, snapshot, () -> select(index, snapshot));
    hasBlocks |= slot.active;
    addRenderableWidget(slot);
  }

  private void select(int index, ItemStack snapshot) {
    var current = stack(index);
    if (!current.is(snapshot.getItem()) || !(current.getItem() instanceof BlockItem item)) {
      notice = "Inventory changed. Pick a block again.";
      rebuildWidgets();
      return;
    }
    accept.accept(item);
    onClose();
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void onClose() {
    if (minecraft != null) minecraft.setScreen(minecraft.player == null ? null : parent);
  }

  @Override
  public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    graphics.fill(0, 0, width, height, 0x88080e15);
    graphics.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0xff101b28);
    graphics.fill(left, top, left + PANEL_WIDTH, top + 26, 0xff203c57);
    graphics.drawString(font, title, left + 11, top + 9, 0xffe6eff9);
    graphics.drawString(font, "Offhand", left + 37, top + 141, 0xffc6d4df);
    String message = !notice.isEmpty() ? notice
        : hasBlocks ? "Choose a block to copy its top texture." : "No blocks in your inventory.";
    graphics.drawString(font, message, left + 11, top + 165, 0xffc6d4df);
  }

  private static final class SlotButton extends Button {
    private final ItemStack stack;

    SlotButton(int x, int y, ItemStack stack, Runnable action) {
      super(x, y, 20, 20, stack.getHoverName(), button -> action.run(), DEFAULT_NARRATION);
      this.stack = stack;
      active = stack.getItem() instanceof BlockItem;
      if (!stack.isEmpty()) setTooltip(Tooltip.create(stack.getHoverName()));
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      int x = getX(), y = getY();
      graphics.fill(x, y, x + 20, y + 20,
          active && isHoveredOrFocused() ? 0xff70caff : 0xff41617a);
      graphics.fill(x + 1, y + 1, x + 19, y + 19, active ? 0xff233e55 : 0xff192635);
      if (!stack.isEmpty()) {
        graphics.renderItem(stack, x + 2, y + 2);
        graphics.renderItemDecorations(Minecraft.getInstance().font, stack, x + 2, y + 2);
      }
    }
  }
}
