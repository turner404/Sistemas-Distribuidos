/**
 * ============================================================================
 * Descrição: Cliente UDP que envia arquivos da pasta "cliente_arquivos" para o
 *            servidor em blocos de 1024 bytes. Envia um pacote e espera o ACK
 *            antes do próximo (pare-e-espere); se o ACK não chegar no tempo
 *            limite, reenvia o pacote. No final envia o SHA-1 do arquivo.
 *            Mostra o percentual enviado e quanto falta.
 * Autor: Victórya Carolina Guimarães da Luz
 * Data de criação: 25/11/2026
 * ============================================================================
 */
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Scanner;

public class ClienteUDP {
    private static final int PORTA = 6000;
    private static final String PASTA_CLIENTE = "cliente_arquivos";
    private static final int TAM_BLOCO = 1024;
    private static final int TIMEOUT_MS = 1000;
    private static final int TENTATIVAS = 5;

    private static final byte INICIO = 1;
    private static final byte DADOS = 2;
    private static final byte FIM = 3;
    private static final byte ACK = 4;
    private static final byte OK = 1;

    /**
     * Ponto de entrada do cliente. Lê os comandos do teclado e envia os arquivos.
     *
     * @param args Opcional: endereço do servidor (padrão 127.0.0.1).
     * @return void
     */
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        new File(PASTA_CLIENTE).mkdir();

        try (DatagramSocket socket = new DatagramSocket();
             Scanner scanner = new Scanner(System.in)) {
            socket.setSoTimeout(TIMEOUT_MS);
            InetSocketAddress servidor = new InetSocketAddress(host, PORTA);

            while (true) {
                System.out.println("\nComandos: UPLOAD <nome> | EXIT");
                System.out.print("> ");
                if (!scanner.hasNextLine()) break;
                String linha = scanner.nextLine().trim();
                if (linha.equalsIgnoreCase("EXIT")) break;

                String[] partes = linha.split(" ", 2);
                if (!partes[0].equalsIgnoreCase("UPLOAD") || partes.length < 2) {
                    System.out.println("Comando inválido.");
                    continue;
                }
                File arquivo = new File(PASTA_CLIENTE, partes[1].trim());
                if (!arquivo.isFile()) {
                    System.out.println("Arquivo não encontrado na pasta " + PASTA_CLIENTE + ".");
                    continue;
                }
                try {
                    enviarArquivo(socket, servidor, arquivo);
                } catch (IOException e) {
                    System.out.println("\nFalha no envio: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            System.err.println("Erro: " + e.getMessage());
        }
    }

    /**
     * Envia um arquivo: pacote INICIO, pacotes DADOS de 1024 bytes e pacote FIM
     * com o SHA-1. Cada pacote só é enviado depois do ACK do anterior.
     *
     * @param socket Socket UDP do cliente.
     * @param servidor Endereço do servidor.
     * @param arquivo Arquivo a ser enviado.
     * @throws Exception Se o servidor não responder ou recusar algum pacote.
     */
    private static void enviarArquivo(DatagramSocket socket, InetSocketAddress servidor, File arquivo) throws Exception {
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        long tamanho = arquivo.length();
        int seq = 0;

        // INICIO: [1 B tipo][4 B seq][1 B tam nome][nome][8 B tamanho]
        byte[] nome = arquivo.getName().getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(INICIO);
        out.writeInt(seq);
        out.writeByte(nome.length);
        out.write(nome);
        out.writeLong(tamanho);
        if (enviarEsperarAck(socket, servidor, bytes.toByteArray(), seq) != OK) {
            throw new IOException("servidor recusou o arquivo");
        }

        // DADOS: [1 B tipo][4 B seq][até 1024 B do arquivo]
        long enviados = 0;
        try (FileInputStream fis = new FileInputStream(arquivo)) {
            byte[] bloco = new byte[TAM_BLOCO];
            int lidos;
            while ((lidos = fis.readNBytes(bloco, 0, TAM_BLOCO)) > 0) {
                seq++;
                sha1.update(bloco, 0, lidos);
                bytes.reset();
                out.writeByte(DADOS);
                out.writeInt(seq);
                out.write(bloco, 0, lidos);
                if (enviarEsperarAck(socket, servidor, bytes.toByteArray(), seq) != OK) {
                    throw new IOException("servidor recusou o bloco " + seq);
                }
                enviados += lidos;
                long pct = (tamanho == 0) ? 100 : enviados * 100 / tamanho;
                System.out.printf("\rEnviado: %3d%% (%d de %d bytes, faltam %d)",
                        pct, enviados, tamanho, tamanho - enviados);
            }
        }

        // FIM: [1 B tipo][4 B seq][20 B SHA-1]
        seq++;
        bytes.reset();
        out.writeByte(FIM);
        out.writeInt(seq);
        out.write(sha1.digest());
        byte status = enviarEsperarAck(socket, servidor, bytes.toByteArray(), seq);
        System.out.println("\nStatus da operação: " + (status == OK ? "SUCCESS (checksum confere)" : "ERROR (checksum não confere)"));
    }

    /**
     * Envia um pacote e espera o ACK com o mesmo número de sequência. Se o
     * tempo limite estourar, reenvia (até TENTATIVAS vezes).
     *
     * @param socket Socket UDP do cliente.
     * @param servidor Endereço do servidor.
     * @param dados Pacote a ser enviado.
     * @param seq Número de sequência do pacote.
     * @return Status do ACK (1=OK, 2=ERRO).
     * @throws IOException Se o servidor não responder depois de todas as tentativas.
     */
    private static byte enviarEsperarAck(DatagramSocket socket, InetSocketAddress servidor, byte[] dados, int seq) throws IOException {
        byte[] buffer = new byte[6]; // ACK: [1 B tipo][4 B seq][1 B status]
        for (int tentativa = 1; tentativa <= TENTATIVAS; tentativa++) {
            socket.send(new DatagramPacket(dados, dados.length, servidor));
            try {
                while (true) {
                    DatagramPacket resposta = new DatagramPacket(buffer, buffer.length);
                    socket.receive(resposta);
                    DataInputStream in = new DataInputStream(
                            new ByteArrayInputStream(resposta.getData(), 0, resposta.getLength()));
                    byte tipo = in.readByte();
                    int seqAck = in.readInt();
                    byte status = in.readByte();
                    if (tipo == ACK && seqAck == seq) return status;
                    // ACK atrasado de um pacote anterior: ignora e continua esperando
                }
            } catch (SocketTimeoutException e) {
                // sem resposta: reenvia
            }
        }
        throw new IOException("servidor não respondeu");
    }
}
