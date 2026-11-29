package com.example.hanzigongyi;

import com.example.hanzigongyi.network.HanziRequestPayload;
import com.example.hanzigongyi.network.HanziResponsePayload;
import com.example.hanzigongyi.server.ServerSyncHandler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

public class HanziGongyiMod implements ModInitializer {

	public static final String MOD_ID = "hanzi_gongyi";

	@Override
	public void onInitialize() {

//		// S2C：服务端 → 客户端
//		PayloadTypeRegistry.playS2C().register(
//				HanziRequestPayload.TYPE, HanziRequestPayload.CODEC
//		);
//
//		// C2S：客户端 → 服务端
//		PayloadTypeRegistry.playC2S().register(
//				HanziResponsePayload.TYPE, HanziResponsePayload.CODEC
//		);

		ModItems.initialize();
		ServerSyncHandler.register();
	}
}