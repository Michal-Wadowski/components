package ddns.wadosm.components.catalog;

import ddns.wadosm.components.store.CategoryStore;
import ddns.wadosm.components.store.ComponentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-20T10:00:00Z");
    private static final Feature RRIO = new Feature("rail-to-rail", "Rail-to-rail");

    @Mock
    private CategoryStore categoryStore;
    @Mock
    private ComponentStore componentStore;

    private CatalogService service;

    @BeforeEach
    void setUp() {
        service = new CatalogService(categoryStore, componentStore, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(categoryStore.findAll()).thenReturn(List.of(
                new Category("opamp", "Op-amp", null, List.of(), List.of(RRIO), 1),
                new Category("opamp-precision", "Precision", "opamp", List.of(), List.of(), 1),
                new Category("diode", "Diode", null, List.of(), List.of(), 2)));
    }

    @Test
    void createsCategoryAfterLastSibling() {
        Category created = service.createCategory(null, "Regulator", List.of(" LDO ", ""));

        assertThat(created).isEqualTo(new Category("regulator", "Regulator", null, List.of("LDO"), List.of(), 3));
        verify(categoryStore).save(created);
    }

    @Test
    void addsFeatureUnlessInheritedAlready() {
        assertThatThrownBy(() -> service.addFeature("opamp-precision", "rail to rail"))
                .isInstanceOf(CatalogException.class);

        Feature feature = service.addFeature("opamp-precision", "Zero-drift");

        assertThat(feature).isEqualTo(new Feature("zero-drift", "Zero-drift"));
    }

    @Test
    void refusesDeletingCategoryWithPartsWithoutTarget() {
        when(componentStore.countByCategory()).thenReturn(Map.of("opamp-precision", 2));

        assertThatThrownBy(() -> service.deleteCategory("opamp", null)).hasMessageContaining("2 part(s)");
        verify(categoryStore, never()).delete(any());
    }

    @Test
    void deletesSubtreeAndMovesParts() {
        when(componentStore.countByCategory()).thenReturn(Map.of("opamp-precision", 2));

        service.deleteCategory("opamp", "diode");

        verify(componentStore).moveToCategory(Set.of("opamp", "opamp-precision"), "diode");
        verify(categoryStore).delete("opamp");
        verify(categoryStore).delete("opamp-precision");
    }

    @Test
    void refusesFeatureFromAnotherBranch() {
        Component part = component("LM358", "diode", List.of("rail-to-rail"));

        assertThatThrownBy(() -> service.create(part)).hasMessageContaining("does not belong");
    }

    @Test
    void createsComponentWithIdAndTimestamps() {
        Component created = service.create(component(" MCP6022 ", "opamp-precision", List.of("rail-to-rail")));

        ArgumentCaptor<Component> saved = ArgumentCaptor.forClass(Component.class);
        verify(componentStore).save(saved.capture());
        assertThat(saved.getValue()).isEqualTo(created);
        assertThat(created.id()).isNotBlank();
        assertThat(created.partNumber()).isEqualTo("MCP6022");
        assertThat(created.createdAt()).isEqualTo(NOW);
    }

    @Test
    void searchCountsWholeSubtreesAndFeaturesOfResult() {
        Component precise = component("MCP6022", "opamp-precision", List.of("rail-to-rail")).withPackageType("SOP-8")
                .withLabels(List.of("Drawer 1"));
        Component plain = component("BB910", "diode", List.of());
        when(componentStore.find(any(), isNull())).thenReturn(List.of(precise, plain));

        SearchResult result = service.search(new ComponentQuery("opamp", List.of(), List.of(), null, null));

        assertThat(result.items()).extracting(view -> view.component().partNumber()).containsExactly("MCP6022");
        assertThat(result.items().getFirst().categoryPath()).isEqualTo("Op-amp › Precision");
        assertThat(result.categoryCounts()).containsExactlyInAnyOrderEntriesOf(
                Map.of("opamp", 1, "opamp-precision", 1, "diode", 1));
        assertThat(result.featureCounts()).containsExactlyEntriesOf(Map.of("rail-to-rail", 1));
        assertThat(result.packageCounts()).containsExactlyEntriesOf(Map.of("SOP-8", 1));
        assertThat(result.labelCounts()).containsExactlyEntriesOf(Map.of("Drawer 1", 1));
    }

    @Test
    void keepsLabelsTrimmedAndDistinct() {
        Component created = service.create(component("BB910", "diode", List.of())
                .withLabels(Arrays.asList(" Drawer 1 ", "drawer 1", "", "Box")));

        assertThat(created.labels()).containsExactly("Drawer 1", "Box");
    }

    @Test
    void addsAndRemovesLabelOnManyParts() {
        Component first = component("BB910", "diode", List.of()).withId("a").withLabels(List.of("Old"));
        Component second = component("BB112", "diode", List.of()).withId("b").withLabels(List.of("Drawer 2"));
        when(componentStore.findById("a")).thenReturn(Optional.of(first));
        when(componentStore.findById("b")).thenReturn(Optional.of(second));

        service.label(List.of("a", "b"), "drawer 2", "old");

        ArgumentCaptor<Component> saved = ArgumentCaptor.forClass(Component.class);
        verify(componentStore, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Component::labels)
                .containsExactly(List.of("drawer 2"), List.of("Drawer 2"));
    }

    @Test
    void mergesDuplicateIntoTargetAndDeletesIt() {
        Source bought = new Source("allegro", "1", null, null, null, null, null, null, 2);
        Source boughtAgain = new Source("tme", "2", null, null, null, null, null, null, 3);
        Component target = new Component("t", "PT4115B89E", List.of(), "opamp", List.of("rail-to-rail"), List.of("Drawer 1"),
                "SOT89-5", 10,
                "LED driver", Map.of("Vin", "30 V"), List.of(bought), NOW, NOW);
        Component duplicate = new Component("d", "PT4115", List.of("pt4115b89e", "PT4115E"), "diode", List.of(),
                List.of("drawer 1", "LED"), null, 3, "Buck LED driver", Map.of("Vin", "6 V", "Iout", "1.2 A"), List.of(boughtAgain), NOW, NOW);
        when(componentStore.findById("t")).thenReturn(Optional.of(target));
        when(componentStore.findById("d")).thenReturn(Optional.of(duplicate));

        Component merged = service.merge("d", "t");

        assertThat(merged.partNumber()).isEqualTo("PT4115B89E");
        assertThat(merged.categoryId()).isEqualTo("opamp");
        assertThat(merged.aliases()).containsExactly("PT4115", "PT4115E");
        assertThat(merged.pieces()).isEqualTo(13);
        assertThat(merged.labels()).containsExactly("Drawer 1", "LED");
        assertThat(merged.notes()).isEqualTo("LED driver; Buck LED driver");
        assertThat(merged.specs()).containsExactlyInAnyOrderEntriesOf(Map.of("Vin", "30 V", "Iout", "1.2 A"));
        assertThat(merged.sources()).containsExactly(bought, boughtAgain);
        assertThat(merged.updatedAt()).isEqualTo(NOW);
        // The duplicate goes first: source keys are unique across parts
        InOrder order = inOrder(componentStore);
        order.verify(componentStore).delete("d");
        order.verify(componentStore).save(merged);
    }

    @Test
    void dropsFeaturesTheTargetCategoryDoesNotHave() {
        Component target = component("BB910", "diode", List.of()).withId("t");
        Component duplicate = component("MCP6022", "opamp", List.of("rail-to-rail")).withId("d");
        when(componentStore.findById("t")).thenReturn(Optional.of(target));
        when(componentStore.findById("d")).thenReturn(Optional.of(duplicate));

        assertThat(service.merge("d", "t").features()).isEmpty();
    }

    @Test
    void refusesMergingPartIntoItself() {
        assertThatThrownBy(() -> service.merge("t", "t")).isInstanceOf(CatalogException.class);
    }

    @Test
    void deletingFeatureStripsItOnlyFromPartsOfThatSubtree() {
        service.deleteFeature("opamp", "rail-to-rail");

        verify(componentStore).removeFeature("rail-to-rail", Set.of("opamp", "opamp-precision"));
    }

    @Test
    void renamesSharedFeatureEverywhere() {
        lenient().when(categoryStore.findAll()).thenReturn(List.of(
                new Category("opamp", "Op-amp", null, List.of(), List.of(RRIO), 1),
                new Category("comparator", "Comparator", null, List.of(), List.of(RRIO), 2)));

        service.renameFeature("opamp", "rail-to-rail", "RRIO");

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categoryStore, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).allSatisfy(category ->
                assertThat(category.features()).containsExactly(new Feature("rail-to-rail", "RRIO")));
    }

    @Test
    void unifiesSameNamedFeaturesUnderOneId() {
        lenient().when(categoryStore.findAll()).thenReturn(List.of(
                new Category("diode", "Diode", null, List.of(), List.of(new Feature("rf", "RF")), 1),
                new Category("transistor", "Transistor", null, List.of(), List.of(new Feature("rf-2", "RF")), 2),
                new Category("module", "Module", null, List.of(), List.of(new Feature("wifi-3", "WiFi")), 3)));

        service.unifyFeatures();

        verify(categoryStore).save(new Category("transistor", "Transistor", null, List.of(),
                List.of(new Feature("rf", "RF")), 2));
        verify(componentStore).replaceFeature("rf-2", "rf");
        verify(categoryStore, times(1)).save(any());
    }

    private static Component component(String part, String categoryId, List<String> features) {
        return new Component(null, part, List.of(), categoryId, features, List.of(), null, null, null, Map.of(), List.of(),
                null, null);
    }
}
