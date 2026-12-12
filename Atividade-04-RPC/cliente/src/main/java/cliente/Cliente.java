/*
 * ============================================================================
 * Descrição: Cliente gRPC (Java) do serviço de filmes. Mostra um menu no
 *            terminal e chama o servidor (Python) para criar, buscar, atualizar,
 *            remover e listar filmes por ator ou por categoria. Os erros
 *            enviados pelo servidor (status gRPC) são mostrados ao usuário.
 * Data de criação: 15/11/2026
 * ============================================================================
 */
package cliente;

import filmes.pb.Ator;
import filmes.pb.Categoria;
import filmes.pb.Filme;
import filmes.pb.FilmeId;
import filmes.pb.FilmeServiceGrpc;
import filmes.pb.ListaFilmes;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Cliente {

    private static final Scanner teclado = new Scanner(System.in);
    private static FilmeServiceGrpc.FilmeServiceBlockingStub stub;

    public static void main(String[] args) throws InterruptedException {
        String endereco = args.length > 0 ? args[0] : "localhost:50051";
        ManagedChannel canal = ManagedChannelBuilder.forTarget(endereco).usePlaintext().build();
        stub = FilmeServiceGrpc.newBlockingStub(canal);
        System.out.println("Conectado ao servidor " + endereco);

        while (true) {
            System.out.println();
            System.out.println("1) Criar filme        2) Buscar por id");
            System.out.println("3) Atualizar filme    4) Remover filme");
            System.out.println("5) Listar por ator    6) Listar por categoria");
            System.out.println("0) Sair");
            String opcao = ler("> ");
            if (opcao.equals("0")) break;
            try {
                switch (opcao) {
                    case "1" -> criar();
                    case "2" -> buscar();
                    case "3" -> atualizar();
                    case "4" -> remover();
                    case "5" -> listarPorAtor();
                    case "6" -> listarPorCategoria();
                    default -> System.out.println("Opção inválida.");
                }
            } catch (StatusRuntimeException e) {
                // erro devolvido pelo servidor: código gRPC + mensagem
                System.out.println("ERRO [" + e.getStatus().getCode() + "]: " + e.getStatus().getDescription());
            }
        }
        canal.shutdown();
    }

    // ------------------------------------------------------------- CRUD

    private static void criar() {
        Filme.Builder f = Filme.newBuilder();
        preencher(f);
        Filme criado = stub.criar(f.build());
        System.out.println("Filme criado com id " + criado.getId());
    }

    private static void buscar() {
        String id = ler("Id: ");
        mostrar(stub.buscar(FilmeId.newBuilder().setId(id).build()));
    }

    // Busca o filme atual e pede os novos valores (Enter mantém o valor atual).
    private static void atualizar() {
        String id = ler("Id: ");
        Filme atual = stub.buscar(FilmeId.newBuilder().setId(id).build());
        System.out.println("(Enter mantém o valor atual)");
        Filme.Builder f = atual.toBuilder();
        preencher(f);
        stub.atualizar(f.build());
        System.out.println("Filme atualizado.");
    }

    private static void remover() {
        String id = ler("Id: ");
        stub.remover(FilmeId.newBuilder().setId(id).build());
        System.out.println("Filme removido.");
    }

    // -------------------------------------------------------- Listagens

    private static void listarPorAtor() {
        String nome = ler("Ator: ");
        listar(stub.listarPorAtor(Ator.newBuilder().setNome(nome).build()));
    }

    private static void listarPorCategoria() {
        String nome = ler("Categoria (ex.: Drama, Comedy): ");
        listar(stub.listarPorCategoria(Categoria.newBuilder().setNome(nome).build()));
    }

    private static void listar(ListaFilmes lista) {
        if (lista.getFilmesCount() == 0) {
            System.out.println("Nenhum filme encontrado.");
            return;
        }
        for (Filme f : lista.getFilmesList()) {
            System.out.printf("%s  %-4d  %s%n", f.getId(), f.getYear(), f.getTitle());
        }
        System.out.println(lista.getFilmesCount() + " filme(s) (máximo 20).");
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
