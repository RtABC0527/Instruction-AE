package com.github.rtabc.instruction_ae.client.navigation;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Mod.EventBusSubscriber(modid = InstructionAE.MODID, value = Dist.CLIENT)
public class NavigationRender {

    private static final double NAV_STEP   = 2.0;//distance between two particle
    private static final int    NAV_POINTS = 20;//max number of particle
    private static final int    MAX_PARTICLES_PER_UPDATE = 128;


    private static ItemStack last = ItemStack.EMPTY;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!ClientNavigationManager.isNavigating()) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        ItemStack hold = mc.player.getMainHandItem();
        if (!hold.is(ModItems.MEMORY_CARD.get())) {
            hold = mc.player.getOffhandItem();
        }
        if (hold != last) {
            last = hold;

            if(!hold.is(ModItems.MEMORY_CARD.get())){
                ClientNavigationManager.stop();
                return;
            }
        }

        if (player.tickCount % 10 != 0) return;

        Level level = player.level();
        Vec3 eye = player.getEyePosition();
        List<BlockPos> targets = new ArrayList<>(ClientNavigationManager.getTargets());
        targets.sort(Comparator.comparingDouble(
                pos -> Vec3.atCenterOf(pos).distanceToSqr(player.position())));

        int budget = MAX_PARTICLES_PER_UPDATE;
        for (BlockPos pos : targets) {
            if (budget <= 0) break;
            if (isDirectlyVisible(pos, player, eye)) {
                level.addParticle(ParticleTypes.END_ROD,
                        pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                        0, 0.05, 0);
                budget--;
            } else {
                int count = Math.min(NAV_POINTS, budget);
                for (int i = 0; i < count; i++) {
                    Vec3 particlePos = calcParticlePos(pos, i, player.position());
                    level.addParticle(ParticleTypes.END_ROD,
                            particlePos.x,
                            particlePos.y,
                            particlePos.z,
                            0, 0.05, 0);
                }
                budget -= count;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (!ClientNavigationManager.isNavigating()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        PoseStack pose = event.getPoseStack();
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();

        pose.pushPose();
        pose.translate(-camPos.x, -camPos.y, -camPos.z);

        MultiBufferSource.BufferSource buffer = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer consumer = buffer.getBuffer(RenderType.lines());

        for (BlockPos pos : ClientNavigationManager.getTargets()) {
            AABB box = new AABB(pos).inflate(0.002);
            LevelRenderer.renderLineBox(pose, consumer, box, 1.0f, 0.8f, 0.0f, 1.0f);
        }

        buffer.endBatch(RenderType.lines());
        pose.popPose();
    }




    /**
     * Only calculate particle pos that > d=32
     * @param index which one is going to calculate
     * */
    private static Vec3 calcParticlePos(BlockPos target, int index, Vec3 from) {
        Vec3 to   = Vec3.atCenterOf(target);
        Vec3 dir  = to.subtract(from);
        double len = dir.length();
        if (len < 1.0e-4) return from;

        double offset = Math.min((index + 1) * NAV_STEP, len);
        return from.add(dir.scale(offset / len));
    }

    /**
     * check whether pos can be directly seen by player
     */
    private static boolean isDirectlyVisible(BlockPos pos, LocalPlayer player, Vec3 eye) {
        // render distance
        int renderDistBlocks = Minecraft.getInstance().options.renderDistance().get() * 16;
        double distSqr = eye.distanceToSqr(Vec3.atCenterOf(pos));
        if (distSqr > (double) renderDistBlocks * renderDistBlocks) return false;

        // FOV
        Vec3 toTarget = Vec3.atCenterOf(pos).subtract(eye);
        double dist = toTarget.length();
        if (dist < 1.0e-4) return true;
        Vec3 dir  = toTarget.scale(1.0 / dist);
        Vec3 look = player.getViewVector(1.0f);

        double halfFov = Math.toRadians(Minecraft.getInstance().options.fov().get() / 2.0);
        double angularRadius = Math.atan(0.9 / Math.max(dist, 1.0));
        if (look.dot(dir) < Math.cos(halfFov + angularRadius)) return false;

        // cover
        BlockHitResult hit = player.level().clip(new ClipContext(
                eye, Vec3.atCenterOf(pos),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                player));
        if (hit.getType() == HitResult.Type.MISS) return true;
        return hit.getBlockPos().equals(pos);
    }
}
