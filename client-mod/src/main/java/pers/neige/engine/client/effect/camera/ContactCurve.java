package pers.neige.engine.client.effect.camera;

/** A local render clock. Event dispatch, hit detection, players and world ticks stay on game time. */
record ContactCurve(double speed, double cue, double windup, double loss, double recovery, double returnDelay) {
    ContactCurve {
        if (!(speed>=0.1 && speed<=8 && cue>=10 && cue<=5000 && windup>=0 && windup<=120
            && loss>=0 && loss<=100 && recovery>=1 && recovery<=500 && returnDelay>=1 && returnDelay<=500
            && windup*speed*Math.PI*0.7 < cue)) throw new IllegalArgumentException("Invalid contact curve");
    }

    double localTime(double rawMs, double sinceHitMs) {
        if (!(rawMs>0) || !Double.isFinite(rawMs)) return 0;
        double real=rawMs/speed, contact=cue/speed;
        double u=Math.min(real/contact,1);
        double s=Math.sin(Math.PI*0.7*u);
        double delay=windup*s*s*window(real-contact,recovery);
        if (sinceHitMs>=0 && loss>0) {
            double end=loss*1.52;
            delay+=Math.min(loss,sinceHitMs/1.52)*window(sinceHitMs-end,returnDelay);
        }
        return Math.max(0,rawMs-speed*delay);
    }

    private static double window(double age, double span) {
        return 1-Math.clamp(age/span,0,1);
    }
}
