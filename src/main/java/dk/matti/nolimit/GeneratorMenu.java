package dk.matti.nolimit;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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

    private static final int TOP = 53, STEP = 36;
    private record Choice(String id, String label) {}
    private final Screen parent;
    private final List<Choice> blocks;
    private List<Choice> matches = List.of();
    private java.util.Set<String> saved = java.util.Set.of();
    private Button toggle, delete;
    private EditBox search;
    private int left, span, bottom, offset;
    private boolean adding, allowed, waiting = true, dragging;
    private String selected, status = "Loading...";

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
        dragging = false;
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
        delete = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> submit(selected, true))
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
        matches = blocks.stream().filter(c -> saved.contains(c.id) != adding)
            .filter(c -> c.id.contains(term) || c.label.toLowerCase(Locale.ROOT).contains(term)).toList();
        if (reset || !saved.contains(selected == null ? "" : selected)) selected = null;
        offset = reset ? 0 : Math.min(offset, limit());
        toggle.setMessage(Component.literal(adding ? "My types" : "+ Add type"));
        toggle.active = !waiting && (allowed || adding);
        delete.visible = !adding;
        delete.active = allowed && !waiting && selected != null;
    }

    private void submit(String id, boolean remove) {
        if (!allowed || waiting || id == null) return;
        waiting = true;
        status = "Saving...";
        delete.active = toggle.active = false;
        PacketDistributor.sendToServer(new NoLimit.Request(id, remove));
    }

    private int limit() { return Math.max(0, matches.size() * STEP - (bottom - TOP)); }
    private int thumb() { return Math.max(14, (bottom - TOP) * (bottom - TOP) / Math.max(1, matches.size() * STEP)); }
    private boolean inside(double x, double y) {
        return x >= left && x < left + span && y >= TOP && y < bottom;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!inside(x, y)) return super.mouseScrolled(x, y, dx, dy);
        offset = Math.clamp(Math.round(offset - dy * STEP), 0, limit());
        return true;
    }

    private void moveThumb(double y) {
        offset = Math.clamp(Math.round((y - TOP - thumb() / 2.0) * limit()
            / Math.max(1, bottom - TOP - thumb())), 0, limit());
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(x, y, button, dx, dy);
        moveThumb(y);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        dragging = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || !inside(x, y)) return super.mouseClicked(x, y, button);
        if (x >= left + span - 8) {
            if (limit() > 0) {
                dragging = true;
                moveThumb(y);
            }
            return true;
        }
        int pos = (int)y - TOP + offset;
        if (pos / STEP >= matches.size() || pos % STEP >= STEP - 3 || waiting || !allowed) return true;
        String id = matches.get(pos / STEP).id;
        if (adding) submit(id, false);
        else {
            selected = id.equals(selected) ? null : id;
            status = "";
            delete.active = selected != null;
        }
        return true;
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
        int right = left + span - 8;
        String tooltip = null;
        g.enableScissor(left, TOP, left + span, bottom);
        for (int i = offset / STEP; i < matches.size(); i++) {
            int top = TOP + i * STEP - offset;
            if (top >= bottom) break;
            Choice c = matches.get(i);
            boolean hover = inside(x, y) && x < right && y >= top && y < top + 33;
            boolean chosen = c.id.equals(selected);
            int accent = chosen ? 0xffffb95f : hover ? 0xff84e5cd : 0xff598b87;
            g.fill(left, top, right, top + 33, accent);
            g.fill(left + 3, top + 1, right - 1, top + 32,
                chosen ? 0xff473626 : hover ? 0xff233e40 : 0xf018232c);
            g.fill(left + 7, top + 4, left + 32, top + 29, 0xff10171c);
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(c.id));
            g.renderItem(block.asItem().getDefaultInstance(), left + 11, top + 8);
            int center = (left + right) / 2;
            int space = right - left - 74;
            g.drawCenteredString(font, font.plainSubstrByWidth(c.label, space), center, top + 6, 0xfff6eb);
            g.pose().pushPose();
            g.pose().translate(center, top + 19, 0);
            g.pose().scale(0.8f, 0.8f, 1);
            g.drawCenteredString(font, font.plainSubstrByWidth(c.id, (int)(space / 0.8f)), 0, 0, 0x9caeb9);
            g.pose().popPose();
            if (chosen || adding) g.drawCenteredString(font, chosen ? "✓" : "+", right - 16, top + 12, accent);
            if (hover && (font.width(c.id) * 0.8 > space || font.width(c.label) > space)) tooltip = c.id;
        }
        if (limit() > 0) {
            int pos = TOP + (bottom - TOP - thumb()) * offset / limit();
            g.fill(right + 3, TOP, right + 8, bottom, 0xaa10171c);
            g.fill(right + 3, pos, right + 8, pos + thumb(), 0xff85c4b5);
        }
        g.disableScissor();
        if (tooltip != null) g.renderTooltip(font, Component.literal(tooltip), x, y);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void removed() { NoLimit.feedback = message -> {}; }
}
