package io.github.mango_clark.emirecipeforest.compat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class EmiCompatibilityTest {
    @Test
    void recipeButtonOverridesTheDrawArgumentAndKeepsTheTextureReadAvailable() throws Exception {
        ClassNode mixin = new ClassNode();
        try (InputStream bytes = getClass().getResourceAsStream(
                "/io/github/mango_clark/emirecipeforest/mixin/RecipeButtonWidgetMixin.class")) {
            new ClassReader(bytes).accept(mixin, ClassReader.SKIP_CODE);
        }
        var injections = mixin.methods.stream()
                .filter(method -> method.visibleAnnotations != null)
                .flatMap(method -> method.visibleAnnotations.stream())
                .filter(annotation -> annotation.desc.endsWith("/ModifyArg;") || annotation.desc.endsWith("/Redirect;"))
                .toList();
        assertEquals(1, injections.size());
        AnnotationNode injection = injections.get(0);
        assertTrue(injection.desc.endsWith("/ModifyArg;"));
        assertEquals(0, annotationValue(injection, "index"));
        AnnotationNode at = (AnnotationNode) annotationValue(injection, "at");
        AnnotationNode descriptor = (AnnotationNode) annotationValue(at, "desc");
        assertEquals("drawTexture", annotationValue(descriptor, "value"));
    }

    private static Object annotationValue(AnnotationNode annotation, String key) {
        return annotation.values.get(annotation.values.indexOf(key) + 1);
    }

    @Test
    void validatesFavoriteComparisonBeforeApplyingItsMixin() {
        String owner = "dev.emi.emi.runtime.EmiFavorite";
        ClassNode target = new ClassNode();
        target.name = owner.replace('.', '/');
        target.methods.add(new MethodNode(Opcodes.ACC_PUBLIC,
                "strictEquals", "(Ldev/emi/emi/api/stack/EmiIngredient;)Z", null, null));

        assertDoesNotThrow(() -> EmiCompatibility.validateTarget(owner, target, "1.1.24+1.20.1"));

        target.methods.clear();
        var failure = assertThrows(IllegalStateException.class,
                () -> EmiCompatibility.validateTarget(owner, target, "1.1.24+1.20.1"));
        assertTrue(failure.getMessage().contains("strictEquals"));
    }

    @Test
    void normalizesForgeResourceNamesWithoutChangingOtherMethods() {
        ClassNode node = new ClassNode();
        node.methods.add(new MethodNode(Opcodes.ACC_PROTECTED, "m_7856_", "()V", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_7933_", "(III)Z", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_7920_", "(III)Z", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_6375_", "(DDI)Z", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_7379_", "()V", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_6702_", "()Ljava/util/List;", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_88315_",
                "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_7856_", "(I)V", null, null));
        MinecraftNames.normalizeForgeResourceMethods(node);
        assertEquals(List.of("init", "keyPressed", "keyReleased", "mouseClicked", "onClose", "children", "render", "m_7856_"),
                node.methods.stream().map(method -> method.name).toList());
    }

    @Test
    void normalizingMixinTargetDoesNotChangeTheOriginal() {
        ClassNode target = new ClassNode();
        target.version = Opcodes.V17;
        target.name = "example/Target";
        target.superName = "java/lang/Object";
        target.methods.add(new MethodNode(Opcodes.ACC_PROTECTED, "m_7856_", "()V", null, null));
        ClassNode copy = MinecraftNames.normalizedCopy(target);
        assertEquals("init", copy.methods.get(0).name);
        assertEquals("m_7856_", target.methods.get(0).name);
    }

    @Test
    void normalizesActualForgeEmiResourceMethods() throws Exception {
        try (var jar = new java.util.jar.JarFile(System.getProperty("recipeforest.forgeEmiJar"))) {
            for (var contract : List.of(
                    List.of("dev/emi/emi/screen/ConfigScreen", "m_7856_", "init", "()V"),
                    List.of("dev/emi/emi/screen/ConfigScreen", "m_6375_", "mouseClicked", "(DDI)Z"),
                    List.of("dev/emi/emi/screen/ConfigScreen", "m_7933_", "keyPressed", "(III)Z"),
                    List.of("dev/emi/emi/screen/ConfigScreen", "m_7920_", "keyReleased", "(III)Z"),
                    List.of("dev/emi/emi/screen/RecipeScreen", "m_7379_", "onClose", "()V"),
                    List.of("dev/emi/emi/screen/widget/config/ListWidget", "m_6702_", "children", "()Ljava/util/List;"),
                    List.of("dev/emi/emi/widget/RecipeButtonWidget", "m_88315_", "render",
                            "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))) {
                ClassNode node = new ClassNode();
                try (var bytes = jar.getInputStream(jar.getJarEntry(contract.get(0) + ".class"))) {
                    new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
                assertTrue(node.methods.stream().anyMatch(method -> method.name.equals(contract.get(1))
                        && method.desc.equals(contract.get(3))), contract.toString());
                MinecraftNames.normalizeForgeResourceMethods(node);
                assertTrue(node.methods.stream().anyMatch(method -> method.name.equals(contract.get(2))
                        && method.desc.equals(contract.get(3))), contract.toString());
            }
        }
    }

    @Test
    void normalizedForgeMethodsRetainRequiredCallSites() throws Exception {
        try (var jar = new java.util.jar.JarFile(System.getProperty("recipeforest.forgeEmiJar"))) {
            ClassNode config = new ClassNode();
            try (var bytes = jar.getInputStream(jar.getJarEntry("dev/emi/emi/screen/ConfigScreen.class"))) {
                new ClassReader(bytes).accept(config, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            MinecraftNames.normalizeForgeResourceMethods(config);
            MethodNode init = config.methods.stream().filter(m -> m.name.equals("init") && m.desc.equals("()V"))
                    .findFirst().orElseThrow();
            long jumps = 0;
            long buttons = 0;
            for (var instruction : init.instructions) {
                if (instruction instanceof org.objectweb.asm.tree.MethodInsnNode call) {
                    if (call.owner.equals(config.name) && call.name.equals("addJumpButtons")
                            && call.desc.equals("()V") && call.getOpcode() == Opcodes.INVOKEVIRTUAL) jumps++;
                    if (call.owner.equals("dev/emi/emi/EmiPort") && call.name.equals("newButton")
                            && call.desc.equals("(IIIILnet/minecraft/network/chat/Component;"
                                    + "Lnet/minecraft/client/gui/components/Button$OnPress;)"
                                    + "Lnet/minecraft/client/gui/components/Button;")
                            && call.getOpcode() == Opcodes.INVOKESTATIC) buttons++;
                }
            }
            assertEquals(1, jumps);
            assertEquals(3, buttons);
        }
    }

    @Test
    void acceptsSupportedBounds() {
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.23+1.20.1"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.23+1.20.1+fabric"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1+forge"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1+fabric+build.1"));
    }

    @Test
    void rejectsVersionsOutsideSupportedPatches() {
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.12+1.20.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.25+1.20.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.12+1.20.1+fabric"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.25+1.20.1+forge"));
    }

    @Test
    void rejectsOtherMinecraftVersionsAndMalformedValues() {
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1+fabric"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1+"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1++fabric"));
        assertFalse(EmiCompatibility.isSupportedVersion("not-a-version"));
        assertFalse(EmiCompatibility.isSupportedVersion(null));
    }
}
