package ddns.wadosm.components.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CategoryTreeTest {

    private static final Feature RF = new Feature("rf", "RF");
    private static final Feature PIN_FAST = new Feature("fast", "Fast");

    private final CategoryTree tree = new CategoryTree(List.of(
            new Category("diode", "Diode", null, List.of(), List.of(RF), 1),
            new Category("diode-pin", "PIN", "diode", List.of("pin diode"), List.of(PIN_FAST), 2),
            new Category("diode-zener", "Zener", "diode", List.of(), List.of(), 1),
            new Category("opamp", "Op-amp", null, List.of("operational amplifier"), List.of(), 2)));

    @Test
    void ordersSiblingsByOrderThenName() {
        assertThat(tree.all()).extracting(Category::id).containsExactly("diode", "diode-zener", "diode-pin", "opamp");
    }

    @Test
    void buildsPathFromRoot() {
        assertThat(tree.pathLabel("diode-pin")).isEqualTo("Diode › PIN");
    }

    @Test
    void subtreeContainsCategoryAndDescendants() {
        assertThat(tree.subtreeIds("diode")).containsExactlyInAnyOrder("diode", "diode-pin", "diode-zener");
        assertThat(tree.subtreeIds("missing")).isEmpty();
    }

    @Test
    void childInheritsParentFeatures() {
        assertThat(tree.inheritedFeatures("diode-pin")).containsExactly(RF, PIN_FAST);
        assertThat(tree.inheritedFeatures("diode-zener")).containsExactly(RF);
    }

    @Test
    void availableFeaturesIncludeThoseBelow() {
        assertThat(tree.availableFeatures("diode")).containsExactly(RF, PIN_FAST);
    }

    @Test
    void refusesMoveUnderOwnSubtree() {
        assertThatThrownBy(() -> tree.checkMove("diode", "diode-pin")).isInstanceOf(CatalogException.class);
        assertThatThrownBy(() -> tree.checkMove("diode", "diode")).isInstanceOf(CatalogException.class);
    }

    @Test
    void allowsMoveToOtherBranchOrTopLevel() {
        tree.checkMove("diode-pin", "opamp");
        tree.checkMove("diode-pin", null);
    }

    @Test
    void refusesSiblingWithSameNormalizedName() {
        assertThatThrownBy(() -> tree.checkName(null, "op amp", null)).hasMessageContaining("Op-amp");
        tree.checkName(null, "Op-amp", "opamp");
        tree.checkName("diode", "Op-amp", null);
    }

    @Test
    void findsChildByAlias() {
        assertThat(tree.findChild("diode", "PIN Diode")).map(Category::id).contains("diode-pin");
        assertThat(tree.findChild(null, "Operational amplifier")).map(Category::id).contains("opamp");
    }

    @Test
    void generatesUniqueIdsUnderParent() {
        assertThat(tree.newId("diode", "Schottky")).isEqualTo("diode-schottky");
        assertThat(tree.newId("diode", "PIN")).isEqualTo("diode-pin-2");
        assertThat(tree.featureIdFor("Rail-to-rail (RRIO)")).isEqualTo("rail-to-rail-rrio");
    }

    @Test
    void sharesFeatureIdWithSameNamedFeatureElsewhere() {
        assertThat(tree.featureIdFor("R.F.")).isEqualTo("rf");
    }
}
