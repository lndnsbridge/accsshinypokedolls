package dev.accs.shinypokedolls;

import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.component.ComponentMap;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class DollGameTests implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
    public void nativeConversionAndProtection(TestContext test) throws Exception {
        var world = test.getWorld();
        var persistencePos = new BlockPos(512, 80, 512);
        if (Boolean.getBoolean("accssp.restart-verify")) {
            var persisted = world.getBlockState(persistencePos);
            test.assertTrue(Registries.BLOCK.getId(persisted.getBlock()).toString().equals("pokeblocks:pokedoll_shiny_bulbasaur_posed"), "shiny variant survives full process restart");
            test.assertTrue(persisted.get(HorizontalFacingBlock.FACING)==Direction.EAST,"facing survives restart");
            var persistedEntity = world.getBlockEntity(persistencePos);
            test.assertTrue(persistedEntity != null && "Restart".equals(persistedEntity.getComponents().get(DataComponentTypes.CUSTOM_NAME).getString()),"components survive restart");
            test.complete();
            return;
        }
        // Vanilla's mock helper permanently overrides isCreative() to true; use a real survival player.
        var data = net.minecraft.server.network.ConnectedClientData.createDefault(
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "DollTest"), false);
        var player = new ServerPlayerEntity(world.getServer(), world, data.gameProfile(), data.syncedOptions());
        var connection = new net.minecraft.network.ClientConnection(net.minecraft.network.NetworkSide.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
        world.getServer().getPlayerManager().onPlayerConnect(connection, player, data);
        var pos = test.getAbsolutePos(new BlockPos(1, 2, 1));
        player.refreshPositionAndAngles(pos.getX()+0.5, pos.getY()-1, pos.getZ()+2, 180, 0);
        player.changeGameMode(GameMode.SURVIVAL);
        var cookie = Registries.ITEM.get(Identifier.of("shinycookie", "star_cookie"));
        test.assertTrue(cookie != net.minecraft.item.Items.AIR, "real cookie registered");
        // Reflection here keeps the test build independent of Cobblemon's newer build-tool metadata.
        // The runtime is the original supplied production JAR, and all API method names below are stable.
        var propertiesClass = Class.forName("com.cobblemon.mod.common.api.pokemon.PokemonProperties");
        var properties = propertiesClass.getConstructor().newInstance();
        propertiesClass.getMethod("setSpecies",String.class).invoke(properties,"snorlax");
        propertiesClass.getMethod("setShiny",Boolean.class).invoke(properties,false);
        var pokemon = propertiesClass.getMethod("create").invoke(properties);
        var pokemonClass = pokemon.getClass();
        var cobblemonClass = Class.forName("com.cobblemon.mod.common.Cobblemon");
        var storage = cobblemonClass.getMethod("getStorage").invoke(cobblemonClass.getField("INSTANCE").get(null));
        var party = storage.getClass().getMethod("getParty",ServerPlayerEntity.class).invoke(storage,player);
        party.getClass().getMethod("add",pokemonClass).invoke(party,pokemon);
        var callbacksClass = Class.forName("com.cobblemon.mod.common.api.callback.PartySelectCallbacks");
        var callbacks = (java.util.Map<?,?>)callbacksClass.getMethod("getCallbacks").invoke(callbacksClass.getField("INSTANCE").get(null));
        var allow = new boolean[] {true};
        var protectedClick = new boolean[] {false};
        PermissionCheckEvent.EVENT.register((source, permission) ->
            permission.equals("accsshinypokedolls.use") ? TriState.of(allow[0]) : TriState.DEFAULT);
        UseBlockCallback.EVENT.register((p, w, hand, hit) ->
            protectedClick[0] && p == player ? ActionResult.FAIL : ActionResult.PASS);
        try {
            // Exercise every native counterpart through the actual mixed-in interaction manager.
            for (var pair : new DollPairs().entries().entrySet()) {
                var normal = Registries.BLOCK.get(Identifier.of("pokeblocks", pair.getKey()));
                var shiny = Registries.BLOCK.get(Identifier.of("pokeblocks", pair.getValue()));
                var state = normal.getDefaultState().with(HorizontalFacingBlock.FACING, Direction.WEST);
                world.setBlockState(pos, state);
                var original = world.getBlockEntity(pos);
                test.assertTrue(original != null, "native block entity " + pair.getKey());
                original.setComponents(ComponentMap.builder().add(DataComponentTypes.CUSTOM_NAME, Text.literal("Preserved")).build());
                player.setStackInHand(Hand.MAIN_HAND, new ItemStack(cookie, 3));
                var hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.SOUTH, pos, false);
                var result = player.interactionManager.interactBlock(player, world, player.getMainHandStack(), Hand.MAIN_HAND, hit);
                test.assertTrue(result.isAccepted(), "conversion accepted " + pair.getKey());
                test.assertTrue(world.getBlockState(pos).isOf(shiny), "native shiny identity " + pair.getKey());
                test.assertTrue(world.getBlockState(pos).get(HorizontalFacingBlock.FACING) == Direction.WEST, "facing preserved");
                test.assertTrue(player.getMainHandStack().getCount() == 2, "exactly one consumed");
                var entity = world.getBlockEntity(pos);
                test.assertTrue("Preserved".equals(entity.getComponents().get(DataComponentTypes.CUSTOM_NAME).getString()), "components preserved");
                var saved = entity.createNbtWithIdentifyingData(world.getRegistryManager());
                var restored = net.minecraft.block.entity.BlockEntity.createFromNbt(pos, world.getBlockState(pos), saved, world.getRegistryManager());
                test.assertTrue(restored != null && restored.getType() == entity.getType(), "native save/load type");
                result = player.interactionManager.interactBlock(player, world, player.getMainHandStack(), Hand.MAIN_HAND, hit);
                test.assertTrue(result.isAccepted() && player.getMainHandStack().getCount() == 2, "repeat click consumes nothing");
                test.assertTrue(world.getBlockEntity(pos) == entity, "already shiny unchanged");
                test.assertFalse(callbacks.containsKey(player.getUuid()),"no party menu on doll clicks");
                // Native loot uses the shiny item, whose BlockItem places the native shiny block again.
                var drops = net.minecraft.block.Block.getDroppedStacks(world.getBlockState(pos), world, pos, entity);
                test.assertTrue(drops.size() == 1 && drops.getFirst().isOf(shiny.asItem()), "shiny drop " + pair.getKey());
            }
            var normal = Registries.BLOCK.get(Identifier.of("pokeblocks", "pokedoll_bulbasaur"));
            var hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.SOUTH, pos, false);
            world.setBlockState(pos, normal.getDefaultState());
            player.setStackInHand(Hand.MAIN_HAND, new ItemStack(cookie, 3));
            allow[0] = false;
            test.assertTrue(player.interactionManager.interactBlock(player,world,player.getMainHandStack(),Hand.MAIN_HAND,hit) == ActionResult.FAIL,"permission denied");
            test.assertTrue(world.getBlockState(pos).isOf(normal) && player.getMainHandStack().getCount()==3,"denial has no side effects");
            allow[0] = true;
            protectedClick[0] = true;
            test.assertTrue(player.interactionManager.interactBlock(player,world,player.getMainHandStack(),Hand.MAIN_HAND,hit)==ActionResult.FAIL,"Fabric protection runs first");
            test.assertTrue(world.getBlockState(pos).isOf(normal) && player.getMainHandStack().getCount()==3,"protection no side effects");
            protectedClick[0] = false;
            player.changeGameMode(GameMode.CREATIVE);
            player.setSneaking(true);
            player.interactionManager.interactBlock(player,world,player.getMainHandStack(),Hand.MAIN_HAND,hit);
            test.assertTrue(player.getMainHandStack().getCount()==3 && !world.getBlockState(pos).isOf(normal),"creative sneaking conversion free");
            player.setSneaking(false);
            player.changeGameMode(GameMode.SURVIVAL);
            world.setBlockState(pos, normal.getDefaultState());
            player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            player.setStackInHand(Hand.OFF_HAND, new ItemStack(cookie, 2));
            player.interactionManager.interactBlock(player,world,player.getOffHandStack(),Hand.OFF_HAND,hit);
            test.assertTrue(player.getOffHandStack().getCount()==1 && !world.getBlockState(pos).isOf(normal),"offhand conversion");
            // Aim the mock player's eyes at the doll to exercise the separate air-use guard.
            player.refreshPositionAndAngles(pos.getX()+0.5,pos.getY()-1,pos.getZ()+2.5,180,0);
            player.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES,
                new Vec3d(pos.getX()+0.5,pos.getY()+0.25,pos.getZ()+0.5));
            test.assertTrue(ShinyPokedolls.blocksAirFallback(player,player.getOffHandStack()),"doll blocks air fallback");
            var before = player.getOffHandStack().getCount();
            test.assertTrue(player.interactionManager.interactItem(player,world,player.getOffHandStack(),Hand.OFF_HAND)==ActionResult.FAIL,"mixed-in air packet cancelled");
            test.assertTrue(player.getOffHandStack().getCount()==before,"fallback consumes nothing");
            test.assertFalse(callbacks.containsKey(player.getUuid()),"no party menu on air fallback");
            test.assertFalse((Boolean)pokemonClass.getMethod("getShiny").invoke(pokemon),"dolls never mutate party Pokemon");
            world.setBlockState(pos, Blocks.AIR.getDefaultState());
            test.assertFalse(ShinyPokedolls.blocksAirFallback(player,player.getOffHandStack()),"air left untouched");
            player.interactionManager.interactItem(player,world,player.getOffHandStack(),Hand.OFF_HAND);
            test.assertTrue(callbacks.containsKey(player.getUuid()),"original real party GUI callback opens on air");
            callbacks.remove(player.getUuid());
            world.setBlockState(pos, Blocks.STONE.getDefaultState());
            test.assertFalse(ShinyPokedolls.blocksAirFallback(player,player.getOffHandStack()),"other blocks left untouched");
            player.interactionManager.interactItem(player,world,player.getOffHandStack(),Hand.OFF_HAND);
            test.assertTrue(callbacks.containsKey(player.getUuid()),"other blocks retain original party GUI behavior");
            callbacks.remove(player.getUuid());
            world.setBlockState(pos, normal.getDefaultState());
            var sendOut = java.util.Arrays.stream(pokemonClass.getMethods()).filter(m -> m.getName().equals("sendOut$default")).findFirst().orElseThrow();
            var pokemonEntity = (net.minecraft.entity.Entity)sendOut.invoke(null,pokemon,world,
                new Vec3d(pos.getX()+0.5,pos.getY()-1,pos.getZ()+1.2),null,null,12,null);
            test.assertFalse(ShinyPokedolls.blocksAirFallback(player,player.getOffHandStack()),"actual Pokemon in front of doll remains usable");
            player.setStackInHand(Hand.OFF_HAND,new ItemStack(cookie,2));
            var configClass = Class.forName("io.github.jaypixl.shinycookie.config.ShinyCookieConfigLoader");
            var config = configClass.getField("CONFIG").get(null);
            var chance = config.getClass().getField("defaultCookieShinyChance");
            var oldChance = chance.getDouble(config);
            try {
                chance.setDouble(config,1.0);
                player.interactionManager.interactItem(player,world,player.getOffHandStack(),Hand.OFF_HAND);
                test.assertTrue((Boolean)pokemonClass.getMethod("getShiny").invoke(pokemon),"original cookie Pokemon conversion remains functional");
                test.assertTrue(player.getOffHandStack().getCount()==1,"original Pokemon cookie consumption retained");
                test.assertTrue(world.getBlockState(pos).isOf(normal),"Pokemon use does not convert doll behind it");
            } finally {
                chance.setDouble(config,oldChance);
                pokemonEntity.discard();
            }
            var persistentNormal = Registries.BLOCK.get(Identifier.of("pokeblocks","pokedoll_bulbasaur_posed"));
            world.setBlockState(persistencePos, persistentNormal.getDefaultState().with(HorizontalFacingBlock.FACING,Direction.EAST));
            world.getBlockEntity(persistencePos).setComponents(ComponentMap.builder().add(DataComponentTypes.CUSTOM_NAME,Text.literal("Restart")).build());
            player.refreshPositionAndAngles(512.5,80,514,180,0);
            player.setStackInHand(Hand.MAIN_HAND,new ItemStack(cookie,2));
            var persistentHit = new BlockHitResult(Vec3d.ofCenter(persistencePos),Direction.SOUTH,persistencePos,false);
            player.interactionManager.interactBlock(player,world,player.getMainHandStack(),Hand.MAIN_HAND,persistentHit);
            test.assertTrue(world.getBlockState(persistencePos).isOf(Registries.BLOCK.get(Identifier.of("pokeblocks","pokedoll_shiny_bulbasaur_posed"))),"restart fixture converted");
            world.getChunkManager().save(true);
            test.complete();
        } finally {
            allow[0] = true;
            protectedClick[0] = false;
            player.discard();
            channel.finishAndReleaseAll();
        }
    }
}
