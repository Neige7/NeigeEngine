package pers.neige.engine.client.effect;

/** A damped follower in seconds. Implicit midpoint integration stays stable at low frame rates. */
public final class SecondOrder {
    private float time = Float.NaN, previous;
    private double position, velocity;

    float sample(float now, float target, float frequency, float damping, float response) {
        if (time == now) return (float) position;
        double dt = now - time;
        time = now;
        if (!(dt > 0 && dt <= .25) || !(frequency > 0)) {
            velocity = 0;
            position = previous = target;
            return target;
        }
        return integrate(dt, target, frequency, damping, response, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
    }

    /** A game-tick follower starts at rest. Its clock is independent of render time and world age. */
    public float tick(float target, float frequency, float damping, float response, float min, float max) {
        return integrate(.05, Math.max(min, Math.min(max, target)), frequency, damping, response, min, max);
    }

    public void reset() {
        time = Float.NaN;
        position = velocity = previous = 0;
    }

    private float integrate(double dt, float target, float frequency, float damping, float response,
                            float min, float max) {
        double omega = 2 * Math.PI * Math.min(30, frequency);
        double drag = omega * Math.min(4, Math.max(0, damping));
        double speed = (target - (double) previous) / dt;
        double lead = drag * Math.min(4, Math.max(-4, response)) * speed;
        int steps = (int) Math.ceil(dt * 60);
        double h = dt / steps;
        double stiffness = omega * omega;
        double divisor = 1 + h * drag + .25 * h * h * stiffness;
        for (int i = 0; i < steps; i++) {
            double goal = previous + speed * h * (i + .5);
            double mid = (velocity + .5 * h * (stiffness * (goal - position) + lead)) / divisor;
            position += mid * h;
            velocity = 2 * mid - velocity;
            // A hard stop removes only the outward velocity. Do not store energy behind a limit.
            if (position > max) {
                position = max;
                velocity = Math.min(velocity, 0);
            } else if (position < min) {
                position = min;
                velocity = Math.max(velocity, 0);
            }
        }
        previous = target;
        if (!Float.isFinite((float) position) || !Double.isFinite(velocity)) {
            position = target;
            velocity = 0;
        }
        return (float) position;
    }
}
