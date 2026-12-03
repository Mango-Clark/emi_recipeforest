package io.github.mango_clark.emirecipeforest.compat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class EmiCompatibilityTest {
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
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.13+1.21.1"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.24+1.21.1"));
        assertTrue(EmiCompatibility.isSupportedVersion("1.1.13+1.21.1+fabric"));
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
