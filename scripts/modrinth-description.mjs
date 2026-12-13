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

if (process.argv[1] === fileURLToPath(import.meta.url)) {
    const [readmePath, releasePath] = process.argv.slice(2);
    const release = latestStableRelease(JSON.parse(readFileSync(releasePath, 'utf8')));
    const body = projectBody(readFileSync(readmePath, 'utf8'), release);
    console.log(JSON.stringify({ body }));
}
