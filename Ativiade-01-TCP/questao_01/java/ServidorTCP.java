/**
 * ============================================================================
 * Descrição: Servidor TCP que fornece acesso remoto ao sistema de arquivos 
 *            via rede. Suporta autenticação de usuário e permite navegação
 *            entre diretórios e listagem de arquivos e pastas.
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 04/10/2026
 * Datas de atualização: 05/10/2026
 * ============================================================================
 */
import java.io.*;// InputStream, OutputStream, DataInputStream, DataOutputStream
import java.net.*;// Socket inet
import java.util.HashMap;// Hash usuários/senhas
import java.util.Map;

public class ServidorTCP {
    private static final int PORTA = 12345;

    // Armazena os pares de usuário e hashes de senha para autenticação
    public static Map<String, String> utilizadores = new HashMap<>();

    static {
        // usuário: admin / senha: password
        utilizadores.put("admin", "b109f3bbbc244eb82441917ed06d618b9008dd09b3befd1b5e07394c706a8bb980b1d7785e5976ec049b46df5f1326af5a2ea6d103fd07c95385ffab0cacbc86");
    }
    /**
     * Ponto de entrada do servidor. Inicializa o socket do servidor e entra 
     * em um loop infinito para aguardar e aceitar conexões de clientes.
     * 
     * @param argumentosLinhaComando Parâmetros informados na inicialização do programa (não utilizados).
     * @return void
     */
    public static void main(String[] args) {
        ClienteHandler handler = null;
        try (ServerSocket serverSocket = new ServerSocket(PORTA)) {
            System.out.println("Servidor iniciado na porta " + PORTA);
            while (true) {
                Socket cliente = serverSocket.accept();
                handler = new ClienteHandler(cliente);
                handler.start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    /**
     * Classe interna (Thread) responsável por gerenciar a comunicação 
     * com um cliente específico de forma assíncrona.
     */
    private static class ClienteHandler extends Thread {
        private Socket socket;
        private boolean autenticado = false;
        private File diretorioAtual;
        /**
         * Construtor para inicializar a classe para Thread de atendimento do cliente
         * 
         * @param socketCliente Instância de Socket representando a conexão aceita com o cliente.
         */
        public ClienteHandler(Socket socket) {
            this.socket = socket;
            this.diretorioAtual = new File("."); // Começa no diretório atual de execução
        }
        /**
         * Método executado ao iniciar a Thread. Lê o fluxo de entrada para 
         * receber comandos do cliente (CONNECT, PWD, CHDIR, GETFILES, GETDIRS, EXIT), 
         * executa a ação solicitada e retorna o resultado no fluxo de saída.
         * 
         * @return void
         */
        @Override
        public void run() {
            try (DataInputStream in = new DataInputStream(socket.getInputStream());
                    DataOutputStream out = new DataOutputStream(socket.getOutputStream())) {

                boolean executando = true;
                while (executando) {
                    String requisicao = in.readUTF(); // Lê a solicitação em UTF
                    String[] partes = requisicao.split(" ", 2);
                    String comando = partes[0].toUpperCase();

                    switch (comando) {
                        case "CONNECT":
                            if (partes.length > 1) {
                                String[] credenciais = partes[1].split(",");
                                if (credenciais.length == 2) {
                                    String user = credenciais[0].trim();
                                    String passHash = credenciais[1].trim();
                                    if (ServidorTCP.utilizadores.containsKey(user) && ServidorTCP.utilizadores.get(user).equalsIgnoreCase(passHash)) {
                                        autenticado = true;
                                        out.writeUTF("SUCCESS"); // Retorna SUCCESS em caso de sucesso
                                    } else {
                                        out.writeUTF("ERROR"); // Retorna ERROR em caso de falha
                                    }
                                } else {
                                    out.writeUTF("ERROR");
                                }
                            } else {
                                out.writeUTF("ERROR");
                            }
                            break;

                        case "PWD":
                            if (!autenticado) { out.writeUTF("ERROR"); break; }
                            out.writeUTF(diretorioAtual.getCanonicalPath().replace("\\", "/")); // Devolve o caminho com barras
                            break;

                        case "CHDIR":
                            if (!autenticado || partes.length < 2) { out.writeUTF("ERROR"); break; }
                            File novoDir = new File(diretorioAtual, partes[1].trim());
                            if (novoDir.exists() && novoDir.isDirectory()) {
                                diretorioAtual = novoDir;
                                out.writeUTF("SUCCESS"); // Retorna SUCCESS se alterar
                            } else {
                                out.writeUTF("ERROR");
                            }
                            break;

                        case "GETFILES":
                            if (!autenticado) { out.writeUTF("ERROR"); break; }
                            File[] ficheiros = diretorioAtual.listFiles(File::isFile);
                            if (ficheiros != null) {
                                out.writeUTF(String.valueOf(ficheiros.length)); // Número de arquivos em String UTF
                                for (File f : ficheiros) {
                                    out.writeUTF(f.getName()); // Nome de cada arquivo em String UTF
                                }
                            } else {
                                out.writeUTF("0");
                            }
                            break;

                        case "GETDIRS":
                            if (!autenticado) { out.writeUTF("ERROR"); break; }
                            File[] diretorios = diretorioAtual.listFiles(File::isDirectory);
                            if (diretorios != null) {
                                out.writeUTF(String.valueOf(diretorios.length)); // Número de diretórios em String UTF
                                for (File d : diretorios) {
                                    out.writeUTF(d.getName()); // Nome de cada diretório em String UTF
                                }
                            } else {
                                out.writeUTF("0");
                            }
                            break;

                        case "EXIT":
                            executando = false; // Finaliza a conexão
                            break;

                        default:
                            out.writeUTF("ERROR");
                    }
                }
            } catch (IOException e) {
                System.out.println("Conexão com cliente terminada.");
            }
        }
    }

}