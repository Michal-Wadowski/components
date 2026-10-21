# Components

A searchable catalog of the electronic parts I have (seeded from AliExpress orders). Find a part by drilling down its
type (Diode › RF › PIN, Op-amp + Rail-to-rail): every picker filters as you type, then you choose. Types, subtypes and
features are edited in the app, and parts are added by hand or imported in bulk.

## Using the app

| View | What it does |
|---|---|
| Search | One picker per tree level: the first lists kinds (Diode, Op-amp…), each choice adds a picker for its subtypes. Typing also finds deeper subtypes ("pin" at the top level finds Diode › PIN). Feature chips, package and free text narrow further. Counts show how many parts each option leads to. Click a part to edit it; "+ New part" starts one in the chosen type. Filters are in the URL, so a search can be bookmarked. |
| Types | The type tree: add kinds and subtypes, rename, aliases (other names a picker matches), move under another parent, reorder, delete (parts move to a type you pick). Features per type. |

**Adding a type or feature while searching.** Type a name that does not exist in any picker: the list offers
"+ Add “Rail-to-rail” to Op-amp" (or "+ Add “TVS” under Diode"). Enter or click creates it and selects it.

**Model.**

- A *type* is a node of a tree of any depth; top-level nodes are *kinds*. A part belongs to exactly one type.
- A *feature* is a tag defined on a type and valid for it and everything below it. Op-amp › Precision parts can
  carry the Op-amp features. A part may have several features. A feature name is one feature across the whole tree
  ("RF" on diodes and on transistors), so one filter finds both.
- A *label* is free text of your own on a part, outside the tree, e.g. the drawer or box it lives in. The search
  filters by labels, and "Label all shown…" / "Unlabel all shown…" change every part a search shows at once.
- Searching a type includes its whole subtree.
- Names match ignoring case, punctuation and diacritics, so "opamp" finds "Op-amp".

## Adding parts in bulk

`POST /api/import` with a JSON array. Categories and features are named, not referenced by id; missing ones are
created, so an import may extend the tree:

```json
[{
  "partNumber": "LM358",
  "aliases": ["LM358N"],
  "categoryPath": ["Op-amp"],
  "features": ["Dual"],
  "packageType": "DIP-8",
  "pieces": 10,
  "notes": "general purpose",
  "specs": {"Vmax": "32 V"},
  "source": {"kind": "aliexpress", "itemId": "1005001", "orderId": "3070001", "date": "Oct 1, 2026",
             "status": "Completed", "store": "...", "title": "...", "url": "https://...", "pieces": 10}
}]
```

The import is safe to repeat:

- An item whose `source` (kind + itemId + orderId) was imported before is skipped.
- An item with the same part number in the same category as an existing part is merged into it: the source is
  added and the pieces are summed.
- The answer lists counts, new categories, new features and per-item errors.
- A feature name not found on the category or its ancestors is added to the category itself, reusing the id of a
  same-named feature elsewhere in the tree.
- `labels` (optional) are added to the part; a merged part keeps its own labels too.
- A part deleted in the app comes back if its import file is loaded again: load only new files.

The first data came from `~/ml/aliexpress-components`, where `export_seed.py` writes `seed/` and `load_seed.py [URL]`
loads it.

## API

| Method | Path | |
|---|---|---|
| GET | `/api/categories` | whole tree, flat, in tree order |
| POST | `/api/categories` | `{name, parentId, aliases}` |
| PUT | `/api/categories/{id}` | `{name, parentId, aliases, order}`; a move into its own subtree is refused |
| DELETE | `/api/categories/{id}?reassignTo=` | with its subtree; parts move to `reassignTo` (required if it has parts) |
| POST/PUT/DELETE | `/api/categories/{id}/features[/{featureId}]` | `{name}` |
| GET | `/api/components?category=&feature=&label=&q=&package=` | items + counts per category (subtree), feature, package and label |
| POST | `/api/components/labels` | `{ids, add?, remove?}`: one label added to / removed from many parts |
| POST | `/api/components/{id}/merge?into={targetId}` | folds a duplicate into another part |
| GET/POST/PUT/DELETE | `/api/components[/{id}]` | features must belong to the part's type |
| POST | `/api/import` | see above |

## Development

Java 25, Maven wrapper, Micronaut 5.2, MongoDB, vanilla-JS single page app in `src/main/resources/public`, the same
stack and layout as footprint.

```bash
./mvnw test                                  # unit tests
node --test "src/test/js/*.test.mjs"         # frontend helpers
```

**Running locally.** Use the "Components local" run configuration, or:

```bash
MICRONAUT_ENVIRONMENTS=local MICRONAUT_CONFIG_FILES=.components/secrets.yml ./mvnw mn:run
```

It serves <http://localhost:8080/> and uses the `components_dev` database on minipc's MongoDB. The Mongo URI is in
the gitignored `.components/secrets.yml` (see `config/secrets.example.yml`).

## Deployment

`components-service` on minipc: host port 8094, route `/components/` (http://192.168.0.52/components/), profile
`minipc` (database `components`). The compose service, nginx route and secret live in the `minipc-docker` repo; the
secret `~/.secrets/components.yml` on minipc holds `mongodb.uri` (host `mongodb-service`).

```bash
./deploy/deploy-minipc.sh   # build + tests on redmi-node, copy the jar to minipc, restart the service, wait for /health
```

The development database `components_dev` (profile `local`) is separate; data entered there does not reach
`components`.
