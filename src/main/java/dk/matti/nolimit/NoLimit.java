package dk.matti.nolimit;

import java.io.IOException;
import java.util.List;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@Mod(NoLimit.ID)
public final class NoLimit {
    static final String ID = "create_cobblestone_no_limit";
    static Consumer<Result> feedback = message -> {};
    private final Recipes recipes = new Recipes();

    public NoLimit(IEventBus bus) {
        bus.addListener(this::network);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> recipes.load(e.getServer()));
        // Restore our types before Create: Cobblestone broadcasts its rebuilt list.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, (OnDatapackSyncEvent e) -> {
            if (e.getPlayer() == null) recipes.restore();
        });
    }

    record Request(String block, boolean remove) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ID, "request"));
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (buf, req) -> buf.writeUtf(req.block, 256).writeBoolean(req.remove), buf -> new Request(buf.readUtf(256), buf.readBoolean()));
        public Type<Request> type() { return TYPE; }
    }

    record Result(String message, boolean allowed, List<String> entries) implements CustomPacketPayload {
        static final Type<Result> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ID, "result"));
        static final StreamCodec<FriendlyByteBuf, Result> CODEC = StreamCodec.of(
            (buf, res) -> {
                buf.writeUtf(res.message);
                buf.writeBoolean(res.allowed);
                buf.writeCollection(res.entries, (b, id) -> b.writeUtf(id));
            }, buf -> new Result(buf.readUtf(), buf.readBoolean(), buf.readList(b -> b.readUtf())));
        public Type<Result> type() { return TYPE; }
    }

    private void network(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("3");
        registrar.playToServer(Request.TYPE, Request.CODEC, this::handle);
        registrar.playToClient(Result.TYPE, Result.CODEC,
            (result, ctx) -> ctx.enqueueWork(() -> feedback.accept(result)));
    }

    private boolean mayEdit(ServerPlayer player) {
        var server = player.serverLevel().getServer();
        var profile = player.getGameProfile();
        return Access.canAdd(server.isDedicatedServer(), server.isSingleplayerOwner(profile),
            server.getPlayerList().getOps().get(profile) != null);
    }

    private void handle(Request request, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) ctx.player();
            var server = player.serverLevel().getServer();
            boolean allowed = mayEdit(player);
            if (!allowed || request.block.isEmpty()) {
                ctx.reply(new Result(allowed ? "Ready" : "OP required", allowed, recipes.entries()));
                return;
            }
            try {
                String message = request.remove ? recipes.remove(server, request.block)
                                                : recipes.add(server, request.block);
                var entries = recipes.entries();
                ctx.reply(new Result(message, true, entries));
                if (message.startsWith("Added ") || message.startsWith("Removed ")) {
                    for (var other : server.getPlayerList().getPlayers()) {
                        if (other != player) PacketDistributor.sendToPlayer(other,
                            new Result("", mayEdit(other), entries));
                    }
                }
            } catch (IOException ex) {
                System.getLogger(ID).log(System.Logger.Level.ERROR, "Cannot save generators", ex);
                ctx.reply(new Result("Save failed", true, recipes.entries()));
            }
        });
    }
}
