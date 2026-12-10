/*
MIT License

Copyright (c) 2026 JsMacros contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
*/

const System = Java.type('java.lang.System');
const Thread = Java.type('java.lang.Thread');
const RenderSystem = Java.type('com.mojang.blaze3d.systems.RenderSystem');
const profile = Java.type('xyz.wagyourtail.jsmacros.client.JsMacrosClient').clientCore.profile;
const results = [];
const draw = Hud.createDraw2D();
const helper = component => Chat.createTextHelperFromJSON(JSON.stringify(typeof component === 'string' ? {text: component} : component));
const check = (name, component, operation, reject = false) => {
    const result = {name, component: typeof component === 'string' ? {text: component} : component,
        thread: String(Thread.currentThread().getName()),
        renderThread: RenderSystem.isOnRenderThread(), joined: profile.checkJoinedThreadStack()};
    const start = System.nanoTime();
    try {
        result.actual = operation();
        if (reject) result.pass = false;
    } catch (error) {
        result.pass = Boolean(reject) && String(error).includes(reject === true ? 'IllegalThreadStateException' : reject);
        result.error = String(error);
        if (error.stack) result.stack = String(error.stack);
    }
    result.milliseconds = Number(System.nanoTime() - start) / 1000000;
    results.push(result);
};
if (!Java.type('java.nio.file.Files').exists(Java.type('java.nio.file.Path').of('.jsmacros-smoke-client.json'))) {
    throw new Error('Run only in an isolated smoke client; this test freezes the game for 3 seconds');
}
const minecraft = Java.type('net.minecraft.client.Minecraft').getInstance();
const Mc = Java.type('xyz.wagyourtail.jsmacros.client.util.Mc');
// Placeholder fonts measure differently until the initial resource load replaces them.
let loadingOverlaySeen = false;
const loading = () => {
    try {
        const overlay = Mc.overlay(minecraft);
        loadingOverlaySeen ||= overlay !== null;
        return !loadingOverlaySeen || overlay !== null;
    } catch (error) {
        // ProfileLoad can start this script before the client creates its GUI.
        return true;
    }
};
const loadDeadline = Date.now() + 120000;
while (loading()) {
    if (Date.now() > loadDeadline) throw new Error('Initial resource loading did not finish within 120 seconds');
    Time.sleep(50);
}
if (RenderSystem.isOnRenderThread() || profile.checkJoinedThreadStack()) {
    throw new Error('Run once in a fresh vanilla-font client as an unjoined ProfileLoad worker');
}
// These runes are bitmap glyphs in vanilla nonlatin_european.png, unused by the English title screen.
check('worker.addText.string.cold', 'ᚠ', () => draw.addText('ᚠ', 0, 0, 0xffffff, false).getWidth());
check('worker.addText.helper.cold', 'ᚢ', () => draw.addText(helper('ᚢ'), 0, 0, 0xffffff, false).getWidth());
const first = draw.addText('', 0, 0, 0xffffff, false);
check('worker.setText.string.cold', 'ᚣ', () => first.setText('ᚣ').getWidth());
const second = draw.addText('', 0, 0, 0xffffff, false);
check('worker.setText.helper.cold', 'ᚤ', () => second.setText(helper('ᚤ')).getWidth());
check('worker.builder.string.cold', 'ᚥ', () => draw.textBuilder('ᚥ').getWidth());
check('worker.builder.helper.cold', 'ᚦ', () => draw.textBuilder(helper('ᚦ')).getWidth());
check('worker.addText.bold.cold', {text: 'ᚨ', bold: true}, () => draw.addText(helper({text: 'ᚨ', bold: true}), 0, 0, 0xffffff, false).getWidth());
check('worker.builder.bold.build', {text: 'ᚩ', bold: true}, () => draw.textBuilder(helper({text: 'ᚩ', bold: true})).build().getWidth());
check('worker.queuedCallback.cold', 'ᚪ', () => {
    let callbackRan = false;
    Client.runOnMainThread(JavaWrapper.methodToJava(() => {
        callbackRan = true;
    }), false, 5000);
    const width = draw.addText('ᚪ', 0, 0, 0xffffff, false).getWidth();
    if (!callbackRan) throw new Error('Queued same-context callback did not run during the measurement');
    return width;
});
let callbackDone = false;
JsMacros.runScript('js', '', JavaWrapper.methodToJava(() => {
    check('callback.runScript.cold', 'ᚮ', () => draw.addText('ᚮ', 0, 0, 0xffffff, false).getWidth());
    callbackDone = true;
}));
for (let attempt = 0; !callbackDone && attempt < 1000; attempt++) Time.sleep(5);
if (!callbackDone) results.push({name: 'callback.runScript.done', pass: false});
const deliver = (eventName, flag) => `
    Client.runOnMainThread(JavaWrapper.methodToJava(() => JsMacros.createCustomEvent('${eventName}').trigger()), true, 5000);
    GlobalVars.putBoolean('${flag}', true);
`;
const awaitDelivery = (name, flag) => {
    for (let attempt = 0; !GlobalVars.getBoolean(flag) && attempt < 600; attempt++) Time.sleep(5);
    results.push({name, pass: GlobalVars.getBoolean(flag) === true});
};
const waitCallbackCheck = (name, glyph, eventName, inFilter) => {
    JsMacros.createCustomEvent(eventName).registerEvent();
    GlobalVars.putBoolean(eventName + 'Delivered', false);
    GlobalVars.putBoolean(eventName + 'Later', false);
    check(name, glyph, () => {
        let inner = null;
        const measure = JavaWrapper.methodToJava(() => {
            try {
                return draw.addText(glyph, 0, 0, 0xffffff, false).getWidth() >= 0;
            } catch (error) {
                inner = String(error);
                throw error;
            }
        });
        const startDelivery = JavaWrapper.methodToJava(() => JsMacros.runScript('js', deliver(eventName, eventName + 'Delivered')));
        try {
            JsMacros.waitForEvent(eventName, inFilter ? measure : null, inFilter ? startDelivery : measure);
        } catch (error) {
            throw new Error((inner || 'no measurement error') + ' / ' + error);
        }
        return 'waitForEvent returned';
    }, 'Cannot wait on the Minecraft thread in a waitForEvent filter or runBeforeWaiting callback');
    if (inFilter) awaitDelivery(name + '.delivery', eventName + 'Delivered');
    JsMacros.runScript('js', deliver(eventName, eventName + 'Later'));
    awaitDelivery(name + '.laterDelivery', eventName + 'Later');
};
waitCallbackCheck('waitForEvent.filter.cold', 'ᚯ', 'Issue9Filter', true);
waitCallbackCheck('waitForEvent.beforeWaiting.cold', 'ᚰ', 'Issue9Before', false);
GlobalVars.putBoolean('issue9Busy', false);
GlobalVars.putBoolean('issue9Measuring', false);
GlobalVars.putBoolean('issue9Measured', false);
JsMacros.runScript('js', `
    Client.runOnMainThread(JavaWrapper.methodToJava(() => {
        GlobalVars.putBoolean('issue9Busy', true);
        const end = Date.now() + 3000;
        while (Date.now() < end) {}
    }), false, 10000);
    Time.sleep(4000);
`);
for (let attempt = 0; !GlobalVars.getBoolean('issue9Busy') && attempt < 1000; attempt++) Time.sleep(5);
const blocked = JsMacros.runScript('js', `
    const draw = Hud.createDraw2D();
    GlobalVars.putBoolean('issue9Measuring', true);
    draw.addText('\\u16ab', 0, 0, 0xffffff, false);
    GlobalVars.putBoolean('issue9Measured', true);
`);
for (let attempt = 0; !GlobalVars.getBoolean('issue9Measuring') && attempt < 1000; attempt++) Time.sleep(5);
Time.sleep(100);
const blockedThread = blocked.getCtx().getMainThread();
const cancelStart = System.nanoTime();
blocked.getCtx().closeContext();
while (blockedThread.isAlive() && Number(System.nanoTime() - cancelStart) < 3000000000) Time.sleep(5);
const cancelMilliseconds = Number(System.nanoTime() - cancelStart) / 1000000;
results.push({name: 'worker.cancel.whileWaiting', busy: GlobalVars.getBoolean('issue9Busy'),
    measuring: GlobalVars.getBoolean('issue9Measuring'), measured: GlobalVars.getBoolean('issue9Measured'),
    alive: blockedThread.isAlive(), milliseconds: cancelMilliseconds,
    pass: GlobalVars.getBoolean('issue9Measuring') && !GlobalVars.getBoolean('issue9Measured')
        && !blockedThread.isAlive() && cancelMilliseconds < 1000});
GlobalVars.putBoolean('issue9NestedReady', false);
JsMacros.runScript('js', `
    GlobalVars.putObject('issue9Nested', JavaWrapper.methodToJava(() =>
        Hud.createDraw2D().addText('\\u16ad', 0, 0, 0xffffff, false).getWidth()));
    GlobalVars.putBoolean('issue9NestedReady', true);
    Time.sleep(3000);
`);
for (let attempt = 0; !GlobalVars.getBoolean('issue9NestedReady') && attempt < 1000; attempt++) Time.sleep(5);
check('nested.addText.cold', 'ᚭ', () => GlobalVars.getObject('issue9Nested').get(),
    'Cannot wait on the Minecraft thread from a callback nested in another script');
GlobalVars.putBoolean('issue9ForeignReady', false);
JsMacros.createCustomEvent('Issue9ForeignWait').registerEvent();
JsMacros.runScript('js', `
    GlobalVars.putObject('issue9Foreign', JavaWrapper.methodToJava(() => {}));
    GlobalVars.putObject('issue9ForeignWait', JavaWrapper.methodToJava(() => {
        JsMacros.waitForEvent('Issue9ForeignWait', false, null, JavaWrapper.methodToJava(() =>
            JsMacros.runScript('js', "JsMacros.createCustomEvent('Issue9ForeignWait').trigger()")));
    }));
    GlobalVars.putBoolean('issue9ForeignReady', true);
    Time.sleep(10000);
`);
for (let attempt = 0; !GlobalVars.getBoolean('issue9ForeignReady') && attempt < 1000; attempt++) Time.sleep(5);
const joinedEvent = JsMacros.createCustomEvent('Issue9Joined');
joinedEvent.joinable = true;
joinedEvent.registerEvent();
const setup = JsMacros.runScript('js', `
    const System = Java.type('java.lang.System');
    const Thread = Java.type('java.lang.Thread');
    const RenderSystem = Java.type('com.mojang.blaze3d.systems.RenderSystem');
    const profile = Java.type('xyz.wagyourtail.jsmacros.client.JsMacrosClient').clientCore.profile;
    const results = [], draw = Hud.createDraw2D(), check = ${check.toString()};
    const listener = JsMacros.on('ANYTHING', true, JavaWrapper.methodToJava((event, outerLock) => {
        if (String(event.getEventName()) !== 'Custom' || String(event.eventName) !== 'Issue9Joined') return;
        check('joined.addText.warm', '\\u16a0', () => draw.addText('\\u16a0', 0, 0, 0xffffff, false).getWidth(), true);
        check('joined.addText.cold', '\\u16a7', () => draw.addText('\\u16a7', 0, 0, 0xffffff, false).getWidth(), true);
        check('joined.builder.build', '\\u16ac', () => draw.textBuilder('\\u16ac').build().getWidth(), true);
        GlobalVars.getObject('issue9Foreign').run();
        check('joined.afterForeign.cold', '\\u16b1', () => draw.addText('\\u16b1', 0, 0, 0xffffff, false).getWidth(), true);
        GlobalVars.getObject('issue9ForeignWait').run();
        const locked = outerLock.isLocked(), joined = profile.checkJoinedThreadStack();
        results.push({name: 'joined.foreignWait.mark', locked, joined, pass: locked && joined});
        check('joined.afterForeignWait.cold', '\\u16b2', () => {
            if (!joined) throw new Error('Foreign wait cleanup removed the outer join mark');
            return draw.addText('\\u16b2', 0, 0, 0xffffff, false).getWidth();
        }, true);
        outerLock.releaseLock();
        check('released.addText.cold', '\\u16b3', () => {
            if (profile.checkJoinedThreadStack()) throw new Error('Explicit release retained its join mark');
            return draw.addText('\\u16b3', 0, 0, 0xffffff, false).getWidth();
        });
        event.putString('results', JSON.stringify(results));
        JsMacros.off(listener);
    }));
`);
for (let attempt = 0; setup.isLocked() && attempt < 100; attempt++) Client.waitTick();
if (setup.isLocked()) throw new Error('Joined listener setup did not complete');
Client.runOnMainThread(JavaWrapper.methodToJava(() => {
    draw.addText('ᚠ', 0, 0, 0xffffff, false);
    joinedEvent.trigger();
}), true, 5000);
for (let attempt = 0; joinedEvent.getString('results') === null && attempt < 1000; attempt++) Time.sleep(5);
if (joinedEvent.getString('results') === null) throw new Error('Joined listener did not finish after explicit release');
results.push(...JSON.parse(joinedEvent.getString('results')));
if (!results.filter(result => result.name.startsWith('joined.')).every(result => result.joined)) {
    throw new Error('Joined callback was not joined');
}
const font = Java.type('net.minecraft.client.Minecraft').getInstance().font;
Client.runOnMainThread(JavaWrapper.methodToJava(() => {
    for (const result of results) {
        if (!result.component) continue;
        result.oracleThread = String(Thread.currentThread().getName());
        result.expected = font.width(helper(result.component).getRaw());
        result.unstyled = font.width(helper(result.component.text).getRaw());
        if (result.pass === undefined) result.pass = result.actual === result.expected;
    }
}), true, 5000);
for (const result of results) System.out.println('ISSUE9 ' + JSON.stringify(result));
FS.open('issue9-results.json').write(JSON.stringify({minecraft: Client.mcVersion(), results}, null, 2));
System.out.println('ISSUE9 COMPLETE ' + JSON.stringify({cases: results.length,
    failures: results.filter(result => !result.pass).length}));
