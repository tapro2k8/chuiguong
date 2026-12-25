package vn.chuiguong;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class ChuiGuong implements ModInitializer {
    static final int MAX = 64;       // khoảng cách tối đa giữa 2 gương
    static final int RANDOM = 24;    // bán kính ném mob của gương dối
    static final int COOLDOWN = 20;  // tick chờ, tránh bị hút qua lại
    static Block mirror, liar;

    @Override
    public void onInitialize() {
        mirror = register("mirror");
        liar = register("lying_mirror");
        registerPortals();
        ServerTickEvents.END_LEVEL_TICK.register(ChuiGuong::tick);
    }

    static Block register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath("chuiguong", name);
        ResourceKey<Block> bk = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> ik = ResourceKey.create(Registries.ITEM, id);
        Block b = Registry.register(BuiltInRegistries.BLOCK, bk, new Block(BlockBehaviour.Properties.of()
                .setId(bk).noCollision().noOcclusion().strength(0.3F).lightLevel(s -> 7)));
        Registry.register(BuiltInRegistries.ITEM, ik, new BlockItem(b, new Item.Properties().setId(ik).useBlockDescriptionPrefix()));
        return b;
    }

    static void registerPortals() {
        for (String c : PortalGun.COLORS)
            for (String f : new String[] {"north", "south", "east", "west"})
                for (String h : new String[] {"low", "high"}) {
                    String name = c + "_" + f + "_" + h;
                    ResourceKey<Block> bk = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("chuiguong", name));
                    PortalGun.BLOCKS.put(name, Registry.register(BuiltInRegistries.BLOCK, bk, new Block(BlockBehaviour.Properties.of()
                            .setId(bk).noCollision().noOcclusion().strength(0.3F).lightLevel(s -> 11))));
                }
        ResourceKey<Item> gk = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("chuiguong", "portal_gun"));
        Registry.register(BuiltInRegistries.ITEM, gk, new PortalGun(new Item.Properties().setId(gk).stacksTo(1)));
    }

    static void tick(ServerLevel level) {
        List<Entity> all = new ArrayList<>();
        level.getAllEntities().forEach(all::add);
        for (Entity e : all) {
            if (!e.isAlive() || e.isPassenger() || e.isVehicle()) continue;
            BlockPos pos = e.blockPosition();
            Block at = level.getBlockState(pos).getBlock();
            boolean portal = PortalGun.isPortal(at);
            if (at != mirror && at != liar && !portal) continue;
            if (e.isOnPortalCooldown()) { e.setPortalCooldown(COOLDOWN); continue; }
            if (portal) PortalGun.pass(level, e, pos);
            else if (at == liar && e instanceof Mob mob) scatter(level, mob);
            else pass(level, e, pos);
        }
    }

    // Tìm gương gần nhất theo 4 hướng ngang, ưu tiên hướng đang nhìn
    static void pass(ServerLevel level, Entity e, BlockPos from) {
        List<Direction> dirs = new ArrayList<>(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST));
        Direction look = e.getDirection();
        dirs.remove(look);
        dirs.add(0, look);
        for (Direction d : dirs) {
            for (int i = 2; i <= MAX; i++) {
                BlockPos to = from.relative(d, i);
                if (!level.isLoaded(to)) break;
                Block b = level.getBlockState(to).getBlock();
                if (b != mirror && b != liar) continue;
                BlockPos out = to.relative(d);
                boolean free = level.getBlockState(out).getCollisionShape(level, out).isEmpty()
                        && level.getBlockState(out.above()).getCollisionShape(level, out.above()).isEmpty();
                BlockPos dest = free ? out : to;
                e.setPortalCooldown(COOLDOWN);
                e.teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
                sound(level, dest);
                return;
            }
        }
    }

    static void scatter(ServerLevel level, Mob mob) {
        var r = mob.getRandom();
        for (int i = 0; i < 16; i++) {
            double x = mob.getX() + r.nextInt(RANDOM * 2 + 1) - RANDOM;
            double y = mob.getY() + r.nextInt(17) - 8;
            double z = mob.getZ() + r.nextInt(RANDOM * 2 + 1) - RANDOM;
            BlockPos to = BlockPos.containing(x, y, z);
            if (!level.isLoaded(to)) continue;
            // cần nền cứng bên dưới và 2 ô trống, không có nước hay dung nham
            if (level.getBlockState(to.below()).getCollisionShape(level, to.below()).isEmpty()) continue;
            if (free(level, to) && free(level, to.above())) {
                mob.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                mob.setPortalCooldown(COOLDOWN);
                sound(level, mob.blockPosition());
                return;
            }
        }
    }

    static boolean free(ServerLevel level, BlockPos p) {
        var s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }

    static void sound(ServerLevel level, BlockPos p) {
        level.playSound(null, p, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.7F, 1.2F);
    }
}
