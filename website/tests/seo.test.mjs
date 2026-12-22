// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { test } from 'node:test';
import { parse } from 'node-html-parser';
import { isIndexableApiSlug } from '../src/lib/api.mjs';

const site = 'https://jsmacros.com/';
const distUrl = (path) => new URL(`../dist/${path}`, import.meta.url);
const read = (path) => readFileSync(distUrl(path), 'utf8');
const readSchemas = (page) =>
	page.querySelectorAll('script[type="application/ld+json"]').map((node) => JSON.parse(node.text));

test('the homepage identifies the site, software, and share metadata', () => {
	const home = parse(read('index.html'));
	const schemas = readSchemas(home);
	const identity = schemas.find((s) => s['@type'] === 'WebSite');
	assert.ok(identity, 'missing WebSite JSON-LD');
	assert.equal(identity.name, 'JsMacros 26+');
	assert.equal(identity.url, site);

	const app = schemas.find((s) => s['@type'] === 'SoftwareApplication');
	assert.ok(app, 'missing SoftwareApplication JSON-LD');
	assert.equal(app.name, 'JsMacros 26+');
	assert.equal(app.url, site);
	assert.equal(app.isAccessibleForFree, true);

	const title = home.querySelector('title').text.trim();
	assert.doesNotMatch(title, /JsMacros 26\+.*JsMacros 26\+/);
	assert.equal(home.querySelector('meta[property="og:title"]').getAttribute('content'), title);
	assert.equal(home.querySelector('meta[name="twitter:title"]').getAttribute('content'), title);
	assert.ok(home.querySelector('meta[name="twitter:description"]').getAttribute('content').trim());

	const image = new URL(home.querySelector('meta[property="og:image"]').getAttribute('content'));
	assert.equal(image.origin, new URL(site).origin);
	assert.ok(readFileSync(distUrl(image.pathname.slice(1))).length);
});

test('the error document is excluded from search', () => {
	const errorPage = parse(read('404.html'));
	assert.equal(errorPage.querySelector('meta[name="robots"]').getAttribute('content'), 'noindex');
	assert.equal(readSchemas(errorPage).length, 0);
});

test('sitemap pages have distinct titles, canonical URLs, structured data, and clean heading hierarchy', () => {
	const titles = new Map();
	const urls = parse(read('sitemap-0.xml')).querySelectorAll('loc').map((node) => node.text);
	assert.ok(urls.includes(site));
	assert.ok(urls.includes(`${site}api/`));
	for (const url of urls) {
		assert.ok(url.startsWith(site), url);
		const relPath = decodeURIComponent(url.slice(site.length));
		if (relPath.startsWith('api/') && relPath !== 'api/') {
			const slug = relPath.slice('api/'.length).replace(/\/$/, '');
			assert.ok(isIndexableApiSlug(slug), `non-indexable API page in sitemap: ${url}`);
		}

		const page = parse(read(`${relPath}index.html`));
		assert.equal(page.querySelector('link[rel="canonical"]').getAttribute('href'), url);
		const robots = page.querySelector('meta[name="robots"]')?.getAttribute('content') ?? '';
		assert.doesNotMatch(robots, /noindex/i, `noindex page in sitemap: ${url}`);

		const title = page.querySelector('title').text.trim();
		assert.ok(title && !titles.has(title), `${url} shares a title with ${titles.get(title)}`);
		titles.set(title, url);

		const desc = page.querySelector('meta[name="description"]').getAttribute('content').trim();
		assert.ok(desc, url);
		if (!relPath.startsWith('api/')) {
			assert.ok(desc.length <= 160, `${url} meta description too long (${desc.length} chars)`);
		}
		assert.equal(page.querySelector('meta[property="og:site_name"]')?.getAttribute('content'), 'JsMacros 26+', url);
		assert.ok(page.querySelector('meta[name="twitter:title"]')?.getAttribute('content')?.trim(), url);
		assert.ok(page.querySelector('meta[name="twitter:description"]')?.getAttribute('content')?.trim(), url);

		if (url !== site) {
			const schemas = readSchemas(page);
			const article = schemas.find((s) => s['@type'] === 'TechArticle');
			assert.ok(article, `missing TechArticle JSON-LD on ${url}`);
			assert.equal(article.url, url);

			const breadcrumbs = schemas.find((s) => s['@type'] === 'BreadcrumbList');
			assert.ok(breadcrumbs, `missing BreadcrumbList JSON-LD on ${url}`);
			assert.ok(breadcrumbs.itemListElement.length >= 2, url);
			for (const crumb of breadcrumbs.itemListElement) {
				assert.ok(crumb.item.startsWith(site), `${url} breadcrumb outside site: ${crumb.item}`);
				const crumbRel = decodeURIComponent(crumb.item.slice(site.length));
				assert.ok(existsSync(distUrl(`${crumbRel}index.html`)), `${url} breadcrumb target missing: ${crumb.item}`);
			}
		}

		assert.equal(page.querySelectorAll('h1').length, 1, url);
		let level = 0;
		for (const h of page.querySelector('main').querySelectorAll('h1, h2, h3, h4, h5, h6')) {
			const next = Number(h.rawTagName[1]);
			assert.ok(next <= level + 1 && h.text.trim(), `${url}: h${level} to h${next} (${h.text})`);
			level = next;
		}
	}
});
