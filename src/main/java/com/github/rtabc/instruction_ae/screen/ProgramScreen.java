package com.github.rtabc.instruction_ae.screen;

import com.github.rtabc.instruction_ae.network.ModNetworkHandler;
import com.github.rtabc.instruction_ae.network.ProgramTextPacket;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLanguage;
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

    private Button quitButton;
    private MultiLineEditBox programEditor;
    protected ProgramScreen(Screen parent, BlockPos blockPos, @NotNull String programText, ProgramLanguage lang) {
        super(Component.translatable("gui.instruction_ae.title.instruction_logistics_controller.program"));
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

        this.quitButton = Button.builder(
                        Component.translatable("gui.instruction_ae.button.instruction_logistics_controller.save_program"),
                        (UnUsedVar) -> {
                            sendMsgAndQuit(programEditor.getValue());
                        })
                .bounds(x, y+166,80,20)
                .build();
        this.addRenderableWidget(quitButton);

        this.programEditor = new MultiLineEditBox(
                this.font,
                x, y,176, 146,
                Component.translatable("gui.instruction_ae.multiline_editbox.instruction_logistics_controller.programming"),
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
            sendMsgAndQuit(programEditor.getValue());
        }
        return super.keyPressed(pKeyCode, pScanCode, pModifiers);
    }

    private void sendMsgAndQuit(String programText){
        if(programText.isEmpty()) return;
        if(programText.equals(this.programText)) return;
        if(programText.length() >= MAX_PROGRAM_TEXT_SIZE) {
            if (this.minecraft != null) {
                if (this.minecraft.player != null) {
                    this.minecraft.player.sendSystemMessage(Component.translatable("warn.instruction_ae.program_text_too_long"));
                }
            }
            return;
        }
        ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.sendToServer(new ProgramTextPacket(this.blockPos,programText,lang));
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }
}
