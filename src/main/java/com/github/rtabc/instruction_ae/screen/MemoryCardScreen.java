package com.github.rtabc.instruction_ae.screen;

import com.github.rtabc.instruction_ae.client.highlight.ClientHighlightManager;
import com.github.rtabc.instruction_ae.client.navigation.ClientNavigationManager;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.github.rtabc.instruction_ae.item.MemoryCard;
import com.github.rtabc.instruction_ae.network.MemoryCardLabelPacket;
import com.github.rtabc.instruction_ae.network.ModNetworkHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.github.rtabc.instruction_ae.item.MemoryCard.TAG_KEY_LABELS;
import static com.github.rtabc.instruction_ae.item.MemoryCard.TAG_KEY_LABEL_NOW;

public class MemoryCardScreen extends Screen {
    //base size(176*166)
    private static final int BASE_W  = 176;
    private static final int BASE_H  = 166;
    //size range
    private static final int MIN_W    = (int) (BASE_W * 0.5);
    private static final int MIN_H    = (int) (BASE_H * 0.5);
    private static final int MAX_W    = (int) (BASE_W * 1.5);
    private static final int MAX_H    = (int) (BASE_H * 1.5);
    //padding
    private static final int PAD      = 12;
    private static final int GAP      = 4;
    //button height
    private static final int WIDGET_H = 20;
    private static final int ROW_H    = WIDGET_H + GAP;

    private int panelX, panelY, panelW, panelH;

    private static final int MAX_LABELS = 20;

    private final InteractionHand hand;

    private int page    = 1;
    private int maxPage = 1;

    private EditBox searchBox;
    private final Button[] removeLabelButtons = new Button[MAX_LABELS];
    private final Button[] labelButtons = new Button[MAX_LABELS];
    private final Button[] navigateButtons = new Button[MAX_LABELS];
    private Button addLabelButton;
    private Button nextPageButton;
    private Button previousPageButton;

    public MemoryCardScreen(InteractionHand hand) {
        super(Component.literal(""));
        this.hand = hand;
    }

    private ItemStack card() {
        if (minecraft == null || minecraft.player == null) return ItemStack.EMPTY;
        return minecraft.player.getItemInHand(hand);
    }

    private CompoundTag currentTag() {
        ItemStack stack = card();
        return stack.is(ModItems.MEMORY_CARD.get()) ? stack.getOrCreateTag() : new CompoundTag();
    }

    private CompoundTag currentLabels() {
        return currentTag().getCompound(TAG_KEY_LABELS);
    }

    @Override
    protected void init() {
        super.init();

        if(minecraft == null || minecraft.player==null) return;

        Arrays.fill(labelButtons, null);
        Arrays.fill(removeLabelButtons, null);
        Arrays.fill(navigateButtons, null);

        //size
        panelW = Mth.clamp(width - PAD * 2, MIN_W, MAX_W);
        panelH = Mth.clamp(height - PAD * 2, MIN_H, MAX_H);

        //pos
        panelX = (width  - panelW) / 2;
        panelY = (height - panelH) / 2;

        int listTop    = panelY + 2 * ROW_H;
        int listBottom = panelY + panelH - ROW_H;
        int capacity   = Math.max(Math.min(MAX_LABELS, (listBottom - listTop) / ROW_H),1);

        int addW    = 60;
        int searchW = panelW - addW - GAP * 2;

        searchBox = new EditBox(
                this.font, panelX, panelY + WIDGET_H, searchW, WIDGET_H,
                Component.translatable("gui.instruction_ae.button.memory_card.search")
        );
        searchBox.setResponder(
                text -> {
                    page = 1;
                    rebuildLabelList(listTop, capacity);
                }
        );

        addLabelButton = Button.builder(
                Component.translatable("gui.instruction_ae.button.memory_card.add"),
                (b) -> {
                    addSetLabelAndQuit();
                }
        ).bounds(panelX + GAP + searchW, panelY + WIDGET_H, addW, WIDGET_H).build();

        nextPageButton = Button.builder(
                Component.translatable("gui.instruction_ae.button.memory_card.next"),
                (b) -> {
                    page = Mth.clamp(page + 1, 1, maxPage);
                    rebuildLabelList(listTop, capacity);
                }
        ).bounds(panelX + panelW/3*2 - 2*GAP , listBottom , 60, WIDGET_H).build();

        previousPageButton = Button.builder(
                Component.translatable("gui.instruction_ae.button.memory_card.prev"),
                (b) -> {
                    page = Mth.clamp(page - 1, 1, maxPage);
                    rebuildLabelList(listTop, capacity);
                }
        ).bounds(panelX, listBottom, 60, WIDGET_H).build();

        addRenderableWidget(searchBox);
        addRenderableWidget(addLabelButton);
        addRenderableWidget(nextPageButton);
        addRenderableWidget(previousPageButton);

        rebuildLabelList(listTop, capacity);
    }

    private void rebuildLabelList(int listTop, int capacity) {
        // Read the labels again instead of keeping the CompoundTag passed to init(): the item or
        // its NBT can be replaced while the screen is open (server sync, another edit, etc.).
        CompoundTag labelTags = currentLabels();

        for (int i = 0; i < MAX_LABELS; i++) {
            if (labelButtons[i]     != null) removeWidget(labelButtons[i]);
            if (removeLabelButtons[i] != null) removeWidget(removeLabelButtons[i]);
            if (navigateButtons[i]  != null) removeWidget(navigateButtons[i]);
        }
        Arrays.fill(labelButtons, null);
        Arrays.fill(removeLabelButtons, null);
        Arrays.fill(navigateButtons, null);

        List<String> all = new ArrayList<>(labelTags.getAllKeys());
        all.sort(String::compareTo);
        int total = countMatches(all, searchBox.getValue());
        maxPage = Math.max(1, (int) Math.ceil(total / (double) capacity));
        page = Mth.clamp(page, 1, maxPage);

        buildLabelButtons(panelX, listTop, panelW, labelTags, capacity);

        nextPageButton.active     = page < maxPage;
        previousPageButton.active = page > 1;
    }

    private void buildLabelButtons(int left, int top, int panelW, CompoundTag labelTags, int count) {

        List<String> labels = new ArrayList<>(labelTags.getAllKeys());
        labels.sort(String::compareTo);
        int i = 0;
        List<String> pageList = getPage(labels, page, count, searchBox.getValue());
        if(pageList.isEmpty()) {
            searchBox.setTextColor(0xFFFF5555);
            return;
        }else {
            searchBox.setTextColor(EditBox.DEFAULT_TEXT_COLOR);
        }

        for (String label : pageList) {

            labelButtons[i] = Button.builder(
                    Component.literal("%s(%d)".formatted(label, labelTags.getLongArray(label).length)),
                    (b) -> {
                        ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.sendToServer(
                                new MemoryCardLabelPacket(MemoryCardLabelPacket.Action.SELECT, hand, label));
                        if (minecraft != null) {
                            minecraft.setScreen(null);
                        }
                    }
            ).bounds(left, top + i * ROW_H , panelW/3 - 2*GAP, WIDGET_H).build();
            addRenderableWidget(labelButtons[i]);

            removeLabelButtons[i] = Button.builder(
                    Component.translatable("gui.instruction_ae.button.memory_card.remove").withStyle(ChatFormatting.RED),
                    (b) -> {
                        ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.sendToServer(
                                new MemoryCardLabelPacket(MemoryCardLabelPacket.Action.CLEAR, hand, label));
                        if (minecraft != null && minecraft.player != null) {
                            MemoryCard.clearLabel(card(), label);
                        }
                        rebuildLabelList(top, count);
                    }
            ).bounds(left + panelW/3 - GAP, top + i * ROW_H , panelW/3 - 2*GAP, WIDGET_H).build();
            addRenderableWidget(removeLabelButtons[i]);

            boolean navigate = !ClientNavigationManager.isNavigating() || !ClientNavigationManager.getCurrentLabel().equals(label);
            navigateButtons[i] = Button.builder(
                    navigate ?
                            Component.translatable("gui.instruction_ae.button.memory_card.navigate"):
                            Component.translatable("gui.instruction_ae.button.memory_card.cancel_navigation"),
                    (b) -> {
                        ClientNavigationManager.stop();
                        if (navigate) {
                            Set<BlockPos> pos = Arrays.stream(currentLabels().getLongArray(label)).mapToObj(BlockPos::of).collect(Collectors.toUnmodifiableSet());
                            if(!pos.isEmpty()) {
                                ClientHighlightManager.clear();
                                ClientNavigationManager.start(label, pos);
                            }
                        }else {
                            ClientNavigationManager.stop();
                        }
                        if (minecraft != null) {
                            minecraft.setScreen(null);
                            if(minecraft.player != null) {
                                if (navigate) {
                                    minecraft.player.displayClientMessage(Component.translatable("info.instruction_ae.navigating", label), true);
                                }else {
                                    minecraft.player.displayClientMessage(Component.translatable("gui.instruction_ae.button.memory_card.cancel_navigation"), true);

                                    ItemStack hold = card();
                                    if(!hold.is(ModItems.MEMORY_CARD.get())) return;
                                    CompoundTag labels = currentLabels();
                                    Set<String> keys = labels.getAllKeys();

                                    for (String key : keys) {
                                        Arrays.stream(labels.getLongArray(key))
                                                .mapToObj(BlockPos::of)
                                                .filter(p -> {
                                                    if (minecraft.level != null) {
                                                        return minecraft.level.isLoaded(p);
                                                    }
                                                    return false;
                                                })
                                                .forEach(p -> ClientHighlightManager.add(key, p));
                                    }
                                }
                            }
                        }
                    }
            ).bounds(left + panelW/3*2 - 2*GAP, top + i * ROW_H , panelW/3 - 2*GAP, WIDGET_H).build();
            addRenderableWidget(navigateButtons[i]);

            i++;
        }
    }

    @Override
    public void render(@NotNull GuiGraphics pGuiGraphics, int pMouseX, int pMouseY, float pPartialTick) {
        this.renderBackground(pGuiGraphics);
        super.render(pGuiGraphics, pMouseX, pMouseY, pPartialTick);


        pGuiGraphics.drawString(
                this.font,
                Component.translatable("gui.instruction_ae.text.memory_card.label_now", currentTag().getString(TAG_KEY_LABEL_NOW)),
                panelX, panelY, 0xFFFFFFFF
        );

        pGuiGraphics.drawString(
                this.font,
                Component.translatable("gui.instruction_ae.text.memory_card.page", page, maxPage),
                panelX + panelW/3 - GAP, panelY + panelH - ROW_H, 0xFFFFFFFF
        );
    }

    @Override
    public boolean keyPressed(int pKeyCode, int pScanCode, int pModifiers) {
        if (searchBox.isFocused() && pKeyCode == GLFW.GLFW_KEY_ENTER) {
            addSetLabelAndQuit();
            return true;
        }
        return super.keyPressed(pKeyCode, pScanCode, pModifiers);
    }

    @Override
    public void resize(@NotNull Minecraft mc, int w, int h) {
        this.init(mc, w, h);
    }

    private void addSetLabelAndQuit() {
        String name = searchBox.getValue();
        if (name != null && !name.isBlank()) {
            if (minecraft == null || minecraft.player == null) return;
            ItemStack stack = card();
            if (!stack.is(ModItems.MEMORY_CARD.get())) return;
            MemoryCard.addLabel(stack, name);
            MemoryCard.selectLabel(stack, name);
            if (!MemoryCard.hasLabel(stack, name)) {
                minecraft.player.displayClientMessage(
                        Component.translatable("warn.instruction_ae.label_limit_reached"), true);
                return;
            }
            ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.sendToServer(
                    new MemoryCardLabelPacket(MemoryCardLabelPacket.Action.CREATE, hand, name));
        }
        if (this.minecraft != null) this.minecraft.setScreen(null);
    }

    private static List<String> getPage(List<String> labels, int page, int capacity, String search) {
        List<String> list = new ArrayList<>();
        labels.stream().filter(l -> l.contains(search)).skip((long) (page-1) * capacity).limit(capacity).forEach(list::add);
        return list;
    }

    private static int countMatches(List<String> labels, String search) {
        if (search.isEmpty()) return labels.size();
        return (int) labels.stream()
                .filter(l -> l.contains(search))
                .count();
    }
}
