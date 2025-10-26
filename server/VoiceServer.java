import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/*
 Simple TCP Voice Server
 - Listens on port 5555
 - Protocol: client sends username line terminated by \\n, then frames [int len][bytes]
 - Server broadcasts frames to other clients using: [short nameLen][name bytes][int len][bytes]
*/
public class VoiceServer {
    private static final int PORT = 5555;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final List<Client> clients = Collections.synchronizedList(new ArrayList<>());

    public static void main(String[] args) throws Exception {
        new VoiceServer().start();
    }

    public void start() throws Exception {
        try (ServerSocket server = new ServerSocket(PORT)) {
            System.out.println("VoiceServer listening on " + PORT);
            while (true) {
                Socket s = server.accept();
                pool.submit(new Client(s));
            }
        }
    }

    class Client implements Runnable {
        private final Socket socket;
        private DataInputStream in;
        private DataOutputStream out;
        private String name;
        Client(Socket s) throws IOException { this.socket = s; in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream())); }

        public void run() {
            try {
                // read name line
                StringBuilder sb = new StringBuilder();
                int b;
                while ((b = in.read()) != -1) {
                    if (b == '\\n') break;
                    sb.append((char)b);
                }
                name = sb.toString().trim();
                if (name.isEmpty()) name = "guest-" + socket.getPort();
                clients.add(this);
                System.out.println("Connected: " + name);
                while (true) {
                    int len = in.readInt();
                    if (len <= 0 || len > 200000) break;
                    byte[] data = new byte[len];
                    in.readFully(data);
                    broadcast(this, data);
                }
            } catch (Exception e) {
                System.err.println("Client error: " + e.getMessage());
            } finally {
                close();
            }
        }

        void sendFrame(String sender, byte[] frame) {
            try {
                byte[] nameBytes = sender.getBytes("UTF-8");
                synchronized(out) {
                    out.writeShort(nameBytes.length);
                    out.write(nameBytes);
                    out.writeInt(frame.length);
                    out.write(frame);
                    out.flush();
                }
            } catch (IOException e) { close(); }
        }

        void close() {
            try { socket.close(); } catch (IOException e) {}
            clients.remove(this);
            System.out.println("Disconnected: " + name);
        }
    }

    void broadcast(Client from, byte[] frame) {
        synchronized(clients) {
            for (Client c : new ArrayList<>(clients)) {
                if (c == from) continue;
                c.sendFrame(from.name, frame);
            }
        }
    }
}