package app.sitara.music.benchmark;

import java.util.List;
import java.util.Map;

/** Host-side behavior tests; the Python gate compiles and runs these without an Android emulator. */
public final class ScrollEvidenceTest {
    private static void expect(boolean expected, boolean actual, String scenario) {
        if (expected != actual) throw new AssertionError(scenario);
    }

    public static void main(String[] args) {
        expect(true, ScrollEvidence.moved(Map.of("Listen again", List.of(500)), Map.of("Listen again", List.of(220))), "forward movement");
        expect(true, ScrollEvidence.moved(Map.of("Collection 4", List.of(200)), Map.of("Collection 4", List.of(510))), "backward movement");
        expect(false, ScrollEvidence.moved(Map.of("Same", List.of(200)), Map.of("Same", List.of(200))), "stationary or horizontal-only gesture");
        expect(false, ScrollEvidence.moved(Map.of("Same", List.of(200)), Map.of("Same", List.of(202))), "rounding noise");
        expect(false, ScrollEvidence.moved(Map.of("Artist", List.of(200, 400)), Map.of("Artist", List.of(300))), "ambiguous repeated label before");
        expect(false, ScrollEvidence.moved(Map.of("Artist", List.of(200)), Map.of("Artist", List.of(300, 500))), "ambiguous repeated label after");
        expect(false, ScrollEvidence.moved(Map.of("Loading", List.of(200)), Map.of("Ready", List.of(300))), "unrelated content update");
        expect(false, ScrollEvidence.moved(Map.of(), Map.of()), "missing destination content");
    }
}
