// SPDX-License-Identifier: MIT

import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { mkdtempSync, readFileSync, realpathSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

assert(process.argv[2], 'Pass the generated TypeScript bundle directory or the combined npm tarball');
assert(process.env.npm_execpath, 'Run this check with npm run test:package');
const bundle = resolve(process.argv[2]);
const combined = bundle.endsWith('.tgz');
const metadata = combined ? null : JSON.parse(readFileSync(join(bundle, 'package.json'), 'utf8'));
const archive = combined ? bundle : resolve(bundle, '../../distributions', `jsmacros-typescript-${metadata.jsmacros.profile}-${metadata.version}.tgz`);
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const compilers = ['typescript', 'typescript6'].map(name => join(root, 'docs/typescript/node_modules', name, 'bin/tsc'));
const project = realpathSync(mkdtempSync(join(tmpdir(), 'jsmacros-package-')));

try {
    writeFileSync(join(project, 'package.json'), JSON.stringify({ private: true }));
    execFileSync(process.execPath, [process.env.npm_execpath, 'install', '--prefix', project, '--offline', '--ignore-scripts', '--no-audit', '--no-fund', '--save-dev', archive], { stdio: 'inherit' });
    const name = combined ? 'jsmacros-types' : '@jsmacros-reloaded/types';
    const installed = JSON.parse(readFileSync(join(project, 'node_modules', name, 'package.json'), 'utf8'));
    if (combined) {
        check(name, installed.jsmacros.defaultProfile);
        for (const profile of Object.keys(installed.jsmacros.profiles)) {
            check(`${name}/${profile}`, profile);
        }
    } else {
        assert.equal(installed.version, metadata.version);
        assert.deepEqual(installed.jsmacros, metadata.jsmacros);
        check(name, '');
    }

    function check(types, profile) {
        writeFileSync(join(project, 'tsconfig.json'), JSON.stringify({
            compilerOptions: {
                target: 'ES2022',
                module: 'CommonJS',
                moduleDetection: 'legacy',
                lib: ['ES2022'],
                types: [types],
                strict: true,
                skipLibCheck: true,
                noEmit: true
            },
            files: [join(root, 'docs/typescript/tests/api.ts')]
        }));
        for (const compiler of compilers) {
            const result = spawnSync(process.execPath, [compiler, '--project', join(project, 'tsconfig.json'), '--pretty', 'false', '--listFiles'], { encoding: 'utf8' });
            assert.ifError(result.error);
            assert.equal(result.status, 0, `${types} failed:\n${result.stdout}${result.stderr}`);
            const headers = result.stdout.split(/\r?\n/).filter(file => file.endsWith(`JsMacros-${installed.version}.d.ts`)).map(file => resolve(file));
            assert.deepEqual(headers, [join(project, 'node_modules', name, profile, 'headers', `JsMacros-${installed.version}.d.ts`)]);
            console.log(`Installed package consumer passed: ${installed.version} / ${types} / ${compiler}`);
        }
    }
} finally {
    rmSync(project, { recursive: true, force: true });
}
