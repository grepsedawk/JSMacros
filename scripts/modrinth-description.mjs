// SPDX-License-Identifier: MIT
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

function isStableRelease(release) {
    return release.tag_name && release.html_url && Number.isFinite(Date.parse(release.published_at))
        && !release.draft && !release.prerelease && !release.tag_name.split('+')[0].includes('-');
}

export function latestStableRelease(pages) {
    const release = pages.flat().filter(isStableRelease)
        .sort((first, second) => Date.parse(second.published_at) - Date.parse(first.published_at))[0];
    if (!release) throw new Error('Expected a published stable GitHub release');
    return release;
}

export function projectBody(readme, release) {
    const guide = readme.replaceAll('\r\n', '\n').match(/^---\n([\s\S]+?)^## Development$/m)?.[1].trim();
    if (!guide?.includes('## Getting started') || !guide.includes('## Languages')) {
        throw new Error('Expected the README player guide before Development');
    }
    if (!isStableRelease(release)) {
        throw new Error('Expected a published stable GitHub release');
    }
    const heading = `## Latest release: [${release.tag_name}](${release.html_url})`;
    const body = [guide, heading, release.body?.trim()].filter(Boolean).join('\n\n');
    if (body.length > 65536) throw new Error('Modrinth project body exceeds 65536 characters');
    return body;
}

function assertHttpsUrl(key, value) {
    if (typeof value !== 'string' || /\s/.test(value)) {
        throw new Error(`Expected https:// URL for ${key}`);
    }
    let parsed;
    try {
        parsed = new URL(value);
    } catch {
        throw new Error(`Expected https:// URL for ${key}`);
    }
    if (parsed.protocol !== 'https:' || !parsed.hostname) {
        throw new Error(`Expected https:// URL for ${key}`);
    }
}

export function projectPatch(readme, release, modMeta) {
    const normalized = readme.replaceAll('\r\n', '\n');
    const title = normalized.match(/<h1 align="center">([^<]+)<\/h1>/)?.[1].trim();
    if (!title || title.length < 3 || title.length > 64) {
        throw new Error('Expected centered README title heading (3-64 chars)');
    }
    if (title !== modMeta?.name) {
        throw new Error(`README title "${title}" does not match fabric.mod.json name "${modMeta?.name}"`);
    }
    const description = normalized.match(/<\/h1>\s*<p align="center">([\s\S]*?)<\/p>/)?.[1]
        .replace(/\s+/g, ' ').trim();
    if (!description || description.length < 3 || description.length > 256 || /[<>]/.test(description) || /\]\(/.test(description)) {
        throw new Error('Expected plain-text README tagline (3-256 chars) after title');
    }
    const contact = modMeta?.contact ?? {};
    const source_url = contact.sources;
    const issues_url = contact.issues;
    const wiki_url = contact.homepage;
    for (const [key, url] of Object.entries({ source_url, issues_url, wiki_url })) {
        assertHttpsUrl(key, url);
    }
    return {
        title,
        description,
        body: projectBody(readme, release),
        source_url,
        issues_url,
        wiki_url,
    };
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
    const [readmePath, releasePath, modJsonPath] = process.argv.slice(2);
    const release = latestStableRelease(JSON.parse(readFileSync(releasePath, 'utf8')));
    const readmeText = readFileSync(readmePath, 'utf8');
    const payload = modJsonPath
        ? projectPatch(readmeText, release, JSON.parse(readFileSync(modJsonPath, 'utf8')))
        : { body: projectBody(readmeText, release) };
    console.log(JSON.stringify(payload));
}
