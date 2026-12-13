// SPDX-License-Identifier: MIT

/** @type {EventContainer} */
const currentContext = context;
// @ts-expect-error Inline scripts have no file.
file.getName();
if (file !== null) Chat.log(file.getName());
// @ts-expect-error A script started without an event has a null event.
event.getEventName();
JsMacros.assertEvent(event, "Key");
Chat.log(event.key);
Client.waitTick(1);

JsMacros.on("RecvMessage", JavaWrapper.methodToJava((received, listenerContext) => {
    /** @type {TextHelper | null} */
    const text = received.text;
    if (text !== null) Chat.log(text.getString());
    listenerContext.releaseLock();
    // @ts-expect-error Event callback autocomplete must not degrade to any.
    received.notAnEventProperty;
}));

const localPlayer = Player.getPlayer();
// @ts-expect-error Player is null outside a world.
localPlayer.getX();
if (localPlayer !== null) {
    /** @type {number} */
    const x = localPlayer.getX();
    Chat.log(x);
    // @ts-expect-error Player helper autocomplete rejects missing methods.
    localPlayer.notAPlayerMethod();
}

/** @type {JavaArray<number>} */
const javaNumbers = Java.to([1, 2, 3], "int[]");
/** @type {number[]} */
const numbers = Java.from(javaNumbers);
// @ts-expect-error Typed array conversions reject the wrong element type in JS too.
Java.to(["wrong"], "int[]");

const words = Packages.java.util.List.of("one", "two");
words.forEach(word => {
    /** @type {string} */
    const text = word;
    // @ts-expect-error Java Consumers infer the element type in JS.
    word.toFixed();
});
const counts = Packages.java.util.Map.of("one", 1);
counts.forEach((key, value) => {
    /** @type {string} */
    const label = key;
    /** @type {number} */
    const count = value;
    // @ts-expect-error Java Maps pass the key before the value.
    key.toFixed();
});
// @ts-expect-error Actual MethodWrapper parameters still require conversion in JS.
JsMacros.on("Tick", () => {});
// @ts-expect-error Threads would call a plain function off the script thread.
new (Java.type("java.lang.Thread"))(() => {});

World.getWorldScanner().withStateFilter("isAir").is(false).build();
// @ts-expect-error Filter autocomplete rejects missing helper methods.
World.getWorldScanner().withStateFilter("notAFilterMethod");
