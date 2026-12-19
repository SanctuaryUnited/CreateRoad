package com.sanctuary.roads.vehicle;

import com.sanctuary.roads.core.DrivingPhysics;
import com.sanctuary.roads.core.DrivingPhysics.Handling;
import net.minecraft.world.phys.Vec3;

public enum VehicleModel {
    COUPE("test_coupe",4.6,1.5,2.2,2.65,Kind.LEGACY),
    HURACAN("huracan_evo_coupe",7.50,1.90625,3,4.34375,Kind.STREET),
    CORVETTE_C8("corvette_c8_convertible",7.8125,1.9375,3,4.34375,Kind.STREET),
    REVUELTO("lamborghini_revuelto",7.75,1.8125,3,4.34375,Kind.TRACK),
    URUS("lamborghini_urus",7.125,2.3125,3,4.1875,Kind.STREET),
    BRONCO("ford_bronco",7.125,2.78125,3,4.375,Kind.RALLY),
    BRONCO_RALLY("ford_bronco_rally",7.125,2.78125,3,4.375,Kind.RALLY),
    TACOMA("toyota_tacoma_trd_off_road",7.875,2.625,3,4.75,Kind.RALLY),
    TRAILCAT("jeep_trailcat",6.75,2.78125,3,4.1875,Kind.RALLY),
    CYBERTRUCK("tesla_cybertruck",7.875,2.5625,3,4.84375,Kind.RALLY),
    ROADSTER("tesla_roadster",7.25,1.71875,3,4.1875,Kind.STREET),
    ALPHA_GP("alpha_gp",7.75,1.65625,3,4.625,Kind.TRACK),
    CYBER_CYCLE("cyber_cycle",5.75,2.125,1.5,3.875,Kind.MOTOCROSS),
    RXR_DEMON("rxr_demon",5.71875,2.5625,1.5,3.9375,Kind.MOTOCROSS),
    FOCUS("ford_focus",6.625,2.4375,3,3.875,Kind.STREET),
    SC_TRANSIT_4207("sc_transit_4207",12,2.8,3,6.4,Kind.SERVICE),
    SC_TRANSIT_4271("sc_transit_4271",19,2.8,3,6.4,Kind.SERVICE),
    TITAN("titan_semi",7.84,2.8,2.96,4.91,Kind.SERVICE),
    SPEAR("spear_semi",8.69,3.30,3.34,5.48,Kind.SERVICE),
    BOX_TRAILER("box_trailer",12.53,3.32,2.70,6.2,Kind.SERVICE),
    LOGGING_TRAILER("logging_trailer",12.29,2.63,2.75,6.1,Kind.SERVICE);

    public enum Kind { LEGACY, STREET, TRACK, RALLY, MOTOCROSS, SERVICE }
    private static final double[] BUS_SEAT_COLUMNS = {.96,.53,-.53,-.96};
    private static final double[] BUS_SEAT_ROWS = {2.35,1.39,-1.55,-2.52,-3.49,-4.46,-5.32};
    public final String id;
    public final double length,height,width,wheelbase;
    public final float scale;
    public final Kind kind;
    VehicleModel(String id,double length,double height,double width,double wheelbase,Kind kind){
        this.id=id;
        this.kind=kind;
        scale=kind==Kind.MOTOCROSS?.60F:1F;
        this.length=length*scale;
        this.height=height*scale;
        this.width=width*scale;
        this.wheelbase=wheelbase*scale;
    }
    public static VehicleModel byId(String id){
        for(var model:values())if(model.id.equals(id))return model;
        return COUPE;
    }
    // Longitudinal pivots from the vehicle models, in local block coordinates.
    public double frontAxle(){
        return scale*switch(this){
            case COUPE -> 1.4375;
            case HURACAN,ROADSTER,CORVETTE_C8 -> 2.125;
            case REVUELTO -> 2.0625;
            case URUS,TRAILCAT -> 2.15625;
            case BRONCO,BRONCO_RALLY -> 2.21875;
            case TACOMA -> 2.65625;
            case CYBERTRUCK -> 2.40625;
            case ALPHA_GP -> 2.1875;
            case CYBER_CYCLE -> 1.90625;
            case RXR_DEMON -> 1.96875;
            case FOCUS -> 1.9375;
            case SC_TRANSIT_4207 -> 3.2;
            case SC_TRANSIT_4271 -> 6.7;
            case TITAN -> 2.335;
            case SPEAR -> 2.542;
            case BOX_TRAILER -> 3.119;
            case LOGGING_TRAILER -> 3.076;
        };
    }
    public double rearAxle(){return this==COUPE?-frontAxle():frontAxle()-wheelbase;}
    public boolean hasPaint(){return this!=COUPE;}
    public int seats(){return switch(this){case ALPHA_GP,CYBER_CYCLE,RXR_DEMON->1;case COUPE,HURACAN,CORVETTE_C8,REVUELTO,TRAILCAT->2;case ROADSTER->4;case TITAN,SPEAR->2;case BOX_TRAILER,LOGGING_TRAILER->0;case SC_TRANSIT_4207->29;case SC_TRANSIT_4271->49;default->5;};}
    public boolean cityBus(){return this==SC_TRANSIT_4207||this==SC_TRANSIT_4271;}
    public boolean articulated(){return this==SC_TRANSIT_4271;}
    public boolean tractor(){return this==TITAN||this==SPEAR;}
    public boolean trailer(){return this==BOX_TRAILER||this==LOGGING_TRAILER;}
    public boolean fixedCabin(){return cityBus()||tractor();}
    public double hitchOffset(){return switch(this){
        case TITAN -> -2.704;
        case SPEAR -> -2.928;
        case BOX_TRAILER -> 5.349;
        case LOGGING_TRAILER -> 5.281;
        default -> 0;
    };}
    public Vec3 seat(int i){
        // Bikes locate the rider's hips on the saddle surface in the model.
        if(this==CYBER_CYCLE)return new Vec3(0,1.125,-.44).scale(scale);
        if(this==RXR_DEMON)return new Vec3(0,1.65625,-.99).scale(scale);
        if(this==ALPHA_GP)return new Vec3(0,-.27,-.32);
        if(this==COUPE)return new Vec3(i==0?.43:-.43,-.42,-.20);
        // Aim the seated player's eye through the Trailcat's windshield, above the dash.
        if(this==TRAILCAT)return new Vec3(i==0?-.468:.468,.6475,.045);
        if(this==FOCUS)return new Vec3(i<2?(i==0?-.50:.50):(i-3)*.49,i<2?-.01:-.07,i<2?.17:-1.13);
        if(this==TITAN)return new Vec3(i==0?.466:-.466,.365,.15);
        if(this==SPEAR)return new Vec3(i==0?.61:-.61,.84,.75);
        if(cityBus()){
            double offset=articulated()?3.5:0;
            if(i==0)return new Vec3(.76,.33,4.93+offset);
            int seat=Math.clamp(i-1,0,seats()-2);
            return new Vec3(BUS_SEAT_COLUMNS[seat%BUS_SEAT_COLUMNS.length],.185,
                seat<28?BUS_SEAT_ROWS[seat/4]+offset:BUS_SEAT_ROWS[2+(seat-28)/4]-3.5);
        }
        if(this==CORVETTE_C8)return new Vec3(i==0?-.58:.58,-.28,-.23);
        if(this==ROADSTER)return new Vec3(i%2==0?-.50:.50,i<2?-.49:-.53,i<2?.071:-.897);
        if(this==CYBERTRUCK)return new Vec3(i<2?(i==0?-.486:.486):(i-3)*.555,i<2?-.28:-.33,i<2?.28:-1.12);
        double x=i<2?(i==0?-.54:.54):(i-3)*.57;
        return new Vec3(x,height-1.88-(this==BRONCO?.24:this==BRONCO_RALLY?.28:0),i<2?(seats()==2?-.27:.51):-1);
    }
    public boolean motorcycle(){return kind==Kind.MOTOCROSS;}
    public boolean allowsDrift(){return kind!=Kind.RALLY&&kind!=Kind.SERVICE&&!motorcycle();}
    public boolean electric(){return this==ALPHA_GP||this==CYBER_CYCLE||this==CYBERTRUCK||this==ROADSTER;}

    public Handling handling(boolean dirt){return handling(dirt,kind);}
    Handling handling(boolean dirt,Kind setup){
        if(this==ALPHA_GP)return new Handling(DrivingPhysics.fromMph(dirt?38:90),.22,.052,.068,.90,wheelbase);
        // Keep the steering response tuned for each model through the visual resize.
        double steeringWheelbase=wheelbase/scale;
        return switch(setup){
            case LEGACY -> Handling.COUPE;
            case STREET -> new Handling(DrivingPhysics.fromMph(dirt?56:84),.22,.035,.055,.77,steeringWheelbase);
            case TRACK -> new Handling(DrivingPhysics.fromMph(dirt?38:90),.22,.043,.062,.85,steeringWheelbase);
            case RALLY,MOTOCROSS -> new Handling(DrivingPhysics.fromMph(dirt?78:74),.24,.031,.049,.79,steeringWheelbase);
            case SERVICE -> new Handling(DrivingPhysics.fromMph(dirt?25:tractor()?57:52),.14,
                tractor()?.020:.023,.057,.86,steeringWheelbase);
        };
    }
    public double gravity(){return gravity(kind);}
    double gravity(Kind setup){return switch(setup){case LEGACY->.08;case STREET->.078;case TRACK->.071;case RALLY,MOTOCROSS->.052;case SERVICE->.09;};}
}
