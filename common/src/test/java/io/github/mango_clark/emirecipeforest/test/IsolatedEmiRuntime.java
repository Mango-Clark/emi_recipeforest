package io.github.mango_clark.emirecipeforest.test;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/** Loads production forest code against small deterministic EMI client doubles. */
final class IsolatedEmiRuntime implements AutoCloseable {
    private final Path directory;
    private final URLClassLoader loader;

    IsolatedEmiRuntime() throws Exception {
        directory = Files.createTempDirectory("recipeforest-test-runtime");
        Path sources = directory.resolve("sources");
        Path classes = directory.resolve("classes");
        Files.createDirectories(sources);
        Files.createDirectories(classes);
        List<Path> files = new ArrayList<>();
        for (Map.Entry<String, String> source : sources().entrySet()) {
            Path file = sources.resolve(source.getKey().replace('.', '/') + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, source.getValue());
            files.add(file);
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        URL fastutil = Class.forName("it.unimi.dsi.fastutil.objects.Object2LongMap")
                .getProtectionDomain().getCodeSource().getLocation();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, null)) {
            var units = manager.getJavaFileObjectsFromPaths(files);
            boolean success = compiler.getTask(null, manager, null,
                    List.of("-d", classes.toString(), "-classpath", Path.of(fastutil.toURI()).toString()), null, units).call();
            if (!success) {
                throw new IllegalStateException("Could not compile isolated EMI test doubles");
            }
        }
        Path mainClasses = Path.of(System.getProperty("user.dir"), "build", "classes", "java", "main");
        loader = new URLClassLoader(new URL[]{classes.toUri().toURL(), mainClasses.toUri().toURL(), fastutil},
                ClassLoader.getPlatformClassLoader());
    }

    Class<?> type(String name) throws ClassNotFoundException {
        return loader.loadClass(name);
    }

    Object stack(String key, long amount) throws Exception {
        return type("dev.emi.emi.api.stack.EmiStack").getConstructor(String.class, long.class)
                .newInstance(key, amount);
    }

    Object recipe(String id, Object output, List<?> inputs) throws Exception {
        return recipe(id, List.of(output), inputs);
    }

    Object recipe(String id, List<?> outputs, List<?> inputs) throws Exception {
        return type("dev.emi.emi.api.recipe.TestRecipe")
                .getConstructor(String.class, List.class, List.class)
                .newInstance(id, outputs, inputs);
    }

    @Override
    public void close() throws Exception {
        loader.close();
        delete(directory);
    }

    private static void delete(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var paths = Files.walk(path)) {
            for (Path child : paths.sorted((a, b) -> b.compareTo(a)).collect(Collectors.toList())) {
                Files.deleteIfExists(child);
            }
        }
    }

    private static Map<String, String> sources() {
        return Map.ofEntries(
            Map.entry("net.minecraft.resources.ResourceLocation", """
                package net.minecraft.resources;
                public record ResourceLocation(String value) { public String toString() { return value; } }
                """),
            Map.entry("net.minecraft.client.gui.GuiGraphics", """
                package net.minecraft.client.gui; public class GuiGraphics {}
                """),
            Map.entry("dev.emi.emi.screen.tooltip.EmiTooltip", """
                package dev.emi.emi.screen.tooltip;
                public class EmiTooltip {
                    public static java.util.List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent>
                            splitTranslate(String key, Object... args) { return java.util.List.of(); }
                }
                """),
            Map.entry("net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent", """
                package net.minecraft.client.gui.screens.inventory.tooltip;
                public class ClientTooltipComponent { public static ClientTooltipComponent create(Object text) { return new ClientTooltipComponent(); } }
                """),
            Map.entry("net.minecraft.network.chat.Component", """
                package net.minecraft.network.chat;
                public interface Component { static MutableComponent translatable(String key) { return new MutableComponent(); } static MutableComponent translatable(String key, Object... args) { return new MutableComponent(); } default Object getVisualOrderText() { return this; } }
                """),
            Map.entry("net.minecraft.network.chat.MutableComponent", """
                package net.minecraft.network.chat; public class MutableComponent implements Component {}
                """),
            Map.entry("net.minecraft.world.level.ItemLike", """
                package net.minecraft.world.level; public interface ItemLike {}
                """),
            Map.entry("net.minecraft.world.item.Item", """
                package net.minecraft.world.item; public final class Item implements net.minecraft.world.level.ItemLike { private final String id; public Item(String id){this.id=id;} public String toString(){return id;} }
                """),
            Map.entry("net.minecraft.world.item.Items", """
                package net.minecraft.world.item; public final class Items { public static final Item COMPASS = new Item("compass"); public static final Item OAK_SAPLING = new Item("oak_sapling"); }
                """),
            Map.entry("net.minecraft.client.Minecraft", """
                package net.minecraft.client;
                public final class Minecraft {
                    private static final Minecraft INSTANCE = new Minecraft();
                    private final Thread clientThread = Thread.currentThread();
                    private final java.util.concurrent.BlockingQueue<Runnable> tasks =
                        new java.util.concurrent.LinkedBlockingQueue<>();
                    public java.io.File gameDirectory = new java.io.File(".");
                    public net.minecraft.client.player.LocalPlayer player;
                    public static Minecraft getInstance() { return INSTANCE; }
                    public boolean isSameThread() { return Thread.currentThread() == clientThread; }
                    public java.util.concurrent.CompletableFuture<Void> submit(Runnable task) {
                        return java.util.concurrent.CompletableFuture.runAsync(task, tasks::add);
                    }
                    public Runnable awaitTask() throws InterruptedException {
                        return tasks.poll(5, java.util.concurrent.TimeUnit.SECONDS);
                    }
                }
                """),
            Map.entry("net.minecraft.client.player.LocalPlayer", """
                package net.minecraft.client.player; public class LocalPlayer extends net.minecraft.world.entity.player.Player { public void displayClientMessage(net.minecraft.network.chat.Component message, boolean actionBar) {} }
                """),
            Map.entry("net.minecraft.world.entity.player.Player", """
                package net.minecraft.world.entity.player; public class Player {}
                """),
            Map.entry("com.mojang.blaze3d.platform.InputConstants", """
                package com.mojang.blaze3d.platform;
                public final class InputConstants {
                    public enum Type { KEYSYM, SCANCODE, MOUSE;
                        public Key getOrCreate(int value){return new Key(this,value,name(this,value));}
                        private static String name(Type type,int value){if(type==MOUSE)return value==0?"key.mouse.left":"key.mouse."+value;if(type==SCANCODE)return "scancode."+value;return switch(value){case 65->"key.keyboard.a";case 70->"key.keyboard.f";case 71->"key.keyboard.g";case 82->"key.keyboard.r";default->"key.keyboard."+value;};}
                    }
                    public static final Key UNKNOWN=new Key(Type.KEYSYM,-1,"key.keyboard.unknown");
                    public static final class Key { private final Type type;private final int value;private final String name;public Key(Type type,int value,String name){this.type=type;this.value=value;this.name=name;}public Type getType(){return type;}public int getValue(){return value;}public String getName(){return name;}public boolean equals(Object o){return o instanceof Key k&&type==k.type&&value==k.value;}public int hashCode(){return type.hashCode()*31+value;} }
                }
                """),
            Map.entry("com.google.gson.JsonElement", """
                package com.google.gson;
                public class JsonElement { public boolean isJsonObject(){return this instanceof JsonObject;} public boolean isJsonArray(){return this instanceof JsonArray;} public boolean isJsonPrimitive(){return this instanceof JsonPrimitive;} public JsonObject getAsJsonObject(){return (JsonObject)this;} public JsonArray getAsJsonArray(){return (JsonArray)this;} public String getAsString(){return ((JsonPrimitive)this).getAsString();} public int getAsInt(){return Integer.parseInt(getAsString());} public long getAsLong(){return Long.parseLong(getAsString());} public boolean getAsBoolean(){return Boolean.parseBoolean(getAsString());} public JsonElement deepCopy(){return this;} }
                """),
            Map.entry("com.google.gson.JsonPrimitive", """
                package com.google.gson;
                public final class JsonPrimitive extends JsonElement { private final String value; public JsonPrimitive(String value){this((Object)value);} public JsonPrimitive(Object value){this.value=String.valueOf(value);} public String getAsString(){return value;} public String toString(){return value;} }
                """),
            Map.entry("com.google.gson.JsonArray", """
                package com.google.gson;
                public final class JsonArray extends JsonElement implements Iterable<JsonElement> { private final java.util.List<JsonElement> values=new java.util.ArrayList<>(); public JsonArray deepCopy(){var copy=new JsonArray();for(var entry:values)copy.add(entry.deepCopy());return copy;} public void add(JsonElement value){values.add(value);} public void add(String value){add(new JsonPrimitive(value));} public int size(){return values.size();} public JsonElement get(int i){return values.get(i);} public java.util.Iterator<JsonElement> iterator(){return values.iterator();} public String toString(){return values.toString();} }
                """),
            Map.entry("com.google.gson.JsonObject", """
                package com.google.gson;
                public final class JsonObject extends JsonElement { private final java.util.Map<String,JsonElement> values=new java.util.LinkedHashMap<>(); public JsonObject deepCopy(){var copy=new JsonObject();values.forEach((key,value)->copy.add(key,value.deepCopy()));return copy;} public void add(String key,JsonElement value){values.put(key,value);} public void addProperty(String key,String value){add(key,new JsonPrimitive(value));} public void addProperty(String key,Number value){add(key,new JsonPrimitive(value));} public void addProperty(String key,Boolean value){add(key,new JsonPrimitive(value));} public boolean has(String key){return values.containsKey(key);} public JsonElement get(String key){return values.get(key);} public JsonObject getAsJsonObject(String key){return (JsonObject)get(key);} public JsonArray getAsJsonArray(String key){return (JsonArray)get(key);} public java.util.Set<String> keySet(){return values.keySet();} public String toString(){return values.toString();} }
                """),
            Map.entry("com.google.gson.Gson", """
                package com.google.gson;
                public class Gson {
                    private static final java.util.Map<String,Object> VALUES = new java.util.HashMap<>();
                    private static int nextId;
                    public static boolean korean;
                    public <T>T fromJson(String value,Class<T> type){
                        Object result=VALUES.get(value);
                        if(result==null||!type.isInstance(result))throw new IllegalArgumentException("Malformed JSON");
                        return type.cast(result);
                    }
                    public String toJson(Object value){
                        String id="json:"+(++nextId)+(korean ? "\uD55C\uAE00" : "");
                        VALUES.put(id,value);
                        return id;
                    }
                    public String toJson(JsonElement value){return toJson((Object)value);}
                }
                """),
            Map.entry("com.google.gson.GsonBuilder", """
                package com.google.gson; public class GsonBuilder { public GsonBuilder setPrettyPrinting(){return this;} public Gson create(){return new Gson();} }
                """),
            Map.entry("dev.emi.emi.api.stack.EmiIngredient", """
                package dev.emi.emi.api.stack;
                public interface EmiIngredient { java.util.List<EmiStack> getEmiStacks(); EmiIngredient copy(); long getAmount(); EmiIngredient setAmount(long amount); float getChance(); EmiIngredient setChance(float chance); default boolean isEmpty(){return getEmiStacks().isEmpty();} default void render(net.minecraft.client.gui.GuiGraphics g,int x,int y,float d,int f){} default java.util.List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> getTooltip(){return java.util.List.of();} }
                """),
            Map.entry("dev.emi.emi.api.stack.EmiStack", """
                package dev.emi.emi.api.stack;
                public class EmiStack implements EmiIngredient { public static final EmiStack EMPTY=new EmiStack("empty",0); private final String key; public boolean serializable = true; private long amount; private float chance=1; public EmiStack(String key,long amount){this.key=key;this.amount=amount;} public static EmiStack of(Object value){return new EmiStack(String.valueOf(System.identityHashCode(value)),1);} public static EmiStack of(net.minecraft.world.level.ItemLike value){return of((Object)value);} public java.util.List<EmiStack> getEmiStacks(){return isEmpty()?java.util.List.of():java.util.List.of(this);} public EmiStack copy(){return new EmiStack(key,amount).setChance(chance);} public long getAmount(){return amount;} public EmiStack setAmount(long value){amount=value;return this;} public float getChance(){return chance;} public EmiStack setChance(float value){chance=value;return this;} public boolean isEmpty(){return amount<=0||key.equals("empty");} public boolean equals(Object other){return other instanceof EmiStack s&&key.equals(s.key);} public int hashCode(){return key.hashCode();} public String toString(){return key+"x"+amount;} }
                """),
            Map.entry("dev.emi.emi.api.recipe.EmiRecipe", """
                package dev.emi.emi.api.recipe;
                public interface EmiRecipe { net.minecraft.resources.ResourceLocation getId(); java.util.List<dev.emi.emi.api.stack.EmiIngredient> getInputs(); java.util.List<dev.emi.emi.api.stack.EmiStack> getOutputs(); default boolean supportsRecipeTree(){return true;} }
                """),
            Map.entry("dev.emi.emi.api.recipe.TestRecipe", """
                package dev.emi.emi.api.recipe;
                public final class TestRecipe implements EmiRecipe { private final net.minecraft.resources.ResourceLocation id; private final java.util.List<dev.emi.emi.api.stack.EmiStack> outputs; private final java.util.List<dev.emi.emi.api.stack.EmiIngredient> inputs; public TestRecipe(String id,java.util.List<dev.emi.emi.api.stack.EmiStack> outputs,java.util.List<dev.emi.emi.api.stack.EmiIngredient> inputs){this.id=new net.minecraft.resources.ResourceLocation(id);this.outputs=outputs;this.inputs=inputs;} public net.minecraft.resources.ResourceLocation getId(){return id;} public java.util.List<dev.emi.emi.api.stack.EmiIngredient> getInputs(){return inputs;} public java.util.List<dev.emi.emi.api.stack.EmiStack> getOutputs(){return outputs;} }
                """),
            Map.entry("dev.emi.emi.api.recipe.EmiResolutionRecipe", """
                package dev.emi.emi.api.recipe;
                public final class EmiResolutionRecipe implements EmiRecipe { public final dev.emi.emi.api.stack.EmiIngredient ingredient; public final dev.emi.emi.api.stack.EmiStack stack; public EmiResolutionRecipe(dev.emi.emi.api.stack.EmiIngredient ingredient,dev.emi.emi.api.stack.EmiStack stack){this.ingredient=ingredient;this.stack=stack;} public net.minecraft.resources.ResourceLocation getId(){return null;} public java.util.List<dev.emi.emi.api.stack.EmiIngredient> getInputs(){return java.util.List.of(stack);} public java.util.List<dev.emi.emi.api.stack.EmiStack> getOutputs(){return java.util.List.of(stack);} }
                """),
            Map.entry("dev.emi.emi.api.recipe.EmiPlayerInventory", """
                package dev.emi.emi.api.recipe;
                public final class EmiPlayerInventory {
                    public java.util.Map<dev.emi.emi.api.stack.EmiStack,dev.emi.emi.api.stack.EmiStack> inventory=new java.util.LinkedHashMap<>();
                    public EmiPlayerInventory(java.util.List<dev.emi.emi.api.stack.EmiStack> stacks){for(var stack:stacks)inventory.put(stack,stack);}
                    public static EmiPlayerInventory of(net.minecraft.world.entity.player.Player player){return new EmiPlayerInventory(java.util.List.of());}
                    public boolean canCraft(EmiRecipe recipe){return canCraft(recipe,1);}
                    // Deliberately retain EMI's unchecked product so regression tests detect a missing guard.
                    public boolean canCraft(EmiRecipe recipe,long amount){
                        java.util.Map<dev.emi.emi.api.stack.EmiStack,Long> used=new java.util.LinkedHashMap<>();
                        outer:for(var ingredient:recipe.getInputs()){
                            if(ingredient.isEmpty())continue;
                            for(var stack:ingredient.getEmiStacks()){
                                long desired=stack.getAmount()*amount;
                                if(inventory.containsKey(stack)){
                                    var identity=inventory.get(stack);
                                    long alreadyUsed=used.getOrDefault(identity,0L);
                                    long available=identity.getAmount()-alreadyUsed;
                                    if(available>=desired){used.put(identity,desired+alreadyUsed);continue outer;}
                                }
                            }
                            return false;
                        }
                        return true;
                    }
                }
                """),
            Map.entry("com.google.common.collect.Maps", """
                package com.google.common.collect;
                public final class Maps {
                    public static <K,V> java.util.HashMap<K,V> newHashMap(java.util.Map<? extends K,? extends V> source){return new java.util.HashMap<>(source);}
                }
                """),
            Map.entry("dev.emi.emi.runtime.EmiFavorite", """
                package dev.emi.emi.runtime;
                import dev.emi.emi.api.recipe.EmiRecipe;
                import dev.emi.emi.api.stack.EmiIngredient;
                import dev.emi.emi.api.stack.EmiStack;
                public class EmiFavorite implements EmiIngredient {
                    private final EmiIngredient stack;
                    private final EmiRecipe recipe;
                    public EmiFavorite(EmiIngredient stack, EmiRecipe recipe) { this.stack=stack; this.recipe=recipe; }
                    public EmiIngredient getStack() { return stack; }
                    public EmiRecipe getRecipe() { return recipe; }
                    public java.util.List<EmiStack> getEmiStacks() { return stack.getEmiStacks(); }
                    public EmiIngredient copy() { return new EmiFavorite(stack.copy(),recipe); }
                    public long getAmount() { return stack.getAmount(); }
                    public EmiIngredient setAmount(long amount) { return this; }
                    public float getChance() { return 1; }
                    public EmiIngredient setChance(float chance) { return this; }
                    public static final class Synthetic extends EmiFavorite {
                        public final dev.emi.emi.api.recipe.EmiRecipe recipe;
                        public final dev.emi.emi.api.stack.EmiIngredient ingredient;
                        public final long batches,amount,total;
                        public final int state;
                        public Synthetic(dev.emi.emi.api.recipe.EmiRecipe recipe,long batches,long amount,long total,int state){super(recipe.getOutputs().get(0),recipe);this.recipe=recipe;this.ingredient=null;this.batches=batches;this.amount=amount;this.total=total;this.state=state;}
                        public Synthetic(dev.emi.emi.api.stack.EmiIngredient ingredient,long amount,long total){super(ingredient,null);this.recipe=null;this.ingredient=ingredient;this.batches=0;this.amount=amount;this.total=total;this.state=0;}
                    }
                }
                """),
            Map.entry("dev.emi.emi.api.EmiInitRegistry", """
                package dev.emi.emi.api;
                public interface EmiInitRegistry {
                    <T extends dev.emi.emi.api.stack.EmiIngredient> void addIngredientSerializer(
                        Class<T> type, dev.emi.emi.api.stack.serializer.EmiIngredientSerializer<T> serializer);
                }
                """),
            Map.entry("dev.emi.emi.runtime.EmiPersistentData", """
                package dev.emi.emi.runtime;
                public final class EmiPersistentData {
                    public static java.io.File FILE = new java.io.File(System.getProperty("java.io.tmpdir"), "rf-emi-test.json");
                    public static boolean fail;
                    public static void save() {
                        if (fail) return;
                        try {
                            var root = new com.google.gson.JsonObject();
                            var array = new com.google.gson.JsonArray();
                            for (var favorite : EmiFavorites.favorites) {
                                var item = favorite.getStack();
                                var cls = item.getClass();
                                var id = cls.getDeclaredField("id"); id.setAccessible(true);
                                var stack = new com.google.gson.JsonObject();
                                stack.addProperty("id", (String)id.get(item));
                                var entry = new com.google.gson.JsonObject();
                                entry.add("stack", stack);
                                array.add(entry);
                            }
                            root.add("favorites", array);
                            // Model the save mixin before EMI opens the destination for writing.
                            Class.forName("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks")
                                .getMethod("addMigrationReceipt", com.google.gson.JsonObject.class).invoke(null, root);
                            java.nio.file.Files.writeString(FILE.toPath(), new com.google.gson.Gson().toJson(root));
                        } catch (Exception e) { throw new RuntimeException(e); }
                    }
                }
                """),
            Map.entry("dev.emi.emi.runtime.EmiFavorites", """
                package dev.emi.emi.runtime;
                public final class EmiFavorites {
                    public static java.util.List<EmiFavorite.Synthetic> syntheticFavorites=new java.util.ArrayList<>();
                    public static java.util.List<EmiFavorite> favorites=new java.util.ArrayList<>();
                    // EMI 1.1.24 countRecipes traversal and accumulation, using the real fastutil maps.
                    public static void countRecipes(it.unimi.dsi.fastutil.objects.Object2LongMap<dev.emi.emi.api.recipe.EmiRecipe> batches,
                            it.unimi.dsi.fastutil.objects.Object2LongMap<dev.emi.emi.api.recipe.EmiRecipe> amounts,dev.emi.emi.bom.MaterialNode node){
                        if(node.recipe instanceof dev.emi.emi.api.recipe.EmiResolutionRecipe){countRecipes(batches,amounts,node.children.get(0));return;}
                        if(node.recipe!=null){
                            long amount=node.neededBatches;
                            if(batches.containsKey(node.recipe)){amount+=batches.getLong(node.recipe);batches.removeLong(node.recipe);}
                            batches.put(node.recipe,amount);
                            amount=node.totalNeeded;
                            if(amounts.containsKey(node.recipe)){amount+=amounts.getLong(node.recipe);amounts.removeLong(node.recipe);}
                            amounts.put(node.recipe,amount);
                            for(var child:node.children)countRecipes(batches,amounts,child);
                        }
                    }
                }
                """),
            Map.entry("dev.emi.emi.bom.ProgressState", """
                package dev.emi.emi.bom; public enum ProgressState { UNSTARTED, PARTIAL, COMPLETED }
                """),
            Map.entry("dev.emi.emi.bom.FoldState", """
                package dev.emi.emi.bom; public enum FoldState { DEFAULT, EXPANDED, COLLAPSED }
                """),
            Map.entry("dev.emi.emi.bom.FlatMaterialCost", """
                package dev.emi.emi.bom; public class FlatMaterialCost { public dev.emi.emi.api.stack.EmiIngredient ingredient; public long amount; public FlatMaterialCost(dev.emi.emi.api.stack.EmiIngredient ingredient,long amount){this.ingredient=ingredient;this.amount=amount;} public long getEffectiveAmount(){return amount;} }
                """),
            Map.entry("dev.emi.emi.bom.ChanceMaterialCost", """
                package dev.emi.emi.bom; public class ChanceMaterialCost extends FlatMaterialCost { public long minBatch=1; public float chance; public ChanceMaterialCost(dev.emi.emi.api.stack.EmiIngredient ingredient,long amount,float chance){super(ingredient,amount);this.chance=chance;} public void merge(long amount,float chance){long sum=this.amount+amount;this.chance=(this.chance*this.amount+chance*amount)/sum;this.amount+=amount;} public void minBatch(long value){minBatch=Math.max(minBatch,value);} public long getEffectiveAmount(){return Math.max(minBatch,Math.round(amount*chance));} }
                """),
            Map.entry("dev.emi.emi.bom.TreeCost", """
                package dev.emi.emi.bom; public final class TreeCost { public static int created; public TreeCost(){created++;} public java.util.Map<dev.emi.emi.api.stack.EmiIngredient,FlatMaterialCost> costs=new java.util.LinkedHashMap<>(); public java.util.Map<dev.emi.emi.api.stack.EmiIngredient,ChanceMaterialCost> chanceCosts=new java.util.LinkedHashMap<>(); public java.util.Map<dev.emi.emi.api.stack.EmiStack,FlatMaterialCost> remainders=new java.util.LinkedHashMap<>(); public java.util.Map<dev.emi.emi.api.stack.EmiStack,ChanceMaterialCost> chanceRemainders=new java.util.LinkedHashMap<>(); public long gcd(long a,long b){return b==0?a:gcd(b,a%b);} }
                """),
            Map.entry("dev.emi.emi.bom.MaterialNode", """
                package dev.emi.emi.bom;
                public class MaterialNode { public final dev.emi.emi.api.stack.EmiIngredient ingredient; public dev.emi.emi.api.stack.EmiStack remainder=dev.emi.emi.api.stack.EmiStack.EMPTY; public dev.emi.emi.api.recipe.EmiRecipe recipe; public java.util.List<MaterialNode> children=new java.util.ArrayList<>(); public float consumeChance=1,produceChance=1; public long amount,divisor=1,remainderAmount; public boolean catalyst; public FoldState state=FoldState.DEFAULT; public ProgressState progress=ProgressState.UNSTARTED; public long neededBatches,totalNeeded; public MaterialNode(dev.emi.emi.api.stack.EmiIngredient ingredient){this.ingredient=ingredient;this.amount=ingredient.getAmount();} public void defineRecipe(dev.emi.emi.api.recipe.EmiRecipe recipe){this.recipe=recipe;children=new java.util.ArrayList<>();if(recipe!=null){var output=recipe.getOutputs().get(0);divisor=Math.max(1,output.getAmount());produceChance=output.getChance();for(var input:recipe.getInputs()){var child=new MaterialNode(input);child.consumeChance=input.getChance();children.add(child);}}} public void recalculate(MaterialTree tree){} }
                """),
            Map.entry("dev.emi.emi.bom.MaterialTree", """
                package dev.emi.emi.bom;
                public class MaterialTree {
                    public MaterialNode goal;
                    public TreeCost cost=new TreeCost();
                    public java.util.Map<dev.emi.emi.api.stack.EmiIngredient,dev.emi.emi.api.recipe.EmiRecipe> resolutions=new java.util.LinkedHashMap<>();
                    public long batches=1;
                    public MaterialTree(dev.emi.emi.api.recipe.EmiRecipe recipe) {
                        goal = new MaterialNode(recipe.getOutputs().get(0));
                        goal.defineRecipe(recipe);
                    }
                    public void addResolution(dev.emi.emi.api.stack.EmiIngredient ingredient, dev.emi.emi.api.recipe.EmiRecipe recipe) {
                        resolutions.put(ingredient, recipe);
                        if (ingredient.equals(goal.ingredient) && recipe != null) {
                            goal.defineRecipe(recipe);
                            goal.amount = ingredient.getAmount();
                        }
                        recalculate();
                    }
                    public void recalculate() {
                        recalculate(goal, goal.recipe, new java.util.HashSet<>());
                    }
                    private void recalculate(MaterialNode node, dev.emi.emi.api.recipe.EmiRecipe recipe,
                            java.util.Set<dev.emi.emi.api.recipe.EmiRecipe> active) {
                        if (recipe == null || !active.add(recipe)) {
                            return;
                        }
                        node.defineRecipe(recipe);
                        for (MaterialNode child : node.children) {
                            recalculate(child, resolutions.get(child.ingredient), active);
                        }
                        active.remove(recipe);
                    }
                }
                """),
            Map.entry("dev.emi.emi.bom.BoM", """
                package dev.emi.emi.bom; public final class BoM { public static MaterialTree tree; public static boolean craftingMode; public static void setGoal(dev.emi.emi.api.recipe.EmiRecipe recipe){tree=new MaterialTree(recipe);craftingMode=false;} }
                """),
            Map.entry("io.github.mango_clark.emirecipeforest.compat.EmiCompatibility", """
                package io.github.mango_clark.emirecipeforest.compat; public final class EmiCompatibility { public static boolean isCatalyst(dev.emi.emi.bom.MaterialNode node){return node.catalyst;} }
                """),
            Map.entry("dev.emi.emi.EmiPort", """
                package dev.emi.emi; public final class EmiPort { public static net.minecraft.resources.ResourceLocation id(String id){return new net.minecraft.resources.ResourceLocation(id);} }
                """),
            Map.entry("dev.emi.emi.input.EmiInput", """
                package dev.emi.emi.input; public final class EmiInput { public static final int CONTROL_MASK=1,ALT_MASK=2,SHIFT_MASK=4;private static int modifiers;public static int getCurrentModifiers(){return modifiers;}public static void setCurrentModifiers(int value){modifiers=value;}public static int maskFromCode(int code){return 0;} }
                """),
            Map.entry("dev.emi.emi.input.EmiBind", """
                package dev.emi.emi.input;
                public class EmiBind {
                    public static final int MAX_BINDS=4;public final String translationKey;public final java.util.List<ModifiedKey> defaultKeys;public java.util.List<ModifiedKey> boundKeys;
                    public EmiBind(String key,int code){this(key,ModifiedKey.of(code,0));}public EmiBind(String key,int modifiers,int code){this(key,ModifiedKey.of(code,modifiers));}
                    public EmiBind(String key,ModifiedKey... defaults){translationKey=key;defaultKeys=java.util.List.of(defaults);boundKeys=new java.util.ArrayList<>(defaultKeys);updateBinds();}
                    public void updateBinds(){boundKeys.removeIf(k->k.isUnbound()&&boundKeys.indexOf(k)<boundKeys.size()-1);if(boundKeys.isEmpty()||(!boundKeys.get(boundKeys.size()-1).isUnbound()&&boundKeys.size()<MAX_BINDS))boundKeys.add(new ModifiedKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN,0));}
                    public void setBind(int offset,ModifiedKey key){if(offset>=0&&offset<boundKeys.size())boundKeys.set(offset,key);updateBinds();}
                    public void setBinds(ModifiedKey... keys){boundKeys=new java.util.ArrayList<>(java.util.List.of(keys));updateBinds();}
                    public void setToDefault(){boundKeys=new java.util.ArrayList<>(defaultKeys);updateBinds();}
                    public boolean matchesKey(int keyCode,int scanCode){for(var b:boundKeys)if(!b.isUnbound()&&EmiInput.getCurrentModifiers()==b.modifiersToMatch()&&b.key.getType()!=com.mojang.blaze3d.platform.InputConstants.Type.MOUSE&&b.key.getValue()==(b.key.getType()==com.mojang.blaze3d.platform.InputConstants.Type.SCANCODE?scanCode:keyCode))return true;return false;}
                    public boolean matchesMouse(int code){for(var b:boundKeys)if(!b.isUnbound()&&EmiInput.getCurrentModifiers()==b.modifiersToMatch()&&b.key.getType()==com.mojang.blaze3d.platform.InputConstants.Type.MOUSE&&b.key.getValue()==code)return true;return false;}
                    public static record ModifiedKey(com.mojang.blaze3d.platform.InputConstants.Key key,int modifiers){public static ModifiedKey of(int code,int modifiers){return new ModifiedKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(code),modifiers);}public int modifiersToMatch(){return modifiers;}public boolean isUnbound(){return key.getValue()<0;}}
                }
                """),
            Map.entry("dev.emi.emi.config.EmiConfig", """
                package dev.emi.emi.config;
                public final class EmiConfig {
                    public static SidebarType searchSidebarFocus=SidebarType.FAVORITES;
                    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) @java.lang.annotation.Target(java.lang.annotation.ElementType.FIELD) public @interface ConfigValue { String value(); }
                    @ConfigValue("binds.view-recipes") public static dev.emi.emi.input.EmiBind viewRecipes=new dev.emi.emi.input.EmiBind("key.emi.view_recipes",82);
                    @ConfigValue("binds.favorite") public static dev.emi.emi.input.EmiBind favorite=new dev.emi.emi.input.EmiBind("key.emi.favorite",65);
                    @ConfigValue("ui.not-a-bind") public static dev.emi.emi.input.EmiBind ignored=new dev.emi.emi.input.EmiBind("key.emi.ignored",70);
                }
                """),
            Map.entry("dev.emi.emi.api.EmiApi", """
                package dev.emi.emi.api; public final class EmiApi { private static final dev.emi.emi.api.recipe.EmiRecipeManager MANAGER=new dev.emi.emi.api.recipe.TestRecipeManager(); public static dev.emi.emi.api.recipe.EmiRecipeManager getRecipeManager(){return MANAGER;} }
                """),
            Map.entry("dev.emi.emi.api.recipe.EmiRecipeManager", """
                package dev.emi.emi.api.recipe; public interface EmiRecipeManager { EmiRecipe getRecipe(net.minecraft.resources.ResourceLocation id); }
                """),
            Map.entry("dev.emi.emi.api.recipe.TestRecipeManager", """
                package dev.emi.emi.api.recipe; public final class TestRecipeManager implements EmiRecipeManager { private final java.util.Map<String,EmiRecipe> recipes=new java.util.HashMap<>(); public EmiRecipe getRecipe(net.minecraft.resources.ResourceLocation id){return recipes.get(id.toString());} public void put(EmiRecipe recipe){recipes.put(recipe.getId().toString(),recipe);} public void clear(){recipes.clear();} }
                """),
            Map.entry("dev.emi.emi.api.stack.serializer.EmiIngredientSerializer", """
                package dev.emi.emi.api.stack.serializer; public interface EmiIngredientSerializer<T extends dev.emi.emi.api.stack.EmiIngredient> { public static com.google.gson.JsonElement getSerialized(dev.emi.emi.api.stack.EmiIngredient value){if(value==null||value.isEmpty())return null;var stack=value.getEmiStacks().get(0);if(!stack.serializable)return null;var object=new com.google.gson.JsonObject();object.addProperty("stack",stack.toString());return object;} public static dev.emi.emi.api.stack.EmiIngredient getDeserialized(com.google.gson.JsonElement value){if(value==null||!value.isJsonObject())return dev.emi.emi.api.stack.EmiStack.EMPTY;String encoded=value.getAsJsonObject().get("stack").getAsString();int split=encoded.lastIndexOf('x');if(split<0)return dev.emi.emi.api.stack.EmiStack.EMPTY;return new dev.emi.emi.api.stack.EmiStack(encoded.substring(0,split),Long.parseLong(encoded.substring(split+1)));} }
                """),
            Map.entry("dev.emi.emi.screen.EmiScreenManager", """
                package dev.emi.emi.screen;
                import java.util.List;
                import java.util.function.Supplier;
                import dev.emi.emi.api.stack.EmiIngredient;
                import dev.emi.emi.api.widget.Bounds;
                import dev.emi.emi.config.SidebarPages;
                import dev.emi.emi.config.SidebarSide;
                import dev.emi.emi.config.SidebarType;
                public final class EmiScreenManager {
                    public static java.util.List<? extends EmiIngredient> searchSource=java.util.List.of();
                    public static java.util.List<? extends EmiIngredient> getSearchSource(){return searchSource;}
                    public static SidebarPanel getSearchPanel(){return null;}
                    public static dev.emi.emi.api.recipe.EmiPlayerInventory lastPlayerInventory;
                    public static final Search search=new Search();
                    public static void repopulatePanels(SidebarType type){}
                    public static final class Search { public void setValue(String value){} }
                    public static class SidebarPanel {
                        public ScreenSpace space;
                        protected List<ScreenSpace> spaces;
                        public SidebarPanel(SidebarSide side, SidebarPages pages) {}
                        public boolean isSearch() { return false; }
                        public boolean supportsType(SidebarType type) { return false; }
                        public void setType(SidebarType type) {}
                        public void cycleType(int amount) {}
                        protected void setSpaces(ScreenSpace space, List<ScreenSpace> spaces) {
                            this.space=space; this.spaces=spaces;
                        }
                    }
                    public static class ScreenSpace {
                        public ScreenSpace(int x, int y, int columns, int rows, boolean rtl, List<Bounds> exclusion,
                                Supplier<SidebarType> type, boolean search) {}
                        public List<? extends EmiIngredient> getStacks() { return List.of(); }
                    }
                }
                """),
            Map.entry("dev.emi.emi.api.widget.Bounds", """
                package dev.emi.emi.api.widget; public class Bounds {}
                """),
            Map.entry("dev.emi.emi.runtime.EmiSidebars", """
                package dev.emi.emi.runtime;
                public final class EmiSidebars {
                    public static java.util.List<? extends dev.emi.emi.api.stack.EmiIngredient> favorites=java.util.List.of();
                    public static java.util.List<? extends dev.emi.emi.api.stack.EmiIngredient> getStacks(dev.emi.emi.config.SidebarType type){
                        return type == dev.emi.emi.config.SidebarType.FAVORITES ? favorites : java.util.List.of();
                    }
                }
                """),
            Map.entry("dev.emi.emi.search.EmiSearch", """
                package dev.emi.emi.search;
                public final class EmiSearch {
                    public static java.util.Set<dev.emi.emi.api.stack.EmiStack> bakedStacks = new java.util.HashSet<>();
                    public static java.util.concurrent.CountDownLatch entered, proceed;
                    public static final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
                    public static boolean matches = true;
                    public static int matchAfter = 0;
                    public static final java.util.concurrent.atomic.AtomicBoolean failNext = new java.util.concurrent.atomic.AtomicBoolean();
                    public static class CompiledQuery {
                        public CompiledQuery(String query) {}
                        public boolean isEmpty(){return false;}
                        public boolean test(dev.emi.emi.api.stack.EmiStack stack){
                            int count = calls.incrementAndGet();
                            if(entered!=null) entered.countDown();
                            try { if(proceed!=null) proceed.await(); } catch(InterruptedException e){Thread.currentThread().interrupt();}
                            if(failNext.getAndSet(false)) throw new IllegalStateException("Test preview failure");
                            return matches && count > matchAfter;
                        }
                    }
                }
                """),
            Map.entry("dev.emi.emi.config.SidebarSide", """
                package dev.emi.emi.config; public enum SidebarSide { LEFT }
                """),
            Map.entry("dev.emi.emi.config.SidebarSettings", """
                package dev.emi.emi.config; public enum SidebarSettings { LEFT }
                """),
            Map.entry("dev.emi.emi.config.SidebarPages", """
                package dev.emi.emi.config;
                public record SidebarPages(java.util.List<SidebarPage> pages, SidebarSettings settings) {
                    public record SidebarPage(SidebarType type) {}
                }
                """),
            Map.entry("dev.emi.emi.config.SidebarType", """
                package dev.emi.emi.config; public enum SidebarType {
                    EMPTY, FAVORITES, LOOKUP_HISTORY, CRAFT_HISTORY, RECIPEFOREST_ROOTS;
                    public static SidebarType fromName(String name) { return RECIPEFOREST_ROOTS; }
                }
                """),
            Map.entry("org.slf4j.Logger", """
                package org.slf4j; public interface Logger { default void warn(String message,Object arg){} default void warn(String message,Object... args){} default void warn(String message,Throwable error){} default void error(String message,Object first,Object second){} default void error(String message,Throwable error){} }
                """),
            Map.entry("io.github.mango_clark.emirecipeforest.Constants", """
                package io.github.mango_clark.emirecipeforest; public final class Constants { public static final org.slf4j.Logger LOG=new org.slf4j.Logger(){}; }
                """)
        );
    }
}
