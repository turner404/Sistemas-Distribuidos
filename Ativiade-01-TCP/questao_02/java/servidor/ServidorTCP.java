/**
 * ============================================================================
 * Descrição: Servidor TCP que implementa um protocolo binário customizado para
 *            transferência de arquivos. Suporta operações de adição (upload), 
 *            remoção, listagem e download de arquivos em um diretório padrão.
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 04/10/2026
 * Datas de atualização: 05/10/2026
 * ============================================================================
 */
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.logging.*;

public class ServidorTCP {
    private static final int PORTA = 12346;
    private static final Logger logger = Logger.getLogger(ServidorTCP.class.getName());
    private static final String PASTA_PADRAO = "servidor_arquivos";

    /**
     * Ponto de entrada do servidor. Configura o registrador de eventos (logger),
     * garante a existência do diretório de armazenamento e inicia o laço de
     * escuta para aceitar conexões TCP de clientes na porta especificada.
     * 
     * @param argumentosLinhaComando Parâmetros de inicialização (não utilizados).
     * @return void
     */
    public static void main(String[] args) {
        configurarLog();
        File dir = new File(PASTA_PADRAO);
        if (!dir.exists()) dir.mkdir();

        try (ServerSocket serverSocket = new ServerSocket(PORTA)) {
            logger.info("Servidor iniciado na porta " + PORTA);
            while (true) {
                Socket cliente = serverSocket.accept();
                ClienteHandler handler = new ClienteHandler(cliente);
                handler.start();
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Erro no servidor", e);
        }
    }
    /**
     * Configura o arquivo para log do Java para gravar os eventos do servidor
     * em um arquivo físico de texto chamado "servidor.log", formatado de forma simples.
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
     * Classe interna responsável por processar as requisições de um cliente específico
     * em uma Thread separada, analisando a estrutura de bytes do protocolo customizado.
     */
    private static class ClienteHandler extends Thread {
        private Socket socket;
        /**
         * Construtor do handle de cliente.
         * 
         * @param socketConexao Instância do Socket conectada ao cliente atual.
         */
        public ClienteHandler(Socket socket) {
            this.socket = socket;
        }
        /**
         * Executa o loop de leitura de bytes do cliente. Identifica o tipo de requisição
         * e o comando desejado (1=ADDFILE, 2=DELETE, 3=GETFILESLIST, 4=GETFILE) e 
         * executa a ação manipulando arquivos no diretório de armazenamento.
         * 
         * @return void
         */
        @Override
        public void run() {
            try (DataInputStream in = new DataInputStream(socket.getInputStream());
                 DataOutputStream out = new DataOutputStream(socket.getOutputStream())) {

                while (true) {
                    try {
                        byte msgType = in.readByte(); // 1 byte: requisição (0x01)
                        if (msgType != 1) continue;

                        byte cmdId = in.readByte(); // 1 byte: código do comando
                        int nameSize = in.readUnsignedByte(); // 1 byte: tamanho do nome
                        byte[] nameBytes = new byte[nameSize];
                        in.readFully(nameBytes);
                        String filename = new String(nameBytes, StandardCharsets.UTF_8); // Nome do arquivo em bytes

                        switch (cmdId) {
                            case 1: // ADDFILE
                                logger.info("Comando ADDFILE para o arquivo: " + filename);
                                int fileSize = in.readInt(); // 4 bytes: tamanho do arquivo em bytes
                                File novoFicheiro = new File(PASTA_PADRAO, filename);
                                try (FileOutputStream fos = new FileOutputStream(novoFicheiro)) {
                                    for (int i = 0; i < fileSize; i++) {
                                        fos.write(in.readByte()); // Recebimento byte a byte
                                    }
                                }
                                enviarResposta(out, cmdId, (byte) 1);
                                break;

                            case 2: // DELETE
                                logger.info("Comando DELETE para o arquivo: " + filename);
                                File ficheiroApagar = new File(PASTA_PADRAO, filename);
                                byte status = (ficheiroApagar.exists() && ficheiroApagar.delete()) ? (byte) 1 : (byte) 2;
                                enviarResposta(out, cmdId, status); // Status 1=SUCCESS, 2=ERROR
                                break;

                            case 3: // GETFILESLIST
                                logger.info("Comando GETFILESLIST");
                                enviarResposta(out, cmdId, (byte) 1);
                                File pasta = new File(PASTA_PADRAO);
                                File[] lista = pasta.listFiles(File::isFile);
                                if (lista == null) lista = new File[0];
                                
                                out.writeShort(lista.length); // 2 bytes: número de arquivos
                                for (File f : lista) {
                                    byte[] fNameBytes = f.getName().getBytes(StandardCharsets.UTF_8);
                                    out.writeByte(fNameBytes.length); // 1 byte: tamanho do nome
                                    out.write(fNameBytes); // Nome do arquivo
                                }
                                break;

                            case 4: // GETFILE
                                logger.info("Comando GETFILE para o arquivo: " + filename);
                                File ficheiroEnviar = new File(PASTA_PADRAO, filename);
                                if (ficheiroEnviar.exists()) {
                                    enviarResposta(out, cmdId, (byte) 1);
                                    out.writeInt((int) ficheiroEnviar.length()); // 4 bytes: tamanho do arquivo
                                    try (FileInputStream fis = new FileInputStream(ficheiroEnviar)) {
                                        int b;
                                        while ((b = fis.read()) != -1) {
                                            out.writeByte(b); // Envio byte a byte
                                        }
                                    }
                                } else {
                                    enviarResposta(out, cmdId, (byte) 2);
                                }
                                break;
                        }
                    } catch (EOFException e) {
                        break; // Conexão encerrada pelo cliente
                    }
                }
            } catch (IOException e) {
                logger.warning("Conexão interrompida com o cliente.");
            }
        }
        /**
         * Monta e envia o cabeçalho de resposta padrão para o cliente seguindo as 
         * regras do protocolo customizado.
         * 
         * @param out Canal de comunicação de saída do socket.
         * @param cmdId Código do comando que gerou a resposta.
         * @param status Código de status final (1 para Sucesso, 2 para Erro).
         * @throws IOException Se houver falha de escrita no soquete.
         */
        private void enviarResposta(DataOutputStream out, byte cmdId, byte status) throws IOException {
            out.writeByte(2); // 1 byte: resposta (0x02)
            out.writeByte(cmdId); // 1 byte: código do comando
            out.writeByte(status); // 1 byte: status code (1 ou 2)
        }
    }
}