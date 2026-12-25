package vn.chuiguong;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Chuột phải: cửa xanh. Ngồi (Shift) + chuột phải: cửa đỏ. */
public class PortalGun extends Item {
    record Door(ServerLevel level, BlockPos low, Direction face) {}

    static final String[] COLORS = {"blue", "red"};
    static final Map<String, Block> BLOCKS = new HashMap<>();   // vd: blue_north_low
    static final Map<UUID, Door[]> DOORS = new HashMap<>();     // cửa của từng người chơi

    public PortalGun(Properties p) { super(p); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel server) shoot(server, player, player.isShiftKeyDown() ? 1 : 0);
        return InteractionResult.SUCCESS;
    }

    static void shoot(ServerLevel level, Player player, int color) {
        HitResult hit = player.pick(64, 0, false);
        if (!(hit instanceof BlockHitResult b) || hit.getType() == HitResult.Type.MISS) return;
        Direction face = b.getDirection();
        if (face.getAxis() == Direction.Axis.Y) return;          // chỉ bắn lên tường
        BlockPos pos = b.getBlockPos().relative(face);
        BlockPos low = fits(level, pos.below(), face) ? pos.below() : pos;
        if (!fits(level, low, face)) return;

        Door[] mine = DOORS.computeIfAbsent(player.getUUID(), k -> new Door[2]);
        remove(mine[color], color);
        String key = COLORS[color] + "_" + face.getName();
        level.setBlockAndUpdate(low, BLOCKS.get(key + "_low").defaultBlockState());
        level.setBlockAndUpdate(low.above(), BLOCKS.get(key + "_high").defaultBlockState());
        mine[color] = new Door(level, low, face);
        level.playSound(null, low, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.5F, color == 0 ? 1.6F : 1.0F);
    }

    // 2 ô đều trống và phía sau là tường
    static boolean fits(ServerLevel level, BlockPos low, Direction face) {
        for (BlockPos p : new BlockPos[] {low, low.above()}) {
            BlockPos wall = p.relative(face.getOpposite());
            if (!level.getBlockState(p).isAir()) return false;
            if (level.getBlockState(wall).getCollisionShape(level, wall).isEmpty()) return false;
        }
        return true;
    }

    static boolean isPortal(Block b) { return BLOCKS.containsValue(b); }

    static void remove(Door d, int color) {
        if (d == null) return;
        for (BlockPos p : new BlockPos[] {d.low(), d.low().above()}) {
            Block at = d.level().getBlockState(p).getBlock();
            if (isPortal(at)) d.level().removeBlock(p, false);
        }
    }

    static void pass(ServerLevel level, Entity e, BlockPos pos) {
        for (Door[] pair : DOORS.values()) {
            for (int c = 0; c < 2; c++) {
                Door in = pair[c], out = pair[1 - c];
                if (in == null || out == null || in.level() != level || out.level() != level) continue;
                if (!pos.equals(in.low()) && !pos.equals(in.low().above())) continue;
                if (!isPortal(level.getBlockState(out.low()).getBlock())) continue;
                BlockPos to = out.low().relative(out.face());
                if (!level.getBlockState(to).getCollisionShape(level, to).isEmpty()) to = out.low();
                e.setPortalCooldown(ChuiGuong.COOLDOWN);
                e.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                ChuiGuong.sound(level, to);
                return;
            }
        }
    }
}
