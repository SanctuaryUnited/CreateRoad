package dev.jonny.createroads.race;

import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

final class RaceBrowser extends Screen {
  private static final String[] FILTERS={"All","Asphalt","Dirt / Sand","Magnetic","Mixed","Grand Prix"};
  private static final int[] COLORS={0xff70bfff,0xffdaa15d,0xffda80f6,0xff8febc5};
  private record Point(double x,double y,double z,int surface) {}
  private record Card(String name,String key,String status,String best,String classes,String vehicles,int joined,
                      int capacity,boolean circuit,int laps,List<Point> route,List<Card> rounds,int mask) {}
  private final List<Card> cards;
  private int filter,page,selected=-1,hovered=-1,round;
  private long hoverTime;

  RaceBrowser(ListTag data) {
    super(Component.literal("Sanctuary Racing"));
    cards=data.stream().map(row->read((CompoundTag)row)).toList();
  }

  private static Card read(CompoundTag data) {
    var route=new ArrayList<Point>();
    int mask=0;
    for (var v:data.getList("route",Tag.TAG_COMPOUND)) {
      var p=(CompoundTag)v;
      var item=new Point(p.getDouble("x"),p.getDouble("y"),p.getDouble("z"),p.getInt("s"));
      route.add(item);mask|=1 << (item.surface==RaceCourse.STREET?RaceCourse.ASPHALT:item.surface);
    }
    return new Card(data.getString("name"),data.getString("key"),data.getString("status"),data.getString("best"),
        data.getString("classes"),data.getString("vehicles"),data.getInt("joined"),data.getInt("capacity"),
        data.getBoolean("circuit"),data.getInt("laps"),List.copyOf(route),
        data.getList("rounds",Tag.TAG_COMPOUND).stream().map(t->read((CompoundTag)t)).toList(),mask);
  }

  @Override protected void init() {
    addRenderableWidget(Button.builder(Component.literal(FILTERS[filter]),b->{
      filter=(filter+1)%FILTERS.length;page=0; selected=-1;rebuildWidgets();
    }).bounds(18,height-33,116,20).build());
    addRenderableWidget(Button.builder(Component.literal("‹"),b->{
      page=Math.max(0,page-1);selected=-1;
    }).bounds(width-151,height-33,22,20).build());
    addRenderableWidget(Button.builder(Component.literal("›"),b->{
      page=Math.min(Math.max(0,(filtered().size()-1)/perPage()),page+1);selected=-1;
    }).bounds(width-126,height-33,22,20).build());
    addRenderableWidget(Button.builder(Component.literal("Join Race"),b->{
      var list=filtered();
      if(selected>=0 && selected<list.size() && minecraft.player!=null)
        minecraft.player.connection.sendCommand("race join "+list.get(selected).key);
    }).bounds(width-101,height-33,83,20).build());
  }

  private List<Card> filtered() {
    return cards.stream().filter(c->switch(filter) {
      case 0 -> true;
      case 4 -> c.rounds.isEmpty() && Integer.bitCount(c.mask)>1;
      case 5 -> !c.rounds.isEmpty();
      default -> c.rounds.isEmpty() && (c.mask & (1 << (filter-1)))!=0;
    }).toList();
  }

  private int columns(){return width>=570?3:width>=350?2:1;}
  private int rows(){return Math.max(1,(height-105)/116);}
  private int perPage(){return columns()*rows();}
  private int cellWidth(){return (width-34)/columns()-8;}
  private int cardX(int i){return 17+(i%columns())*(cellWidth()+8);}
  private int cardY(int i){return 43+(i/columns())*116;}
  private int hit(int mx,int my,int count) {
    for(int i=0;i<perPage() && i+page*perPage()<count;i++)
      if(mx>=cardX(i)&&mx<cardX(i)+cellWidth()&&my>=cardY(i)&&my<cardY(i)+106) return i+page*perPage();
    return -1;
  }

  @Override public boolean mouseClicked(double mx,double my,int button) {
    if(super.mouseClicked(mx,my,button))return true;
    int clicked=hit((int)mx,(int)my,filtered().size());
    if(button==0 && clicked>=0) {
      if(clicked==selected)round++;
      else {selected=clicked;round=0;}
      return true;
    }
    return false;
  }

  @Override public boolean isPauseScreen(){return false;}

  @Override public void render(GuiGraphics graphics,int mx,int my,float partialTick) {
    graphics.fill(0,0,width,height,0xf21b1c1e);
    graphics.drawString(font,title,18,15,0xffffd189);
    graphics.drawString(font,"Select a race · hover to orbit · click a Grand Prix again to preview its next round",
        18,30,0xffc5c2b6);
    var entries=filtered();
    var next=hit(mx,my,entries.size());
    long now=System.nanoTime();
    if(next!=hovered){hovered=next;hoverTime=now;}
    for(int i=0;i<perPage() && i+page*perPage()<entries.size();i++){
      int index=i+page*perPage();
      var card=entries.get(index);
      int x=cardX(i),y=cardY(i),w=cellWidth();
      boolean chosen=index==selected;
      graphics.fill(x,y,x+w,y+106,chosen?0xff544736:index==hovered?0xff3b3832:0xff2b2d31);
      graphics.fill(x+1,y+1,x+w-1,y+3,chosen?0xffedb05d:0xff565b60);
      graphics.drawString(font,font.plainSubstrByWidth(card.name,w-14),x+7,y+8,0xfff5e8d3);
      Card preview=card.rounds.isEmpty()?card:card.rounds.get(Math.floorMod(chosen?round:0,card.rounds.size()));
      boolean orbit=index==hovered && now-hoverTime>250_000_000;
      map(graphics,preview,x+8,y+23,w-16,56,orbit?(now-hoverTime)*.00000000052:0,orbit);
      String detail=card.rounds.isEmpty()?(card.circuit?card.laps+" laps":"Point-to-point")+" · "+surfaces(card.mask)
          :"Grand Prix · "+card.rounds.size()+" rounds";
      graphics.drawString(font,font.plainSubstrByWidth(detail,w-12),x+6,y+81,0xffe2be83);
      String status=card.joined+"/"+card.capacity+" · "+card.status+(card.best.isBlank()?"":" · "+card.best);
      if(chosen && !card.rounds.isEmpty()) status=preview.name+" · Round "+(Math.floorMod(round,card.rounds.size())+1);
      graphics.drawString(font,font.plainSubstrByWidth(status,w-12),x+6,y+93,0xffccc6b9);
    }
    if(entries.isEmpty())graphics.drawCenteredString(font,"No races in this filter",width/2,height/2,0xffeee3d1);
    if(selected>=0 && selected<entries.size()){
      var card=entries.get(selected);
      var preview=card.rounds.isEmpty()?card:card.rounds.get(Math.floorMod(round,card.rounds.size()));
      String details=(preview.classes.isBlank()?"All race classes":preview.classes.replace(",",", "))
          +(preview.vehicles.isBlank()?"":" · "+preview.vehicles.replace(",",", "));
      graphics.drawString(font,font.plainSubstrByWidth(details,width-36),18,height-47,0xffe7d9ba);
    }
    super.render(graphics,mx,my,partialTick);
  }

  private static String surfaces(int mask) {
    var labels=new ArrayList<String>();
    if((mask&1)!=0)labels.add("Asphalt");
    if((mask&2)!=0)labels.add("Dirt");
    if((mask&4)!=0)labels.add("Magnetic");
    return String.join(" + ",labels);
  }

  private static void map(GuiGraphics g,Card c,int x,int y,int width,int height,double angle,boolean tilt) {
    var p=c.route;
    if(p.size()<2)return;
    double cx=p.stream().mapToDouble(Point::x).average().orElse(0),
        cy=p.stream().mapToDouble(Point::y).average().orElse(0),
        cz=p.stream().mapToDouble(Point::z).average().orElse(0);
    var drawn=new ArrayList<double[]>();
    double maxU=1,maxV=1;
    for(var q:p){
      double dx=q.x-cx,dz=q.z-cz;
      double u=dx*Math.cos(angle)-dz*Math.sin(angle);
      double v=dx*Math.sin(angle)+dz*Math.cos(angle);
      if(tilt)v=.55*v-(q.y-cy)*.95;
      maxU=Math.max(maxU,Math.abs(u));maxV=Math.max(maxV,Math.abs(v));
      drawn.add(new double[]{u,v});
    }
    double scale=Math.min(width*.46/maxU,height*.42/maxV);
    for(int i=1;i<drawn.size();i++){
      var a=drawn.get(i-1);var b=drawn.get(i);
      double dx=(b[0]-a[0])*scale,dy=(b[1]-a[1])*scale;
      if(Math.hypot(dx,dy)<.1)continue;
      var pose=g.pose();
      pose.pushPose();
      pose.translate(x+width*.5+a[0]*scale,y+height*.5+a[1]*scale,0);
      pose.mulPose(Axis.ZP.rotation((float)Math.atan2(dy,dx)));
      g.fill(0,-1,Math.max(1,(int)Math.ceil(Math.hypot(dx,dy))),2,COLORS[p.get(i).surface]);
      pose.popPose();
    }
    for(int idx : new int[]{0,drawn.size()-1}) {
      var point=drawn.get(idx);
      int a=(int)(x+width*.5+point[0]*scale),b=(int)(y+height*.5+point[1]*scale);
      g.fill(a-2,b-2,a+3,b+3,idx==0?0xff65f39e:0xffffdd8f);
    }
  }
}
