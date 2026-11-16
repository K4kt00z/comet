package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;

public class GhostHand extends Module {
    private static final double STEP = 0.05;

    private final BoolSetting enderChests = bool("Ender Chests", "Also open ender chests through walls.", true);

    public GhostHand() { super("Ghost Hand", "Lets you open containers through walls.", Category.PLAYER); }

    @SubscribeEvent
    public void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || mc.player == null || mc.level == null || mc.player.isShiftKeyDown()) return;
        if (mc.hitResult instanceof EntityHitResult) return;
        if (mc.hitResult instanceof BlockHitResult bhr && isContainer(bhr.getBlockPos())) return; // vanilla handles it

        Vec3 eyes = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        double range = mc.player.blockInteractionRange();
        BlockPos last = null;
        for (double d = 0; d <= range; d += STEP) {
            Vec3 point = eyes.add(look.scale(d));
            BlockPos pos = BlockPos.containing(point);
            if (pos.equals(last)) continue;
            last = pos;
            if (!isContainer(pos)) continue;

            Direction face = Direction.getNearest(-look.x, -look.y, -look.z);
            var result = mc.gameMode.useItemOn(mc.player, event.getHand(), new BlockHitResult(point, face, pos, false));
            if (result.consumesAction()) mc.player.swing(InteractionHand.MAIN_HAND);
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
    }

    private boolean isContainer(BlockPos pos) {
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (be instanceof EnderChestBlockEntity) return enderChests.get();
        // Chiseled bookshelves are containers, but clicking them takes or places books.
        return be instanceof Container && !(be instanceof ChiseledBookShelfBlockEntity);
    }
}
