package voice;

import mindustry.mod.*;
import arc.util.Log;
import arc.Core;
import arc.scene.ui.layout.Table;
import arc.scene.ui.Dialog;
import mindustry.ui.Styles;
import arc.scene.ui.Label;
import arc.scene.ui.Button;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

/*
 VoiceChatMod - простая интеграция: в игре появляется UI для голосового чата,
 и стартует "control socket" для связи с локальным внешним клиентом.
 Реальная обработка аудио выполняется внешним Java-клиентом.
*/
public class VoiceChatMod extends Mod {
    private final int controlPort = 5566; // порт для связи мод <-> клиент
    private ServerSocket controlSocket;
    private final ExecutorService ex = Executors.newSingleThreadExecutor();

    @Override
    public void init() {
        Log.info("[VoiceChatPro] Инициализация VoiceChatMod...");
        startControlSocket();
        Core.app.post(() -> addButtonToMainMenu());
    }

    private void startControlSocket() {
        ex.submit(() -> {
            try (ServerSocket ss = new ServerSocket(controlPort)) {
                controlSocket = ss;
                Log.info("[VoiceChatPro] Control socket слушает на порту " + controlPort);
                while (!ss.isClosed()) {
                    Socket s = ss.accept();
                    Log.info("[VoiceChatPro] Контрольное подключение: " + s.getInetAddress());
                    BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                    String line = br.readLine();
                    Log.info("[VoiceChatPro] Сообщение от клиента: " + line);
                    s.close();
                }
            } catch (IOException e) {
                Log.err("[VoiceChatPro] Ошибка control socket: " + e.getMessage());
            }
        });
    }

    private void addButtonToMainMenu() {
        try {
            Button btn = new Button(Styles.clears);
            btn.clicked(() -> showVoiceDialog());
            Core.scene.add(btn);
            btn.add(new Label("🎤 Voice Chat"));
        } catch (Exception e) {
            Log.err("[VoiceChatPro] Не удалось добавить кнопку UI: " + e.getMessage());
        }
    }

    private void showVoiceDialog() {
        Dialog dialog = new Dialog("Voice Chat", Styles.black3) {
            public void result(Object obj) {}
        };
        dialog.cont.pane(table -> {
            table.add("Control port: " + controlPort).row();
            table.add("Запустите включённый клиент (VoiceClient) перед подключением.").row();
            table.add("Если вы — хост, запустите server/VoiceServer на машине-хосте.").row();
        }).row();
        dialog.buttons.button("Закрыть", () -> dialog.hide()).size(220f, 64f);
        dialog.show();
    }

    @Override
    public void dispose() {
        try { if (controlSocket != null) controlSocket.close(); } catch (IOException e) {}
        ex.shutdownNow();
    }
}