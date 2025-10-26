import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/*
 VoiceClientGUI - Swing client with Push-To-Talk button and mic selection.
 Protocol:
 - Connect to server: host:port
 - Send username line terminated with \\n
 - Then send frames as [int len][bytes]
 - Incoming frames: [short nameLen][name bytes][int len][bytes]
*/
public class VoiceClientGUI extends JFrame {
    private JComboBox<Mixer.Info> micList;
    private JTextField serverField, portField, nameField;
    private JButton connectBtn, pttBtn;
    private JSlider volumeSlider;
    private volatile boolean connected = false;
    private Socket socket;
    private DataOutputStream dout;
    private DataInputStream din;
    private TargetDataLine micLine;
    private SourceDataLine speakerLine;
    private ExecutorService pool = Executors.newFixedThreadPool(2);
    private volatile boolean sending = false;

    public VoiceClientGUI() {
        super("Voice Client");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(460, 240);
        setLayout(new BorderLayout());

        JPanel top = new JPanel(new GridLayout(3,2));
        top.add(new JLabel("Server IP:"));
        serverField = new JTextField("localhost");
        top.add(serverField);
        top.add(new JLabel("Port:"));
        portField = new JTextField("5555");
        top.add(portField);
        top.add(new JLabel("Name:"));
        nameField = new JTextField(System.getProperty("user.name", "Player"));
        top.add(nameField);
        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new FlowLayout());
        micList = new JComboBox<>(getMicrophones());
        center.add(new JLabel("Microphone:"));
        center.add(micList);

        volumeSlider = new JSlider(0, 200, 100);
        center.add(new JLabel("Volume:"));
        center.add(volumeSlider);

        add(center, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout());
        connectBtn = new JButton("Connect");
        connectBtn.addActionListener(e -> { if(!connected) connect(); else disconnect(); });
        bottom.add(connectBtn);

        pttBtn = new JButton("Push-To-Talk (hold)");
        pttBtn.addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) { startSending(); }
            public void mouseReleased(MouseEvent e) { stopSending(); }
        });
        bottom.add(pttBtn);

        add(bottom, BorderLayout.SOUTH);

        setVisible(true);
    }

    private Mixer.Info[] getMicrophones() {
        Mixer.Info[] infos = AudioSystem.getMixerInfo();
        ArrayList<Mixer.Info> mics = new ArrayList<>();
        for (Mixer.Info info : infos) {
            Mixer mixer = AudioSystem.getMixer(info);
            Line.Info[] lines = mixer.getTargetLineInfo();
            if (lines != null && lines.length > 0) {
                mics.add(info);
            }
        }
        return mics.toArray(new Mixer.Info[0]);
    }

    private void connect() {
        String host = serverField.getText().trim();
        int port = Integer.parseInt(portField.getText().trim());
        String name = nameField.getText().trim();
        try {
            socket = new Socket(host, port);
            dout = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            din = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            // send username line
            dout.write((name + "\\n").getBytes("UTF-8"));
            dout.flush();
            setupAudio();
            connected = true;
            connectBtn.setText("Disconnect");
            startReceiver();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to connect: " + ex.getMessage());
            ex.printStackTrace();
        }
    }

    private void disconnect() {
        try { connected = false; if (socket != null) socket.close(); } catch (IOException e) {}
        connectBtn.setText("Connect");
    }

    private void setupAudio() throws LineUnavailableException {
        float sampleRate = 16000f;
        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
        Mixer.Info info = (Mixer.Info) micList.getSelectedItem();
        if (info == null) info = AudioSystem.getMixerInfo()[0];
        Mixer mixer = AudioSystem.getMixer(info);
        DataLine.Info micInfo = new DataLine.Info(TargetDataLine.class, format);
        micLine = (TargetDataLine) mixer.getLine(micInfo);
        micLine.open(format);
        micLine.start();

        DataLine.Info spInfo = new DataLine.Info(SourceDataLine.class, format);
        speakerLine = (SourceDataLine) AudioSystem.getLine(spInfo);
        speakerLine.open(format);
        speakerLine.start();
    }

    private void startSending() {
        if (!connected || sending) return;
        sending = true;
        pool.submit(() -> {
            byte[] buf = new byte[3200];
            try {
                while (sending) {
                    int r = micLine.read(buf, 0, buf.length);
                    if (r <= 0) continue;
                    synchronized(dout) {
                        dout.writeInt(r);
                        dout.write(buf, 0, r);
                        dout.flush();
                    }
                }
            } catch (IOException e) {
                e.printStackTrace();
                sending = false;
            }
        });
    }

    private void stopSending() {
        sending = false;
    }

    private void startReceiver() {
        pool.submit(() -> {
            try {
                while (connected) {
                    short nameLen = din.readShort();
                    byte[] nameB = new byte[nameLen];
                    din.readFully(nameB);
                    String from = new String(nameB, "UTF-8");
                    int len = din.readInt();
                    byte[] audio = new byte[len];
                    din.readFully(audio);
                    float vol = volumeSlider.getValue() / 100f;
                    byte[] adjusted = adjustVolume(audio, vol);
                    speakerLine.write(adjusted, 0, adjusted.length);
                }
            } catch (IOException e) {
                e.printStackTrace();
                connected = false;
            }
        });
    }

    private byte[] adjustVolume(byte[] audio, float vol) {
        byte[] out = new byte[audio.length];
        for (int i = 0; i < audio.length; i += 2) {
            if (i+1 >= audio.length) break;
            short s = (short)((audio[i] & 0xff) | (audio[i+1] << 8));
            int v = (int)(s * vol);
            if (v > Short.MAX_VALUE) v = Short.MAX_VALUE;
            if (v < Short.MIN_VALUE) v = Short.MIN_VALUE;
            out[i] = (byte)(v & 0xff);
            out[i+1] = (byte)((v >> 8) & 0xff);
        }
        return out;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            VoiceClientGUI gui = new VoiceClientGUI();
            gui.setLocationRelativeTo(null);
        });
    }
}