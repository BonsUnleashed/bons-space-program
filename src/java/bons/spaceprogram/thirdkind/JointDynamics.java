package bons.spaceprogram.thirdkind;

/** Bounded joint mechanics, shared by the renderer and native verification fixtures. */
public final class JointDynamics {
    public static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
    public static double wrap(double a){return Math.atan2(Math.sin(a),Math.cos(a));}
    public static final class Spring {
        public double position,velocity;
        public void advance(double target,double dt,double frequency,double damping,double limit){
            if(!Double.isFinite(target)||!Double.isFinite(dt)||dt<=0)return;
            target=clamp(target,-limit,limit);dt=Math.min(.05,dt);
            int steps=Math.min(6,Math.max(1,(int)Math.ceil(dt*120)));double step=dt/steps;
            for(int i=0;i<steps;i++){
                velocity+=(frequency*frequency*(target-position)-2*damping*frequency*velocity)*step;
                position+=velocity*step;
                if(Math.abs(position)>limit){position=clamp(position,-limit,limit);velocity*=.2;}
            }
        }
    }
    public static void solveLeg(double[] a,double[] b,double[] c,double targetY,double targetZ,double[] out){
        double uy=b[1]-a[1],uz=b[2]-a[2],vy=c[1]-b[1],vz=c[2]-b[2];
        double l1=Math.hypot(uy,uz),l2=Math.hypot(vy,vz),rest=Math.atan2(uz,uy),restK=wrap(Math.atan2(vz,vy)-rest);
        double dy=targetY-a[1],dz=targetZ-a[2];
        double k=Math.copySign(Math.acos(clamp((dy*dy+dz*dz-l1*l1-l2*l2)/(2*l1*l2),-.99999,.99999)),restK);
        out[0]=wrap(Math.atan2(dz,dy)-Math.atan2(l2*Math.sin(k),l1+l2*Math.cos(k))-rest);out[1]=k-restK;out[2]=-out[0]-out[1];
    }
    private JointDynamics(){}
}
