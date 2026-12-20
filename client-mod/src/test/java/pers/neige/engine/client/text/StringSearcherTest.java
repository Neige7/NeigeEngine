package pers.neige.engine.client.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.List;
import org.junit.jupiter.api.Test;

class StringSearcherTest {
    @Test
    void prefersLongestNonOverlappingMatchLikeNeigeItems() {
        StringSearcher searcher = StringSearcher.builder().ignoreOverlaps()
            .addSearchString(":heart:").addSearchString(":he:").build();
        List<StringSearcher.Token> tokens = searcher.tokenize("A:heart:B:he:C");
        assertEquals(List.of(new StringSearcher.Token("A", false),
            new StringSearcher.Token(":heart:", true), new StringSearcher.Token("B", false),
            new StringSearcher.Token(":he:", true), new StringSearcher.Token("C", false)), tokens);
    }
}
