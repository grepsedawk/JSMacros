// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { latestStableRelease, projectBody, projectPatch, versionChangelog, versionPatches } from './modrinth-description.mjs';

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
    assert.equal(patch.wiki_url, 'https://jsmacros.com/');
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

test('versionChangelog formats release notes, linkifies issues, and appends release link once', () => {
    const githubRelease = {
        tag_name: 'v2.5.0',
        html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.5.0',
        published_at: '2026-12-14T11:01:12Z',
        body: [
            '## Also in 2.5.0\r',
            '\r',
            'Fixed in #10 and (#24).\r',
            'Already linked [Fix #11](https://github.com/grepsedawk/JSMacros/pull/11) and [Support 26.4 (#16)](https://github.com/grepsedawk/JSMacros/pull/16).\r',
            'Ignore `#12`, https://example.com/docs#13, and entity &#10;.\r',
            '```js\r',
            '// keep #14 untouched\r',
            '```\r',
            '~~~\r',
            '#15 inside tilde fence\r',
            '~~~\r',
        ].join('\n'),
    };

    const rendered = versionChangelog(githubRelease, modMeta);
    assert.ok(!rendered.includes('\r'));
    assert.match(rendered, /## Also in 2\.5\.0/);
    assert.match(rendered, /Fixed in \[#10\]\(https:\/\/github\.com\/grepsedawk\/JSMacros\/issues\/10\) and \(\[#24\]\(https:\/\/github\.com\/grepsedawk\/JSMacros\/issues\/24\)\)\./);
    assert.match(rendered, /\[Fix #11\]\(https:\/\/github\.com\/grepsedawk\/JSMacros\/pull\/11\)/);
    assert.match(rendered, /\[Support 26\.4 \(#16\)\]\(https:\/\/github\.com\/grepsedawk\/JSMacros\/pull\/16\)/);
    assert.match(rendered, /Ignore `#12`, https:\/\/example\.com\/docs#13, and entity &#10;\./);
    assert.match(rendered, /\/\/ keep #14 untouched/);
    assert.match(rendered, /#15 inside tilde fence/);
    assert.ok(rendered.endsWith(`\n\n[GitHub release](${githubRelease.html_url})`));

    const derived = versionChangelog({
        ...githubRelease,
        body: 'Fixed #10.',
    });
    assert.equal(derived, `Fixed [#10](https://github.com/grepsedawk/JSMacros/issues/10).\n\n[GitHub release](${githubRelease.html_url})`);

    const alreadyLinked = versionChangelog({
        ...githubRelease,
        body: 'Notes at HTTPS://GITHUB.COM/grepsedawk/JSMacros/releases/tag/v2.5.0',
    }, modMeta);
    assert.equal(alreadyLinked, 'Notes at HTTPS://GITHUB.COM/grepsedawk/JSMacros/releases/tag/v2.5.0');

    const rc = versionChangelog({
        tag_name: 'v2.6.0-rc.1',
        html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.6.0-rc.1',
        published_at: '2026-12-16T00:00:00Z',
        prerelease: true,
        body: 'RC fixes #33.',
    }, modMeta);
    assert.equal(rc, 'RC fixes [#33](https://github.com/grepsedawk/JSMacros/issues/33).\n\n[GitHub release](https://github.com/grepsedawk/JSMacros/releases/tag/v2.6.0-rc.1)');

    assert.throws(() => versionChangelog({ ...githubRelease, draft: true }, modMeta), /published/);
    assert.throws(() => versionChangelog({ ...githubRelease, published_at: null }, modMeta), /published/);
    assert.throws(() => versionChangelog({ ...githubRelease, html_url: 'http://example.com/r' }, modMeta), /https:\/\//);
    assert.throws(() => versionChangelog({ ...githubRelease, body: '   \r\n  ' }, modMeta), /non-empty/);
});

test('versionPatches matches releases to Modrinth versions and skips up-to-date or unsafe entries', () => {
    const pages = [[
        {
            tag_name: 'v2.6.0-rc.1',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.6.0-rc.1',
            published_at: '2026-12-16T00:00:00Z',
            prerelease: true,
            body: 'RC notes.',
        },
        {
            tag_name: 'v2.5.0',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.5.0',
            published_at: '2026-12-14T00:00:00Z',
            body: 'Universal notes.',
        },
        {
            tag_name: 'v2.4.0',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.4.0',
            published_at: '2026-12-12T00:00:00Z',
            draft: true,
            body: 'Draft should be ignored.',
        },
        {
            tag_name: 'v2.3.1',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.3.1',
            published_at: '2026-12-10T00:00:00Z',
            body: '   ',
        },
    ], [
        {
            tag_name: 'v2.3.0',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.3.0',
            published_at: '2026-12-09T00:00:00Z',
            body: 'Per-profile notes.',
        },
        {
            tag_name: 'v2.1.0+26.2',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.1.0%2B26.2',
            published_at: '2026-07-08T00:00:00Z',
            body: 'MC 26.2 port.',
        },
    ]];

    const versions = [
        { id: 'verRc1', version_number: '2.6.0-rc.1+fabric', game_versions: ['26.4'], changelog: 'Old' },
        { id: 'ver250', version_number: '2.5.0+fabric', game_versions: ['26.1', '26.4'], changelog: 'Universal notes.\r\n\r\n[GitHub release](https://github.com/grepsedawk/JSMacros/releases/tag/v2.5.0)' },
        { id: 'ver240', version_number: '2.4.0+fabric', game_versions: ['26.4'], changelog: 'Keep existing 2.4.0 changelog' },
        { id: 'ver231', version_number: '2.3.1+fabric', game_versions: ['26.4'], changelog: 'Keep existing 2.3.1 changelog' },
        { id: 'ver230a', version_number: '2.3.0+26.4-fabric', game_versions: ['26.4'], changelog: 'Old' },
        { id: 'ver230b', version_number: '2.3.0+26.1-fabric', game_versions: ['26.1', '26.1.1', '26.1.2'], changelog: null },
        { id: 'ver210b', version_number: '2.1.0+26.2-fabric', game_versions: ['26.2'], changelog: 'Old' },
        { id: 'ver210a', version_number: '2.1.0+26.1-fabric', game_versions: ['26.1'], changelog: 'Should stay untouched' },
    ];

    const patches = versionPatches(pages, versions, modMeta);
    assert.deepEqual(patches.map((p) => p.id), ['verRc1', 'ver230a', 'ver230b', 'ver210b']);
    assert.equal(patches[3].body.changelog, 'MC 26.2 port.\n\n[GitHub release](https://github.com/grepsedawk/JSMacros/releases/tag/v2.1.0%2B26.2)');

    assert.throws(() => versionPatches(pages, [{ id: '../bad', version_number: '2.5.0+fabric' }], modMeta), /alphanumeric/);
    assert.throws(() => versionPatches(pages, [{ id: '', version_number: '2.5.0+fabric' }], modMeta), /alphanumeric/);
});

test('CLI supports --version-changelog and --version-patches', () => {
    const dir = mkdtempSync(join(tmpdir(), 'jsm-modrinth-cli-'));
    try {
        const singleRelease = {
            tag_name: 'v2.5.0',
            html_url: 'https://github.com/grepsedawk/JSMacros/releases/tag/v2.5.0',
            published_at: '2026-12-14T11:01:12Z',
            body: 'Fixed #24.',
        };
        const singlePath = join(dir, 'release.json');
        const pagesPath = join(dir, 'releases.json');
        const versionsPath = join(dir, 'versions.json');
        writeFileSync(singlePath, JSON.stringify(singleRelease));
        writeFileSync(pagesPath, JSON.stringify([[singleRelease]]));
        writeFileSync(versionsPath, JSON.stringify([
            { id: 'uKKledfp', version_number: '2.5.0+fabric', game_versions: ['26.4'], changelog: 'Old' },
        ]));

        const scriptPath = new URL('./modrinth-description.mjs', import.meta.url).pathname;
        const modJsonPath = new URL('../src/fabric/resources/fabric.mod.json', import.meta.url).pathname;

        const rendered = execFileSync(process.execPath, [scriptPath, '--version-changelog', singlePath, modJsonPath], { encoding: 'utf8' });
        assert.equal(rendered, 'Fixed [#24](https://github.com/grepsedawk/JSMacros/issues/24).\n\n[GitHub release](https://github.com/grepsedawk/JSMacros/releases/tag/v2.5.0)\n');

        const patches = JSON.parse(execFileSync(process.execPath, [scriptPath, '--version-patches', pagesPath, versionsPath, modJsonPath], { encoding: 'utf8' }));
        assert.deepEqual(patches, [{
            id: 'uKKledfp',
            version_number: '2.5.0+fabric',
            body: { changelog: rendered.trim() },
        }]);
    } finally {
        rmSync(dir, { recursive: true, force: true });
    }
});
