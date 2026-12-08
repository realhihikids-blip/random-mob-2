package dev.randommorph;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

public final class MorphCommand {
	private MorphCommand() {
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("morph")
						.then(Commands.literal("random").executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							MorphManager.morphRandom(player);
							return 1;
						}))
						.then(Commands.literal("reset").executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							MorphManager.reset(player);
							ctx.getSource().sendSuccess(() -> Component.literal("Ты снова игрок"), false);
							return 1;
						}))
						.then(Commands.literal("on").executes(ctx -> {
							MorphManager.setEnabled(true);
							ctx.getSource().sendSuccess(() -> Component.literal("Авто-смена включена"), true);
							return 1;
						}))
						.then(Commands.literal("off").executes(ctx -> {
							MorphManager.setEnabled(false);
							ctx.getSource().sendSuccess(() -> Component.literal("Авто-смена выключена"), true);
							return 1;
						}))
						.then(Commands.literal("interval")
								.then(Commands.argument("seconds", IntegerArgumentType.integer(5, 3600))
										.executes(ctx -> {
											int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
											MorphManager.setInterval(seconds);
											ctx.getSource().sendSuccess(
													() -> Component.literal("Смена моба каждые " + seconds + " сек."), true);
											return 1;
										})))
						.then(Commands.literal("set")
								.then(Commands.argument("mob", StringArgumentType.word())
										.executes(ctx -> {
											ServerPlayer player = ctx.getSource().getPlayerOrException();
											String name = StringArgumentType.getString(ctx, "mob");
											Identifier id = Identifier.withDefaultNamespace(name);
											var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
											if (type.isEmpty() || !MorphManager.candidates().contains(type.get())) {
												ctx.getSource().sendFailure(Component.literal("Такого моба нет: " + name));
												return 0;
											}
											EntityType<?> entityType = type.get();
											if (!MorphManager.morph(player, entityType)) {
												ctx.getSource().sendFailure(Component.literal("Не удалось стать: " + name));
												return 0;
											}
											return 1;
										})))));
	}
}
