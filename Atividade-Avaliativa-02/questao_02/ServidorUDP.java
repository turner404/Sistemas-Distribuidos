/**
 * ============================================================================
 * Descrição: Servidor UDP que recebe arquivos em blocos de 1024 bytes, confere
 *            a integridade com SHA-1 no final e grava o arquivo na pasta
 *            "servidor_arquivos". Cada pacote recebido é confirmado com um ACK
 *            (protocolo pare-e-espere). As transferências são separadas pelo
 *            endereço de origem, então vários clientes podem enviar ao mesmo tempo.
 *            O protocolo está descrito no README.md.
 * Autor: Victórya Carolina Guimarães da Luz
 * Data de criação: 25/11/2026
 * ============================================================================
 */
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.logging.*;

public class ServidorUDP {
    private static final int PORTA = 6000;
    private static final String PASTA_PADRAO = "servidor_arquivos";
    private static final Logger logger = Logger.getLogger(ServidorUDP.class.getName());

    private static final byte INICIO = 1;
    private static final byte DADOS = 2;
    private static final byte FIM = 3;
    private static final byte ACK = 4;
    private static final byte OK = 1;
    private static final byte ERRO = 2;

    /** Estado de uma transferência em andamento (uma por endereço de origem). */
    private static class Transferencia {
        String nome;
        long tamanho;
        long recebidos;
        int esperado;           // número de sequência do próximo pacote
        byte statusFinal = OK;  // resultado do checksum (para repetir o ACK do FIM)
        MessageDigest sha1;
        FileOutputStream arquivo;
        File temporario;
    }

    private static final Map<SocketAddress, Transferencia> transferencias = new HashMap<>();

    /**
     * Ponto de entrada do servidor. Configura o log, cria a pasta padrão e
     * fica recebendo pacotes, respondendo cada um com um ACK.
     *
     * @param args Argumentos de linha de comando (não utilizados).
     * @return void
     */
    public static void main(String[] args) {
        configurarLog();
        new File(PASTA_PADRAO).mkdir();

        try (DatagramSocket socket = new DatagramSocket(PORTA)) {
            logger.info("Servidor UDP iniciado na porta " + PORTA);
            byte[] buffer = new byte[2048];
            while (true) {
                DatagramPacket pacote = new DatagramPacket(buffer, buffer.length);
                socket.receive(pacote);
                tratar(socket, pacote);
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Erro no servidor", e);
        }
    }

    /**
     * Configura o log para gravar os eventos em "servidor.log" (além da tela).
     *
     * @return void
     */
    private static void configurarLog() {
        try {
            FileHandler fh = new FileHandler("servidor.log", true);
            fh.setFormatter(new SimpleFormatter());
            logger.addHandler(fh);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Processa um pacote recebido conforme o tipo (INICIO, DADOS ou FIM) e
     * envia o ACK com o mesmo número de sequência e o status.
     *
     * @param socket Socket UDP do servidor.
     * @param pacote Datagrama recebido.
     * @throws IOException Se falhar o envio do ACK.
     */
    private static void tratar(DatagramSocket socket, DatagramPacket pacote) throws IOException {
        SocketAddress origem = pacote.getSocketAddress();
        DataInputStream in = new DataInputStream(
                new ByteArrayInputStream(pacote.getData(), 0, pacote.getLength()));
        byte tipo;
        int seq;
        try {
            tipo = in.readByte();  // 1 byte: tipo
            seq = in.readInt();    // 4 bytes: número de sequência
        } catch (EOFException e) {
            return; // pacote curto demais: ignora
        }

        byte status;
        Transferencia t = transferencias.get(origem);
        try {
            if (tipo == INICIO) {
                if (t != null && t.esperado == 1) {
                    status = OK; // INICIO repetido (o ACK se perdeu)
                } else {
                    status = iniciar(origem, in);
                }
            } else if (t == null || seq > t.esperado) {
                status = ERRO; // não há transferência ou pacote fora de ordem
            } else if (seq < t.esperado) {
                status = (tipo == FIM) ? t.statusFinal : OK; // pacote repetido: só confirma de novo
            } else if (tipo == DADOS) {
                byte[] bloco = in.readAllBytes(); // até 1024 bytes
                t.arquivo.write(bloco);
                t.sha1.update(bloco);
                t.recebidos += bloco.length;
                t.esperado++;
                status = OK;
            } else if (tipo == FIM) {
                status = finalizar(origem, t, in.readNBytes(20)); // 20 bytes: SHA-1
            } else {
                status = ERRO;
            }
        } catch (Exception e) {
            logger.warning("Erro na transferência de " + origem + ": " + e.getMessage());
            status = ERRO;
        }

        // ACK: [1 B tipo=4][4 B seq][1 B status]
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(ACK);
        out.writeInt(seq);
        out.writeByte(status);
        socket.send(new DatagramPacket(bytes.toByteArray(), bytes.size(), origem));
    }

    /**
     * Lê o pacote INICIO (nome e tamanho do arquivo) e abre um arquivo
     * temporário para gravar os blocos.
     *
     * @param origem Endereço do cliente.
     * @param in Restante do pacote: [1 B tam nome][nome][8 B tamanho].
     * @return OK se a transferência foi aberta, ERRO caso contrário.
     * @throws Exception Se o pacote for inválido ou o arquivo não puder ser criado.
     */
    private static byte iniciar(SocketAddress origem, DataInputStream in) throws Exception {
        Transferencia antiga = transferencias.remove(origem);
        if (antiga != null && antiga.arquivo != null) {
            antiga.arquivo.close();
            antiga.temporario.delete(); // transferência anterior abandonada
        }

        byte[] nomeBytes = new byte[in.readUnsignedByte()];
        in.readFully(nomeBytes);
        // getName() remove qualquer caminho, para não gravar fora da pasta
        String nome = new File(new String(nomeBytes, StandardCharsets.UTF_8)).getName();
        if (nome.isEmpty()) return ERRO;

        Transferencia t = new Transferencia();
        t.nome = nome;
        t.tamanho = in.readLong();
        t.esperado = 1;
        t.sha1 = MessageDigest.getInstance("SHA-1");
        t.temporario = new File(PASTA_PADRAO, nome + ".part");
        t.arquivo = new FileOutputStream(t.temporario);
        transferencias.put(origem, t);

        logger.info("INICIO arquivo=" + nome + " tamanho=" + t.tamanho + " origem=" + origem);
        return OK;
    }

    /**
     * Fecha o arquivo e compara o SHA-1 recebido com o calculado. Se forem
     * iguais, o arquivo temporário vira o arquivo final; senão, é apagado.
     *
     * @param origem Endereço do cliente.
     * @param t Transferência em andamento.
     * @param hashCliente SHA-1 enviado pelo cliente (20 bytes).
     * @return OK se o checksum confere, ERRO caso contrário.
     * @throws IOException Se falhar ao fechar ou mover o arquivo.
     */
    private static byte finalizar(SocketAddress origem, Transferencia t, byte[] hashCliente) throws IOException {
        t.arquivo.close();
        t.arquivo = null;
        boolean integro = Arrays.equals(hashCliente, t.sha1.digest()) && t.recebidos == t.tamanho;

        if (integro) {
            Files.move(t.temporario.toPath(), new File(PASTA_PADRAO, t.nome).toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
        } else {
            t.temporario.delete();
        }
        t.statusFinal = integro ? OK : ERRO;
        t.esperado++;

        logger.info("FIM arquivo=" + t.nome + " tamanho=" + t.recebidos + " origem=" + origem
                + " checksum=" + (integro ? "OK" : "ERRO"));
        return t.statusFinal;
    }
}
