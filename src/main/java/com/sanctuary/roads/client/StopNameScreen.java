package com.sanctuary.roads.client;

import com.sanctuary.roads.traffic.StopNameMenu;
import com.sanctuary.roads.traffic.TrafficBlock;
import com.sanctuary.roads.traffic.TrafficEditorPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

final class StopNameScreen extends AbstractContainerScreen<StopNameMenu> {
    private EditBox name;

    StopNameScreen(StopNameMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 222;
        imageHeight = 100;
    }

    @Override protected void init() {
        String current = name == null ? menu.initialName() : name.getValue();
        super.init();
        name = addRenderableWidget(new EditBox(font, leftPos + 15, topPos + 40, 192, 20,
            Component.literal("Stop name")));
        name.setMaxLength(StopNameMenu.MAX_NAME_LENGTH);
        name.setHint(Component.literal("Stop name"));
        name.setValue(current);
        name.moveCursorToEnd(false);
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
            .bounds(leftPos + 15, topPos + 68, 75, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Save name"), button -> save())
            .bounds(leftPos + 120, topPos + 68, 87, 20).build());
    }

    @Override protected void setInitialFocus() {
        setInitialFocus(name);
    }

    private void save() {
        PacketDistributor.sendToServer(new TrafficEditorPackets.NameStop(menu.containerId, name.getValue()));
        onClose();
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (key == GLFW.GLFW_KEY_TAB) {
            var navigation = new FocusNavigationEvent.TabNavigation(!hasShiftDown());
            var path = nextFocusPath(navigation);
            if (path == null) {
                clearFocus();
                path = nextFocusPath(navigation);
            }
            if (path != null) changeFocus(path);
            return true;
        }
        if (getFocused() == name) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) save();
            else name.keyPressed(key, scan, modifiers);
            return true;
        }
        if (getFocused() != null) getFocused().keyPressed(key, scan, modifiers);
        return true;
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        return getFocused() == name || super.keyReleased(key, scan, modifiers);
    }

    @Override public boolean charTyped(char character, int modifiers) {
        if (getFocused() == name) name.charTyped(character, modifiers);
        return true;
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xff18232b);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xff6a8493);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + 29, 0xff2c454f);
        graphics.fill(leftPos + 1, topPos + 29, leftPos + imageWidth - 1, topPos + 30, 0xffb67d4f);
        graphics.renderItem(TrafficBlock.STOP.asItem().getDefaultInstance(), leftPos + 12, topPos + 7);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {
        graphics.drawString(font, title, 35, 11, 0xffe0edf1, false);
    }
}
