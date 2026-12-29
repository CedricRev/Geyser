package org.geysermc.geyser.translator.text;

import net.kyori.adventure.text.Component;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.geysermc.geyser.configuration.GeyserConfig;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.auth.AuthData;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlayerChatTest {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void showAllPlayerChat(boolean enabled) {
        mockSession(context -> {
            var session = context.mockOrSpy(GeyserSession.class);
            var gameplay = context.mock(GeyserConfig.GameplayConfig.class);
            when(context.mockOrSpy(GeyserConfig.class).gameplay()).thenReturn(gameplay);
            when(gameplay.showAllPlayerChat()).thenReturn(enabled);
            var authData = mock(AuthData.class);
            when(authData.xuid()).thenReturn("1");
            when(session.getAuthData()).thenReturn(authData);

            MessageTranslator.handleChatPacket(session, Component.text("hello"), mock(Holder.class),
                Component.empty(), Component.empty(), new UUID(0, 2));

            TextPacket packet = (TextPacket) context.nextPacket();
            assertEquals(enabled ? TextPacket.Type.SYSTEM : TextPacket.Type.CHAT, packet.getType());
            assertEquals(enabled ? "1" : "2", packet.getXuid());
            assertEquals("§rhello", packet.getMessage().toString());
        });
    }
}
