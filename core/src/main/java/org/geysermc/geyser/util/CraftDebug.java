/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.util;

import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.geysermc.geyser.GeyserImpl;

import java.util.Arrays;
import java.util.stream.Collectors;

public final class CraftDebug {

    private CraftDebug() {
    }

    public static void log(String message) {
        GeyserImpl.getInstance().getLogger().info("[craftdebug] " + message);
    }

    public static String actions(ItemStackRequest request) {
        return Arrays.stream(request.getActions())
            .map(ItemStackRequestAction::toString)
            .collect(Collectors.joining(" | "));
    }

    public static String caller() {
        StackTraceElement[] trace = new Throwable().getStackTrace();
        StringBuilder builder = new StringBuilder();
        for (int i = 2; i < Math.min(trace.length, 5); i++) {
            if (!builder.isEmpty()) {
                builder.append(" <- ");
            }
            builder.append(trace[i].getClassName().substring(trace[i].getClassName().lastIndexOf('.') + 1))
                .append('.').append(trace[i].getMethodName()).append(':').append(trace[i].getLineNumber());
        }
        return builder.toString();
    }
}
