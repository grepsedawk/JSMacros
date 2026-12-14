// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { latestStableRelease, projectBody, projectPatch } from './modrinth-description.mjs';

const readme = readFileSync(new URL('../README.md', import.meta.url), 'utf8');
const modMeta = JSON.parse(readFileSync(new URL('../src/fabric/resources/fabric.mod.json', import.meta.url), 'utf8'));
const release = { tag_name: 'v1.2.3', html_url: 'https://example.org/releases/v1.2.3', published_at: '2026-01-01T00:00:00Z', body: 'Fixed `Chat.log`.' };

test('Modrinth shows the player guide, absolute links, and release notes', () => {
    const body = projectBody(readme, release);
    assert.match(body, /## Getting started/);
    assert.match(body, /## Languages/);
    assert.doesNotMatch(body, /## Development|<img|\]\((?!https:\/\/|#)/);
    assert.ok(body.endsWith(`[v1.2.3](${release.html_url})\n\nFixed \`Chat.log\`.`));
    assert.ok(projectBody(readme, { ...release, body: null }).endsWith(`(${release.html_url})`));
});

test('projectPatch builds full Modrinth metadata from README and fabric.mod.json', () => {
    const patch = projectPatch(readme, release, modMeta);
    assert.equal(patch.title, 'JsMacros 26+');
    assert.ok(patch.description.length >= 3 && patch.description.length <= 256);
    assert.equal(patch.source_url, 'https://github.com/grepsedawk/JSMacros');
    assert.equal(patch.issues_url, 'https://github.com/grepsedawk/JSMacros/issues');
    assert.equal(patch.wiki_url, 'https://grepsedawk.github.io/JSMacros/');
    assert.match(patch.body, /## Getting started/);

    assert.throws(() => projectPatch(readme.replace(/<h1 align="center">[^<]+<\/h1>/, ''), release, modMeta), /title/);
    assert.throws(() => projectPatch(readme.replace(/<h1 align="center">[^<]+<\/h1>/, `<h1 align="center">${'A'.repeat(65)}</h1>`), release, { ...modMeta, name: 'A'.repeat(65) }), /3-64/);
    assert.throws(() => projectPatch(readme, release, { ...modMeta, name: 'Other Mod' }), /does not match/);
    assert.throws(() => projectPatch(readme.replace(/<\/h1>\s*<p align="center">[\s\S]*?<\/p>/, '</h1>\n<p align="center">x</p>'), release, modMeta), /tagline/);
    assert.throws(() => projectPatch(readme.replace(/<\/h1>\s*<p align="center">[\s\S]*?<\/p>/, `</h1>\n<p align="center">${'a'.repeat(257)}</p>`), release, modMeta), /tagline/);
    assert.throws(() => projectPatch(readme.replace(/<\/h1>\s*<p align="center">[\s\S]*?<\/p>/, '</h1>\n<p align="center">[link](https://example.com)</p>'), release, modMeta), /tagline/);
    assert.throws(() => projectPatch(readme, release, { ...modMeta, contact: undefined }), /https:\/\//);
    assert.throws(() => projectPatch(readme, release, { ...modMeta, contact: { ...modMeta.contact, sources: 'https://' } }), /https:\/\//);
    assert.throws(() => projectPatch(readme, release, { ...modMeta, contact: { ...modMeta.contact, issues: 'https://example.com/bad space' } }), /https:\/\//);
    assert.throws(() => projectPatch(readme, release, { ...modMeta, contact: { ...modMeta.contact, homepage: 'http://example.com' } }), /https:\/\//);
});

test('Modrinth icon matches fabric.mod.json and satisfies PNG limits', () => {
    assert.equal(modMeta.icon, 'assets/jsmacros/icon.png');
    const iconBytes = readFileSync(new URL(`../src/main/resources/${modMeta.icon}`, import.meta.url));
    assert.ok(iconBytes.length > 0 && iconBytes.length <= 262144);
    assert.equal(iconBytes.subarray(0, 8).toString('hex'), '89504e470d0a1a0a');
});

test('CLI outputs full project patch with 3 args and body-only with 2 args', () => {
    const dir = mkdtempSync(join(tmpdir(), 'jsm-modrinth-'));
    try {
        const releaseFile = join(dir, 'releases.json');
        writeFileSync(releaseFile, JSON.stringify([[release]]));
        const scriptPath = new URL('./modrinth-description.mjs', import.meta.url).pathname;
        const readmePath = new URL('../README.md', import.meta.url).pathname;
        const modJsonPath = new URL('../src/fabric/resources/fabric.mod.json', import.meta.url).pathname;

        const full = JSON.parse(execFileSync(process.execPath, [scriptPath, readmePath, releaseFile, modJsonPath], { encoding: 'utf8' }));
        assert.equal(full.title, 'JsMacros 26+');
        assert.equal(full.source_url, 'https://github.com/grepsedawk/JSMacros');
        assert.ok(full.body.includes('## Getting started'));

        const legacy = JSON.parse(execFileSync(process.execPath, [scriptPath, readmePath, releaseFile], { encoding: 'utf8' }));
        assert.deepEqual(Object.keys(legacy), ['body']);
    } finally {
        rmSync(dir, { recursive: true, force: true });
    }
});

test('refuse to replace the project page with an incomplete guide or prerelease', () => {
    assert.throws(() => projectBody(readme.replace('## Development', '## Building'), release), /player guide/);
    assert.throws(() => projectBody(readme, { ...release, prerelease: true }), /stable/);
    assert.throws(() => projectBody(readme, { ...release, tag_name: 'v1.3.0-beta.1+mc26.4' }), /stable/);
    assert.throws(() => projectBody(readme, { ...release, draft: true }), /stable/);
    assert.throws(() => projectBody(readme, { ...release, published_at: null }), /stable/);
});

test('select the newest published stable release across all API pages', () => {
    const uncheckedBeta = { ...release, tag_name: 'v2.0.0-beta.1+mc26.4', prerelease: false, published_at: '2026-03-01T00:00:00Z' };
    const prerelease = { ...release, tag_name: 'v2.0.0', prerelease: true, published_at: '2026-03-02T00:00:00Z' };
    const draft = { ...release, tag_name: 'v2.0.1', draft: true, published_at: '2026-03-03T00:00:00Z' };
    const unpublished = { ...release, tag_name: 'v2.0.2', published_at: null };
    const legacy = { ...release, tag_name: 'v1.2.4+mc26.1-pre.1', published_at: '2026-02-01T00:00:00Z' };
    const pages = [[uncheckedBeta, prerelease, draft, unpublished, release], [legacy]];
    assert.equal(latestStableRelease(pages), legacy);
    assert.equal(latestStableRelease(pages.flat()), legacy);
    const latest = { ...release, tag_name: 'v1.2.5', published_at: '2026-02-02T00:00:00Z' };
    assert.equal(latestStableRelease([[latest, ...pages[0]], pages[1]]), latest);
    assert.throws(() => latestStableRelease([[uncheckedBeta, prerelease, draft, unpublished]]), /stable/);
    assert.throws(() => latestStableRelease([]), /stable/);
});
