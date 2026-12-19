package com.sanctuary.roads.core;

/** Fixed 20 Hz bicycle-style planar dynamics. Cosmetics never enter this calculation. */
public final class DrivingPhysics {
    // One block is one metre, with 20 simulation ticks per second.
    private static final double BLOCKS_PER_TICK_PER_MPH=.44704/20;
    public static double fromMph(double mph){return mph*BLOCKS_PER_TICK_PER_MPH;}
    public static double toMph(double speed){return speed/BLOCKS_PER_TICK_PER_MPH;}
    public record Handling(double maxForward,double maxReverse,double acceleration,double brake,double grip,double wheelbase) {
        public static final Handling COUPE=new Handling(.72,.22,.012,.035,.70,2.65);
    }
    public record Input(float throttle,float steering,boolean handbrake) {
        public static final Input ZERO=new Input(0,0,false);
        public Input {
            if(!Float.isFinite(throttle)||!Float.isFinite(steering))throw new IllegalArgumentException("Non-finite controls");
            throttle=Math.clamp(throttle,-1,1);steering=Math.clamp(steering,-1,1);
        }
    }
    public record State(double vx,double vz,double yaw) {}
    public static State step(State state,Input input,Handling h,double surfaceGrip,boolean grounded) {
        double angle=Math.toRadians(state.yaw), fx=-Math.sin(angle),fz=Math.cos(angle);
        double forward=state.vx*fx+state.vz*fz;
        double lateral=state.vx*fz-state.vz*fx;
        if(grounded) {
            double power=input.throttle;
            if(power!=0&&Math.signum(power)!=Math.signum(forward)&&Math.abs(forward)>.025)
                forward=approach(forward,0,h.brake*Math.abs(power));
            else forward+=power*h.acceleration*(1-Math.min(1,Math.abs(forward)/(power>=0?h.maxForward:h.maxReverse))*.65);
            forward=approach(forward,0,input.handbrake?.028:.002);
            forward=Math.clamp(forward,-h.maxReverse,h.maxForward);
            double grip=Math.clamp(h.grip*surfaceGrip*(input.handbrake?.12:1),.015,.95);
            lateral*=1-grip;
            // Steering weakens at high speed, remains signed in reverse.
            double steeringAngle=input.steering*Math.toRadians(31)/(1+Math.abs(forward)*1.1);
            double yawRate=Math.toDegrees(forward/h.wheelbase*Math.tan(steeringAngle));
            double yaw=state.yaw+yawRate;
            double next=Math.toRadians(yaw),nx=-Math.sin(next),nz=Math.cos(next);
            double retained=input.handbrake?.40:.92;
            double vx=(nx*forward+nz*lateral)*retained+state.vx*(1-retained);
            double vz=(nz*forward-nx*lateral)*retained+state.vz*(1-retained);
            return new State(vx,vz,yaw);
        }
        return new State(state.vx*.995,state.vz*.995,state.yaw);
    }
    private static double approach(double a,double b,double step) { return a<b?Math.min(a+step,b):Math.max(a-step,b); }
}

