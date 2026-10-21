package ddns.wadosm.components.catalog;

/**
 * A request that breaks a catalog rule (cycle in the tree, duplicate name, ...); answered with 400 and this message.
 */
public class CatalogException extends RuntimeException {

    public CatalogException(String message) {
        super(message);
    }
}
