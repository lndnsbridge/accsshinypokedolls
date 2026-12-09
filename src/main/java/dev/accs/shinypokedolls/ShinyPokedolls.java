package dev.accs.shinypokedolls;

import dev.mrshawn.pokeblocks.block.custom.PokedollBlock;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ShinyPokedolls implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("ACCSShinyPokedolls");
    private static final Identifier COOKIE = Identifier.of("shinycookie", "star_cookie");
    private static final DollPairs PAIRS = new DollPairs();
    private static Messages messages;

    @Override public void onInitialize() {
        messages = Messages.load();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (!Registries.ITEM.containsId(COOKIE)) throw new IllegalStateException("Shiny Cookie item missing: " + COOKIE);
            for (var pair : PAIRS.entries().entrySet()) {
                for (var path : new String[] {pair.getKey(), pair.getValue()}) {
                    var id = Identifier.of("pokeblocks", path);
                    if (!Registries.BLOCK.containsId(id) || !(Registries.BLOCK.get(id) instanceof PokedollBlock<?>))
                        throw new IllegalStateException("Unsupported Pokeblocks registry: " + id);
                }
            }
            LOGGER.info("Ready: {} native normal/shiny doll pairs", PAIRS.entries().size());
        });
    }

    public static boolean isCookie(ItemStack stack) {
        return !stack.isEmpty() && COOKIE.equals(Registries.ITEM.getId(stack.getItem()));
    }

    public static boolean isDoll(BlockState state) {
        return state.getBlock() instanceof PokedollBlock<?> &&
            Registries.BLOCK.getId(state.getBlock()).getNamespace().equals("pokeblocks");
    }

    /** Called only after Fabric's UseBlockCallback chain has passed. */
    public static ActionResult interact(ServerPlayerEntity player, World level, ItemStack cookie, BlockHitResult hit) {
        if (!isCookie(cookie) || !isDoll(level.getBlockState(hit.getBlockPos()))) return ActionResult.PASS;
        if (!(level instanceof ServerWorld world) || !world.getServer().isOnThread()) return ActionResult.FAIL;
        var pos = hit.getBlockPos();
        if (player.isSpectator() || !player.canModifyBlocks() || !world.canPlayerModifyAt(player, pos)
            || !player.canInteractWithBlockAt(pos, 1.0) || !world.getWorldBorder().contains(pos)
            || !Permissions.check(player, "accsshinypokedolls.use", true)
            || player.getItemCooldownManager().isCoolingDown(cookie.getItem())) {
            Messages.send(player, messages.failure);
            return ActionResult.FAIL;
        }
        var oldState = world.getBlockState(pos);
        var id = Registries.BLOCK.getId(oldState.getBlock());
        if (PAIRS.isShiny(id.getPath())) {
            Messages.send(player, messages.alreadyShiny);
            return ActionResult.SUCCESS;
        }
        var path = PAIRS.target(id.getPath());
        if (path == null) {
            Messages.send(player, messages.failure);
            return ActionResult.FAIL;
        }
        var target = Registries.BLOCK.get(Identifier.of("pokeblocks", path));
        if (!(target instanceof PokedollBlock<?> doll) || world.getBlockEntity(pos) == null) {
            Messages.send(player, messages.failure);
            return ActionResult.FAIL;
        }
        var oldEntity = world.getBlockEntity(pos);
        var replacement = target.getStateWithProperties(oldState);
        BlockEntity prepared;
        try {
            // Prepare and deserialize before changing the world. The native target type supplies its model.
            prepared = doll.createBlockEntity(pos, replacement);
            if (prepared == null) throw new IllegalStateException("Missing target block entity");
            prepared.read(oldEntity.createNbt(world.getRegistryManager()), world.getRegistryManager());
            prepared.setComponents(oldEntity.getComponents());
        } catch (RuntimeException e) {
            LOGGER.error("Cannot prepare shiny doll at {}", pos, e);
            Messages.send(player, messages.failure);
            return ActionResult.FAIL;
        }
        try {
            if (!world.setBlockState(pos, replacement, Block.NOTIFY_ALL)) {
                Messages.send(player, messages.failure);
                return ActionResult.FAIL;
            }
            world.addBlockEntity(prepared);
            prepared.markDirty();
            world.updateListeners(pos, oldState, replacement, Block.NOTIFY_ALL);
        } catch (RuntimeException e) {
            // Preserve the original data on an unexpected replacement failure; no cookie has been consumed.
            try {
                world.setBlockState(pos, oldState, Block.NOTIFY_ALL);
                oldEntity.cancelRemoval();
                world.addBlockEntity(oldEntity);
                oldEntity.markDirty();
                world.updateListeners(pos, replacement, oldState, Block.NOTIFY_ALL);
            } catch (RuntimeException rollback) { e.addSuppressed(rollback); }
            LOGGER.error("Shiny doll replacement failed at {}", pos, e);
            Messages.send(player, messages.failure);
            return ActionResult.FAIL;
        }
        if (!player.isCreative()) cookie.decrement(1);
        player.currentScreenHandler.sendContentUpdates();
        Messages.send(player, messages.success);
        return ActionResult.SUCCESS;
    }

    /** Never converts from an air-use packet, which has not passed block-protection callbacks. */
    public static boolean blocksAirFallback(ServerPlayerEntity player, ItemStack stack) {
        if (!isCookie(stack)) return false;
        double range = player.getBlockInteractionRange();
        var hit = player.raycast(range, 1.0F, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK
            || !isDoll(player.getWorld().getBlockState(block.getBlockPos()))) return false;
        // Leave entity-targeted use intact, including Cobblemon's PokemonSelectingItem path.
        var start = player.getEyePos();
        var delta = player.getRotationVec(1.0F).multiply(range);
        var entity = ProjectileUtil.raycast(player, start, start.add(delta),
            player.getBoundingBox().stretch(delta).expand(1.0),
            e -> !e.isSpectator() && e.canHit(), start.squaredDistanceTo(hit.getPos()));
        return entity == null;
    }
}
