// Matching typed text against names, with the same normalization as the server (Names.java): case, diacritics and
// punctuation are ignored, so "opamp", "op amp" and "OP-AMP" all find "Op-amp".

export function key(text) {
    return String(text ?? '').normalize('NFD').replace(/\p{M}+/gu, '').toLowerCase().replace(/[^a-z0-9]+/g, '');
}

export function words(query) {
    return String(query ?? '').trim().split(/\s+/).map(key).filter(Boolean);
}

const RANK_EXACT = 0;
const RANK_PREFIX = 1;
const RANK_WORD_PREFIX = 2;
const RANK_CONTAINS = 3;

/**
 * Rank of the best of the texts (name and aliases) for the query, lower is better; null when no text matches.
 * Every query word must appear in the same text; the whole query typed without spaces ("opamp") also counts.
 */
export function rank(query, texts) {
    const queryWords = words(query);
    if (queryWords.length === 0) {
        return RANK_CONTAINS;
    }
    const joined = queryWords.join('');
    const ranks = texts.filter(Boolean).map(text => rankOne(joined, queryWords, text)).filter(r => r !== null);
    return ranks.length ? Math.min(...ranks) : null;
}

function rankOne(joined, queryWords, text) {
    const textKey = key(text);
    if (textKey === joined) {
        return RANK_EXACT;
    }
    if (textKey.startsWith(joined)) {
        return RANK_PREFIX;
    }
    const textWords = String(text).split(/[^\p{L}\p{N}]+/u).map(key).filter(Boolean);
    if (queryWords.every(word => textWords.some(textWord => textWord.startsWith(word)))) {
        return RANK_WORD_PREFIX;
    }
    if (textKey.includes(joined) || queryWords.every(word => textKey.includes(word))) {
        return RANK_CONTAINS;
    }
    return null;
}

/** Splits the label into [before, match, after] around the first literal, case-insensitive occurrence of the query. */
export function highlight(label, query) {
    const needle = String(query ?? '').trim().toLowerCase();
    const index = needle ? label.toLowerCase().indexOf(needle) : -1;
    return index < 0 ? [label, '', ''] : [label.slice(0, index), label.slice(index, index + needle.length),
        label.slice(index + needle.length)];
}
