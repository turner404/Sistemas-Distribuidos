/**
 * ============================================================================
 * Descrição: Cliente TCP interativo para o servidor de arquivos. Conecta-se 
 *            ao servidor, lê comandos inseridos pelo usuário no terminal, 
 *            processa hashes SHA-512 para senhas automaticamente e exibe as 
 *            respostas formatadas (arquivos, diretórios ou mensagens de status).
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 04/10/2026
 * Datas de atualização: 05/10/2026
 * ============================================================================
 */
import java.io.*;
import java.net.Socket;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Scanner;

public class ClienteTCP {
    private static final String HOST = "127.0.0.1";
    private static final int PORTA = 12345;
    /**
     * Método principal que inicializa a conexão via soquete e mantém um laço 
     * contínuo de leitura de comandos do terminal, envio ao servidor e exibição 
     * das respectivas respostas.
     * 
     * @param argumentosLinhaComando Argumentos recebidos via linha de comando (não utilizados).
     * @return void
     */
    public static void main(String[] args) {
        try (Socket socket = new Socket(HOST, PORTA);
             DataInputStream in = new DataInputStream(socket.getInputStream());
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             Scanner scanner = new Scanner(System.in)) {

            System.out.println("Conectado ao Servidor Q1. Insira comandos (ex: CONNECT user, password):");
            boolean executando = true;

            while (executando) {
                System.out.print("> ");
                String linha = scanner.nextLine().trim();
                if (linha.isEmpty()) continue;

                // Tratamento especial para enviar a password em SHA-512 no comando CONNECT
                if (linha.toUpperCase().startsWith("CONNECT ")) {
                    linha = processarComandoConnect(linha);
                }

                out.writeUTF(linha); // Envio da solicitação em String UTF

                String comando = linha.split(" ")[0].toUpperCase();
                if (comando.equals("EXIT")) {
                    executando = false; // Finaliza a conexão
                    break;
                }

                // Processamento das respostas
                if (comando.equals("GETFILES") || comando.equals("GETDIRS")) {
                    String respostaStatusOuNum = in.readUTF();
                    if (respostaStatusOuNum.equals("ERROR")) {
                        System.out.println(respostaStatusOuNum);
                    } else {
                        int numItens = Integer.parseInt(respostaStatusOuNum);
                        System.out.println("Total de itens: " + numItens);
                        for (int i = 0; i < numItens; i++) {
                            System.out.println(" - " + in.readUTF()); // Lê cada ficheiro/diretório em String UTF
                        }
                    }
                } else {
                    // Para CONNECT, PWD e CHDIR
                    System.out.println("Resposta: " + in.readUTF());
                }
            }
        } catch (IOException e) {
            System.err.println("Erro de conexão: " + e.getMessage());
        }
    }
    /**
     * Intercepta a string original do comando de conexão, extrai a senha em texto 
     * plano, calcula o hash SHA-512 correspondente e recria a string para envio seguro.
     * 
     * @param linhaComandoOriginal A linha digitada pelo usuário no formato "CONNECT usuario, senha_plana".
     * @return Uma String contendo o comando reconstruído com o hash da senha, 
     *         ou a linha original caso ocorra falha na extração ou no algoritmo.
     */
    private static String processarComandoConnect(String linha) {
        try {
            String[] partes = linha.split(" ", 2);
            if (partes.length < 2) return linha;
            
            String[] credenciais = partes[1].split(",");
            if (credenciais.length < 2) return linha;

            String user = credenciais[0].trim();
            String passwordPlain = credenciais[1].trim();
            
            MessageDigest md = MessageDigest.getInstance("SHA-512"); // Hash SHA-512 da senha
            byte[] hashBytes = md.digest(passwordPlain.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return "CONNECT " + user + ", " + sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return linha;
        }
    }
}