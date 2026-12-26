package pers.neige.engine.client.effect.particle;

import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.particle.ParticleTexture.Budget;
import static org.junit.jupiter.api.Assertions.*;

class ParticleTextureBudgetTest {
    @Test void acceptsLongFlipbooksWithoutExceedingTheSharedBudget() {
        assertTrue(Budget.fits(2048, 512, 1048576));
        assertTrue(Budget.fits(512, 2048, 0));
        assertFalse(Budget.fits(2048, 512, 1048577));
        assertFalse(Budget.fits(2048, 513, 0));
        assertFalse(Budget.fits(2049, 1, 0));
        assertFalse(Budget.fits(1, 0, 0));
        assertFalse(Budget.fits(1, 1, Integer.MAX_VALUE));
        assertFalse(Budget.fits(Integer.MAX_VALUE, Integer.MAX_VALUE, 0));
    }
}
