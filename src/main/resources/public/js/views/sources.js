import {el} from '../dom.js';

/** Order lines a part came from (AliExpress, TME…), newest data as imported, with a link to the shop when known. */
export function sourcesList(sources) {
    return el('ul', {class: 'sources'}, sources.map(source =>
        el('li', {}, [source.date, source.store, source.status !== 'Completed' ? source.status : null,
            source.pieces && `${source.pieces} pcs`].filter(Boolean).join(' · '), ' — ',
            source.url ? el('a', {href: source.url, target: '_blank', rel: 'noopener'}, source.title ?? source.url)
                : source.title)));
}
