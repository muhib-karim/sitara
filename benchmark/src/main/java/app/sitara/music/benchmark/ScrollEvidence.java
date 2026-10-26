package app.sitara.music.benchmark;

import java.util.List;
import java.util.Map;

/** Visible, uniquely labelled anchors prove vertical movement without accessibility scroll events. */
public final class ScrollEvidence {
    private ScrollEvidence() {}

    public static boolean moved(Map<String, List<Integer>> before, Map<String, List<Integer>> after) {
        for (Map.Entry<String, List<Integer>> entry : before.entrySet()) {
            List<Integer> next = after.get(entry.getKey());
            if (entry.getValue().size() == 1 && next != null && next.size() == 1
                    && Math.abs((long) next.get(0) - entry.getValue().get(0)) >= 8) {
                return true;
            }
        }
        return false;
    }
}
