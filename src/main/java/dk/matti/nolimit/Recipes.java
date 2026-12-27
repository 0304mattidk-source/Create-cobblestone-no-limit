package dk.matti.nolimit;

import java.io.IOException;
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

    private void install(ResourceLocation block) {
        String key = NoLimit.ID + ":generator_types/" + block.getNamespace() + "/" + block.getPath() + ".json";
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
