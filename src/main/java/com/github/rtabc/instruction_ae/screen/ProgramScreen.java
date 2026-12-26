package com.github.rtabc.instruction_ae.screen;

import com.github.rtabc.instruction_ae.network.ModNetworkHandler;
import com.github.rtabc.instruction_ae.network.ProgramTextPacket;
import com.github.rtabc.instruction_ae.program.langs.ProgramLanguage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import static com.github.rtabc.instruction_ae.network.ProgramTextPacket.MAX_PROGRAM_TEXT_SIZE;

public class ProgramScreen extends Screen {

    private final Screen parent;
    private final BlockPos blockPos;
    private final String programText;
    private final ProgramLanguage lang;

    private Button saveButton;
    private Button cancelButton;
    private MultiLineEditBox programEditor;
    protected ProgramScreen(Screen parent, BlockPos blockPos, @NotNull String programText, ProgramLanguage lang) {
        super(Component.translatable("gui.instruction_ae.title.logistics_controller.program"));
        this.parent = parent;
        this.blockPos = blockPos;
        this.programText = programText;
        this.lang = lang;
    }

    @Override
    protected void init() {
        super.init();

        int x = (width-176) / 2;
        int y = (height-166) / 2;

        this.saveButton = Button.builder(
                        Component.translatable("gui.instruction_ae.button.logistics_controller.save_program"),
                        (UnUsedVar) -> {
                            saveAndQuit();
                        })
                .bounds(x, y+166,80,20)
                .build();
        this.addRenderableWidget(saveButton);

        this.cancelButton = Button.builder(
                        Component.translatable("gui.instruction_ae.button.logistics_controller.cancel_program"),
                        (UnUsedVar) -> closeToParent())
                .bounds(x+96, y+166,80,20)
                .build();
        this.addRenderableWidget(cancelButton);

        this.programEditor = new MultiLineEditBox(
                this.font,
                x, y,176, 146,
                Component.translatable("gui.instruction_ae.multiline_editbox.logistics_controller.programming"),
                Component.literal("")
        );
        programEditor.setValue(programText);
        this.addRenderableWidget(programEditor);
    }


    @Override
    public void render(@NotNull GuiGraphics pGuiGraphics, int pMouseX, int pMouseY, float pPartialTick) {
        this.renderBackground(pGuiGraphics);
        super.render(pGuiGraphics, pMouseX, pMouseY, pPartialTick);
    }

    @Override
    public boolean keyPressed(int pKeyCode, int pScanCode, int pModifiers) {
        if(pKeyCode == GLFW.GLFW_KEY_ESCAPE){
            saveAndQuit();
            return true;
        }
        return super.keyPressed(pKeyCode, pScanCode, pModifiers);
    }

    private boolean saveAndQuit() {
        String programText = programEditor.getValue();
        if (programText.length() >= MAX_PROGRAM_TEXT_SIZE) {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.sendSystemMessage(Component.translatable("warn.instruction_ae.program_text_too_long"));
            }
            return false;
        }
        if (!programText.equals(this.programText)) {
            ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.sendToServer(new ProgramTextPacket(this.blockPos, programText, lang));
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.displayClientMessage(Component.translatable("info.instruction_ae.program_saved"), true);
            }
        }
        closeToParent();
        return true;
    }

    private void closeToParent() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }
}
