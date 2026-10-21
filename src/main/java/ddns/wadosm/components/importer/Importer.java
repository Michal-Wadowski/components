package ddns.wadosm.components.importer;

import ddns.wadosm.components.catalog.CatalogException;
import ddns.wadosm.components.catalog.CatalogService;
import ddns.wadosm.components.catalog.Category;
import ddns.wadosm.components.catalog.CategoryTree;
import ddns.wadosm.components.catalog.Component;
import ddns.wadosm.components.catalog.Feature;
import ddns.wadosm.components.catalog.Names;
import ddns.wadosm.components.store.ComponentStore;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Bulk add, safe to repeat. An item whose source was imported before is skipped. An item with the same part number in
 * the same category as an existing part is merged into it (new source added, pieces summed): buying the same part
 * twice gives one row. Anything else becomes a new part.
 */
@Singleton
@RequiredArgsConstructor
public class Importer {

    private final CatalogService catalog;
    private final ComponentStore componentStore;

    public ImportResult run(List<ImportItem> items) {
        Counters counters = new Counters();
        items.forEach(item -> {
            try {
                importOne(item, counters);
            } catch (CatalogException e) {
                counters.errors.add(item.partNumber() + ": " + e.getMessage());
            }
        });
        return new ImportResult(counters.created, counters.merged, counters.skipped, counters.newCategories,
                counters.newFeatures, counters.errors);
    }

    private void importOne(ImportItem item, Counters counters) {
        Optional<String> sourceKey = Optional.ofNullable(item.source()).flatMap(source -> source.key());
        if (sourceKey.flatMap(componentStore::findBySourceKey).isPresent()) {
            counters.skipped++;
            return;
        }
        String categoryId = ensureCategory(item.categoryPath(), counters);
        List<String> features = Optional.ofNullable(item.features()).orElse(List.of()).stream()
                .map(name -> ensureFeature(categoryId, name, counters)).distinct().toList();
        Optional<Component> samePart = Optional.ofNullable(item.partNumber())
                .flatMap(part -> componentStore.findByPartNumber(part, categoryId));
        if (samePart.isPresent()) {
            catalog.update(samePart.get().id(), merged(samePart.get(), item, features));
            counters.merged++;
        } else {
            catalog.create(new Component(null, item.partNumber(), item.aliases(), categoryId, features, item.labels(),
                    item.packageType(), item.pieces(), item.notes(), item.specs(),
                    Optional.ofNullable(item.source()).stream().toList(), null, null));
            counters.created++;
        }
    }

    private static Component merged(Component existing, ImportItem item, List<String> features) {
        return existing
                .withAliases(union(existing.aliases(), item.aliases()))
                .withFeatures(union(existing.features(), features))
                .withLabels(union(existing.labels(), item.labels()))
                .withPackageType(Optional.ofNullable(existing.packageType()).orElse(item.packageType()))
                .withPieces(sum(existing.pieces(), item.pieces()))
                .withNotes(Optional.ofNullable(existing.notes()).filter(n -> !n.isBlank()).orElse(item.notes()))
                .withSources(Stream.concat(existing.sources().stream(), Optional.ofNullable(item.source()).stream()).toList());
    }

    private String ensureCategory(List<String> path, Counters counters) {
        if (path == null || path.isEmpty()) {
            throw new CatalogException("categoryPath is required");
        }
        String parentId = null;
        for (String name : path) {
            CategoryTree tree = catalog.tree();
            String currentParent = parentId;
            parentId = tree.findChild(currentParent, name).map(Category::id).orElseGet(() -> {
                Category created = catalog.createCategory(currentParent, name, List.of());
                counters.newCategories.add(catalog.tree().pathLabel(created.id()));
                return created.id();
            });
        }
        return parentId;
    }

    /** Matches a feature the category already has (own, inherited or below); a new one is added to the category itself. */
    private String ensureFeature(String categoryId, String name, Counters counters) {
        return catalog.tree().inheritedFeatures(categoryId).stream()
                .filter(feature -> Names.key(feature.name()).equals(Names.key(name)))
                .findFirst()
                .map(Feature::id)
                .orElseGet(() -> {
                    Feature created = catalog.addFeature(categoryId, name);
                    counters.newFeatures.add(catalog.tree().pathLabel(categoryId) + ": " + created.name());
                    return created.id();
                });
    }

    private static List<String> union(List<String> a, List<String> b) {
        return Stream.concat(a.stream(), Optional.ofNullable(b).orElse(List.of()).stream()).distinct().toList();
    }

    private static Integer sum(Integer a, Integer b) {
        return a == null ? b : b == null ? a : Integer.valueOf(a + b);
    }

    private static final class Counters {
        int created;
        int merged;
        int skipped;
        final List<String> newCategories = new ArrayList<>();
        final List<String> newFeatures = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
    }
}
