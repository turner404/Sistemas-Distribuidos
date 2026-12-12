import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;

public class Cliente {
    private static final int TAMANHO_PARTE = 1024;
    private static final int TIMEOUT_MS = 500;
    private static final int MAX_TENTATIVAS = 10;

    private static final byte TIPO_START = 1;
    private static final byte TIPO_DATA = 2;
    private static final byte TIPO_END = 3;
    private static final byte TIPO_ACK = 4;
    private static final byte TIPO_OK = 5;
    private static final byte TIPO_ERRO = 6;

    /** 
    * Rotina principal do cliente para envio do arquivo ao servidor.
    * @param args Argumentos da linha de comando: <arquivo> [servidor:porta]
    */
    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("uso: java Cliente.java <arquivo> [servidor:porta]");
            return;
        }

        File arquivo = new File(args[0]);
        String servidor = null;
        Integer porta = null;

        // Processa o parâmetro [servidor:porta]
        if (args.length > 1) {
            String[] partes = args[1].split(":");
            servidor = partes[0];
            if (partes.length > 1) {
                porta = Integer.parseInt(partes[1]);
            }
        }

        if(servidor == null){
            System.out.println("uso: java Cliente.java <arquivo> [servidor:porta]");
            return;
        }

        if(porta == null){
            System.out.println("Porta não especificada. Uso: java Cliente.java <arquivo> [servidor:porta]");
            return;
        }

        if (!arquivo.exists() || !arquivo.isFile()) {
            System.out.println("Erro: Arquivo não encontrado ou inválido.");
            return;
        }

        try {
            byte[] dados = Files.readAllBytes(arquivo.toPath());
            InetAddress enderecoServidor = InetAddress.getByName(servidor);
            DatagramSocket socket = new DatagramSocket();
            socket.setSoTimeout(TIMEOUT_MS);

            String nomeFicheiro = arquivo.getName();
            byte[] nomeBytes = nomeFicheiro.getBytes();
            ByteBuffer payloadStart = ByteBuffer.allocate(8 + nomeBytes.length);
            payloadStart.putLong(dados.length);
            payloadStart.put(nomeBytes);

            byte[] respostaStart = trocar(socket, enderecoServidor, porta, montar(TIPO_START, 0, payloadStart.array()), 0);
            if (respostaStart == null) {
                System.out.println("servidor não respondeu");
                socket.close();
                return;
            }

            int totalPartes = (dados.length + TAMANHO_PARTE - 1) / TAMANHO_PARTE;
            for (int i = 0; i < totalPartes; i++) {
                int ini = i * TAMANHO_PARTE;
                int fim = Math.min(ini + TAMANHO_PARTE, dados.length);
                int seq = i + 1;

                byte[] pedaco = Arrays.copyOfRange(dados, ini, fim);
                byte[] pacoteData = montar(TIPO_DATA, seq, pedaco);

                if (trocar(socket, enderecoServidor, porta, pacoteData, seq) == null) {
                    System.out.println("\nservidor parou de responder");
                    socket.close();
                    return;
                }

                int pct = (fim * 100) / dados.length;
                System.out.print(String.format("\rTransferido: %3d%% | Restante: %3d%%", pct, 100 - pct));
            }
            System.out.println();

            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] sha1 = digest.digest(dados);

            int seqFinal = totalPartes + 1;
            byte[] pacoteEnd = montar(TIPO_END, seqFinal, sha1);
            byte[] respostaFinal = trocar(socket, enderecoServidor, porta, pacoteEnd, seqFinal);

            if (respostaFinal == null) {
                System.out.println("servidor não confirmou o final da transferência");
            } else if (respostaFinal[0] == TIPO_OK) {
                System.out.println("Arquivo enviado e verificado pelo servidor (SHA-1 confere)");
            } else {
                System.out.println("O servidor reportou ERRO na verificação");
            }

            socket.close();

        } catch (Exception e) {
            System.out.println("erro: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Monta um pacote de dados com o tipo, sequência e payload fornecidos.
     * @param tipo Tipo do pacote (START, DATA, END).
     * @param seq Número de sequência do pacote.
     * @param payload Dados a serem enviados no pacote.
     */
    private static byte[] montar(byte tipo, int seq, byte[] payload) {
        ByteBuffer buffer = ByteBuffer.allocate(5 + payload.length);
        buffer.put(tipo);
        buffer.putInt(seq);
        buffer.put(payload);
        return buffer.array();
    }

    /**
     * Troca pacotes com o servidor, enviando um pacote e aguardando a resposta correta.
     * @param socket Socket UDP para comunicação.
     * @param endereco Endereço do servidor.
     * @param porta Porta do servidor.
     * @param pacoteEnvio Pacote a ser enviado.
     * @param seqEsperado Número de sequência esperado na resposta.
     */
    private static byte[] trocar(DatagramSocket socket, InetAddress endereco, int porta, byte[] pacoteEnvio, int seqEsperado) {
        byte[] bufferResposta = new byte[16];
        DatagramPacket pacoteReceber = new DatagramPacket(bufferResposta, bufferResposta.length);
        DatagramPacket pacoteMandar = new DatagramPacket(pacoteEnvio, pacoteEnvio.length, endereco, porta);

        for (int tentativa = 0; tentativa < MAX_TENTATIVAS; tentativa++) {
            try {
                socket.send(pacoteMandar);
                
                while (true) {
                    socket.receive(pacoteReceber);
                    if (pacoteReceber.getLength() >= 5) {
                        ByteBuffer bb = ByteBuffer.wrap(pacoteReceber.getData(), 0, pacoteReceber.getLength());
                        byte tipoRecebido = bb.get();
                        int seqRecebido = bb.getInt();
                        
                        if (seqRecebido == seqEsperado) {
                            return Arrays.copyOfRange(pacoteReceber.getData(), 0, pacoteReceber.getLength());
                        }
                    }
                }
            } catch (SocketTimeoutException e) {
                // Tenta enviar novamente após timeout
            } catch (IOException e) {
                break;
            }
        }
        return null;
    }
}