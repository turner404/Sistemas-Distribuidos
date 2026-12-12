import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class Servidor {
    private static final int PORTA = 9001;
    private static final String PASTA_DESTINO = "servidor_arquivos";
    private static final String ARQUIVO_LOG = "servidor.log";

    // Tipos de pacotes do protocolo
    private static final byte TIPO_START = 1;
    private static final byte TIPO_DATA = 2;
    private static final byte TIPO_END = 3;
    private static final byte TIPO_ACK = 4;
    private static final byte TIPO_OK = 5;
    private static final byte TIPO_ERRO = 6;

    // Estado da transferência para suportar múltiplos clientes simultaneamente
    private static class Transferencia {
        String nome;
        long tamanho;
        ByteArrayOutputStream dados = new ByteArrayOutputStream();
        int proximo = 1;
        LocalDateTime inicio;
        boolean concluida = false;
        byte respostaFinal;
    }

    /**
     * Rotina principal do servidor para receber arquivos dos clientes.
     * O servidor escuta na porta definida e processa pacotes de múltiplos clientes
     * @param args Argumentos da linha de comando (não utilizados)
     */
    public static void main(String[] args) {
        try {
            Files.createDirectories(Paths.get(PASTA_DESTINO));
            DatagramSocket socket = new DatagramSocket(PORTA);
            Map<String, Transferencia> transferencias = new ConcurrentHashMap<>();
            
            System.out.println("Servidor UDP rodando na porta " + PORTA);
            escreverLog("Servidor iniciado na porta " + PORTA);

            byte[] buffer = new byte[2048];

            while (true) {
                DatagramPacket pacote = new DatagramPacket(buffer, buffer.length);
                socket.receive(pacote);

                if (pacote.getLength() < 5) continue;

                ByteBuffer bb = ByteBuffer.wrap(pacote.getData(), 0, pacote.getLength());
                byte tipo = bb.get();
                int seq = bb.getInt(); // Lê 4 bytes (Big Endian por padrão no Java)
                
                byte[] payload = new byte[pacote.getLength() - 5];
                bb.get(payload);

                String origem = pacote.getAddress().getHostAddress() + ":" + pacote.getPort();
                Transferencia t = transferencias.get(origem);

                switch (tipo) {
                    case TIPO_START:
                        if (payload.length < 9) break;
                        ByteBuffer payloadBb = ByteBuffer.wrap(payload);
                        t = new Transferencia();
                        t.tamanho = payloadBb.getLong(); // Lê 8 bytes
                        
                        byte[] nomeBytes = new byte[payload.length - 8];
                        payloadBb.get(nomeBytes);
                        t.nome = new File(new String(nomeBytes)).getName(); // Extrai apenas o nome do arquivo
                        t.inicio = LocalDateTime.now();
                        
                        transferencias.put(origem, t);
                        responder(socket, pacote.getAddress(), pacote.getPort(), TIPO_ACK, seq);
                        break;

                    case TIPO_DATA:
                        if (t == null || t.concluida) break;
                        
                        if (seq == t.proximo) {
                            t.dados.write(payload);
                            t.proximo++;
                        }
                        // Envia ACK mesmo se for pacote repetido (seq < proximo) para destrancar o cliente
                        if (seq < t.proximo) {
                            responder(socket, pacote.getAddress(), pacote.getPort(), TIPO_ACK, seq);
                        }
                        break;

                    case TIPO_END:
                        if (t == null) break;
                        
                        if (!t.concluida) {
                            t.concluida = true;
                            t.respostaFinal = finalizarTransferencia(t, payload, origem);
                        }
                        responder(socket, pacote.getAddress(), pacote.getPort(), t.respostaFinal, seq);
                        break;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Finaliza a transferência de um arquivo, verificando tamanho e hash SHA-1.
     * @param t Transferência em andamento
     * @param shaRecebido Hash SHA-1 recebido do cliente
     * @param origem Origem do cliente (IP:porta)
     * @return Tipo de resposta final (TIPO_OK ou TIPO_ERRO)
     */
    private static byte finalizarTransferencia(Transferencia t, byte[] shaRecebido, String origem) {
        boolean sucesso = false;
        String status = "ERRO";
        byte resposta = TIPO_ERRO;

        try {
            byte[] dadosArquivo = t.dados.toByteArray();
            
            // Verifica Tamanho e SHA-1
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] shaCalculado = digest.digest(dadosArquivo);

            if (dadosArquivo.length == t.tamanho && Arrays.equals(shaCalculado, shaRecebido)) {
                Path destino = Paths.get(PASTA_DESTINO, t.nome);
                Files.write(destino, dadosArquivo);
                sucesso = true;
                status = "OK";
                resposta = TIPO_OK;
            }
            
            t.dados.reset(); // Limpa memória
            
        } catch (Exception e) {
            e.printStackTrace();
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        String logMsg = String.format("inicio=%s fim=%s arquivo=%s tamanho=%d origem=%s status=%s",
                t.inicio.format(fmt), LocalDateTime.now().format(fmt), t.nome, t.tamanho, origem, status);
        
        System.out.println(logMsg);
        escreverLog(logMsg);

        return resposta;
    }

    /**
     * Envia uma resposta ao cliente com o tipo e sequência fornecidos.
     * @param socket Socket UDP para comunicação.
     * @param endereco Endereço do cliente.
     * @param porta Porta do cliente.
     * @param tipo Tipo do pacote de resposta (ACK, OK, ERRO).
     * @param seq Número de sequência do pacote.
     */
    private static void responder(DatagramSocket socket, InetAddress endereco, int porta, byte tipo, int seq) {
        try {
            ByteBuffer buffer = ByteBuffer.allocate(5);
            buffer.put(tipo);
            buffer.putInt(seq);
            
            DatagramPacket pacote = new DatagramPacket(buffer.array(), 5, endereco, porta);
            socket.send(pacote);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Escreve uma mensagem no arquivo de log do servidor.
     * @param mensagem Mensagem a ser gravada no log.
     */
    private static synchronized void escreverLog(String mensagem) {
        try (FileWriter fw = new FileWriter(ARQUIVO_LOG, true);
             PrintWriter pw = new PrintWriter(fw)) {
            pw.println(mensagem);
        } catch (IOException e) {
            System.err.println("Falha ao gravar no log: " + e.getMessage());
        }
    }
}