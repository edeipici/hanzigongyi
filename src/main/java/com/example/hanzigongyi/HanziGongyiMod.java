package com.example.hanzigongyi;

import com.example.hanzigongyi.item.ModItems;
import net.fabricmc.api.ModInitializer;

public class HanziGongyiMod implements ModInitializer {

	public static final String MOD_ID = "hanzigongyi";

	@Override
	public void onInitialize() {
		ModMappings.initialize();
		ModItems.initialize();
	}
}