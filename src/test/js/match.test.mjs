import {test} from 'node:test';
import assert from 'node:assert/strict';
import {highlight, key, rank} from '../../main/resources/public/js/match.js';

test('key ignores case, punctuation and diacritics', () => {
    assert.equal(key('Op-Amp'), 'opamp');
    assert.equal(key('Żarówka 2'), 'zarowka2');
});

test('rank prefers exact, then prefix, then word prefix, then contains', () => {
    assert.equal(rank('op amp', ['Op-amp']), 0);
    assert.equal(rank('op', ['Op-amp']), 1);
    assert.equal(rank('rail', ['Low-noise rail-to-rail']), 2);
    assert.equal(rank('amp', ['Op-amp']), 2);
    assert.equal(rank('oise', ['Low-noise']), 3);
    assert.equal(rank('zener', ['Schottky']), null);
});

test('rank takes the best of name and aliases', () => {
    assert.equal(rank('operational', ['Op-amp', 'Operational amplifier']), 1);
});

test('rank requires every word', () => {
    assert.equal(rank('rf pin', ['RF PIN diode']), 1);
    assert.equal(rank('pin rf', ['RF PIN diode']), 2);
    assert.equal(rank('rf zener', ['RF PIN diode']), null);
});

test('empty query matches everything', () => {
    assert.equal(rank('', ['Anything']), 3);
});

test('highlight splits around the literal match', () => {
    assert.deepEqual(highlight('Rail-to-rail', 'to'), ['Rail-', 'to', '-rail']);
    assert.deepEqual(highlight('Diode', 'x'), ['Diode', '', '']);
});
