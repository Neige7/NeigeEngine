package pers.neige.engine.client.gui;

/** Piecewise linear opacity on the original millisecond clock, including held endpoints. */
public final class AlphaTrack {
    public record Cue(int delay, int duration, double from, double to) {
        public Cue {
            if (delay < 0 || duration <= 0 || duration > 3600000 || delay > 3600000
                    || !(from >= 0 && from <= 1) || !(to >= 0 && to <= 1))
                throw new IllegalArgumentException("invalid alpha range");
        }
    }
    private final Cue[] cues;
    public AlphaTrack(Cue... input) {
        if (input == null || input.length == 0 || input.length > 128) throw new IllegalArgumentException("invalid track");
        cues = input.clone();
        int end = 0;
        for (Cue cue : cues) {
            if (cue == null || cue.delay < end) throw new IllegalArgumentException("overlapping alpha cues");
            end = cue.delay + cue.duration;
        }
    }
    public int sample(long millis) {
        double a = cues[0].from;
        for (Cue cue : cues) {
            if (millis < cue.delay) break;
            if (millis < cue.delay + cue.duration) {
                double t = (millis - cue.delay) / (double) cue.duration;
                a = cue.from + t * (cue.to - cue.from);
                break;
            }
            a = cue.to;
        }
        return (int) Math.round(a * 255.0);
    }
}
