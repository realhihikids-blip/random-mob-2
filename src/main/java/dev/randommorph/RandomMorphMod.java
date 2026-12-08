package dev.randommorph;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RandomMorphMod implements ModInitializer {
	public static final String MOD_ID = "randommorph";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		MorphManager.init();
		MorphCommand.init();
		LOGGER.info("Random Morph loaded");
	}
}
