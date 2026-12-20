package pers.neige.engine.client.node;

import org.junit.jupiter.api.Test;
import pers.neige.engine.common.variable.ClientNodeSpec;
import static org.junit.jupiter.api.Assertions.assertEquals;

class NodeNamesTest {
    @Test void serverReservesAllBuiltinsAndAliases() {
        assertEquals(new NodeResolver().getParsers().keySet(), ClientNodeSpec.RESERVED);
    }
}
