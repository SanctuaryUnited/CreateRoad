package dev.jonny.createroads.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class LayerNameScreen extends Screen {
  private final Screen back;
  private final String initial;
  private final Consumer<String> save;
  LayerNameScreen(Screen back,String initial,Consumer<String> save) {
    super(Component.literal("Rename décor layer"));
    this.back=back;
    this.initial=initial;
    this.save=save;
  }
  @Override protected void init() {
    int w=Math.min(250,width-20),x=(width-w)/2,y=height/2-19;
    var field=new EditBox(font,x,y,w,20,title);
    field.setMaxLength(40);
    field.setValue(initial);
    addRenderableWidget(field);
    setInitialFocus(field);
    addRenderableWidget(new HammerTheme.Control(x,y+23,w/2-2,20,"Apply",true,()->{
      save.accept(field.getValue().trim());
      onClose();
    }));
    addRenderableWidget(new HammerTheme.Control(x+w/2+2,y+23,w/2-2,20,"Cancel",false,this::onClose));
  }
  @Override public void onClose(){minecraft.setScreen(back);}
  @Override public boolean isPauseScreen(){return false;}
  @Override public void render(GuiGraphics g,int mx,int my,float delta) {
    g.drawCenteredString(font,title,width/2,height/2-36,HammerTheme.GOLD);
    super.render(g,mx,my,delta);
  }
}
