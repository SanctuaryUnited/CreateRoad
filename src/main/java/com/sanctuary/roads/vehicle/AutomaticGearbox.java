package com.sanctuary.roads.vehicle;

final class AutomaticGearbox {
    private static final float[] UPSHIFT={.23F,.43F,.63F,.82F,1.06F};
    private static final float[] DOWNSHIFT={0F,.16F,.35F,.54F,.73F};
    private AutomaticGearbox(){}
    static int nextGear(int gear,float speed){
        if(gear<5&&speed>=UPSHIFT[gear-1])return gear+1;
        if(gear>1&&speed<DOWNSHIFT[gear-1])return gear-1;
        return gear;
    }
    static float rpm(int gear,float speed,float load){
        float base=gear==1?.14F:.39F;
        float start=gear==1?0:UPSHIFT[gear-2];
        float travel=(speed-start)/(UPSHIFT[gear-1]-start);
        return Math.clamp(base+travel*(.91F-base)+load*.07F,.14F,1F);
    }
}
