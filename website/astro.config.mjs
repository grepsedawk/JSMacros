import { defineConfig } from 'astro/config';
import sitemap from '@astrojs/sitemap';
import starlight from '@astrojs/starlight';
import { isIndexableApiSlug, loadApi } from './src/lib/api.mjs';

const site = 'https://jsmacros.com';
const repo = 'https://github.com/grepsedawk/JSMacros';
const isProduction = process.env.GITHUB_REPOSITORY === 'grepsedawk/JSMacros' && process.env.GITHUB_REF === 'refs/heads/main';

const api = loadApi();
const apiLinks = (kind) =>
	(api?.classes ?? [])
		.filter((entry) => entry.kind === kind)
		.sort((a, b) => a.title.localeCompare(b.title))
		.map((entry) => ({ label: entry.title, link: `/api/${entry.slug}/` }));

const isSitemapUrl = (page) => {
	const { pathname } = new URL(page);
	if (pathname === '/404/' || pathname === '/404.html') return false;
	if (!pathname.startsWith('/api/') || pathname === '/api/') return true;
	const slug = pathname.slice('/api/'.length).replace(/\/$/, '');
	const entry = api?.bySlug.get(slug);
	return entry ? entry.indexable : isIndexableApiSlug(slug);
};

export default defineConfig({
	site,
	integrations: [
		starlight({
			title: 'JsMacros 26+',
			description: 'Script Minecraft with JavaScript, Ruby, Python, or Rust. A maintained fork of JsMacros for current Fabric versions.',
			components: {
				Head: './src/components/Head.astro',
			},
			logo: { src: './src/assets/logo-small.webp', alt: '' },
			favicon: '/favicon.png',
			head: [
				{ tag: 'meta', attrs: { property: 'og:image', content: `${site}/social.png` } },
				{ tag: 'meta', attrs: { property: 'og:image:width', content: '1200' } },
				{ tag: 'meta', attrs: { property: 'og:image:height', content: '630' } },
				{ tag: 'meta', attrs: { property: 'og:image:alt', content: 'JsMacros 26+ logo' } },
				{ tag: 'meta', attrs: { name: 'twitter:image', content: `${site}/social.png` } },
				{ tag: 'meta', attrs: { name: 'twitter:image:alt', content: 'JsMacros 26+ logo' } },
				...(isProduction ? [{
					tag: 'script',
					attrs: {
						type: 'module',
						src: 'https://static.cloudflareinsights.com/beacon.min.js',
						'data-cf-beacon': JSON.stringify({ token: 'aa3a0497841447f6bb255abf675475df' }),
					},
				}] : []),
			],
			social: [
				{ icon: 'github', label: 'GitHub', href: repo },
				{ icon: 'external', label: 'Modrinth', href: 'https://modrinth.com/mod/jsmacros-reloaded' },
			],
			editLink: { baseUrl: `${repo}/edit/main/website/` },
			lastUpdated: true,
			customCss: ['./src/styles/theme.css', './src/styles/api.css'],
			expressiveCode: { themes: ['github-dark-dimmed', 'github-light'] },
			sidebar: [
				{
					label: 'Start here',
					items: [
						{ label: 'Install', slug: 'start/install' },
						{ label: 'Your first script', slug: 'start/first-script' },
						{ label: 'The macro hub', slug: 'start/hub' },
					],
				},
				{
					label: 'Guides',
					items: [
						{ label: 'Events and triggers', slug: 'guides/events' },
						{ label: 'Threads and ticks', slug: 'guides/threads-and-ticks' },
						{ label: 'Services', slug: 'guides/services' },
						{ label: 'Keybinds and input', slug: 'guides/keybinds' },
						{ label: 'Drawing on screen and in world', slug: 'guides/rendering' },
						{ label: 'Files, HTTP and storage', slug: 'guides/files-and-http' },
						{ label: 'Examples', slug: 'guides/examples' },
					],
				},
				{
					label: 'Languages',
					items: [
						{ label: 'JavaScript', slug: 'languages/javascript' },
						{ label: 'Ruby', slug: 'languages/ruby' },
						{ label: 'Python', slug: 'languages/python' },
						{ label: 'Rust', slug: 'languages/rust' },
						{ label: 'Editor setup and typings', slug: 'languages/editor-setup' },
					],
				},
				{
					label: 'Reference',
					items: [
						{ label: 'API overview', link: '/api/' },
						{ label: 'Libraries', collapsed: false, items: apiLinks('library') },
						{ label: 'Events', collapsed: true, items: apiLinks('event') },
						{ label: 'Configuration', slug: 'reference/configuration' },
						{ label: 'Language extensions', slug: 'reference/extensions' },
					],
				},
				{
					label: 'Project',
					items: [
						{ label: 'About this fork', slug: 'project/about' },
						{ label: 'Building from source', slug: 'project/building' },
					],
				},
			],
		}),
		sitemap({ filter: isSitemapUrl }),
	],
});
