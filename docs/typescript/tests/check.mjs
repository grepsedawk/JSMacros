// SPDX-License-Identifier: MIT

import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const tests = dirname(fileURLToPath(import.meta.url));
const packageRoot = resolve(tests, "..");
const argument = process.argv[2];
assert(argument, "Usage: npm test -- <generated TypeScript bundle directory>");
const bundle = resolve(packageRoot, argument);
const index = join(bundle, "index.d.ts");
assert(existsSync(index), `Generate the declaration bundle first: ${index}`);
const compilers = [["TypeScript 7", "typescript"], ["TypeScript 6", "typescript6"]]
    .map(([label, name]) => [label, join(packageRoot, "node_modules", name, "bin/tsc")]);
const temporary = mkdtempSync(join(tmpdir(), "jsmacros-types-"));

function check(compiler, name, config, fixture, compilerOptions = {}) {
    const project = join(temporary, `${name}.json`);
    writeFileSync(project, JSON.stringify({
        extends: join(tests, config),
        compilerOptions,
        files: [index, join(tests, fixture)]
    }));
    const result = spawnSync(process.execPath, [compiler, "--project", project, "--pretty", "false"], {
        cwd: packageRoot,
        encoding: "utf8",
        maxBuffer: 16 * 1024 * 1024
    });
    assert.ifError(result.error);
    assert.equal(result.status, 0, `${name} failed:\n${result.stdout}${result.stderr}`);
    console.log(`${name} passed`);
}

function assertGlobalScript(script) {
    assert(!/\brequire\s*\(|\bexports\s*[.[]|\bimport\s|\bexport\s/.test(script), "Global macros must not emit module wrappers");
}

function documentedConfigs(markdown) {
    return [...markdown.matchAll(/```json\r?\n([\s\S]*?)```/g)].map(match => match[1]);
}

assert.deepEqual(documentedConfigs('```json\n{}\n```'), ['{}\n']);
assert.deepEqual(documentedConfigs('```json\r\n{}\r\n```'), ['{}\r\n']);

function checkDocumentedConfigs(compiler, name, document) {
    const blocks = documentedConfigs(readFileSync(document, "utf8"));
    assert(blocks.length > 0, `${name} has no JSON project config`);
    const { jsmacros: { profile } } = JSON.parse(readFileSync(join(bundle, "package.json"), "utf8"));
    blocks.forEach((block, index) => {
        const config = block.replace("jsmacros-types/26.4", `jsmacros-types/${profile}`);
        const npm = JSON.parse(config).compilerOptions.types.length > 0;
        const project = mkdtempSync(join(temporary, `${name}-${index}-`));
        const scripts = npm ? project : join(project, "scripts");
        mkdirSync(scripts, { recursive: true });
        cpSync(bundle, join(project, npm ? `node_modules/jsmacros-types/${profile}` : "types"), { recursive: true });
        writeFileSync(join(project, "tsconfig.json"), config);
        writeFileSync(join(scripts, "hello.ts"), 'const greeting: string = "hello";\nChat.log(greeting);\nif (event !== null) Chat.log(event.getEventName());\n');
        if (!npm) writeFileSync(join(scripts, "greet.js"), 'Chat.log(Player.getPlayer() === null ? "menu" : "world");\n');
        const result = spawnSync(process.execPath, [compiler, "--noEmit", "false", "--outDir", "build", "--pretty", "false"], {
            cwd: project,
            encoding: "utf8",
            maxBuffer: 16 * 1024 * 1024
        });
        assert.ifError(result.error);
        assert.equal(result.status, 0, `${name} config ${index} failed:\n${result.stdout}${result.stderr}`);
        const script = readFileSync(join(project, "build/hello.js"), "utf8");
        assert(script.includes("Chat.log(greeting)"), `${name} config ${index} must emit the script body`);
        assertGlobalScript(script);
        if (!npm) assert(existsSync(join(project, "build/greet.js")), `${name} config ${index} must emit JavaScript scripts`);
    });
    console.log(`${name} project config passed`);
}

try {
    for (const [label, compiler] of compilers) {
        console.log(label);
        check(compiler, "typescript", "tsconfig.json", "api.ts");
        check(compiler, "javascript", "tsconfig.js.json", "autocomplete.js");
        const output = mkdtempSync(join(temporary, "emitted-"));
        check(compiler, "emit", "tsconfig.json", "api.ts", { noEmit: false, rootDir: tests, outDir: output });
        const script = readFileSync(join(output, "api.js"), "utf8");
        assert(script.includes("JavaWrapper.methodToJava"), "TypeScript must emit the macro body");
        assertGlobalScript(script);
        console.log("Global macro output passed");
        checkDocumentedConfigs(compiler, "README", join(packageRoot, "README.md"));
        checkDocumentedConfigs(compiler, "editor-setup", resolve(packageRoot, "../../website/src/content/docs/languages/editor-setup.mdx"));
    }
} finally {
    rmSync(temporary, { recursive: true, force: true });
}
