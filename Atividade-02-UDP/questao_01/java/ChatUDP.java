/**
 * ============================================================================
 * Descrição: Chat P2P via UDP. Cada participante abre um socket UDP em uma
 *            porta, envia as mensagens para todos os pares conhecidos e recebe
 *            mensagens em uma thread separada. Quem envia uma mensagem passa
 *            a ser um par conhecido automaticamente.
 *
 *            Formato da mensagem:
 *              [1 B tipo][1 B tam_apl][apelido (1 a 64 B)][1 B tam_msg][mensagem]
 *            Tipos: 1=normal, 2=emoji, 3=URL, 4=ECHO
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 25/11/2026
 * ============================================================================
 */
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ChatUDP {
    private static final byte NORMAL = 1;
    private static final byte EMOJI = 2;
    private static final byte URL = 3;
    private static final byte ECHO = 4;

    // Atalhos de emoji: o texto enviado é o código, quem recebe mostra o ícone
    private static final Map<String, String> EMOJIS = Map.of(
            ":)", "😀", ":(", "😢", ":D", "😂", ";)", "😉", "<3", "❤", ":O", "😮");

    private static String apelido;
    private static DatagramSocket socket;
    private static final Set<InetSocketAddress> pares = Collections.synchronizedSet(new HashSet<>());

    /**
     * Ponto de entrada do chat. Lê apelido, porta local e pares iniciais dos
     * argumentos, inicia a thread de recepção e lê as mensagens do teclado.
     *
     * @param args apelido, porta local e, opcionalmente, pares no formato host:porta.
     * @return void
     */
    public static void main(String[] args) {
        if (args.length < 2) {
            System.out.println("Uso: java ChatUDP.java <apelido> <porta> [host:porta ...]");
            return;
        }
        apelido = args[0];
        int tamApelido = apelido.getBytes(StandardCharsets.UTF_8).length;
        if (tamApelido < 1 || tamApelido > 64) {
            System.out.println("O apelido deve ter de 1 a 64 bytes.");
            return;
        }
        for (int i = 2; i < args.length; i++) {
            String[] hp = args[i].split(":");
            pares.add(new InetSocketAddress(hp[0], Integer.parseInt(hp[1])));
        }

        try (Scanner scanner = new Scanner(System.in)) {
            socket = new DatagramSocket(Integer.parseInt(args[1]));
            Thread receptor = new Thread(ChatUDP::receber);
            receptor.setDaemon(true); // termina junto com o programa
            receptor.start();

            System.out.println("Chat iniciado na porta " + args[1] + " como \"" + apelido + "\"");
            System.out.println("Comandos: <texto> | /emoji <código> | /url <link> | /echo | /sair");
            System.out.println("Emojis: " + EMOJIS.keySet());

            while (scanner.hasNextLine()) {
                String linha = scanner.nextLine().trim();
                if (linha.isEmpty()) continue;
                if (linha.equals("/sair")) break;

                if (linha.startsWith("/emoji ")) enviar(EMOJI, linha.substring(7).trim());
                else if (linha.startsWith("/url ")) enviar(URL, linha.substring(5).trim());
                else if (linha.equals("/echo")) enviar(ECHO, "ECHO");
                else enviar(NORMAL, linha);
            }
        } catch (IOException e) {
            System.err.println("Erro: " + e.getMessage());
        } finally {
            if (socket != null) socket.close();
        }
    }

    /**
     * Monta a mensagem no formato do protocolo e envia para todos os pares conhecidos.
     *
     * @param tipo Tipo da mensagem (1=normal, 2=emoji, 3=URL, 4=ECHO).
     * @param texto Conteúdo da mensagem.
     * @throws IOException Se houver falha no envio.
     */
    private static void enviar(byte tipo, String texto) throws IOException {
        byte[] apl = apelido.getBytes(StandardCharsets.UTF_8);
        byte[] msg = texto.getBytes(StandardCharsets.UTF_8);
        if (msg.length > 255) {
            System.out.println("Mensagem muito longa (máximo 255 bytes).");
            return;
        }
        if (pares.isEmpty()) {
            System.out.println("Nenhum par conhecido ainda.");
            return;
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(tipo);        // 1 byte: tipo
        out.writeByte(apl.length);  // 1 byte: tamanho do apelido
        out.write(apl);             // apelido
        out.writeByte(msg.length);  // 1 byte: tamanho da mensagem
        out.write(msg);             // mensagem
        byte[] dados = bytes.toByteArray();

        synchronized (pares) {
            for (InetSocketAddress par : pares) {
                socket.send(new DatagramPacket(dados, dados.length, par));
            }
        }
    }

    /**
     * Laço da thread de recepção: lê cada datagrama, separa os campos e mostra
     * a mensagem. Para ECHO, devolve o mesmo pacote ao remetente; quando o ECHO
     * volta com o próprio apelido, indica que o par está ativo.
     *
     * @return void
     */
    private static void receber() {
        byte[] buffer = new byte[1 + 1 + 64 + 1 + 255]; // maior mensagem possível
        while (true) {
            try {
                DatagramPacket pacote = new DatagramPacket(buffer, buffer.length);
                socket.receive(pacote);
                InetSocketAddress remetente = (InetSocketAddress) pacote.getSocketAddress();
                pares.add(remetente); // quem fala com a gente vira par conhecido

                DataInputStream in = new DataInputStream(
                        new ByteArrayInputStream(pacote.getData(), 0, pacote.getLength()));
                byte tipo = in.readByte();
                byte[] apl = new byte[in.readUnsignedByte()];
                in.readFully(apl);
                byte[] msg = new byte[in.readUnsignedByte()];
                in.readFully(msg);
                String nome = new String(apl, StandardCharsets.UTF_8);
                String texto = new String(msg, StandardCharsets.UTF_8);

                switch (tipo) {
                    case NORMAL:
                        System.out.println("[" + nome + "] " + texto);
                        break;
                    case EMOJI:
                        System.out.println("[" + nome + "] " + EMOJIS.getOrDefault(texto, texto));
                        break;
                    case URL:
                        System.out.println("[" + nome + "] (link) " + texto);
                        break;
                    case ECHO:
                        if (nome.equals(apelido)) {
                            System.out.println("* " + remetente + " está ativo");
                        } else {
                            // devolve exatamente o mesmo pacote
                            socket.send(new DatagramPacket(pacote.getData(), pacote.getLength(), remetente));
                        }
                        break;
                    default:
                        System.out.println("Tipo de mensagem desconhecido: " + tipo);
                }
            } catch (SocketException e) {
                return; // socket fechado: fim do programa
            } catch (IOException e) {
                System.out.println("Mensagem mal formada ignorada.");
            }
        }
    }
}
