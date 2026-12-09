#!/usr/bin/env node
/*
 * Dependency-free runner for the pure test suite.
 *
 *   node tools/run-pure-tests.js [--json]
 *
 * Loads the same IIFE modules the plugin bundle uses, plus the fixtures and the simulator, and
 * reports every assertion. Exits non-zero on failure.
 */
'use strict';

const fs = require('fs');
const path = require('path');
const vm = require('vm');

const ROOT = path.resolve(__dirname, '..');
const FILES = [
    'src/core/constants.js',
    'src/core/math3.js',
    'src/core/geometry.js',
    'src/core/optics.js',
    'src/core/roles.js',
    'src/core/assignment.js',
    'tests/fixtures/hierarchies.js',
    'tests/fixtures/sim-scene.js',
    'tests/pure-tests.js'
];

for (const relative of FILES) {
    const filename = path.join(ROOT, relative);
    vm.runInThisContext(fs.readFileSync(filename, 'utf8'), { filename });
}

const results = globalThis.OAT_PURE_TESTS.run(globalThis);
const json = process.argv.includes('--json');
let failed = 0;

if (!json) {
    for (const entry of results) {
        if (entry.ok) {
            console.log('PASS ' + entry.name + (entry.value ? '  [' + entry.value + ']' : ''));
        } else {
            failed++;
            console.log('FAIL ' + entry.name);
            console.log('  ' + String(entry.error).replace(/\n/g, '\n  '));
        }
    }
} else {
    failed = results.filter(entry => !entry.ok).length;
}

const passed = results.length - failed;
console.log('');
console.log((failed ? 'FAILED' : 'OK') + ' - ' + passed + '/' + results.length + ' pure tests passed');
process.exit(failed ? 1 : 0);
