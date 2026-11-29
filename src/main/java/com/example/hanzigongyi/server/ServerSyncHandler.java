package com.example.hanzigongyi.server;

import com.example.hanzigongyi.network.HanziRequestPayload;
import com.example.hanzigongyi.network.HanziResponsePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class ServerSyncHandler {

    public static void register() {

        // 玩家加入 → 向客户端请求物品名称
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ServerPlayNetworking.send(handler.player, new HanziRequestPayload())
        );

        // 接收客户端回传的名称映射
        ServerPlayNetworking.registerGlobalReceiver(
                HanziResponsePayload.TYPE,
                (payload, context) ->
                        HanziServerData.update(payload.translationKeyToName())
        );
    }
}