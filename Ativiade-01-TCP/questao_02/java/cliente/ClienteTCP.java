/**
 * ============================================================================
 * Descrição: Cliente TCP que utiliza protocolo binário customizado para
 *            se comunicar com o servidor de arquivos. Converte os comandos em
 *            texto do usuário nos respectivos arrays de bytes estruturados.
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 04/10/2026
 * Datas de atualização: 05/10/2026
 * ============================================================================
 */
import java.io.*;
import java.net.Socket;// Socket inet
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class ClienteTCP {
    private static final String HOST = "127.0.0.1";
    private static final int PORTA = 12346;
    private static final String PASTA_CLIENTE = "cliente_arquivos";
    /**
     * Ponto de entrada do Cliente. Garante a criação da pasta local de downloads,
     * conecta-se ao servidor e processa o envio interativo de comandos 
     * traduzindo-os para o formato binário exigido pela rede.
     * 
     * @param args Argumentos recebidos via linha de comando (não utilizados).
     * @return void
     */    public static void main(String[] args) {
        File dir = new File(PASTA_CLIENTE);
        if (!dir.exists()) dir.mkdir(); // Pasta padrão para gravar os downloads

        try (Socket socket = new Socket(HOST, PORTA);
             DataInputStream in = new DataInputStream(socket.getInputStream());
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             Scanner scanner = new Scanner(System.in)) {

            while (true) {
                System.out.println("\nComandos: ADDFILE <nome> | DELETE <nome> | GETFILESLIST | GETFILE <nome> | EXIT");
                System.out.print("> ");
                String linha = scanner.nextLine().trim();
                if (linha.equalsIgnoreCase("EXIT")) break;

                String[] partes = linha.split(" ");
                String comando = partes[0].toUpperCase();
                String filename = partes.length > 1 ? partes[1] : "";

                byte[] nameBytes = filename.getBytes(StandardCharsets.UTF_8);

                switch (comando) {
                    case "ADDFILE":
                        File uploadFile = new File(PASTA_CLIENTE, filename);
                        if (!uploadFile.exists()) {
                            System.out.println("Ficheiro não encontrado na pasta do cliente.");
                            continue;
                        }
                        enviarCabecalho(out, (byte) 1, nameBytes); // Requisicao(1), Comando(1), FilenameSize, Filename
                        out.writeInt((int) uploadFile.length()); // Tamanho do ficheiro em 4 bytes
                        try (FileInputStream fis = new FileInputStream(uploadFile)) {
                            int b;
                            while ((b = fis.read()) != -1) out.writeByte(b); // Envio byte a byte
                        }
                        lerResposta(in);
                        break;

                    case "DELETE":
                        enviarCabecalho(out, (byte) 2, nameBytes); // Comando(2) para remoção
                        lerResposta(in);
                        break;

                    case "GETFILESLIST":
                        enviarCabecalho(out, (byte) 3, new byte[0]); // Comando(3) sem nome de ficheiro
                        if (lerResposta(in) == 1) { // 1 = SUCCESS
                            int numFiles = in.readUnsignedShort(); // 2 bytes: número de ficheiros
                            System.out.println("Ficheiros no servidor (" + numFiles + "):");
                            for (int i = 0; i < numFiles; i++) {
                                int size = in.readUnsignedByte(); // 1 byte: tamanho do nome
                                byte[] fBytes = new byte[size];
                                in.readFully(fBytes);
                                System.out.println(" - " + new String(fBytes, StandardCharsets.UTF_8)); // Nome do arquivo
                            }
                        }
                        break;

                    case "GETFILE":
                        enviarCabecalho(out, (byte) 4, nameBytes); // Comando(4) para download
                        if (lerResposta(in) == 1) { // Verifica o código de status
                            int fileSize = in.readInt(); // 4 bytes: tamanho do ficheiro
                            File downloadFile = new File(PASTA_CLIENTE, filename);
                            try (FileOutputStream fos = new FileOutputStream(downloadFile)) {
                                System.out.println("Iniciando download de " + fileSize + " bytes...");
                                for (int i = 0; i < fileSize; i++) {
                                    fos.write(in.readByte()); // Receção byte a byte
                                    if(i % (fileSize / 100) == 0) { // A cada 1%, imprime progresso
                                        System.out.print("\r|");
                                        for(int j = 0; j < 100; j++){
                                            if(j <= (i * 100 / fileSize)) System.out.print("█");
                                            else System.out.print(" ");
                                        }
                                        System.out.print("|");
                                    }
                                }
                                System.out.println("");
                            }
                            System.out.println("Download concluído: " + fileSize + " bytes recebidos.");
                        }
                        break;

                    default:
                        System.out.println("Comando inválido.");
                }
            }
        } catch (IOException e) {
            System.err.println("Erro na comunicação: " + e.getMessage());
        }
    }
    /**
     * Escreve o cabeçalho base de requisição no canal de comunicação seguindo 
     * a estrutura do protocolo binário customizado.
     * 
     * @param out O canal de dados de saída TCP.
     * @param cmdId ID binário do comando sendo requisitado (ex: 1, 2, 3 ou 4).
     * @param nameBytes O nome do arquivo codificado em UTF-8.
     * @throws IOException Se a conexão de rede falhar durante o envio.
     */
    private static void enviarCabecalho(DataOutputStream out, byte cmdId, byte[] nameBytes) throws IOException {
        out.writeByte(1); // 1 byte: requisição (0x01)
        out.writeByte(cmdId); // 1 byte: código do comando
        out.writeByte(nameBytes.length); // 1 byte: tamanho do nome
        if (nameBytes.length > 0) out.write(nameBytes); // Nome do ficheiro em bytes
    }
    /**
     * Lê a resposta do servidor TCP baseada no protocolo customizado e 
     * retorna o código numérico do status.
     * 
     * @param in O canal de dados de entrada TCP.
     * @return 1 se a operação no servidor foi um sucesso, 2 caso contrário.
     * @throws IOException Se houver interrupção abrupta da rede.
     */
    private static byte lerResposta(DataInputStream in) throws IOException {
        byte msgType = in.readByte(); // 1 byte: resposta (0x02)
        byte cmdId = in.readByte();   // 1 byte: código do comando
        byte status = in.readByte();  // 1 byte: status code (1-SUCCESS, 2-ERROR)
        
        System.out.println("Status da operação: " + (status == 1 ? "SUCCESS" : "ERROR"));
        return status;
    }
}