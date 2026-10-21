package ddns.wadosm.components.catalog;

import io.micronaut.serde.annotation.Serdeable;

import java.util.List;
import java.util.Map;

/**
 * Found components plus counts that drive the pickers.
 * categoryCounts: per category, matches in its subtree when the category filter is ignored (so every level of the
 * drill-down shows how many parts each option leads to). featureCounts and packageCounts: within the full result.
 */
@Serdeable
public record SearchResult(List<ComponentView> items, int total, Map<String, Integer> categoryCounts,
                           Map<String, Integer> featureCounts, Map<String, Integer> packageCounts,
                           Map<String, Integer> labelCounts) {
}
