package com.sanctuary.roads.client;

import com.sanctuary.roads.traffic.TrafficEditorPackets;
import com.sanctuary.roads.traffic.TrafficMenu;
import com.sanctuary.roads.traffic.VehicleSchedule;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

final class TrafficScreen extends AbstractContainerScreen<TrafficMenu> {
    private boolean edit;
    private int page, selected, scheduleSize;
    private StepEditor editor;
    private boolean editorMousePress;
    private long layoutKey=Long.MIN_VALUE;

    TrafficScreen(TrafficMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=288;
        imageHeight=menu.standalone()?220:252;
        edit=menu.standalone();
    }

    @Override protected void init(){
        super.init();
        if (editor == null) layout();
        else editor.layout();
    }
    @Override protected void setInitialFocus() {
        if (editor == null) super.setInitialFocus();
        else editor.focusInput();
    }

    private void send(int operation,int value){
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,TrafficMenu.command(operation,value));
    }
    private Button button(int x,int y,int w,String caption,Runnable operation){
        return addRenderableWidget(Button.builder(Component.literal(caption),btn->operation.run())
            .bounds(leftPos+x,topPos+y,w,18).build());
    }
    private void selectPage(boolean schedule){
        edit=schedule;
        page=selected=0;
        layout();
    }
    @Override protected void containerTick(){
        super.containerTick();
        if (editor != null) {
            if (menu.scheduleItem().isEmpty()) closeEditor();
        } else if (layoutKey != key()) layout();
    }
    private long key(){
        return java.util.Objects.hash(menu.schedule(),menu.interval(),menu.limit(),menu.speed(),
            menu.random(),menu.paused(),menu.primary(),menu.secondary(),menu.homeIndex(),
            java.util.stream.IntStream.range(0,menu.standalone()?0:menu.choices().size()).filter(menu::enabled).map(i->1<<i).sum(),
            menu.scheduleItem().isEmpty());
    }
    private void layout(){
        clearFocus();
        clearWidgets();
        layoutKey=key();
        if(!menu.standalone()){
            button(9,30,76,"Spawner",()->selectPage(false)).active=edit;
            button(89,30,78,"Schedule",()->selectPage(true)).active=!edit;
        }
        if(edit){schedule();return;}
        var choices=menu.choices();
        page=Math.min(page,Math.max(0,(choices.size()-1)/4));
        for(int row=0;row<4;row++){
            int index=page*4+row;
            if(index>=choices.size())break;
            var entry=choices.get(index);
            String name=Component.translatable("item.create_roads."+entry.vehicle().id).getString();
            if(entry.trailer()!=null)name+=" + "+Component.translatable("item.create_roads."+entry.trailer().id).getString();
            button(9,54+20*row,147,(menu.enabled(index)?"[x] ":"[ ] ")+font.plainSubstrByWidth(name,125),
                ()->send(TrafficMenu.FLEET,index));
        }
        button(9,137,30,"<",()->{page--;layout();}).active=page>0;
        button(43,137,30,">",()->{page++;layout();}).active=(page+1)*4<choices.size();
        counter(54,menu.interval()+" s",TrafficMenu.INTERVAL,1);
        counter(74,menu.limit()+" active",TrafficMenu.LIMIT,1);
        counter(94,menu.speed()+" MPH",TrafficMenu.SPEED,5);
        if(menu.ambient())button(164,114,115,menu.random()?"Random paint: On":"Random paint: Off",()->send(TrafficMenu.RANDOM,0));
        else{
            button(164,114,56,paint(menu.primary()),()->send(TrafficMenu.PRIMARY,0));
            button(222,114,57,paint(menu.secondary()),()->send(TrafficMenu.SECONDARY,0));
        }
        button(164,137,115,menu.paused()?"Resume dispatch":"Pause dispatch",()->send(TrafficMenu.PAUSE,0));
    }
    private String paint(int dye){return dye<0?"Factory":DyeColor.byId(dye).getName().replace('_',' ');}
    private void counter(int y,String label,int control,int delta){
        button(164,y,20,"-",()->send(control,-delta));
        button(187,y,69,label,()->{}).active=false;
        button(259,y,20,"+",()->send(control,delta));
    }
    private int scheduleTop() { return menu.standalone() ? 34 : 52; }
    private int rowsPerPage() { return menu.standalone() ? 7 : 3; }
    private int timelineHeight() { return rowsPerPage() * 20 + 7; }

    private void schedule() {
        if (menu.scheduleItem().isEmpty()) return;
        int y = scheduleTop();
        var schedule = menu.schedule();
        var rows = schedule.steps();
        scheduleSize = rows.size();
        selected = Math.clamp(selected, 0, Math.max(0, rows.size() - 1));
        int lastPage = Math.min(rows.size(), VehicleSchedule.MAX_STEPS - 1) / rowsPerPage();
        page = Math.clamp(page, 0, lastPage);
        for (int row = 0; row < rowsPerPage(); row++) {
            int index = page * rowsPerPage() + row;
            if (index >= rows.size()) {
                if (rows.size() < VehicleSchedule.MAX_STEPS)
                    button(33, y + 6 + 20 * row, 82, "+ Add step", () -> openEditor(rows.size()));
                break;
            }
            var step = rows.get(index);
            String label = switch (step.kind()) {
                case DRIVE -> "Drive to " + step.name();
                case SPEED -> "Max speed  " + step.value() + " MPH";
                case HOME -> "Return home";
            };
            Button entry = button(33, y + 6 + 20 * row, 244,
                (index == selected ? ">  " : "") + font.plainSubstrByWidth(label, 212), () -> openEditor(index));
            if (step.kind() == VehicleSchedule.Kind.DRIVE)
                entry.setTooltip(Tooltip.create(Component.literal(step.stop().toShortString() + "  •  " + conditionLabel(step.condition()))));
        }
        int controls = y + timelineHeight() + 3;
        button(10, controls, 72, schedule.repeat() ? "Repeat route" : "Run once", () -> send(TrafficMenu.LOOP, 0));
        button(86, controls, 29, "Up", () -> moveSelection(-1)).active = selected > 0;
        button(118, controls, 42, "Down", () -> moveSelection(1)).active = selected + 1 < rows.size();
        button(164, controls, 23, "<", () -> { page--; layout(); }).active = page > 0;
        button(190, controls, 23, ">", () -> { page++; layout(); }).active = page < lastPage;
        if (menu.standalone()) {
            button(221, controls, 56, "Done", this::onClose);
        } else {
            button(221, controls, 56, "Set home", () -> openEditorForHome(menu.homeIndex())).active = !menu.stations().isEmpty();
        }
    }

    private void moveSelection(int offset) {
        send(offset < 0 ? TrafficMenu.MOVE_UP : TrafficMenu.MOVE_DOWN, selected);
        selected += offset;
        page = selected / rowsPerPage();
        layout();
    }

    private void openEditor(int index) {
        selected = index;
        editor = new StepEditor(index, false);
        editor.layout();
    }

    private void openEditorForHome(int station) {
        editor = new StepEditor(-1, true);
        if (station >= 0) editor.chooseStation(station);
        editor.layout();
    }

    private void closeEditor() {
        editor = null;
        layout();
    }

    private static String conditionLabel(VehicleSchedule.Condition condition) {
        return switch (condition) {
            case STATION_DEFAULT -> "Stop default";
            case TIMER -> "Timer";
            case REDSTONE -> "Redstone";
            case LOADED -> "Load target";
            case EMPTY -> "Trailer empty";
        };
    }

    private final class StepEditor {
        private final int index;
        private final boolean settingHome;
        private final VehicleSchedule snapshot = menu.schedule();
        private final boolean existing;
        private final List<AbstractWidget> widgets = new ArrayList<>();
        private VehicleSchedule.Kind kind = VehicleSchedule.Kind.DRIVE;
        private VehicleSchedule.Condition condition = VehicleSchedule.Condition.STATION_DEFAULT;
        private boolean either;
        private int station = -1;
        private boolean keepOriginalStop;
        private int resultPage;
        private String query = "";
        private String wait = "5";
        private String speed = "25";
        private EditBox search;
        private EditBox number;
        private Button save;
        private Button previous;
        private Button next;
        private Button combine;
        private final Button[] results = new Button[2];
        private int[] matches = new int[0];
        private int x, y;

        StepEditor(int index, boolean settingHome) {
            this.index = index;
            this.settingHome = settingHome;
            existing = !settingHome && index < snapshot.steps().size();
            if (!existing) return;
            var step = snapshot.steps().get(index);
            kind = step.kind();
            condition = step.condition();
            either = step.either();
            if (kind == VehicleSchedule.Kind.SPEED) speed = Integer.toString(step.value());
            if (kind == VehicleSchedule.Kind.DRIVE) {
                wait = Integer.toString(step.value());
                var stations = menu.stations();
                for (int i = 0; i < stations.size(); i++)
                    if (stations.get(i).pos().equals(step.stop())) { station = i; break; }
                query = station >= 0 ? stations.get(station).name() : step.name();
                keepOriginalStop = station < 0;
            }
        }

        void layout() {
            clearFocus();
            clearWidgets();
            widgets.clear();
            x = leftPos + 15;
            y = (height - 160) / 2;
            search = number = null;
            if (!settingHome) {
                modalButton(12, 28, 72, "Drive to stop", () -> changeKind(VehicleSchedule.Kind.DRIVE)).active =
                    kind != VehicleSchedule.Kind.DRIVE;
                modalButton(88, 28, 78, "Max speed", () -> changeKind(VehicleSchedule.Kind.SPEED)).active =
                    kind != VehicleSchedule.Kind.SPEED;
                modalButton(170, 28, 78, "Return home", () -> changeKind(VehicleSchedule.Kind.HOME)).active =
                    kind != VehicleSchedule.Kind.HOME;
            }
            if (kind == VehicleSchedule.Kind.DRIVE) {
                search = field(12, 51, 236, "Find a stop", query, 36);
                search.setResponder(value -> {
                    query = value;
                    station = -1;
                    keepOriginalStop = false;
                    resultPage = 0;
                    refreshResults();
                });
                for (int row = 0; row < results.length; row++) {
                    int entry = row;
                    results[row] = modalButton(12, 72 + row * 18, 206, "", () -> {
                        chooseStation(matches[resultPage * results.length + entry]);
                        refreshResults();
                    });
                }
                previous = modalButton(223, 72, 25, "<", () -> { resultPage--; refreshResults(); });
                next = modalButton(223, 90, 25, ">", () -> { resultPage++; refreshResults(); });
                if (!settingHome) {
                    number = field(53, 112, 32, "Seconds", wait, 3);
                    number.setFilter(value -> value.matches("[0-9]{0,3}"));
                    number.setResponder(value -> { wait = value; updateSave(); });
                    modalButton(91, 112, 94, conditionLabel(condition), () -> {
                        condition = VehicleSchedule.Condition.values()[(condition.ordinal() + 1)
                            % VehicleSchedule.Condition.values().length];
                        layout();
                    });
                    combine = modalButton(190, 112, 58, either ? "Either" : "Both", () -> {
                        either = !either;
                        combine.setMessage(Component.literal(either ? "Either" : "Both"));
                    });
                    combine.setTooltip(Tooltip.create(Component.literal("Combine the timer with the stop condition.")));
                    number.setEditable(condition != VehicleSchedule.Condition.STATION_DEFAULT);
                }
            } else if (kind == VehicleSchedule.Kind.SPEED) {
                number = field(12, 70, 56, "Miles per hour", speed, 3);
                number.setFilter(value -> value.matches("[0-9]{0,3}"));
                number.setResponder(value -> { speed = value; updateSave(); });
            }
            if (existing) modalButton(12, 135, 56, "Remove", () -> {
                if (snapshot.equals(menu.schedule())) send(TrafficMenu.REMOVE, index);
                closeEditor();
            });
            modalButton(114, 135, 62, "Cancel", TrafficScreen.this::closeEditor);
            save = modalButton(180, 135, 68, "Confirm", this::save);
            if (kind == VehicleSchedule.Kind.DRIVE) refreshResults();
            else updateSave();
            focusInput();
        }

        private void focusInput() {
            if (search != null) setInitialFocus(search);
            else if (number != null) setInitialFocus(number);
            else setInitialFocus(save);
        }

        private void changeKind(VehicleSchedule.Kind type) {
            kind = type;
            layout();
        }

        private Button modalButton(int dx, int dy, int width, String text, Runnable action) {
            var button = Button.builder(Component.literal(text), clicked -> action.run())
                .bounds(x + dx, y + dy, width, 16).build();
            widgets.add(addWidget(button));
            return button;
        }

        private EditBox field(int dx, int dy, int width, String label, String value, int limit) {
            var box = new EditBox(font, x + dx, y + dy, width, 16, Component.literal(label));
            box.setMaxLength(limit);
            box.setHint(Component.literal(label));
            box.setValue(value);
            widgets.add(addWidget(box));
            return box;
        }

        private void chooseStation(int choice) {
            String name = menu.stations().get(choice).name();
            if (search != null) search.setValue(name);
            query = name;
            station = choice;
            keepOriginalStop = false;
        }

        private void refreshResults() {
            String term = query.strip().toLowerCase(Locale.ROOT);
            matches = IntStream.range(0, menu.stations().size()).filter(i -> {
                var entry = menu.stations().get(i);
                return entry.name().toLowerCase(Locale.ROOT).contains(term) || entry.pos().toShortString().contains(term);
            }).toArray();
            resultPage = Math.clamp(resultPage, 0, Math.max(0, (matches.length - 1) / results.length));
            for (int row = 0; row < results.length; row++) {
                int match = resultPage * results.length + row;
                Button button = results[row];
                button.visible = match < matches.length;
                if (!button.visible) continue;
                int result = matches[match];
                var entry = menu.stations().get(result);
                String coords = entry.pos().toShortString();
                button.setMessage(Component.literal((station == result ? "> " : "")
                    + font.plainSubstrByWidth(entry.name(), 169 - font.width(coords)) + "  •  " + coords));
                button.setTooltip(Tooltip.create(Component.literal(entry.name() + "  •  " + coords)));
            }
            previous.active = resultPage > 0;
            next.active = (resultPage + 1) * results.length < matches.length;
            updateSave();
        }

        private void updateSave() {
            if (kind == VehicleSchedule.Kind.DRIVE && !settingHome) {
                combine.active = condition != VehicleSchedule.Condition.STATION_DEFAULT
                    && condition != VehicleSchedule.Condition.TIMER && !wait.isEmpty() && !wait.matches("0+");
            }
            save.active = switch (kind) {
                case DRIVE -> (station >= 0 || keepOriginalStop) && (settingHome || !wait.isEmpty());
                case SPEED -> !speed.isEmpty();
                case HOME -> true;
            };
        }

        void enter() {
            if (save.active) save();
            else if (getFocused() == search && matches.length == 1) {
                chooseStation(matches[0]);
                refreshResults();
            }
        }

        private void save() {
            if (!save.active) return;
            if (settingHome) send(TrafficMenu.SET_HOME, station);
            else {
                int value = switch (kind) {
                    case DRIVE -> Integer.parseInt(wait);
                    case SPEED -> Integer.parseInt(speed);
                    case HOME -> 0;
                };
                PacketDistributor.sendToServer(new TrafficEditorPackets.EditStep(menu.containerId,
                    snapshot.revision(), index, kind.ordinal(), station, value, condition.ordinal(), either));
                page = index / rowsPerPage();
            }
            closeEditor();
        }

        void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            graphics.fill(0, 0, width, height, 0xa0091118);
            graphics.fill(x + 3, y + 4, x + 261, y + 163, 0xa0000000);
            graphics.fill(x, y, x + 260, y + 160, 0xff19232c);
            graphics.renderOutline(x, y, 260, 160, 0xff6a8493);
            graphics.fill(x + 1, y + 1, x + 259, y + 22, 0xff2c454f);
            graphics.fill(x + 1, y + 22, x + 259, y + 23, 0xffb67d4f);
            graphics.drawString(font, settingHome ? "Set Home Stop" : "Schedule Instruction", x + 12, y + 7,
                0xffe0edf1, false);
            if (kind == VehicleSchedule.Kind.DRIVE) {
                if (matches.length == 0) graphics.drawString(font,
                    keepOriginalStop ? "Keeping the saved stop" : "No matching stops", x + 12, y + 84, 0xffb4c7cf, false);
                if (!settingHome) graphics.drawString(font, "Wait (s)", x + 12, y + 117, 0xffb4c7cf, false);
            } else if (kind == VehicleSchedule.Kind.SPEED) {
                graphics.drawString(font, "Speed limit applies to following legs.", x + 12, y + 54, 0xffb4c7cf, false);
                graphics.drawString(font, "MPH", x + 73, y + 74, 0xffb4c7cf, false);
            } else {
                graphics.drawString(font, "Drive to the spawner's configured home stop.", x + 12, y + 54,
                    0xffb4c7cf, false);
            }
            for (AbstractWidget widget : widgets) widget.render(graphics, mouseX, mouseY, partial);
        }
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (editor == null) return super.keyPressed(key, scan, modifiers);
        if (key == GLFW.GLFW_KEY_ESCAPE) { closeEditor(); return true; }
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
        if (getFocused() instanceof EditBox field) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) editor.enter();
            else field.keyPressed(key, scan, modifiers);
        } else if (getFocused() != null) getFocused().keyPressed(key, scan, modifiers);
        return true;
    }

    @Override public boolean charTyped(char character, int modifiers) {
        if (editor == null) return super.charTyped(character, modifiers);
        if (getFocused() instanceof EditBox field) field.charTyped(character, modifiers);
        return true;
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        return editor != null || super.keyReleased(key, scan, modifiers);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (editor == null) return super.mouseClicked(x, y, button);
        editorMousePress = true;
        var activeEditor = editor;
        for (var widget : List.copyOf(activeEditor.widgets)) {
            if (!widget.mouseClicked(x, y, button)) continue;
            if (editor == activeEditor && activeEditor.widgets.contains(widget)) {
                setFocused(widget);
                if (button == 0) setDragging(true);
            }
            break;
        }
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (editor == null && !editorMousePress) return super.mouseReleased(x, y, button);
        editorMousePress = false;
        setDragging(false);
        if (getFocused() != null) getFocused().mouseReleased(x, y, button);
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (editor == null) return editorMousePress || super.mouseDragged(x, y, button, dx, dy);
        if (isDragging() && getFocused() != null) getFocused().mouseDragged(x, y, button, dx, dy);
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (editor != null) return true;
        int yTop = topPos + scheduleTop();
        if (!edit || menu.scheduleItem().isEmpty() || vertical == 0 || x < leftPos + 9
                || x >= leftPos + 279 || y < yTop || y >= yTop + timelineHeight()) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        int lastPage = Math.min(menu.schedule().steps().size(), VehicleSchedule.MAX_STEPS - 1) / rowsPerPage();
        page = Math.clamp(page + (vertical > 0 ? -1 : 1), 0, lastPage);
        layout();
        return true;
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY){
        graphics.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xff171e24);
        graphics.renderOutline(leftPos,topPos,imageWidth,imageHeight,0xff586976);
        graphics.fill(leftPos+5,topPos+6,leftPos+imageWidth-5,topPos+28,0xff24303a);
        slot(graphics,255,11);
        if (edit && !menu.scheduleItem().isEmpty()) {
            int y = topPos + scheduleTop();
            graphics.fill(leftPos + 9, y, leftPos + 279, y + timelineHeight(), 0xff101a21);
            graphics.renderOutline(leftPos + 9, y, 270, timelineHeight(), 0xff3e5663);
            graphics.fill(leftPos + 21, y + 1, leftPos + 22, y + timelineHeight() - 1, 0xffb67d4f);
            int entries = Math.min(scheduleSize + 1, VehicleSchedule.MAX_STEPS);
            int count = Math.min(rowsPerPage(), entries - page * rowsPerPage());
            for (int row = 0; row < count; row++) {
                int dot = y + 13 + 20 * row;
                graphics.fill(leftPos + 19, dot, leftPos + 24, dot + 4, 0xfff0bd7a);
            }
        }
        if(!menu.standalone())for(int i=1;i<menu.slots.size();i++){
            var slot=menu.slots.get(i);
            slot(graphics,slot.x,slot.y);
        }
    }
    private void slot(GuiGraphics graphics,int x,int y){
        graphics.fill(leftPos+x-1,topPos+y-1,leftPos+x+17,topPos+y+17,0xff44545f);
        graphics.fill(leftPos+x,topPos+y,leftPos+x+16,topPos+y+16,0xff10161b);
    }
    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY){
        graphics.drawString(font,title,10,13,0xffd9e5ea,false);
        if(!menu.standalone()){
            graphics.drawString(font,"Schedule slot",181,14,0xffabbfc8,false);
            graphics.drawString(font,playerInventoryTitle,9,161,0xffabbfc8,false);
        }
        if(edit&&menu.scheduleItem().isEmpty())graphics.drawString(font,"Place a Vehicle Schedule in the slot.",
            10,65,0xffd9e5ea,false);
        if(edit&&!menu.standalone()&&menu.homeIndex()>=0)graphics.drawString(font,
            "Home  "+menu.stations().get(menu.homeIndex()).name(),10,34+122,0xffabbfc8,false);
    }

    @Override public void render(GuiGraphics graphics,int x,int y,float partial){
        super.render(graphics,x,y,partial);
        if (editor == null) renderTooltip(graphics,x,y);
        else editor.render(graphics,x,y,partial);
    }
}
