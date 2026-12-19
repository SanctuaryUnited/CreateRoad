package dev.jonny.createroads.race;

import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.context.CommandContext;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.CreateRoads;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=CreateRoads.MOD_ID)
final class RaceCommands {
  private RaceCommands() {}

  @SubscribeEvent
  public static void register(RegisterCommandsEvent event) {
    var root=Commands.literal("race").executes(ctx->run(ctx,Races::browse));
    root.then(Commands.literal("edit").then(Commands.argument("name",StringArgumentType.greedyString())
        .executes(ctx->run(ctx,p->Races.edit(p,arg(ctx,"name"))))));
    root.then(Commands.literal("join").then(Commands.argument("name",StringArgumentType.greedyString())
        .executes(ctx->run(ctx,p->Races.join(p,arg(ctx,"name"))))));
    root.then(Commands.literal("save").then(Commands.literal("circuit").executes(ctx->run(ctx,p->Races.save(p,true))))
        .then(Commands.literal("sprint").executes(ctx->run(ctx,p->Races.save(p,false)))));
    root.then(Commands.literal("waypoints").then(Commands.argument("name",StringArgumentType.greedyString())
        .executes(ctx->run(ctx,p->waypoints(p,arg(ctx,"name"))))));
    root.then(Commands.literal("clearroute").executes(ctx->run(ctx,p->{Races.draft(p).anchors().clear();Races.showDraft(p);})));
    root.then(Commands.literal("discard").executes(ctx->run(ctx,Races::cancelDraft)));
    root.then(Commands.literal("leave").executes(ctx->run(ctx,p->Races.leave(p,false))));
    root.then(Commands.literal("cancel").executes(ctx->run(ctx,p->Races.leave(p,true))));
    root.then(Commands.literal("start").executes(ctx->run(ctx,Races::start)));
    root.then(Commands.literal("assign").then(Commands.argument("driver",EntityArgument.player())
        .then(Commands.argument("slot",IntegerArgumentType.integer(1,32)).executes(ctx->{
          var driver=EntityArgument.getPlayer(ctx,"driver");
          return run(ctx,p->Races.assign(p,driver,IntegerArgumentType.getInteger(ctx,"slot")));
        }))));
    var config=Commands.literal("set");
    for (String option : List.of("class","vehicles","grid","sky","speed","capacity","laps","boost","line","closed"))
      config.then(Commands.literal(option).then(Commands.argument("value",StringArgumentType.greedyString())
          .executes(ctx->run(ctx,p->set(p,option,arg(ctx,"value"))))));
    root.then(config);
    root.then(Commands.literal("slot").then(Commands.argument("number",IntegerArgumentType.integer(1,32))
        .then(Commands.argument("side",DoubleArgumentType.doubleArg(-40,40))
        .then(Commands.argument("distance",DoubleArgumentType.doubleArg(0,400)).executes(ctx->run(ctx,p->{
          var options=Races.draft(p).options();
          var slots=options.getCompound("slots");
          var slot=new CompoundTag();
          slot.putDouble("side",DoubleArgumentType.getDouble(ctx,"side"));
          slot.putDouble("back",DoubleArgumentType.getDouble(ctx,"distance"));
          slots.put(Integer.toString(IntegerArgumentType.getInteger(ctx,"number")),slot);
          options.put("slots",slots);
          Races.showDraft(p);
        }))))));
    root.then(Commands.literal("series").then(Commands.literal("save")
        .then(Commands.argument("name",StringArgumentType.string())
        .then(Commands.argument("rounds",StringArgumentType.greedyString()).executes(ctx->run(ctx,p->series(p,arg(ctx,"name"),arg(ctx,"rounds"))))))));
    root.then(Commands.literal("line").then(Commands.literal("full").executes(ctx->run(ctx,p->line(p,"full"))))
        .then(Commands.literal("braking").executes(ctx->run(ctx,p->line(p,"braking"))))
        .then(Commands.literal("off").executes(ctx->run(ctx,p->line(p,"off")))));
    root.then(Commands.literal("help").executes(ctx->run(ctx,p->Races.say(p,
        "/race edit <name>, right-click anchors with a Road Hammer, /race set, /race save circuit|sprint, /race start, /race leave"))));
    event.getDispatcher().register(root);
  }

  private static void waypoints(ServerPlayer player,String name) {
    var level=player.serverLevel();
    var course=RaceData.get(level).courses.get(RaceCourse.key(name));
    if(course==null)throw new IllegalArgumentException("Race not found.");
    var gates=RaceRoute.resolve(level,course).gates();
    String dimension=level.dimension().location().toString();
    String mapDimension=switch(dimension) {
      case "minecraft:overworld" -> "Internal-overworld";
      case "minecraft:the_nether" -> "Internal-the-nether";
      case "minecraft:the_end" -> "Internal-the-end";
      default -> "";
    };
    Races.say(player,"Click a checkpoint to copy it. Custom dimensions use plain XYZ coordinates.");
    String safe=course.name().replaceAll("[^a-zA-Z0-9 _-]","_");
    if(safe.length()>20)safe=safe.substring(0,20);
    int count=course.circuit()?gates.size()-1:gates.size();
    for(int i=0;i<count;i++) {
      var point=gates.get(i).pos();
      var pos=net.minecraft.core.BlockPos.containing(point.x(),point.y(),point.z());
      String marker=i==0?"S":i+1==count&&!course.circuit()?"F":Integer.toString(i);
      String xyz=pos.getX()+" "+pos.getY()+" "+pos.getZ();
      String payload=mapDimension.isEmpty()?xyz:"xaero-waypoint:"+safe+" "+marker+":"+marker+":"
          +pos.getX()+":"+pos.getY()+":"+pos.getZ()+":10:false:0:"+mapDimension;
      player.sendSystemMessage(net.minecraft.network.chat.Component.literal(marker+" · "+xyz)
          .withStyle(style->style.withClickEvent(new net.minecraft.network.chat.ClickEvent(
              net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD,payload))));
    }
  }

  private static void line(ServerPlayer player,String mode) {
    var tag=new CompoundTag();
    tag.putString("mode",mode);
    RacePackets.send(player,"line",tag);
  }

  private static String arg(CommandContext<CommandSourceStack> ctx,String name) {
    return StringArgumentType.getString(ctx,name);
  }

  private static int run(CommandContext<CommandSourceStack> ctx,Consumer<ServerPlayer> work)
      throws com.mojang.brigadier.exceptions.CommandSyntaxException {
    var player=ctx.getSource().getPlayerOrException();
    try {
      work.accept(player);
      return 1;
    } catch(IllegalArgumentException error) {
      Races.say(player,error.getMessage());
      return 0;
    }
  }

  private static void set(ServerPlayer player,String key,String input) {
    var options=Races.draft(player).options();
    String value=input.trim().toLowerCase(Locale.ROOT);
    switch(key) {
      case "class" -> options.putString("classes",select(value,Set.of("street","rally","motogp","racing")));
      case "vehicles" -> options.putString("vehicles",select(value,
          Arrays.stream(VehicleModel.values()).map(model->model.id).collect(java.util.stream.Collectors.toSet())));
      case "grid" -> {
        if(!Set.of("paired","staggered","single").contains(value)) throw new IllegalArgumentException("Use paired, staggered, or single.");
        options.putString("grid",value);
      }
      case "sky" -> options.putInt("sky",value.equals("world")?-1:integer(value,0,23999));
      case "speed" -> options.putDouble("skySpeed",number(value,0,20));
      case "capacity" -> options.putInt(key,integer(value,1,32));
      case "laps" -> options.putInt(key,integer(value,1,20));
      case "boost","line","closed" -> {
        if(!Set.of("on","off").contains(value)) throw new IllegalArgumentException("Use on or off.");
        options.putBoolean(key,value.equals("on"));
      }
      default -> throw new IllegalArgumentException("Unknown race option.");
    }
    Races.showDraft(player);
    Races.say(player,key+" set to "+value);
  }

  private static String select(String value,Set<String> possible) {
    if(value.equals("any")) return "";
    var list=Arrays.stream(value.split(",")).map(String::trim).distinct().toList();
    if(list.isEmpty() || !possible.containsAll(list)) throw new IllegalArgumentException("Use any or valid names separated by commas.");
    return String.join(",",list);
  }

  private static int integer(String value,int min,int max) {
    double result=number(value,min,max);
    if(result!=Math.rint(result)) throw new IllegalArgumentException("Use a whole number.");
    return (int)result;
  }

  private static double number(String value,double min,double max) {
    double parsed;
    try { parsed=Double.parseDouble(value); }
    catch(NumberFormatException e) { throw new IllegalArgumentException("Enter a number from "+min+" to "+max); }
    if(!Double.isFinite(parsed)||parsed<min||parsed>max)
      throw new IllegalArgumentException("Enter a number from "+min+" to "+max);
    return parsed;
  }

  private static void series(ServerPlayer player,String name,String definition) {
    var data=RaceData.get(player.serverLevel());
    String id=RaceCourse.key(name);
    var previous=data.series.get(id);
    if(previous!=null) Races.own(player,previous.owner());
    if(previous==null && data.series.size()>=8) throw new IllegalArgumentException("The dimension has eight saved series.");
    var pieces=definition.split(";");
    var rounds=Arrays.stream(pieces[0].split("\\|")).map(String::trim).map(RaceCourse::key).toList();
    if(rounds.size()<2 || rounds.size()>6 || !data.courses.keySet().containsAll(rounds))
      throw new IllegalArgumentException("List two to six saved layouts separated by |.");
    String grid="finish";
    boolean swaps=false;
    int sky=-1;
    double skySpeed=1;
    List<Integer> points=List.of(15,12,10,8,6,5,4,3,2,1);
    for (int i=1;i<pieces.length;i++) {
      var pair=pieces[i].trim().split("=",2);
      if(pair.length!=2) throw new IllegalArgumentException("Use grid=finish; swaps=on; points=15,12,10");
      var value=pair[1].trim();
      switch(pair[0].trim()) {
        case "grid" -> {
          if(!Set.of("finish","standings","reverse").contains(value)) throw new IllegalArgumentException("Unknown grid order.");
          grid=value;
        }
        case "swaps" -> {
          if(!Set.of("on","off").contains(value)) throw new IllegalArgumentException("Use swaps=on or swaps=off.");
          swaps=value.equals("on");
        }
        case "sky" -> sky=value.equals("world")?-1:integer(value,0,23999);
        case "speed" -> skySpeed=number(value,0,20);
        case "points" -> {
          points=Arrays.stream(value.split(",")).map(v->integer(v.trim(),0,999)).toList();
          if(points.isEmpty()||points.size()>32) throw new IllegalArgumentException("Enter one to 32 point awards.");
        }
        default -> throw new IllegalArgumentException("Unknown series option.");
      }
    }
    data.series.put(id,new RaceData.Series(name,previous==null?player.getUUID():previous.owner(),rounds,points,grid,swaps,sky,skySpeed));
    data.setDirty();
    Races.say(player,"Saved Grand Prix "+name);
  }
}
