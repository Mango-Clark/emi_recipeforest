package io.github.mango_clark.emirecipeforest.compat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class EmiCompatibilityTest {
    @Test
    void recipeButtonFieldSelectorIncludesBothRuntimeDescriptors() throws Exception {
        ClassNode mixin = new ClassNode();
        try (InputStream bytes = getClass().getResourceAsStream(
                "/io/github/mango_clark/emirecipeforest/mixin/RecipeButtonWidgetMixin.class")) {
            new ClassReader(bytes).accept(mixin, ClassReader.SKIP_CODE);
        }
        var injector = mixin.methods.stream()
                .filter(method -> method.visibleAnnotations != null)
                .flatMap(method -> method.visibleAnnotations.stream())
                .filter(annotation -> annotation.desc.endsWith("/ModifyExpressionValue;"))
                .findFirst().orElseThrow();
        List<?> selectors = (List<?>) injector.values.get(injector.values.indexOf("at") + 1);
        Set<?> targets = selectors.stream()
                .map(AnnotationNode.class::cast)
                .map(selector -> selector.values.get(selector.values.indexOf("target") + 1))
                .collect(Collectors.toSet());

        assertEquals(Set.of(
                "Ldev/emi/emi/EmiRenderHelper;BUTTONS:Lnet/minecraft/resources/ResourceLocation;",
                "Ldev/emi/emi/EmiRenderHelper;BUTTONS:Lnet/minecraft/class_2960;"), targets);
    }

    @Test
    void validatesFavoriteComparisonBeforeApplyingItsMixin() {
        String owner = "dev.emi.emi.runtime.EmiFavorite";
        ClassNode target = new ClassNode();
        target.name = owner.replace('.', '/');
        target.methods.add(new MethodNode(Opcodes.ACC_PUBLIC,
                "strictEquals", "(Ldev/emi/emi/api/stack/EmiIngredient;)Z", null, null));

        assertDoesNotThrow(() -> EmiCompatibility.validateTarget(owner, target, "1.1.24+1.21.1"));

        target.methods.clear();
        var failure = assertThrows(IllegalStateException.class,
                () -> EmiCompatibility.validateTarget(owner, target, "1.1.24+1.21.1"));
        assertTrue(failure.getMessage().contains("strictEquals"));
    }

    @Test
    void acceptsSupportedBounds() {
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.23+1.21.1"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.23+1.21.1+fabric"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1+neoforge"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1+fabric+build.1"));
    }

    @Test
    void rejectsVersionsOutsideSupportedPatches() {
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.12+1.21.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.25+1.21.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.12+1.21.1+fabric"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.25+1.21.1+neoforge"));
    }

    @Test
    void rejectsOtherMinecraftVersionsAndMalformedValues() {
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.20.1+fabric"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1+"));
        assertFalse(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1++fabric"));
        assertFalse(EmiCompatibility.isSupportedVersion("not-a-version"));
        assertFalse(EmiCompatibility.isSupportedVersion(null));
    }
}
