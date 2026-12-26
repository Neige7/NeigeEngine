package pers.neige.engine.client.gui;

import java.util.List;

/** A data-only label timeline. The caller supplies the clock of the first visible frame. */
public final class SurfaceCaptions {
    public record Cue(int at, int interval, String text) {}
    public record Sample(int index, String text, int glyphs) {}
    private final List<Cue> cues;
    private final int repeat;
    public SurfaceCaptions(List<Cue> cues,int repeat) {
        this.cues=List.copyOf(cues);
        this.repeat=repeat;
        if(cues.isEmpty() || cues.size()>2048 || repeat<0)throw new IllegalArgumentException("cue count or repeat");
        int last=-1;
        for(Cue cue:cues){
            if(cue.at<=last || cue.at>3600000 || cue.interval<0 || cue.interval>60000 ||
                cue.text==null || cue.text.length()>16384)throw new IllegalArgumentException("invalid cue");
            last=cue.at;
        }
        if(repeat>0 && repeat<=last)throw new IllegalArgumentException("short loop");
    }
    public Sample sample(long clock) {
        long ms=repeat>0&&clock>=0?clock%repeat:clock;
        int lo=0,hi=cues.size();
        while(lo<hi){
            int mid=(lo+hi)>>>1;
            if(cues.get(mid).at<=ms)lo=mid+1;
            else hi=mid;
        }
        if(lo==0)return new Sample(-1,"",0);
        Cue cue=cues.get(lo-1);
        long elapsed=ms-cue.at;
        int shown=cue.interval==0||elapsed>=((long)cue.interval*cue.text.length())
            ? Integer.MAX_VALUE : (int)(elapsed/cue.interval)+1;
        return new Sample(lo-1,cue.text,shown);
    }
    public static int fade(long elapsed,int start,int duration,int end,int fadeOut) {
        if(start<0 || duration<0 || end<0 || fadeOut<0)throw new IllegalArgumentException("fade span");
        if(elapsed<start)return 0;
        if(end>0 && elapsed>=end){
            if(elapsed-end>=fadeOut)return 0;
            return (int)Math.round(255.0*(fadeOut-(elapsed-end))/fadeOut);
        }
        if(elapsed-start>=duration)return 255;
        return (int)Math.round(255.0*(elapsed-start)/duration);
    }
}
