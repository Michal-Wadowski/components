import {test} from 'node:test';
import assert from 'node:assert/strict';
import {buildTree} from '../../main/resources/public/js/tree.js';

const rf = {id: 'rf', name: 'RF'};
const fast = {id: 'fast', name: 'Fast'};
const tree = buildTree([
    {id: 'diode', name: 'Diode', parentId: null, aliases: [], features: [rf]},
    {id: 'diode-pin', name: 'PIN', parentId: 'diode', aliases: [], features: [fast]},
    {id: 'opamp', name: 'Op-amp', parentId: null, aliases: [], features: []},
]);

test('path and label', () => {
    assert.equal(tree.pathLabel('diode-pin'), 'Diode › PIN');
    assert.deepEqual(tree.children(null).map(c => c.id), ['diode', 'opamp']);
});

test('features inherit down and are available up', () => {
    assert.deepEqual(tree.inheritedFeatures('diode-pin'), [rf, fast]);
    assert.deepEqual(tree.availableFeatures('diode'), [rf, fast]);
    assert.deepEqual(tree.availableFeatures(null), [rf, fast]);
    assert.equal(tree.featureName('fast'), 'Fast');
});
