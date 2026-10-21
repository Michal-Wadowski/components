package ddns.wadosm.components.importer;

import ddns.wadosm.components.catalog.CatalogService;
import ddns.wadosm.components.catalog.Category;
import ddns.wadosm.components.catalog.CategoryTree;
import ddns.wadosm.components.catalog.Component;
import ddns.wadosm.components.catalog.Feature;
import ddns.wadosm.components.catalog.Source;
import ddns.wadosm.components.store.ComponentStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImporterTest {

    private static final Source ORDER_LINE = new Source("aliexpress", "100", "200", "Jan 1, 2026", "Completed", null,
            "BAR64 PIN diode", null, 20);
    private static final CategoryTree TREE = new CategoryTree(List.of(
            new Category("diode", "Diode", null, List.of(), List.of(new Feature("rf", "RF")), 1),
            new Category("diode-pin", "PIN", "diode", List.of(), List.of(), 1)));

    @Mock
    private CatalogService catalog;
    @Mock
    private ComponentStore componentStore;

    @Test
    void skipsSourceImportedBefore() {
        when(componentStore.findBySourceKey("aliexpress:100:200")).thenReturn(Optional.of(part("BAR64", 20)));

        ImportResult result = new Importer(catalog, componentStore).run(List.of(item(List.of("Diode", "PIN"))));

        assertThat(result.skipped()).isEqualTo(1);
        verify(catalog, never()).create(any());
    }

    @Test
    void createsPartInExistingCategoryWithInheritedFeature() {
        when(catalog.tree()).thenReturn(TREE);

        ImportResult result = new Importer(catalog, componentStore).run(List.of(item(List.of("diode", "pin"))));

        ArgumentCaptor<Component> created = ArgumentCaptor.forClass(Component.class);
        verify(catalog).create(created.capture());
        assertThat(created.getValue().categoryId()).isEqualTo("diode-pin");
        assertThat(created.getValue().features()).containsExactly("rf");
        assertThat(created.getValue().labels()).containsExactly("Drawer RF");
        assertThat(created.getValue().sources()).containsExactly(ORDER_LINE);
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.newCategories()).isEmpty();
    }

    @Test
    void mergesRepeatedPurchaseOfSamePart() {
        when(catalog.tree()).thenReturn(TREE);
        Component existing = part("BAR64", 10);
        when(componentStore.findByPartNumber("BAR64", "diode-pin")).thenReturn(Optional.of(existing));

        ImportResult result = new Importer(catalog, componentStore).run(List.of(item(List.of("Diode", "PIN"))));

        ArgumentCaptor<Component> merged = ArgumentCaptor.forClass(Component.class);
        verify(catalog).update(any(), merged.capture());
        assertThat(merged.getValue().pieces()).isEqualTo(30);
        assertThat(merged.getValue().labels()).containsExactly("Drawer RF");
        assertThat(merged.getValue().sources()).containsExactly(ORDER_LINE);
        assertThat(result.merged()).isEqualTo(1);
    }

    @Test
    void createsMissingCategory() {
        CategoryTree extended = new CategoryTree(List.of(
                new Category("diode", "Diode", null, List.of(), List.of(new Feature("rf", "RF")), 1),
                new Category("diode-pin", "PIN", "diode", List.of(), List.of(), 1),
                new Category("diode-tvs", "TVS", "diode", List.of(), List.of(), 2)));
        when(catalog.tree()).thenReturn(TREE, TREE, extended);
        when(catalog.createCategory("diode", "TVS", List.of())).thenReturn(extended.get("diode-tvs"));

        ImportResult result = new Importer(catalog, componentStore).run(List.of(
                new ImportItem("SMBJ5", null, List.of("Diode", "TVS"), null, null, null, null, null, null, null)));

        assertThat(result.newCategories()).containsExactly("Diode › TVS");
        assertThat(result.created()).isEqualTo(1);
    }

    private static ImportItem item(List<String> path) {
        return new ImportItem("BAR64", null, path, List.of("rf"), List.of("Drawer RF"), "SOD-523", 20, null, null,
                ORDER_LINE);
    }

    private static Component part(String partNumber, int pieces) {
        return new Component("id-1", partNumber, List.of(), "diode-pin", List.of(), List.of(), null, pieces, null, Map.of(),
                List.of(), null, null);
    }
}
