// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import xyz.wagyourtail.jsmacros.client.JsMacrosClient;
import xyz.wagyourtail.jsmacros.core.language.BaseScriptContext;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class ClientTextWidth {
    private static final long JOIN_CHECK_MILLIS = 10;

    private ClientTextWidth() {
    }

    // An uncached glyph may upload its texture, so only the client thread may measure.
    public static int measure(Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            return mc.font.width(text);
        }
        rejectIfJoined();
        if (JsMacrosClient.clientCore.profile.eventWaitCallbackThreads.contains(Thread.currentThread())) {
            throw new IllegalThreadStateException("Cannot wait on the Minecraft thread in a waitForEvent filter or runBeforeWaiting callback");
        }
        BaseScriptContext<?> ctx = activeContext();
        CompletableFuture<Integer> width = mc.submit(() -> mc.font.width(text));
        int[] result = new int[1];
        try {
            if (ctx == null) {
                result[0] = await(width);
            } else {
                ctx.wrapSleep(() -> result[0] = await(width));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while measuring text on the Minecraft thread", e);
        } finally {
            width.cancel(false);
        }
        return result[0];
    }

    private static int await(CompletableFuture<Integer> width) throws InterruptedException {
        while (true) {
            try {
                return width.get(JOIN_CHECK_MILLIS, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                // The listener thread can start before the main thread records the join.
                rejectIfJoined();
            } catch (ExecutionException e) {
                throw new RuntimeException(e.getCause());
            }
        }
    }

    private static void rejectIfJoined() {
        if (JsMacrosClient.clientCore.profile.checkJoinedThreadStack()) {
            throw new IllegalThreadStateException("Attempted to wait on a thread that is currently joined to main!");
        }
    }

    private static BaseScriptContext<?> activeContext() {
        Thread thread = Thread.currentThread();
        BaseScriptContext<?> active = null;
        for (BaseScriptContext<?> ctx : JsMacrosClient.clientCore.getContexts()) {
            if (ctx.isActiveThread(thread)) {
                if (active != null) {
                    // Nested contexts cannot release their turns in a known order.
                    throw new IllegalThreadStateException("Cannot wait on the Minecraft thread from a callback nested in another script");
                }
                active = ctx;
            }
        }
        return active;
    }
}
