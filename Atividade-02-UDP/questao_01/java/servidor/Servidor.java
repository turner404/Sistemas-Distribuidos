/*
Descrição: Classe par serve como servidor de diretório TCP, gerenciando a lista de usuários ativos e notificando os clientes sobre mudanças.
Autor: Augusto M. Mendes
Data de criação: 19/10/2026
*/

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Servidor {
    private static final int DIR_PORT = 9000;
    
    // Armazena os clientes conectados: Socket -> Info (Apelido, IP, Porta P2P)
    private static final Map<Socket, UserInfo> activeUsers = new ConcurrentHashMap<>();

    /**
     * Classe que representa as informações de um usuário ativo.
     */
    static class UserInfo {
        String apelido;
        String ip;
        int portaP2P;

        /**
         * Construtor para inicializar as informações do usuário.
         * @param apelido apelido do usuário.
         * @param ip ip do usuário.
         * @param portaP2P porta do usuário.
         */
        public UserInfo(String apelido, String ip, int portaP2P) {
            this.apelido = apelido;
            this.ip = ip;
            this.portaP2P = portaP2P;
        }
    }

    /**
     * Método principal do servidor de diretório, que inicia o socket TCP e aguarda conexões de clientes.
     * @param args Argumentos da linha de comando.
     */
    public static void main(String[] args) {
        System.out.println("Servidor de Diretório TCP iniciado na porta " + DIR_PORT);
        try (ServerSocket serverSocket = new ServerSocket(DIR_PORT)) {
            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleClient(clientSocket)).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Método para lidar com a conexão de um cliente, registrando-o e mantendo a lista de usuários ativos.
     * @param socket Socket do cliente conectado.
     */
    private static void handleClient(Socket socket) {
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        try {

            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            OutputStream out = socket.getOutputStream();
            String input_line;

            // Keep reading as long as the client sends data
            while ((input_line = reader.readLine()) != null) {
                input_line = input_line.trim();
                if (input_line.isEmpty()) continue;

                String[] parts = input_line.split(" ");
                
                if (parts[0].contains("LISTA")) {
                    sendActiveList(socket);
                } else {
                    int portaP2P = Integer.parseInt(parts[0]);
                    String apelido = parts[1];
                    String ip = socket.getInetAddress().getHostAddress();
                    
                    UserInfo user = new UserInfo(apelido, ip, portaP2P);
                    activeUsers.put(socket, user);
                    System.out.println(now.format(formatter) + " [+] Novo usuário conectado: " + apelido + " (" + ip + ":" + portaP2P + ")");

                    // responder OK ao cliente
                    out.write("OK\n".getBytes("UTF-8"));
                    out.flush();
                }
            }

        } catch (IOException e) {
            // Cliente se desconectou de forma abrupta
        } finally {
            UserInfo removed = activeUsers.remove(socket);
            if (removed != null) {
                System.out.println(now.format(formatter) + " [-] Usuário desconectado: " + removed.apelido);
            }
            try { socket.close(); } catch (IOException e) {}
        }
    }

    /**
     * Método para broadcast da lista de usuários ativos para todos os clientes conectados.
     */
    private static synchronized void sendActiveList(Socket clientSocket) {
        try {
            OutputStream out = clientSocket.getOutputStream();
            for (UserInfo u : activeUsers.values()) {
                String userInfo = u.ip + ":" + u.portaP2P + " " + u.apelido + "\n";
                out.write(userInfo.getBytes("UTF-8"));
                out.flush();
            }
            out.write("\n".getBytes("UTF-8"));
            out.flush();
        } catch (IOException e) {
            // Tratamento da lista de sockets ativos pela thread de leitura
            System.err.println("Erro ao enviar lista de usuários ativos para o cliente " + clientSocket.getInetAddress());
        }
    }
}