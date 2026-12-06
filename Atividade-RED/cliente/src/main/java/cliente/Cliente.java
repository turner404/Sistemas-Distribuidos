/*
 * ============================================================================
 * Descrição: Cliente TCP (Java) do serviço de filmes. Monta uma Requisicao
 *            (Protocol Buffers), envia pelo socket como
 *            [4 bytes com o tamanho][bytes do protobuf] e lê a Resposta no
 *            mesmo formato. Se o servidor devolver erro, mostra a mensagem.
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 01/12/2026
 * ============================================================================
 */
package cliente;

import filmes.pb.Filme;
import filmes.pb.Requisicao;
import filmes.pb.Requisicao.Operacao;
import filmes.pb.Resposta;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Cliente {

    private static final Scanner teclado = new Scanner(System.in);
    private static DataInputStream entrada;
    private static DataOutputStream saida;

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "localhost";
        int porta = args.length > 1 ? Integer.parseInt(args[1]) : 7000;

        try (Socket socket = new Socket(host, porta)) {
            entrada = new DataInputStream(socket.getInputStream());
            saida = new DataOutputStream(socket.getOutputStream());
            System.out.println("Conectado ao servidor " + host + ":" + porta);

            while (true) {
                System.out.println();
                System.out.println("1) Criar filme        2) Buscar por id");
                System.out.println("3) Atualizar filme    4) Remover filme");
                System.out.println("5) Listar por ator    6) Listar por categoria");
                System.out.println("0) Sair");
                String opcao = ler("> ");
                switch (opcao) {
                    case "0" -> { return; }
                    case "1" -> criar();
                    case "2" -> buscar();
                    case "3" -> atualizar();
                    case "4" -> remover();
                    case "5" -> listar(Operacao.LISTAR_POR_ATOR, ler("Ator: "));
                    case "6" -> listar(Operacao.LISTAR_POR_CATEGORIA, ler("Categoria (ex.: Drama, Comedy): "));
                    default -> System.out.println("Opção inválida.");
                }
            }
        }
    }

    // ----------------------------------------------------- Comunicação

    // Envia a requisição e espera a resposta. Devolve null (e mostra o erro) se falhou.
    private static Resposta enviar(Requisicao req) throws IOException {
        byte[] dados = req.toByteArray();          // objeto -> bytes (serialização)
        saida.writeInt(dados.length);              // 4 bytes de tamanho (big-endian)
        saida.write(dados);
        saida.flush();

        byte[] resposta = new byte[entrada.readInt()];
        entrada.readFully(resposta);
        Resposta resp = Resposta.parseFrom(resposta); // bytes -> objeto
        if (!resp.getSucesso()) {
            System.out.println("ERRO: " + resp.getErro());
            return null;
        }
        return resp;
    }

    // ------------------------------------------------------------- CRUD

    private static void criar() throws IOException {
        Filme.Builder f = Filme.newBuilder();
        preencher(f);
        Resposta resp = enviar(Requisicao.newBuilder().setOperacao(Operacao.CRIAR).setFilme(f).build());
        if (resp != null) System.out.println("Filme criado com id " + resp.getFilmes(0).getId());
    }

    private static void buscar() throws IOException {
        Resposta resp = enviar(Requisicao.newBuilder().setOperacao(Operacao.BUSCAR).setId(ler("Id: ")).build());
        if (resp != null) mostrar(resp.getFilmes(0));
    }

    // Busca o filme atual e pede os novos valores (Enter mantém o valor atual).
    private static void atualizar() throws IOException {
        Resposta atual = enviar(Requisicao.newBuilder().setOperacao(Operacao.BUSCAR).setId(ler("Id: ")).build());
        if (atual == null) return;
        System.out.println("(Enter mantém o valor atual)");
        Filme.Builder f = atual.getFilmes(0).toBuilder();
        preencher(f);
        Resposta resp = enviar(Requisicao.newBuilder().setOperacao(Operacao.ATUALIZAR).setFilme(f).build());
        if (resp != null) System.out.println("Filme atualizado.");
    }

    private static void remover() throws IOException {
        Resposta resp = enviar(Requisicao.newBuilder().setOperacao(Operacao.REMOVER).setId(ler("Id: ")).build());
        if (resp != null) System.out.println("Filme removido.");
    }

    // -------------------------------------------------------- Listagens

    private static void listar(Operacao operacao, String filtro) throws IOException {
        Resposta resp = enviar(Requisicao.newBuilder().setOperacao(operacao).setFiltro(filtro).build());
        if (resp == null) return;
        if (resp.getFilmesCount() == 0) {
            System.out.println("Nenhum filme encontrado.");
            return;
        }
        for (Filme f : resp.getFilmesList()) {
            System.out.printf("%s  %-4d  %s%n", f.getId(), f.getYear(), f.getTitle());
        }
        System.out.println(resp.getFilmesCount() + " filme(s) (máximo 20).");
    }

    // ---------------------------------------------------------- Auxiliares

    // Pede cada campo ao usuário. Se ele só apertar Enter, o valor atual fica.
    private static void preencher(Filme.Builder f) {
        f.setTitle(ler("Título", f.getTitle()));
        f.setYear(lerInt("Ano", f.getYear()));
        f.setRuntime(lerInt("Duração (min)", f.getRuntime()));
        f.setReleased(ler("Lançamento (AAAA-MM-DD)", f.getReleased()));
        f.setRated(ler("Classificação", f.getRated()));
        f.setPlot(ler("Sinopse", f.getPlot()));
        f.setFullplot(ler("Sinopse completa", f.getFullplot()));
        List<String> generos = lerLista("Gêneros", f.getGenresList());
        List<String> elenco = lerLista("Elenco", f.getCastList());
        List<String> diretores = lerLista("Diretores", f.getDirectorsList());
        List<String> paises = lerLista("Países", f.getCountriesList());
        f.clearGenres().addAllGenres(generos);
        f.clearCast().addAllCast(elenco);
        f.clearDirectors().addAllDirectors(diretores);
        f.clearCountries().addAllCountries(paises);
    }

    private static void mostrar(Filme f) {
        System.out.println("Id:            " + f.getId());
        System.out.println("Título:        " + f.getTitle());
        System.out.println("Ano:           " + f.getYear());
        System.out.println("Duração:       " + f.getRuntime() + " min");
        System.out.println("Lançamento:    " + f.getReleased());
        System.out.println("Classificação: " + f.getRated());
        System.out.println("Tipo:          " + f.getType());
        System.out.println("Gêneros:       " + String.join(", ", f.getGenresList()));
        System.out.println("Elenco:        " + String.join(", ", f.getCastList()));
        System.out.println("Diretores:     " + String.join(", ", f.getDirectorsList()));
        System.out.println("Países:        " + String.join(", ", f.getCountriesList()));
        System.out.println("Sinopse:       " + f.getPlot());
        System.out.println("Comentários:   " + f.getNumMflixComments());
        System.out.println("Atualizado em: " + f.getLastupdated());
    }

    private static String ler(String prompt) {
        System.out.print(prompt);
        return teclado.nextLine().trim();
    }

    private static String ler(String campo, String atual) {
        String s = ler(campo + (atual.isEmpty() ? "" : " [" + atual + "]") + ": ");
        return s.isEmpty() ? atual : s;
    }

    private static int lerInt(String campo, int atual) {
        String s = ler(campo, atual == 0 ? "" : String.valueOf(atual));
        try {
            return s.isEmpty() ? 0 : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            System.out.println("  número inválido, usando 0");
            return 0;
        }
    }

    // Lista digitada separada por vírgulas: "Drama, Comedy"
    private static List<String> lerLista(String campo, List<String> atual) {
        String s = ler(campo + " (separados por vírgula)", String.join(", ", atual));
        List<String> lista = new ArrayList<>();
        for (String item : s.split(",")) {
            if (!item.isBlank()) lista.add(item.trim());
        }
        return lista;
    }
}
