// SPDX-License-Identifier: MIT

import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { copyFileSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

const profiles = readdirSync('versions').filter(file => file.endsWith('.properties'))
    .map(file => file.slice(0, -'.properties'.length)).sort((a, b) => a.localeCompare(b, 'en', { numeric: true }));
const archives = process.argv.slice(2);
assert.equal(archives.length, profiles.length, 'Pass one JsMacros TypeScript .tgz per Minecraft profile');

const directory = mkdtempSync(join(tmpdir(), 'jsmacros-npm-'));
try {
    const minecraftVersions = {};
    let version;
    for (const archive of archives) {
        const read = file => execFileSync('tar', ['-xOzf', resolve(archive), `package/${file}`], { maxBuffer: 16 * 1024 * 1024 });
        const metadata = JSON.parse(read('package.json'));
        const { profile } = metadata.jsmacros;
        assert.equal(metadata.name, '@jsmacros-reloaded/types');
        assert(profiles.includes(profile) && !(profile in minecraftVersions), `Unexpected or duplicate profile: ${profile}`);
        version ??= metadata.version;
        assert.match(version, /^\d+\.\d+\.\d+(?:-[\w.-]+)?$/);
        assert.equal(metadata.version, version, `Mixed mod versions in ${archive}`);
        minecraftVersions[profile] = metadata.jsmacros.minecraftVersions;
        const target = join(directory, profile);
        mkdirSync(target);
        mkdirSync(join(target, 'headers'));
        const index = read('index.d.ts').toString();
        writeFileSync(join(target, 'index.d.ts'), index);
        for (const [, file] of index.matchAll(/path="\.\/(headers\/[\w.-]+\.d\.ts)"/g)) {
            writeFileSync(join(target, file), read(file));
        }
    }

    const defaultProfile = profiles.at(-1);
    const manifest = {
        name: 'jsmacros-types',
        version,
        description: 'TypeScript declarations for JsMacros 26+ scripts',
        types: `./${defaultProfile}/index.d.ts`,
        license: '(MPL-2.0 AND MIT)',
        repository: { type: 'git', url: 'git+https://github.com/grepsedawk/JSMacros.git' },
        homepage: 'https://grepsedawk.github.io/JSMacros/languages/editor-setup/',
        jsmacros: { defaultProfile, profiles: minecraftVersions }
    };
    writeFileSync(join(directory, 'package.json'), JSON.stringify(manifest, null, 2) + '\n');
    copyFileSync('LICENSE', join(directory, 'LICENSE'));
    copyFileSync('docs/typescript/LICENSE-MIT', join(directory, 'LICENSE-MIT'));
    const readme = readFileSync('docs/typescript/README.md', 'utf8');
    writeFileSync(join(directory, 'README.md'), readme
        .replace('Replace `VERSION` with your JsMacros version:', `For JsMacros ${version}:`)
        .replace('jsmacros-types@VERSION', `jsmacros-types@${version}`));
    mkdirSync('dist/npm', { recursive: true });
    execFileSync('npm', ['pack', directory, '--pack-destination', 'dist/npm', '--ignore-scripts'], { stdio: 'inherit' });
} finally {
    rmSync(directory, { recursive: true, force: true });
}
