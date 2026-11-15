package dev.comet.client.module.modules.world;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.util.InvUtil;
import dev.comet.client.util.PlayerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class Scaffold extends Module {
    private final BoolSetting rotate = bool("Rotate", "Face the block you place against (server-side).", true);
    private final BoolSetting tower = bool("Tower", "Move up quickly while holding jump.", true);
    private final BoolSetting switchBack = bool("Switch Back", "Return to your previous hotbar slot afterwards.", true);

    public Scaffold() { super("Scaffold", "Places blocks under you as you walk.", Category.WORLD); }

    @Override
    public void onTick() {
        BlockPos below = PlayerUtil.below();
        if (!mc.level.getBlockState(below).canBeReplaced()) return;

        int slot = InvUtil.find(s -> s.getItem() instanceof BlockItem bi
                && !(bi.getBlock() instanceof FallingBlock) && bi.getBlock().defaultBlockState().isCollisionShapeFullBlock(mc.level, below), true);
        if (slot == -1) return;

        // find a neighbour to place against
        for (Direction d : Direction.values()) {
            BlockPos neighbour = below.relative(d);
            if (mc.level.getBlockState(neighbour).canBeReplaced()) continue;
            Direction face = d.getOpposite();
            Vec3 hitVec = Vec3.atCenterOf(neighbour).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));

            int prev = mc.player.getInventory().selected;
            InvUtil.selectHotbar(slot);
            if (rotate.get()) {
                float[] rot = PlayerUtil.rotationsTo(hitVec);
                mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], mc.player.onGround()));
            }
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hitVec, face, neighbour, false));
            mc.player.swing(InteractionHand.MAIN_HAND);
            if (switchBack.get()) InvUtil.selectHotbar(prev);

            if (tower.get() && mc.options.keyJump.isDown() && !PlayerUtil.isMoving()) {
                mc.player.setDeltaMovement(0, 0.42, 0);
            }
            return;
        }
    }
}
