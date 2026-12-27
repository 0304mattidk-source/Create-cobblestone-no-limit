package dk.matti.nolimit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = NoLimit.ID, value = Dist.CLIENT)
public final class GeneratorMenu extends Screen {
    @SubscribeEvent
    public static void pause(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof PauseScreen pause && pause.showsPauseMenu()) {
            event.addListener(Button.builder(Component.literal("Generator Types"),
                button -> Minecraft.getInstance().setScreen(new GeneratorMenu(pause)))
                .bounds(6, 6, 108, 20).build());
        }
    }

    private record Choice(ResourceLocation id, String label) {}
    private final Screen parent;
    private final List<Choice> blocks;
    private final List<Button> rows = new ArrayList<>();
    private List<Choice> matches;
    private Button previous, next;
    private int page;
    private String status = "Checking access...";
    private boolean allowed, waiting;

    private GeneratorMenu(Screen parent) {
        super(Component.literal("Add generator"));
        this.parent = parent;
        blocks = BuiltInRegistries.BLOCK.keySet().stream().filter(Recipes::usable)
            .map(id -> new Choice(id, BuiltInRegistries.BLOCK.get(id).getName().getString()))
            .sorted(Comparator.comparing(Choice::label)).toList();
        matches = blocks;
    }

    @Override
    protected void init() {
        int left = width / 2 - 130;
        var search = addRenderableWidget(new EditBox(font, left, 28, 260, 20, Component.literal("Search")));
        search.setHint(Component.literal("Search by block name or ID"));
        search.setMaxLength(256);
        setInitialFocus(search);
        rows.clear();
        for (int i = 0; i < Math.max(1, (height - 110) / 22); i++) {
            int index = i;
            rows.add(addRenderableWidget(Button.builder(Component.empty(), b -> {
                var choice = matches.get(page * rows.size() + index);
                waiting = true;
                status = "Adding...";
                refresh();
                PacketDistributor.sendToServer(new NoLimit.Request(choice.id.toString()));
            }).bounds(left, 54 + i * 22, 260, 20).build()));
        }
        previous = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            page--;
            refresh();
        }).bounds(left, height - 28, 45, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            page++;
            refresh();
        }).bounds(left + 215, height - 28, 45, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds(left + 55, height - 28, 150, 20).build());
        search.setResponder(query -> {
            String term = query.toLowerCase(Locale.ROOT).strip();
            matches = blocks.stream().filter(c -> c.id.toString().contains(term)
                || c.label.toLowerCase(Locale.ROOT).contains(term)).toList();
            page = 0;
            refresh();
        });
        matches = blocks;
        page = 0;
        NoLimit.feedback = message -> {
            allowed = !message.equals("OP required");
            waiting = false;
            status = message;
            refresh();
        };
        refresh();
        PacketDistributor.sendToServer(new NoLimit.Request(""));
    }

    private void refresh() {
        previous.active = page > 0;
        next.active = (page + 1) * rows.size() < matches.size();
        for (int i = 0; i < rows.size(); i++) {
            int index = page * rows.size() + i;
            Button row = rows.get(i);
            row.visible = index < matches.size();
            row.active = row.visible && allowed && !waiting;
            if (row.visible) {
                Choice c = matches.get(index);
                row.setMessage(Component.literal("+ " + c.label + "  [" + c.id + "]"));
                row.setTooltip(Tooltip.create(Component.literal(c.id.toString())));
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        super.render(graphics, x, y, partialTick);
        int pages = Math.max(1, Math.ceilDiv(matches.size(), rows.size()));
        graphics.drawCenteredString(font, "Add generator  " + (page + 1) + "/" + pages, width / 2, 10, 0xffffff);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(status, width - 12), width / 2, height - 44, 0xffdd88);
        if (matches.isEmpty()) graphics.drawCenteredString(font, "No matching blocks", width / 2, 60, 0xffffff);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void removed() { NoLimit.feedback = message -> {}; }
}
