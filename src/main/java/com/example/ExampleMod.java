package com.example;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExampleMod implements ModInitializer {
	public static final String MOD_ID = "drill-remote";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<Item> REMOTE_KEY =
			ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, "drill_remote"));

	public static final Item DRILL_REMOTE = Registry.register(
			BuiltInRegistries.ITEM,
			REMOTE_KEY,
			new DrillRemoteItem(new Item.Properties().setId(REMOTE_KEY).stacksTo(1))
	);

	// Players who already got the remote in this session (the datapack gave it once)
	private static final Set<UUID> GIVEN = new HashSet<>();

	@Override
	public void onInitialize() {
		ServerTickEvents.END_SERVER_TICK.register(DrillCore::tick);

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (GIVEN.add(player.getUUID())) {
				player.getInventory().add(new ItemStack(DRILL_REMOTE));
				player.sendSystemMessage(Component.literal("You got the Drill Remote! Hold it and right-click."));
			}
		});

		LOGGER.info("Drill Remote loaded!");
	}
}
