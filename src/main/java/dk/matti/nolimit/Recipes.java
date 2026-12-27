package dk.matti.nolimit;

import java.io.IOException;
import java.util.List;
import net.createcobblestone.neoforge.data.GeneratorTypesPayload;
import net.createcobblestone.neoforge.data.GeneratorType;
import net.createcobblestone.neoforge.data.GeneratorTypeLoader;
import net.createcobblestone.neoforge.data.GeneratorTypesPayload.GeneratorTypePayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

final class Recipes {
    private WorldStore store;

    void load(MinecraftServer server) {
        try {
            store = new WorldStore(server.getWorldPath(LevelResource.ROOT));
            restore();
        } catch (IOException e) {
            store = null;
            System.getLogger(NoLimit.ID).log(System.Logger.Level.ERROR, "Cannot read generators", e);
        }
    }

    static boolean usable(ResourceLocation id) {
        return id != null && BuiltInRegistries.BLOCK.getOptional(id)
            .filter(block -> block.asItem() != Items.AIR).isPresent();
    }

    private boolean registered(ResourceLocation id) {
        return GeneratorTypeLoader.loadedTypes.stream()
            .anyMatch(type -> id.equals(ResourceLocation.tryParse(type.block())));
    }

    void restore() {
        if (store == null) return;
        for (String line : store.entries()) {
            var id = ResourceLocation.tryParse(line);
            if (usable(id) && !registered(id)) install(id);
        }
    }

    private String key(ResourceLocation block) {
        return NoLimit.ID + ":generator_types/" + block.getNamespace() + "/" + block.getPath() + ".json";
    }

    List<String> entries() {
        return store == null ? List.of() : List.copyOf(store.entries());
    }

    String remove(MinecraftServer server, String input) throws IOException {
        var id = ResourceLocation.tryParse(input);
        if (store == null || id == null || !store.remove(id.toString())) return "Type not found";
        // Only remove our own entry. Keep built-in and datapack types intact.
        var types = GeneratorTypeLoader.loadedTypes;
        if (types.removeIf(t -> t.id().equals(key(id)) && t.block().equals(id.toString()))) {
            GeneratorTypeLoader.loadGeneratorTypesFromPacket(new GeneratorTypesPayload(List.copyOf(types)));
            GeneratorTypeLoader.sendGeneratorTypesToClient(server.getPlayerList().getPlayers());
        }
        return "Removed " + id;
    }

    private void install(ResourceLocation block) {
        String key = key(block);
        GeneratorType.initializeNewType(key, block, -1, -1, -1);
        GeneratorTypeLoader.loadedTypes.add(new GeneratorTypePayload(key, block.toString(), -1, -1, -1));
    }

    String add(MinecraftServer server, String input) throws IOException {
        var id = ResourceLocation.tryParse(input);
        if (!usable(id)) return "Invalid block";
        if (registered(id)) return "Already a generator";
        if (store == null) return "Storage unavailable";

        store.save(id.toString());
        install(id);
        GeneratorTypeLoader.sendGeneratorTypesToClient(server.getPlayerList().getPlayers());
        return "Added " + id;
    }
}
