package ddns.wadosm.components.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ComponentQueryTest {

    @Test
    void splitsTextIntoNormalizedWords() {
        assertThat(new ComponentQuery(null, null, null, "  Op-Amp  rail ", null).words()).containsExactly("opamp", "rail");
        assertThat(ComponentQuery.all().words()).isEmpty();
    }

    @Test
    void searchTextHoldsNormalizedFields() {
        Component component = new Component(null, "NE612", List.of("SA612"), "mixer", List.of(), List.of("Drawer A3"), "DIP-8", 2,
                "Mixer + oscillator", Map.of(), List.of(new Source("aliexpress", "1", "2", null, null, null,
                "NE612AN DIP-8 new", null, 2)), null, null);

        assertThat(component.searchText()).isEqualTo("ne612 dip8 mixeroscillator sa612 drawera3 ne612andip8new");
    }
}
