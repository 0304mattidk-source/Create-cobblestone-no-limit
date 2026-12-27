package dk.matti.nolimit;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.components.EditBox;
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

    private static final int TOP = 60;
    private TypeList rows;
    private record Choice(String id, String label) {}
    private final Screen parent;
    private final List<Choice> blocks;
    private List<Choice> matches = List.of();
    private java.util.Set<String> saved = java.util.Set.of();
    private Button toggle, delete;
    private EditBox search;
    private int left, span, bottom;
    private boolean adding, allowed, waiting = true;
    private String status = "Loading...";

    private GeneratorMenu(Screen parent) {
        super(Component.literal("Generator Types"));
        this.parent = parent;
        blocks = BuiltInRegistries.BLOCK.keySet().stream().filter(Recipes::usable)
            .map(id -> new Choice(id.toString(), BuiltInRegistries.BLOCK.get(id).getName().getString()))
            .sorted(Comparator.comparing(Choice::label)).toList();
    }

    @Override
    protected void init() {
        span = Math.min(370, width - 28);
        left = (width - span) / 2;
        bottom = height - 49;
        rows = addRenderableWidget(new TypeList(minecraft, width - 40, bottom - TOP));
        search = addRenderableWidget(new EditBox(font, left, 26, span, 20, Component.literal("Search")));
        search.setHint(Component.literal("Search by name or ID"));
        setInitialFocus(search);
        search.setMaxLength(256);
        int third = (span - 8) / 3;
        toggle = addRenderableWidget(Button.builder(Component.empty(), b -> {
            adding = !adding;
            status = "";
            search.setValue("");
            filter(true);
            setFocused(search);
        }).bounds(left, height - 27, third, 20).build());
        delete = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> {
            Row row = rows.getSelected();
            if (row != null) submit(row.choice.id, true);
        })
            .bounds(left + third + 4, height - 27, third, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds(left + span - third, height - 27, third, 20).build());
        search.setResponder(query -> filter(true));
        NoLimit.feedback = result -> {
            saved = java.util.Set.copyOf(result.entries());
            allowed = result.allowed();
            if (!result.message().isEmpty()) {
                waiting = false;
                status = result.message().equals("Ready") ? "" : result.message();
            }
            filter(false);
        };
        filter(true);
        PacketDistributor.sendToServer(new NoLimit.Request("", false));
    }

    private void filter(boolean reset) {
        String term = search.getValue().strip().toLowerCase(Locale.ROOT);
        matches = blocks.stream().filter(c -> adding || saved.contains(c.id))
            .filter(c -> c.id.contains(term) || c.label.toLowerCase(Locale.ROOT).contains(term)).toList();
        rows.refresh(reset);
        toggle.setMessage(Component.literal(adding ? "My types" : "+ Add type"));
        toggle.active = !waiting && (allowed || adding);
        delete.visible = !adding;
        delete.active = allowed && !waiting && rows.getSelected() != null;
    }

    private void submit(String id, boolean remove) {
        if (!allowed || waiting || id == null) return;
        waiting = true;
        status = "Saving...";
        delete.active = toggle.active = false;
        PacketDistributor.sendToServer(new NoLimit.Request(id, remove));
    }

    private final class TypeList extends ObjectSelectionList<Row> {
        TypeList(Minecraft client, int width, int height) {
            super(client, width, height, TOP, 32);
            setX(20);
        }

        @Override public int getRowWidth() { return width - 10; }

        void refresh(boolean reset) {
            double scroll = reset ? 0 : getScrollAmount();
            Row old = reset ? null : getSelected();
            setFocused(null);
            clearEntries();
            for (Choice choice : matches) {
                Row row = new Row(choice);
                addEntry(row);
                if (old != null && old.choice.equals(choice)) setSelected(row);
            }
            setClampedScrollAmount(scroll);
        }

        @Override
        public void setSelected(Row row) {
            super.setSelected(row);
            if (delete != null) delete.active = allowed && !waiting && !adding && row != null;
        }
    }

    private final class Row extends ObjectSelectionList.Entry<Row> {
        private final Choice choice;
        private ItemStack icon;

        Row(Choice choice) { this.choice = choice; }

        @Override public Component getNarration() { return Component.literal(choice.label); }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (button != 0 || waiting) return false;
            if (adding && !saved.contains(choice.id)) submit(choice.id, false);
            else if (!adding) status = "";
            return true;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float tick) {
            if (icon == null) {
                var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(choice.id));
                icon = new ItemStack(block.asItem());
            }
            boolean added = adding && saved.contains(choice.id);
            if (!icon.isEmpty()) g.renderItem(icon, left + 4, top + 8);
            g.drawString(font, choice.label, left + 26, top + 7, added ? 0x888888 : 0xFFFFFF);
            g.drawString(font, choice.id, left + 26, top + 18, 0xAAAAAA);
            if (added) g.drawString(font, "✓ Added", left + width - 55, top + 11, 0x55FF55);
        }
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float tick) {
        super.render(g, x, y, tick);
        String heading = adding ? "Add generator" : "Generator Types";
        g.drawCenteredString(font, heading + "  (" + matches.size() + ")", width / 2, 9, 0xfff0cc);
        String hint = !allowed && !waiting ? "OP required to edit" : status.isEmpty()
            ? (adding ? "Click a block to add it" : "Select a type to delete it") : status;
        g.drawCenteredString(font, font.plainSubstrByWidth(hint, span), width / 2, bottom + 7, 0xffdcad);
        if (matches.isEmpty() && !waiting) {
            g.drawCenteredString(font, saved.isEmpty() && !adding ? "No custom types yet" : "No matching blocks",
                width / 2, (TOP + bottom) / 2, 0xbfcbd0);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void removed() { NoLimit.feedback = message -> {}; }
}
