// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { parse } from 'node-html-parser';

const site = 'https://jsmacros.com/';
const read = (path) => readFileSync(new URL(`../dist/${path}`, import.meta.url), 'utf8');

test('the homepage identifies the site and provides a share image', () => {
	const home = parse(read('index.html'));
	const identity = JSON.parse(home.querySelector('script[type="application/ld+json"]').text);
	assert.equal(identity['@type'], 'WebSite');
	assert.equal(identity.name, 'JsMacros 26+');
	assert.equal(identity.url, site);
	assert.doesNotMatch(home.querySelector('title').text, /JsMacros 26\+.*JsMacros 26\+/);
	const image = new URL(home.querySelector('meta[property="og:image"]').getAttribute('content'));
	assert.equal(image.origin, new URL(site).origin);
	assert.ok(readFileSync(new URL(`../dist${image.pathname}`, import.meta.url)).length);
});

test('the error document is excluded from search', () => {
	assert.equal(parse(read('404.html')).querySelector('meta[name="robots"]').getAttribute('content'), 'noindex');
});

test('sitemap pages have distinct titles, canonical URLs, and a complete heading hierarchy', () => {
	const titles = new Map();
	const urls = parse(read('sitemap-0.xml')).querySelectorAll('loc').map((node) => node.text);
	assert.ok(urls.includes(site));
	assert.ok(urls.includes(`${site}api/`));
	for (const url of urls) {
		assert.ok(url.startsWith(site), url);
		const page = parse(read(`${decodeURIComponent(url.slice(site.length))}index.html`));
		assert.equal(page.querySelector('link[rel="canonical"]').getAttribute('href'), url);
		const title = page.querySelector('title').text.trim();
		assert.ok(title && !titles.has(title), `${url} shares a title with ${titles.get(title)}`);
		titles.set(title, url);
		assert.ok(page.querySelector('meta[name="description"]').getAttribute('content').trim(), url);
		assert.equal(page.querySelectorAll('h1').length, 1, url);
		let level = 0;
		for (const h of page.querySelector('main').querySelectorAll('h1, h2, h3, h4, h5, h6')) {
			const next = Number(h.rawTagName[1]);
			assert.ok(next <= level + 1 && h.text.trim(), `${url}: h${level} to h${next} (${h.text})`);
			level = next;
		}
	}
});
