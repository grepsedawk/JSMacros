// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import { latestStableRelease, projectBody } from './modrinth-description.mjs';

const readme = readFileSync(new URL('../README.md', import.meta.url), 'utf8');
const release = { tag_name: 'v1.2.3', html_url: 'https://example.org/releases/v1.2.3', published_at: '2026-01-01T00:00:00Z', body: 'Fixed `Chat.log`.' };

test('Modrinth shows the player guide, absolute links, and release notes', () => {
    const body = projectBody(readme, release);
    assert.match(body, /## Getting started/);
    assert.match(body, /## Languages/);
    assert.doesNotMatch(body, /## Development|<img|\]\((?!https:\/\/|#)/);
    assert.ok(body.endsWith(`[v1.2.3](${release.html_url})\n\nFixed \`Chat.log\`.`));
    assert.ok(projectBody(readme, { ...release, body: null }).endsWith(`(${release.html_url})`));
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
