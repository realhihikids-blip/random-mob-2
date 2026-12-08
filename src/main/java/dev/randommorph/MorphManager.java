package dev.randommorph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MorphManager {
	private static final double PLAYER_HEIGHT = 1.8;

	/**
	 * If the Identity 2 mod is installed, it draws the mob model and handles health, size and abilities.
	 * We only pick the mob and tell Identity to morph the player.
	 */
	private static final boolean IDENTITY = FabricLoader.getInstance().isModLoaded("identity2");

	/** Mobs that are never picked by the random roll. */
	private static final Set<String> EXCLUDED = Set.of(
			"player", "armor_stand", "ender_dragon", "giant");

	/** Mobs that get slow falling (they "flap" instead of falling fast). */
	private static final Set<String> FLOATY = Set.of(
			"chicken", "parrot", "bat", "bee", "allay", "phantom", "vex");

	private static final Map<UUID, EntityType<?>> MORPHS = new HashMap<>();
	private static final Map<UUID, Long> ABILITY_READY = new HashMap<>();

	private static boolean enabled = true;
	private static int intervalTicks = 60 * 20; // 1 minute by default
	private static int timer = 0;
	private static long tickCount = 0;

	private MorphManager() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(MorphManager::onTick);

		// Attributes are saved with the player, so after a restart clear any leftover morph.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (!IDENTITY) {
				reset(handler.getPlayer());
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			MORPHS.remove(handler.getPlayer().getUUID());
			ABILITY_READY.remove(handler.getPlayer().getUUID());
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			MORPHS.remove(oldPlayer.getUUID());
			MORPHS.remove(newPlayer.getUUID());
		});

		// Enderman ability: right click with an empty hand to teleport where you look.
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!IDENTITY
					&& hand == InteractionHand.MAIN_HAND
					&& player instanceof ServerPlayer sp
					&& player.getItemInHand(hand).isEmpty()
					&& isMorph(sp, "enderman")) {
				teleportAbility(sp);
			}
			return InteractionResult.PASS;
		});
	}

	// ---------------------------------------------------------------- settings

	public static void setInterval(int seconds) {
		intervalTicks = Math.max(5, seconds) * 20;
		timer = 0;
	}

	public static int getIntervalSeconds() {
		return intervalTicks / 20;
	}

	public static void setEnabled(boolean value) {
		enabled = value;
		timer = 0;
	}

	public static boolean isEnabled() {
		return enabled;
	}

	// ------------------------------------------------------------------- timer

	private static void onTick(MinecraftServer server) {
		tickCount++;

		if (enabled && ++timer >= intervalTicks) {
			timer = 0;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				morphRandom(player);
			}
		}

		if (!IDENTITY && tickCount % 20 == 0) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				EntityType<?> type = MORPHS.get(player.getUUID());
				if (type != null) {
					applyPassives(player, type);
				}
			}
		}
	}

	// ------------------------------------------------------------------- morph

	public static List<EntityType<?>> candidates() {
		List<EntityType<?>> list = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (EXCLUDED.contains(idOf(type)) || !DefaultAttributes.hasSupplier(type)) {
				continue;
			}
			if (!supplierOf(type).hasAttribute(Attributes.MAX_HEALTH)) {
				continue;
			}
			list.add(type);
		}
		return list;
	}

	public static void morphRandom(ServerPlayer player) {
		List<EntityType<?>> list = candidates();
		if (list.isEmpty()) {
			return;
		}
		// With Identity some mobs are not supported, so try a few times.
		int attempts = IDENTITY ? 25 : 1;
		for (int i = 0; i < attempts; i++) {
			EntityType<?> type = list.get(player.getRandom().nextInt(list.size()));
			if (morph(player, type)) {
				return;
			}
		}
	}

	public static boolean morph(ServerPlayer player, EntityType<?> type) {
		if (IDENTITY) {
			return morphWithIdentity(player, type);
		}

		AttributeSupplier base = supplierOf(type);

		double health = base.hasAttribute(Attributes.MAX_HEALTH) ? base.getBaseValue(Attributes.MAX_HEALTH) : 20.0;
		double damage = base.hasAttribute(Attributes.ATTACK_DAMAGE) ? base.getBaseValue(Attributes.ATTACK_DAMAGE) : 1.0;
		double scale = Mth.clamp(type.getDimensions().height() / PLAYER_HEIGHT, 0.25, 4.0);

		clearEffects(player);
		setBase(player, Attributes.MAX_HEALTH, health);
		setBase(player, Attributes.ATTACK_DAMAGE, Math.max(1.0, damage));
		setBase(player, Attributes.SCALE, scale);
		player.setHealth(player.getMaxHealth());

		MORPHS.put(player.getUUID(), type);
		player.sendSystemMessage(Component.literal("Ты теперь: ").append(type.getDescription()), true);
		applyPassives(player, type);
		return true;
	}

	private static boolean morphWithIdentity(ServerPlayer player, EntityType<?> type) {
		String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
		if (!runCommandAs(player, "identity morph " + id)) {
			return false;
		}
		MORPHS.put(player.getUUID(), type);
		player.sendSystemMessage(Component.literal("Ты теперь: ").append(type.getDescription()), true);
		return true;
	}

	/** Runs a command as the player, with server permissions. Returns true if it succeeded. */
	private static boolean runCommandAs(ServerPlayer player, String command) {
		MinecraftServer server = ((ServerLevel) player.level()).getServer();
		try {
			int result = server.getCommands().getDispatcher().execute(
					"execute as " + player.getStringUUID() + " run " + command,
					server.createCommandSourceStack());
			return result > 0;
		} catch (CommandSyntaxException e) {
			return false;
		}
	}

	public static void reset(ServerPlayer player) {
		MORPHS.remove(player.getUUID());
		if (IDENTITY) {
			runCommandAs(player, "identity clear");
			return;
		}
		clearEffects(player);
		setBase(player, Attributes.MAX_HEALTH, 20.0);
		setBase(player, Attributes.ATTACK_DAMAGE, 1.0);
		setBase(player, Attributes.SCALE, 1.0);
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	private static String idOf(EntityType<?> type) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
	}

	private static boolean isMorph(ServerPlayer player, String path) {
		EntityType<?> type = MORPHS.get(player.getUUID());
		return type != null && path.equals(idOf(type));
	}

	@SuppressWarnings("unchecked")
	private static AttributeSupplier supplierOf(EntityType<?> type) {
		return DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
	}

	private static void setBase(ServerPlayer player, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	// --------------------------------------------------------------- abilities

	private static void applyPassives(ServerPlayer player, EntityType<?> type) {
		MobCategory category = type.getCategory();
		boolean aquatic = category == MobCategory.WATER_CREATURE
				|| category == MobCategory.WATER_AMBIENT
				|| category == MobCategory.UNDERGROUND_WATER_CREATURE
				|| category == MobCategory.AXOLOTLS;

		if (aquatic) {
			player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 100, 0, false, false));
			if (!player.isInWater()) {
				// Fish out of water slowly die.
				ServerLevel level = (ServerLevel) player.level();
				player.hurtServer(level, level.damageSources().dryOut(), 1.0F);
			}
		}
		if (type.fireImmune()) {
			player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100, 0, false, false));
		}
		if (FLOATY.contains(idOf(type))) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
		}
	}

	private static void clearEffects(ServerPlayer player) {
		player.removeEffect(MobEffects.WATER_BREATHING);
		player.removeEffect(MobEffects.FIRE_RESISTANCE);
		player.removeEffect(MobEffects.SLOW_FALLING);
	}

	private static void teleportAbility(ServerPlayer player) {
		long ready = ABILITY_READY.getOrDefault(player.getUUID(), 0L);
		if (tickCount < ready) {
			return;
		}
		ABILITY_READY.put(player.getUUID(), tickCount + 20);

		HitResult hit = player.pick(32.0, 1.0F, false);
		Vec3 target;
		if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
			target = Vec3.atBottomCenterOf(blockHit.getBlockPos().relative(blockHit.getDirection()));
		} else {
			target = hit.getLocation();
		}
		player.teleportTo(target.x, target.y, target.z);
	}
}
