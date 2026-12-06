package io.github.mango_clark.emirecipeforest.compat;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.mango_clark.emirecipeforest.platform.Services;

/** Minecraft 1.20.1 mappings used by the EMI bytecode contracts and Mixin selectors. */
public final class MinecraftNames {
    public static final String INTERMEDIARY_CHILDREN = "method_25396";
    public static final String INTERMEDIARY_INIT = "method_25426";
    public static final String INTERMEDIARY_KEY_PRESSED = "method_25404";
    public static final String INTERMEDIARY_KEY_RELEASED = "method_16803";
    public static final String INTERMEDIARY_MOUSE_CLICKED = "method_25402";
    public static final String INTERMEDIARY_ON_CLOSE = "method_25419";
    public static final String INTERMEDIARY_RENDER = "method_25394";

    private static final Pattern CLASS_DESCRIPTOR = Pattern.compile("L([^;]+);");
    private static final Map<String, String> INTERMEDIARY_TYPES = Map.of(
            "com/mojang/blaze3d/platform/InputConstants$Key", "net/minecraft/class_3675$class_306",
            "net/minecraft/client/gui/GuiGraphics", "net/minecraft/class_332",
            "net/minecraft/client/gui/components/Button", "net/minecraft/class_4185",
            "net/minecraft/client/gui/components/Button$OnPress", "net/minecraft/class_4185$class_4241",
            "net/minecraft/client/gui/components/EditBox", "net/minecraft/class_342",
            "net/minecraft/client/gui/screens/Screen", "net/minecraft/class_437",
            "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen", "net/minecraft/class_465",
            "net/minecraft/network/chat/Component", "net/minecraft/class_2561",
            "net/minecraft/resources/ResourceLocation", "net/minecraft/class_2960");

    private MinecraftNames() {
    }

    static String runtimeMethod(String named, String intermediary) {
        return RuntimeNamespace.INTERMEDIARY ? intermediary : named;
    }

    static String runtimeDescriptor(String descriptor) {
        if (!RuntimeNamespace.INTERMEDIARY) {
            return descriptor;
        }
        // Do not resolve class literals during Mixin onLoad: those classes may themselves be mixin targets.
        return CLASS_DESCRIPTOR.matcher(descriptor).replaceAll(match -> {
            String type = match.group(1);
            return Matcher.quoteReplacement("L" + INTERMEDIARY_TYPES.getOrDefault(type, type) + ";");
        });
    }

    private static final class RuntimeNamespace {
        private static final boolean INTERMEDIARY = Services.PLATFORM.usesIntermediaryNames();
    }
}
