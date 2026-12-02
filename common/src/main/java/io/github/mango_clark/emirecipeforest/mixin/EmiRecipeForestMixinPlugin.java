package io.github.mango_clark.emirecipeforest.mixin;

import java.util.List;
import java.util.Set;

import io.github.mango_clark.emirecipeforest.compat.EmiCompatibility;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Performs EMI compatibility validation before RecipeForest mixins apply. */
public final class EmiRecipeForestMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
        EmiCompatibility.validateEarlyOrThrow();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!targetClassName.equals("dev.emi.emi.config.SidebarType")
                && !targetClassName.equals("dev.emi.emi.screen.EmiScreenManager$ScreenSpace")
                && !targetClassName.equals("dev.emi.emi.screen.widget.config.SidebarSubpanelsWidget")
                && !targetClassName.equals("dev.emi.emi.screen.widget.SizedButtonWidget")) {
            EmiCompatibility.validateTargetOrThrow(targetClassName, targetClass);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (targetClassName.equals("dev.emi.emi.config.SidebarType")) {
            addRootsType(targetClass);
        }
    }

    private static void addRootsType(ClassNode target) {
        String owner = target.name;
        String array = "[L" + owner + ";";
        boolean valuesField = target.fields.stream().anyMatch(f -> f.name.equals("$VALUES") && f.desc.equals(array));
        boolean constructor = target.methods.stream().anyMatch(m -> m.name.equals("<init>")
                && m.desc.equals("(Ljava/lang/String;ILjava/lang/String;II)V"));
        MethodNode clinit = target.methods.stream().filter(m -> m.name.equals("<clinit>") && m.desc.equals("()V"))
                .findFirst().orElseThrow(() -> new IllegalStateException("EMI SidebarType has no class initializer"));
        List<AbstractInsnNode> returns = new java.util.ArrayList<>();
        for (AbstractInsnNode insn : clinit.instructions) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                returns.add(insn);
            }
        }
        if (!valuesField || !constructor || returns.size() != 1) {
            throw new IllegalStateException("Unsupported EMI SidebarType enum structure");
        }
        InsnList code = new InsnList();
        code.add(new FieldInsnNode(Opcodes.GETSTATIC, owner, "$VALUES", array));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new InsnNode(Opcodes.ARRAYLENGTH));
        code.add(new InsnNode(Opcodes.ICONST_1));
        code.add(new InsnNode(Opcodes.IADD));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Arrays", "copyOf",
                "([Ljava/lang/Object;I)[Ljava/lang/Object;", false));
        code.add(new TypeInsnNode(Opcodes.CHECKCAST, array));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new InsnNode(Opcodes.ARRAYLENGTH));
        code.add(new InsnNode(Opcodes.ICONST_1));
        code.add(new InsnNode(Opcodes.ISUB));
        code.add(new TypeInsnNode(Opcodes.NEW, owner));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new LdcInsnNode("RECIPEFOREST_ROOTS"));
        code.add(new FieldInsnNode(Opcodes.GETSTATIC, owner, "$VALUES", array));
        code.add(new InsnNode(Opcodes.ARRAYLENGTH));
        code.add(new LdcInsnNode("recipeforest-roots"));
        code.add(new IntInsnNode(Opcodes.BIPUSH, 80));
        code.add(new IntInsnNode(Opcodes.SIPUSH, 146));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, "<init>",
                "(Ljava/lang/String;ILjava/lang/String;II)V", false));
        code.add(new InsnNode(Opcodes.AASTORE));
        code.add(new FieldInsnNode(Opcodes.PUTSTATIC, owner, "$VALUES", array));
        clinit.instructions.insertBefore(returns.get(0), code);
        clinit.maxStack = Math.max(clinit.maxStack, 10);
    }
}
