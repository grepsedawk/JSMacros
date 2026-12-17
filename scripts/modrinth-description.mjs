// SPDX-License-Identifier: MIT
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

function isPublishedRelease(release) {
    return Boolean(release?.tag_name && release?.html_url && Number.isFinite(Date.parse(release?.published_at))
        && !release.draft);
}

function isStableRelease(release) {
    return isPublishedRelease(release) && !release.prerelease && !release.tag_name.split('+')[0].includes('-');
}

export function latestStableRelease(pages) {
    const release = pages.flat().filter(isStableRelease)
        .sort((first, second) => Date.parse(second.published_at) - Date.parse(first.published_at))[0];
    if (!release) throw new Error('Expected a published stable GitHub release');
    return release;
}

function resolveSourceUrl(release, modMeta) {
    if (modMeta !== undefined) {
        assertHttpsUrl('source_url', modMeta?.contact?.sources);
        return modMeta.contact.sources.replace(/\/+$/, '');
    }
    return release?.html_url?.match(/^(https:\/\/[^/]+\/[^/]+\/[^/]+)\/releases\//)?.[1] ?? null;
}

function linkifyIssueRefs(markdown, sourceUrl) {
    if (!markdown || !sourceUrl) return markdown;
    const base = sourceUrl.replace(/\/+$/, '');
    return markdown.replace(
        /```[\s\S]*?```|~~~[\s\S]*?~~~|`+[^`\n]*`+|!?\[[^\]]*\](?:\([^)]*\)|\[[^\]]*\])|https?:\/\/\S+|(?<![\w/&`#])#(\d+)\b/g,
        (match, issue) => (issue ? `[#${issue}](${base}/issues/${issue})` : match),
    );
}

export function projectBody(readme, release, modMeta) {
    const guide = readme.replaceAll('\r\n', '\n').match(/^---\n([\s\S]+?)^## Development$/m)?.[1].trim();
    if (!guide?.includes('## Getting started') || !guide.includes('## Languages')) {
        throw new Error('Expected the README player guide before Development');
    }
    if (!isStableRelease(release)) {
        throw new Error('Expected a published stable GitHub release');
    }
    const heading = `## Latest release: [${release.tag_name}](${release.html_url})`;
    const rawNotes = release.body?.replaceAll('\r\n', '\n').trim();
    const notes = rawNotes ? linkifyIssueRefs(rawNotes, resolveSourceUrl(release, modMeta)) : '';
    const body = [guide, heading, notes].filter(Boolean).join('\n\n');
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
        body: projectBody(readme, release, modMeta),
        source_url,
        issues_url,
        wiki_url,
    };
}

export function versionChangelog(release, modMeta) {
    if (!isPublishedRelease(release)) {
        throw new Error('Expected a published GitHub release');
    }
    assertHttpsUrl('html_url', release.html_url);
    const rawNotes = release.body?.replaceAll('\r\n', '\n').trim() ?? '';
    if (!rawNotes) {
        throw new Error('Expected non-empty GitHub release notes');
    }
    const notes = linkifyIssueRefs(rawNotes, resolveSourceUrl(release, modMeta));
    if (notes.toLowerCase().includes(release.html_url.toLowerCase())) {
        return notes;
    }
    return `${notes}\n\n[GitHub release](${release.html_url})`;
}

function parseReleaseTag(tagName) {
    const [base, ...rest] = tagName.replace(/^v/i, '').split('+');
    const target = rest.length ? rest.join('+').replace(/^mc/i, '') : null;
    return { base, target };
}

export function versionPatches(releasePages, modrinthVersions, modMeta) {
    if (!Array.isArray(releasePages) || !Array.isArray(modrinthVersions)) {
        throw new Error('Expected releasePages and modrinthVersions arrays');
    }
    if (modMeta !== undefined) {
        assertHttpsUrl('source_url', modMeta?.contact?.sources);
    }
    const releases = releasePages.flat()
        .filter((release) => isPublishedRelease(release) && Boolean(release.body?.trim()))
        .sort((first, second) => Date.parse(second.published_at) - Date.parse(first.published_at))
        .map((release) => ({ release, ...parseReleaseTag(release.tag_name) }));
    const patches = [];
    for (const version of modrinthVersions) {
        if (typeof version?.id !== 'string' || !/^[A-Za-z0-9]+$/.test(version.id)
            || typeof version?.version_number !== 'string' || version.version_number.length === 0) {
            throw new Error('Expected Modrinth version objects with alphanumeric id and version_number');
        }
        const [vBase, ...vRest] = version.version_number.split('+');
        const buildTarget = vRest.join('+').replace(/(?:^|-)fabric$/i, '') || null;
        const matched = releases.find((entry) =>
            entry.base === vBase && entry.target
            && (entry.target === buildTarget || Boolean(version.game_versions?.includes(entry.target))))
            ?? releases.find((entry) => entry.base === vBase && !entry.target);
        if (!matched) continue;
        const changelog = versionChangelog(matched.release, modMeta);
        const current = (version.changelog ?? '').replaceAll('\r\n', '\n').trim();
        if (current !== changelog) {
            patches.push({ id: version.id, version_number: version.version_number, body: { changelog } });
        }
    }
    return patches;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
    const args = process.argv.slice(2);
    if (args[0] === '--version-changelog') {
        const [releasePath, modJsonPath] = args.slice(1);
        if (!releasePath) {
            throw new Error('Usage: --version-changelog <release.json> [fabric.mod.json]');
        }
        const release = JSON.parse(readFileSync(releasePath, 'utf8'));
        const modMeta = modJsonPath ? JSON.parse(readFileSync(modJsonPath, 'utf8')) : undefined;
        process.stdout.write(`${versionChangelog(release, modMeta)}\n`);
    } else if (args[0] === '--version-patches') {
        const [releasePagesPath, versionsPath, modJsonPath] = args.slice(1);
        if (!releasePagesPath || !versionsPath) {
            throw new Error('Usage: --version-patches <releases.json> <modrinth-versions.json> [fabric.mod.json]');
        }
        const releasePages = JSON.parse(readFileSync(releasePagesPath, 'utf8'));
        const modrinthVersions = JSON.parse(readFileSync(versionsPath, 'utf8'));
        const modMeta = modJsonPath ? JSON.parse(readFileSync(modJsonPath, 'utf8')) : undefined;
        console.log(JSON.stringify(versionPatches(releasePages, modrinthVersions, modMeta)));
    } else {
        const [readmePath, releasePath, modJsonPath] = args;
        const release = latestStableRelease(JSON.parse(readFileSync(releasePath, 'utf8')));
        const readmeText = readFileSync(readmePath, 'utf8');
        const payload = modJsonPath
            ? projectPatch(readmeText, release, JSON.parse(readFileSync(modJsonPath, 'utf8')))
            : { body: projectBody(readmeText, release) };
        console.log(JSON.stringify(payload));
    }
}
