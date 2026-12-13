// SPDX-License-Identifier: MIT

import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

assert(process.argv[2], 'Pass the generated TypeScript bundle directory');
assert(process.env.npm_execpath, 'Run this check with npm run test:package');
const bundle = resolve(process.argv[2]);
const metadata = JSON.parse(readFileSync(join(bundle, 'package.json'), 'utf8'));
const archive = resolve(bundle, '../../distributions', `jsmacros-typescript-${metadata.jsmacros.profile}-${metadata.version}.tgz`);
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const compilers = ['typescript', 'typescript6'].map(name => join(root, 'docs/typescript/node_modules', name, 'bin/tsc'));
const project = mkdtempSync(join(tmpdir(), 'jsmacros-package-'));

try {
    writeFileSync(join(project, 'package.json'), JSON.stringify({ private: true }));
    execFileSync(process.execPath, [process.env.npm_execpath, 'install', '--prefix', project, '--offline', '--ignore-scripts', '--no-audit', '--no-fund', '--save-dev', archive], { stdio: 'inherit' });
    const installed = JSON.parse(readFileSync(join(project, 'node_modules/@jsmacros-reloaded/types/package.json'), 'utf8'));
    assert.equal(installed.version, metadata.version);
    assert.deepEqual(installed.jsmacros, metadata.jsmacros);
    writeFileSync(join(project, 'tsconfig.json'), JSON.stringify({
        compilerOptions: {
            target: 'ES2022',
            module: 'CommonJS',
            moduleDetection: 'legacy',
            lib: ['ES2022'],
            types: ['@jsmacros-reloaded/types'],
            strict: true,
            skipLibCheck: true,
            noEmit: true
        },
        files: [join(root, 'docs/typescript/tests/api.ts')]
    }));
    for (const compiler of compilers) {
        execFileSync(process.execPath, [compiler, '--project', join(project, 'tsconfig.json'), '--pretty', 'false'], { stdio: 'inherit' });
        console.log(`Installed package consumer passed: ${metadata.version} / ${metadata.jsmacros.profile} / ${compiler}`);
    }
} finally {
    rmSync(project, { recursive: true, force: true });
}
