package io.github.mango_clark.emirecipeforest.mixin;

import com.google.gson.JsonObject;
import dev.emi.emi.runtime.EmiPersistentData;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks;
import io.github.mango_clark.emirecipeforest.bookmark.AtomicFileWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EmiPersistentData.class, remap = false)
public abstract class EmiPersistentDataMixin {
    @Redirect(method = "save", at = @At(value = "NEW", target = "(Ljava/io/File;)Ljava/io/FileWriter;"))
    private static FileWriter recipeForest$atomicWriter(File file) throws IOException {
        return new AtomicFileWriter(file);
    }

    @ModifyArg(method = "save", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/runtime/EmiSidebars;save(Lcom/google/gson/JsonObject;)V"), index = 0)
    private static JsonObject recipeForest$addMigrationReceipt(JsonObject root) {
        ForestBookmarks.addMigrationReceipt(root);
        return root;
    }

    @Inject(method = "load", at = @At("RETURN"))
    private static void recipeForest$loadBookmarks(CallbackInfo ci) {
        ForestBookmarks.load();
    }
}
