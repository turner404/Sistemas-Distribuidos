/*
Descrição: Classe que representa um Peer no sistema de mensagens, capaz de enviar e receber mensagens de outros peers.
Autor: Augusto M. Mendes
Data de criação: 16/10/2026
*/

import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class Cliente {
    private String apelido;
    private int portaP2P;
    private String serverIP;

    // Lista local de usuários ativos recebida do servidor TCP
    public record UsuarioAtivo(String apelido, String ip) {}
    private final List<UsuarioAtivo> usuariosAtivos = new ArrayList<>();

    private static final Map<String, String> EMOJIS = new HashMap<>();
    static {
        EMOJIS.put(":feliz:", "🙂");
        EMOJIS.put(":triste:", "😢");
        EMOJIS.put(":rindo:", "😂");
        EMOJIS.put(":coracao:", "❤️");
        EMOJIS.put(":joia:", "👍");
    }

    /**
     * Método para inicialização do peer com os parâmetros especificados.
     * 
     * @param apelido Apelido do usuário.
     * @param portaLocal Porta local para ouvir mensagens.
     * @param serverIP IP do servidor de diretório.
     */
    public Cliente(String apelido, int portaP2P, String serverIP) {
        this.apelido = apelido;
        this.portaP2P = portaP2P;
        this.serverIP = serverIP;
    }
    /**
     * Método principal do peer, inicializa a thread do servidor e fica em loop para envio de mensagens do cliente.
     */
    public void start() {
        // 1. Thread: Conectar ao Servidor de Diretório TCP e escutar atualizações
        new Thread(this::connectToDirectoryServer).start();

        // 2. Thread: Servidor P2P para receber mensagens diretas
        new Thread(this::startP2PServer).start();

        // 3. Loop Principal: Interface do usuário para enviar mensagens
        handleUserInput();
    }

    /**
     * Método para conectar ao servidor de diretório TCP, registrar o peer e receber atualizações da lista de usuários ativos.
     * Este método mantém a conexão aberta e atualiza a lista de usuários ativos a cada 2 segundos.
     * Caso a conexão seja perdida, o peer será encerrado.
     */
    private void connectToDirectoryServer() {
        try {
            Socket tcpSocket = new Socket(serverIP, 9000);
            OutputStream out = tcpSocket.getOutputStream();
            InputStreamReader isr = new InputStreamReader(tcpSocket.getInputStream(), "UTF-8");
            BufferedReader reader = new BufferedReader(isr);
            String line;

            // Registrar no servidor
            String output_line = portaP2P + " " + apelido + "\n";
            out.write(output_line.getBytes("UTF-8"));
            out.flush();

            line = reader.readLine(); // Espera resposta "OK" do servidor
            
            if(!line.contains("OK")){
                System.err.println("\n[!] Servidor recusou apelido.");
                System.exit(1);
            }

            // Atualizações da lista de usuários ativos
            while (true) {
                output_line = "LISTA\n";
                out.write(output_line.getBytes("UTF-8"));
                out.flush();

                synchronized (usuariosAtivos) {
                    usuariosAtivos.clear();
                    while (true){
                        line = reader.readLine();
                        if(line == null || line.trim().isEmpty()){
                            break;
                        }
                        String[] parts = line.split(" ");
                        String ip = parts[0];
                        String apelido = parts[1];
                        usuariosAtivos.add(new UsuarioAtivo(apelido, ip));
                    }
                }
                Thread.sleep(2000);// Atualização a cada 2 segundos
            }
        } catch (InterruptedException e) {
            System.err.println("Thread de atualização interrompida.");
        } catch (IOException e) {
            System.err.println("\n[!] Conexão com o Servidor de Diretório perdida.");
            System.exit(1);
        }
    }

    /**
     * Método para iniciar o servidor P2P do peer, que escuta por mensagens de outros peers na porta especificada.
     * As mensagens recebidas são processadas e exibidas no console.
     */
    private void startP2PServer() {
        try (DatagramSocket socket = new DatagramSocket(portaP2P)) {
            byte[] buffer = new byte[1024];
            while (true) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                
                DataInputStream input = new DataInputStream(new ByteArrayInputStream(packet.getData(), 0, packet.getLength()));
                Message msg = Message.fromStream(input);
                
                if (msg.tipo == Message.TYPE_ECHO) {
                    System.out.println("\n[ECHO recebido de " + msg.apelido + "]");
                } else {
                    String conteudo = msg.mensagem;
                    String tipoStr = "[MSG]";
                    
                    if (msg.tipo == Message.TYPE_EMOJI) {
                        tipoStr = "[EMOJI]";
                        for (Map.Entry<String, String> entry : EMOJIS.entrySet()) {
                            conteudo = conteudo.replace(entry.getKey(), entry.getValue());
                        }
                    } else if (msg.tipo == Message.TYPE_URL) {
                        tipoStr = "[URL]";
                    }
                    
                    System.out.println("\n" + tipoStr + " " + msg.apelido + ": " + conteudo);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Método para lidar com a entrada do usuário no console, permitindo enviar mensagens, listar usuários ativos e sair do programa.
     * O método processa comandos como /lista, /echo <apelido> e /sair, além de enviar mensagens normais para todos os usuários ativos.
     */
    private void handleUserInput() {
        Scanner scanner = new Scanner(System.in);
        try { Thread.sleep(500); } catch (InterruptedException e) {} // Aguarda a primeira lista

        System.out.println("\nConectado como " + apelido + " - comandos: /lista, /echo <apelido>, /sair");
        while (true) {
            String entrada = scanner.nextLine();
            
            String prefix = entrada.split(" ")[0];

            switch (prefix) {
                case "":
                    continue;
                case "/lista":
                    synchronized (usuariosAtivos) {
                        for (UsuarioAtivo u : usuariosAtivos) {
                            System.out.println(u.apelido() + " [" + u.ip() + "]");
                        }
                    }
                    continue;
                case "/sair":
                    System.out.println("Saindo...");
                    scanner.close();
                    System.exit(0);
                case "/echo":
                    String[] parts = entrada.split(" ");
                    if (parts.length < 2) {
                        System.out.println("Uso: /echo <apelido>");
                        continue;
                    }
                    String destinatario = parts[1];

                    if(usuariosAtivos.isEmpty()) {
                        System.out.println("Lista de usuários vazia. Aguarde a atualização do servidor.");
                        continue;
                    }
                    if(!usuariosAtivos.stream().anyMatch(u -> u.apelido().equals(destinatario))) {
                        System.out.println(destinatario + " não está ativo.");
                        continue;
                    }

                    if(usuariosAtivos.stream().anyMatch(u -> u.apelido().equals(destinatario))) {
                        System.out.println("<" + destinatario + " está ativo>");
                        continue;
                    }
                    
                    continue;
                default:
                    // detectar tipo da mensagem
                    byte tipo =  Message.TYPE_NORMAL;
                    if(entrada.startsWith("http://") || entrada.startsWith("https://")) {
                        tipo = Message.TYPE_URL;
                    } else if(EMOJIS.containsKey(entrada)) {
                        tipo = Message.TYPE_EMOJI;
                    }
                    // enviar mensagem para todos os usuários ativos
                    synchronized (usuariosAtivos) {
                        for (UsuarioAtivo destino : usuariosAtivos) {
                            if(!destino.ip.split(":")[1].equals(String.valueOf(portaP2P))) { // Evita enviar para si mesmo
                                enviarMensagem(destino.ip(), tipo, entrada);
                            }
                        }
                    }
            }
        }
    }
    /**
     * Método para enviar mensagem para um usuário específico.
     * @param destino IP e porta do destinatário.
     * @param tipo Tipo da mensagem.
     * @param texto Conteúdo da mensagem.
     */
    private void enviarMensagem(String destino, byte tipo, String texto) {
        String[] parts = destino.split(":");
        String ip = parts[0];
        int porta = Integer.parseInt(parts[1]);

        try (DatagramSocket socket = new DatagramSocket()) {
            Message msg = new Message(tipo, apelido, texto);
            byte[] dados = msg.toBytes();

            InetAddress endereco = InetAddress.getByName(ip);
            DatagramPacket pacote = new DatagramPacket(dados, dados.length, endereco, porta);

            socket.send(pacote);
        } catch (IOException e) {
            System.err.println("Falha ao enviar pacote UDP para " + destino + ": " + e.getMessage());
        }
    }


    /**
     * Método principal de execução do programa, que inicializa o peer com os argumentos fornecidos.
     */
    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("Uso: java Cliente <apelido> <porta_local>");
            System.exit(1);
        }

        String serverIP = "127.0.0.1"; // IP do servidor de diretório
        
        String apelido = args[0];
        int porta = Integer.parseInt(args[1]);

        Cliente cliente = new Cliente(apelido, porta, serverIP);
        cliente.start();
    }
}


class Message {
    public static final byte TYPE_NORMAL = 1;
    public static final byte TYPE_EMOJI = 2;
    public static final byte TYPE_URL = 3;
    public static final byte TYPE_ECHO = 4;

    public byte tipo;
    public byte tam_apl;
    public String apelido;
    public byte tam_msg;
    public String mensagem;
    /**
     * Método para criação da mensagem com os parâmetros especificados.
     * 
     * @param tipo Tipo da mensagem.
     * @param apelido Apelido do usuário.
     * @param mensagem Conteúdo da mensagem.
     * @return Message
     */
    public Message(byte tipo, String apelido, String mensagem) {
        this.tipo = tipo;
        this.apelido = apelido;
        this.mensagem = mensagem;

        byte[] aplBytes = apelido.getBytes(StandardCharsets.UTF_8);
        byte[] msgBytes = mensagem.getBytes(StandardCharsets.UTF_8);

        this.tam_apl = (byte) Math.min(aplBytes.length, 64); // Limite de 64 bytes
        this.tam_msg = (byte) Math.min(msgBytes.length, 255); // Limite de 255 bytes
    }

    /**
     * Método para serialização (marshalling) da mensagem.
     * 
     * @return byte[]
     */
    public byte[] toBytes() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        
        out.writeByte(tipo);
        out.writeByte(tam_apl);
        out.write(apelido.getBytes(StandardCharsets.UTF_8), 0, tam_apl);
        out.writeByte(tam_msg);
        out.write(mensagem.getBytes(StandardCharsets.UTF_8), 0, tam_msg);
        
        return bytes.toByteArray();
    }

    /**
     * Método para deserialização (unmarshalling) da mensagem.
     * 
     * @param dis DataInputStream contendo os dados da mensagem.
     * @return Message
     */
    public static Message fromStream(DataInputStream dis) throws IOException {
        byte tipo = dis.readByte();
        
        byte tam_apl = dis.readByte();
        byte[] aplBytes = new byte[tam_apl];
        dis.readFully(aplBytes);
        String apelido = new String(aplBytes, StandardCharsets.UTF_8);
        
        byte tam_msg = dis.readByte();
        byte[] msgBytes = new byte[tam_msg];
        dis.readFully(msgBytes);
        String mensagem = new String(msgBytes, StandardCharsets.UTF_8);
        
        return new Message(tipo, apelido, mensagem);
    }
}