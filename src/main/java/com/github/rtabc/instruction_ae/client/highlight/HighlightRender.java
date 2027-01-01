package com.github.rtabc.instruction_ae.client.highlight;

import com.github.rtabc.instruction_ae.client.setup.ModRenderTypes;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;
import static com.github.rtabc.instruction_ae.item.MemoryCard.TAG_KEY_LABELS;

@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public class HighlightRender {
    private static final Logger log = LoggerFactory.getLogger(HighlightRender.class);

    private static double FOV = 70.0;
    private static Item lastItem = Items.AIR;
    private static CompoundTag lastLabels;

    private static final int MAX_LABELS_RENDERED = 200;

    private static void renderFilledBox(VertexConsumer vc, PoseStack.Pose pose, AABB box,
                                        float r, float g, float b, float a) {
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;

        // down (-Y)
        addVertex(vc, pose, x1, y1, z1, r, g, b, a);
        addVertex(vc, pose, x2, y1, z1, r, g, b, a);
        addVertex(vc, pose, x2, y1, z2, r, g, b, a);
        addVertex(vc, pose, x1, y1, z2, r, g, b, a);

        // up (+Y)
        addVertex(vc, pose, x1, y2, z2, r, g, b, a);
        addVertex(vc, pose, x2, y2, z2, r, g, b, a);
        addVertex(vc, pose, x2, y2, z1, r, g, b, a);
        addVertex(vc, pose, x1, y2, z1, r, g, b, a);

        // north (-Z)
        addVertex(vc, pose, x1, y1, z1, r, g, b, a);
        addVertex(vc, pose, x1, y2, z1, r, g, b, a);
        addVertex(vc, pose, x2, y2, z1, r, g, b, a);
        addVertex(vc, pose, x2, y1, z1, r, g, b, a);

        // south (+Z)
        addVertex(vc, pose, x2, y1, z2, r, g, b, a);
        addVertex(vc, pose, x2, y2, z2, r, g, b, a);
        addVertex(vc, pose, x1, y2, z2, r, g, b, a);
        addVertex(vc, pose, x1, y1, z2, r, g, b, a);

        // east (-X)
        addVertex(vc, pose, x1, y1, z2, r, g, b, a);
        addVertex(vc, pose, x1, y2, z2, r, g, b, a);
        addVertex(vc, pose, x1, y2, z1, r, g, b, a);
        addVertex(vc, pose, x1, y1, z1, r, g, b, a);

        // west (+X)
        addVertex(vc, pose, x2, y1, z1, r, g, b, a);
        addVertex(vc, pose, x2, y2, z1, r, g, b, a);
        addVertex(vc, pose, x2, y2, z2, r, g, b, a);
        addVertex(vc, pose, x2, y1, z2, r, g, b, a);
    }

    private static void addVertex(VertexConsumer vc, PoseStack.Pose pose,
                                  float x, float y, float z,
                                  float r, float g, float b, float a) {
        vc.vertex(pose.pose(), x, y, z).color(r, g, b, a).endVertex();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (mc.level == null) return;

        ItemStack hold = mc.player.getMainHandItem();
        if (!hold.is(ModItems.MEMORY_CARD.get())) {
            hold = mc.player.getOffhandItem();
        }
        Item item = hold.getItem();
        boolean isCard = item == ModItems.MEMORY_CARD.get();
        CompoundTag labels = isCard
                ? (hold.getTag() == null ? new CompoundTag() : hold.getTag().getCompound(TAG_KEY_LABELS))
                : null;
        if (item != lastItem || !Objects.equals(labels, lastLabels)) {
            lastItem = item;
            lastLabels = labels == null ? null : labels.copy();
            ClientHighlightManager.clear();
            if (isCard) {
                for (String key : labels.getAllKeys()) {
                    Set<BlockPos> pos = Arrays.stream(labels.getLongArray(key))
                            .mapToObj(BlockPos::of)
                            .collect(Collectors.toUnmodifiableSet());
                    ClientHighlightManager.setAll(key, pos);
                }
            }
        }

        Set<BlockPos> blockPosSet = new HashSet<>();
        for (BlockPos pos : ClientHighlightManager.getAll()) {
            if (mc.level.isLoaded(pos)) {
                blockPosSet.add(pos);
            }
        }
        if (blockPosSet.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);

        // fill faces
        VertexConsumer fill = bufferSource.getBuffer(ModRenderTypes.highlightFace());
        for (BlockPos pos : blockPosSet) {
            AABB box = new AABB(pos).inflate(0.02);
            renderFilledBox(fill, poseStack.last(),  box, 0.6f, 0.2f, 1.0f, 0.25f);
        }
        bufferSource.endBatch(ModRenderTypes.highlightFace());

        // draw borders
        VertexConsumer line = bufferSource.getBuffer(RenderType.lines());
        for (BlockPos pos : blockPosSet) {
            AABB box = new AABB(pos).inflate(0.02);
            LevelRenderer.renderLineBox(poseStack, line, box, 0.7f, 0.4f, 1.0f, 1.0f);
        }
        bufferSource.endBatch(RenderType.lines());

        poseStack.popPose();
    }


    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null) return;
        if (ClientHighlightManager.size() == 0) return;

        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 eye = cam.getPosition();
        Vec3 look = new Vec3(cam.getLookVector());
        Vec3 up = new Vec3(cam.getUpVector());
        Vec3 right = new Vec3(cam.getLeftVector());

        int guiW = mc.getWindow().getGuiScaledWidth();
        int guiH = mc.getWindow().getGuiScaledHeight();
        double fov = Math.toRadians(FOV);
        double halfTan = Math.tan(fov / 2);
        double aspect = (double) mc.getWindow().getWidth() / mc.getWindow().getHeight();

        GuiGraphics g = event.getGuiGraphics();
        int rendered = 0;
        double renderDistanceBlocks = mc.options.renderDistance().get() * 16.0;

        for (Map.Entry<BlockPos, Set<String>> entry : ClientHighlightManager.toPosLabelsMap().entrySet()) {
            if(rendered >= MAX_LABELS_RENDERED) return;
            BlockPos pos =  entry.getKey();
            if (!mc.level.isLoaded(pos)) continue;
            Set<String> labels = entry.getValue();

            Vec3 worldPos = Vec3.atCenterOf(pos).add(0, 1.0, 0);
            Vec3 rel = worldPos.subtract(eye);

            double distSq = rel.lengthSqr();
            if (distSq > renderDistanceBlocks * renderDistanceBlocks) continue;

            double depth = rel.dot(look);
            if (depth <= 0.1) continue;

            double ndcX = rel.dot(right) / (depth * halfTan * aspect);
            double ndcY = rel.dot(up)    / (depth * halfTan);
            if (Math.abs(ndcX) > 1.0 || Math.abs(ndcY) > 1.0) continue;

            int sx = (int) (( ndcX * 0.5 + 0.5) * guiW);
            int sy = (int) ((-ndcY * 0.5 + 0.5) * guiH);

            float scale = Mth.clamp((float) (16.0 / Math.sqrt(distSq)), 0.5f, 1.75f);

            float alpha = Mth.clamp(1.0f - (float) Math.sqrt(distSq) / 64.0f, 0.35f, 1.0f);
            int bgA     = (int) (alpha * 120) << 24;
            int textCol = ((int) (alpha * 255) << 24) | 0xFFFFFF;

            List<String> labelList = new ArrayList<>(labels);
            labelList.sort(String::compareTo);

            g.pose().pushPose();
            g.pose().translate(sx, sy, 0);
            g.pose().scale(scale, scale, 1);

            for (int li = 0; li < labelList.size(); li++) {
                String text = labelList.get(li);
                int textW = mc.font.width(text);
                int drawY = li * 10;

                g.fill(-textW/2 - 2, drawY - 1,
                        textW/2 + 2, drawY + 10, bgA);
                g.drawString(mc.font, text, -textW/2, drawY, textCol, true);
            }

            g.pose().popPose();

            rendered++;
        }
    }

    @SubscribeEvent
    public static void onComputeFOV(ViewportEvent.ComputeFov event){
        FOV = event.getFOV();
    }
}
