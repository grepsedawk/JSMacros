import fs from 'node:fs';
import path from 'node:path';
import { parse } from 'node-html-parser';

// Astro bundles this module before prerendering, so import.meta.url is unreliable here.
const repoRoot = path.resolve(process.cwd(), '..');

function defaultApiRoot() {
	const build = path.join(repoRoot, 'build');
	const profiles = fs.existsSync(build)
		? fs
				.readdirSync(build)
				.filter((name) => fs.existsSync(path.join(build, name, 'docs/web')))
				.sort((a, b) => a.localeCompare(b, undefined, { numeric: true }))
		: [];
	return profiles.length ? path.join(build, profiles.at(-1), 'docs/web') : path.join(build, 'docs/web');
}

function findApiDir() {
	const root = process.env.JSMACROS_API_DIR ? path.resolve(process.env.JSMACROS_API_DIR) : defaultApiRoot();
	if (!fs.existsSync(root)) return null;
	if (fs.existsSync(path.join(root, 'search-list'))) return { dir: root, version: path.basename(root) };
	const versions = fs
		.readdirSync(root)
		.filter((name) => /^\d/.test(name) && fs.existsSync(path.join(root, name, 'search-list')))
		.sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
	if (!versions.length) return null;
	const version = versions.at(-1);
	return { dir: path.join(root, version), version };
}

function walk(dir, out = []) {
	for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
		const full = path.join(dir, entry.name);
		if (entry.isDirectory()) walk(full, out);
		else if (entry.name.endsWith('.html')) out.push(full);
	}
	return out;
}

function walkJava(dir, out = []) {
	if (!fs.existsSync(dir)) return out;
	for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
		const full = path.join(dir, entry.name);
		if (entry.isDirectory()) walkJava(full, out);
		else if (entry.name.endsWith('.java')) out.push(full);
	}
	return out;
}

function scanAnnotations() {
	const libraries = new Map();
	const events = new Map();
	const registeredEvents = new Set();
	for (const file of walkJava(path.join(repoRoot, 'src'))) {
		const source = fs.readFileSync(file, 'utf8');
		for (const match of source.matchAll(/eventRegistry\.addEvent\(\s*(\w+)\.class\s*\)/g)) {
			registeredEvents.add(match[1]);
		}
		const pkg = source.match(/^package\s+([\w.]+);/m)?.[1];
		if (!pkg) continue;
		const owner = (re) => {
			const match = source.match(re);
			if (!match) return null;
			const cls = source.slice(match.index).match(/\b(?:class|interface)\s+(\w+)/)?.[1];
			return cls ? { name: match[1], slug: `${pkg.replaceAll('.', '/')}/${cls}` } : null;
		};
		const lib = owner(/@Library\(\s*(?:value\s*=\s*)?"(\w+)"/);
		if (lib) libraries.set(lib.slug, lib.name);
		const event = owner(/@Event\(\s*(?:value\s*=\s*)?"(\w+)"/);
		if (event) events.set(event.slug, event.name);
	}
	return {
		libraries,
		events: new Map([...events].filter(([slug]) => registeredEvents.has(slug.split('/').at(-1)))),
	};
}

const text = (node) => (node?.textContent ?? '').replace(/\s+/g, ' ').trim();

let cache;

const EXCLUDED_API_PACKAGES = [
	'io.noties.prism4j',
	'xyz.wagyourtail.doclet',
	'xyz.wagyourtail.jsmacros.access',
	'xyz.wagyourtail.jsmacros.client.mixin',
	'xyz.wagyourtail.jsmacros.client.access',
];

const INDEXABLE_API_PACKAGES = [
	'xyz.wagyourtail.jsmacros.api',
	'xyz.wagyourtail.jsmacros.client.api',
	'xyz.wagyourtail.jsmacros.core.classes',
	'xyz.wagyourtail.jsmacros.core.event',
	'xyz.wagyourtail.jsmacros.core.helper',
	'xyz.wagyourtail.jsmacros.core.helpers',
	'xyz.wagyourtail.jsmacros.core.library',
	'xyz.wagyourtail.jsmacros.core.service',
];

function matchesPackage(pkg, prefixes) {
	return prefixes.some((prefix) => pkg === prefix || pkg.startsWith(`${prefix}.`));
}

export function isIndexableApiPackage(pkg) {
	return matchesPackage(pkg, INDEXABLE_API_PACKAGES);
}

export function isIndexableApiSlug(slug) {
	const parts = slug.split('/');
	if (parts.length < 2) return false;
	const pkg = parts.slice(0, -1).join('.');
	return !matchesPackage(pkg, EXCLUDED_API_PACKAGES) && isIndexableApiPackage(pkg);
}

export function loadApi() {
	if (cache !== undefined) return cache;
	const found = findApiDir();
	if (!found) {
		if (process.env.CI) throw new Error('[api] No generated API docs found. Run ./gradlew copyWebDoc first.');
		console.warn('[api] No generated API docs found. Run ./gradlew copyWebDoc from the repo root.');
		cache = null;
		return cache;
	}
	const { libraries, events } = scanAnnotations();
	const classes = walk(found.dir)
		.map((file) => {
			const slug = path.relative(found.dir, file).replace(/\\/g, '/').replace(/\.html$/, '');
			const qualified = slug.replaceAll('/', '.');
			const simple = slug.split('/').at(-1);
			const pkg = qualified.slice(0, qualified.length - simple.length - 1);
			const kind = libraries.has(slug) ? 'library' : events.has(slug) ? 'event' : 'class';
			const alias = libraries.get(slug) ?? events.get(slug) ?? null;
			const indexable = kind !== 'class' || isIndexableApiPackage(pkg);
			return { file, slug, simple, pkg, qualified, kind, alias, indexable, title: alias ?? simple };
		})
		.filter(({ pkg }) => !matchesPackage(pkg, EXCLUDED_API_PACKAGES));
	cache = { ...found, classes, bySlug: new Map(classes.map((c) => [c.slug, c])) };
	return cache;
}

function apiSummary(entry, main) {
	const description = text(main.querySelector(':scope > p.description'));
	if (description) {
		if (description.length <= 200) return description;
		return description.slice(0, 200).replace(/\s+\S*$/, '') + '…';
	}

	const intro = {
		library: `Use the ${entry.title} global in your JsMacros scripts.`,
		event: `Listen for the ${entry.title} event with JsMacros.on("${entry.title}", ...).`,
		class: `JsMacros API reference for ${entry.title}.`,
	}[entry.kind];
	const members = new Set();
	for (const title of main.querySelectorAll('.field .classItemTitle, .methodTitle')) {
		const name = text(title).replace(/^\./, '').split(/[<(]/, 1)[0].trim();
		if (name && name !== 'toString') members.add(name);
		if (members.size === 4) break;
	}
	return members.size ? `${intro} Members: ${[...members].join(', ')}.` : intro;
}

export function renderClass(entry, base) {
	const api = loadApi();
	const main = parseMain(entry);
	const summary = apiSummary(entry, main);

	main.querySelector('.shortFieldMethods')?.remove();
	main.querySelector('h2.classTitle')?.remove();
	const pageDir = path.posix.dirname(entry.slug);
	for (const a of main.querySelectorAll('a[href]')) {
		const href = a.getAttribute('href');
		if (/^[a-z]+:/i.test(href) || href.startsWith('//')) {
			a.setAttribute('rel', 'noopener');
			continue;
		}
		if (href.startsWith('#')) continue;
		const [target, hash] = href.split('#');
		if (!target.endsWith('.html')) continue;
		const resolved = path.posix.normalize(path.posix.join(pageDir, target)).replace(/\.html$/, '');
		if (!api.bySlug.has(resolved)) {
			a.replaceWith(a.rawText);
			continue;
		}
		a.setAttribute('href', `${base}api/${resolved}/${hash ? `#${hash}` : ''}`);
	}

	for (const empty of main.querySelectorAll('#subClasses, .flags, .since, .classExtends, p.description')) {
		if (!text(empty) && !empty.querySelector('img')) empty.remove();
	}

	for (const inheritance of main.querySelectorAll('h4.classExtends')) inheritance.tagName = 'div';
	const headings = [];
	for (const heading of main.querySelectorAll('h3, h4.classItemTitle, h5.classItemTypeTitle')) {
		if (heading.rawTagName === 'h3') {
			heading.tagName = 'h2';
			const label = text(heading);
			const id = label.toLowerCase().replace(/[^a-z0-9]+/g, '-');
			heading.setAttribute('id', id);
			headings.push({ depth: 2, slug: id, text: label });
		} else if (heading.rawTagName === 'h4') {
			heading.tagName = 'h3';
			const slug = heading.parentNode.getAttribute('id');
			if (slug) headings.push({ depth: 3, slug, text: text(heading).replace(/^\./, '') });
		} else {
			heading.tagName = 'h4';
		}
	}

	return { html: main.innerHTML, headings, summary };
}

export function describe(entry) {
	return text(parseMain(entry).querySelector(':scope > p.description')).split(/(?<=\.)\s/)[0] ?? '';
}

// The doclet emits <main> after </body>, which trips the parser on some pages, so parse the <main> block alone.
function parseMain(entry) {
	const raw = fs.readFileSync(entry.file, 'utf8');
	const start = raw.indexOf('<main class="classDoc">');
	const end = raw.lastIndexOf('</main>');
	const main = start >= 0 && end > start ? parse(raw.slice(start, end + '</main>'.length)).querySelector('main') : null;
	if (!main?.querySelector('.classTitle')) throw new Error(`[api] Could not read class body from ${entry.file}`);
	return main;
}
