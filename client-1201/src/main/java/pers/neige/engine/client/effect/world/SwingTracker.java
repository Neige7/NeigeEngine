package pers.neige.engine.client.effect.world;

/** Identifies the last accepted swing even on mobs that never advance swingTime. */
public interface SwingTracker {
    int neigeengine$swingTick();
    int neigeengine$duration();
}
