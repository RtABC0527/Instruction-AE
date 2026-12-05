package com.github.rtabc.instruction_ae.block;

import appeng.api.upgrades.IUpgradeInventory;
import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import com.github.rtabc.instruction_ae.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class InstructionLogisticsControllerBlock extends Block implements EntityBlock {
    private static final Logger log = LoggerFactory.getLogger(InstructionLogisticsControllerBlock.class);

    public InstructionLogisticsControllerBlock(Properties pProperties) {
        super(pProperties);
    }

    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pPos, @NotNull BlockState pState) {
        return new InstructionLogisticsControllerBlockEntity(pPos,pState);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        if(level.isClientSide()) return null;
        if(type != ModBlockEntities.INSTRUCTION_LOGISTICS_CONTROLLER_BLOCK_ENTITY.get()) return null;

        return InstructionLogisticsControllerBlockEntity::tick;
    }

    @Override
    @NotNull
    public InteractionResult use(@NotNull BlockState pState, Level pLevel, @NotNull BlockPos pPos, @NotNull Player pPlayer, @NotNull InteractionHand pHand, @NotNull BlockHitResult pHit) {
        if (!pLevel.isClientSide()){
            if (pLevel.getBlockEntity(pPos) instanceof InstructionLogisticsControllerBlockEntity host){
                host.openMenu(pPlayer);
            }
        }
        return InteractionResult.sidedSuccess(pLevel.isClientSide());
    }

    @Override
    public void setPlacedBy(@NotNull Level pLevel, @NotNull BlockPos pPos, @NotNull BlockState pState, @Nullable LivingEntity pPlacer, @NotNull ItemStack pStack) {
        super.setPlacedBy(pLevel, pPos, pState, pPlacer, pStack);
        if(pLevel.isClientSide()) return;
        if(!(pPlacer instanceof Player)) return;

        BlockEntity be = pLevel.getBlockEntity(pPos);
        if(be instanceof InstructionLogisticsControllerBlockEntity controllerBlockEntity){
            controllerBlockEntity.setOwnerPlayer((Player) pPlacer);
        }
    }

    @Override
    public void playerWillDestroy(Level pLevel, @NotNull BlockPos pPos, @NotNull BlockState pState, @NotNull Player pPlayer) {
        if(!pLevel.isClientSide() && !pPlayer.isCreative()) {
            BlockEntity be = pLevel.getBlockEntity(pPos);
            if(be instanceof InstructionLogisticsControllerBlockEntity controller){
                ItemStackHandler handler = controller.getItemHandler();
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        Block.popResource(pLevel, pPos, stack.copy());
                        handler.setStackInSlot(i, ItemStack.EMPTY);
                    }
                }

                IUpgradeInventory upgrades = controller.getUpgrades();
                for (int i = 0; i < upgrades.size(); i++) {
                    ItemStack stack = upgrades.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        Block.popResource(pLevel, pPos, stack.copy());
                        upgrades.extractItem(i, stack.getCount(), false);
                    }
                }
            }
        }
        super.playerWillDestroy(pLevel, pPos, pState, pPlayer);
    }
}
