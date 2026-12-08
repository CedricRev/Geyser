/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.translator.protocol.bedrock;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.cloudburstmc.protocol.bedrock.data.skin.SerializedSkin;
import org.cloudburstmc.protocol.bedrock.packet.PlayerSkinPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.entity.type.player.AvatarEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.skin.SkinManager;
import org.geysermc.geyser.skin.SkinProvider;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Translator(packet = PlayerSkinPacket.class)
public class BedrockPlayerSkinTranslator extends PacketTranslator<PlayerSkinPacket> {
    private static final long COOLDOWN_MILLIS = 5000;

    private static final Cache<UUID, Long> LAST_CHANGE = CacheBuilder.newBuilder()
        .expireAfterWrite(1, TimeUnit.MINUTES)
        .build();

    @Override
    public void translate(GeyserSession session, PlayerSkinPacket packet) {
        if (!session.isSpawned() || session.getPlayerEntity() == null) {
            return;
        }

        SerializedSkin skin = packet.getSkin();
        if (!SkinManager.isAllowedLiveSkin(skin)) {
            GeyserImpl.getInstance().getLogger().debug("Ignored in-game skin change from " + session.bedrockUsername());
            return;
        }

        UUID uuid = session.getPlayerEntity().uuid();
        long now = System.currentTimeMillis();
        Long last = LAST_CHANGE.getIfPresent(uuid);
        if (last != null && now - last < COOLDOWN_MILLIS) {
            return;
        }
        LAST_CHANGE.put(uuid, now);

        SerializedSkin liveSkin = skin.toBuilder().trusted(true).build();
        SkinProvider.storeLiveBedrockSkin(uuid, liveSkin);

        for (GeyserSession viewer : GeyserImpl.getInstance().onlineConnections()) {
            viewer.ensureInEventLoop(() -> {
                AvatarEntity entity = viewer.getEntityCache().getEntityByUuid(uuid) instanceof AvatarEntity avatar
                    ? avatar : viewer.getEntityCache().getPlayerEntity(uuid);
                if (entity != null) {
                    SkinManager.sendLiveSkinPacket(viewer, entity, liveSkin);
                }
            });
        }
    }
}
