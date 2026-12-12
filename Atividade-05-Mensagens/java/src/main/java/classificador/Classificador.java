/*
 * ============================================================================
 * Descrição: Classificador de tweets. Consome os tweets da fila "tweets",
 *            identifica o tópico principal por palavras-chave (o tópico com
 *            mais palavras encontradas no texto) e publica o tweet no
 *            exchange "topicos" com o nome do tópico como routing key.
 *            Tweets sem nenhuma palavra-chave são descartados.
 *            Vários classificadores podem rodar ao mesmo tempo: o RabbitMQ
 *            divide os tweets da fila entre eles.
 * Autor: Augusto Maccagnan Mendes
 * Data de criação: 20/11/2026
 * ============================================================================
 */
package classificador;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;
import com.rabbitmq.client.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Classificador {

    private static final String FILA = "tweets";
    private static final String EXCHANGE = "topicos";

    // palavras-chave de cada tópico (minúsculas e sem acento)
    private static final Map<String, List<String>> TOPICOS = new LinkedHashMap<>();
    static {
        TOPICOS.put("futebol", List.of("futebol", "gol", "goleiro", "atacante", "brasileirao",
                "libertadores", "copa", "flamengo", "palmeiras", "corinthians", "gremio"));
        TOPICOS.put("volei", List.of("volei", "saque", "bloqueio", "levantador", "ponteiro",
                "superliga", "set"));
        TOPICOS.put("basquete", List.of("basquete", "nba", "nbb", "enterrada", "arremesso",
                "cesta", "lakers"));
    }

    public static void main(String[] args) throws Exception {
        ConnectionFactory fabrica = new ConnectionFactory();
        fabrica.setHost(variavel("RABBIT_HOST", "localhost"));
        fabrica.setUsername(variavel("RABBIT_USER", "sd"));
        fabrica.setPassword(variavel("RABBIT_PASS", "sd"));
        Connection conexao = fabrica.newConnection();
        Channel canal = conexao.createChannel();

        canal.queueDeclare(FILA, true, false, false, null);                // fila de entrada
        canal.exchangeDeclare(EXCHANGE, BuiltinExchangeType.DIRECT, true); // tópicos de saída
        canal.basicQos(1); // um tweet por vez para cada classificador

        System.out.println("Classificador aguardando tweets na fila '" + FILA + "'...");

        DeliverCallback aoReceber = (tag, mensagem) -> {
            String json = new String(mensagem.getBody(), StandardCharsets.UTF_8);
            JsonObject tweet = JsonParser.parseString(json).getAsJsonObject();
            String texto = tweet.get("texto").getAsString();
            String topico = classificar(texto);

            if (topico == null) {
                System.out.println("DESCARTADO        " + texto);
            } else {
                canal.basicPublish(EXCHANGE, topico, MessageProperties.PERSISTENT_TEXT_PLAIN,
                        mensagem.getBody());
                System.out.printf("%-17s %s%n", "-> " + topico, texto);
            }
            canal.basicAck(mensagem.getEnvelope().getDeliveryTag(), false);
        };
        canal.basicConsume(FILA, false, aoReceber, tag -> { });
    }

    // Devolve o tópico com mais palavras-chave no texto, ou null se nenhuma aparecer.
    static String classificar(String texto) {
        List<String> palavras = List.of(normalizar(texto).split("[^a-z0-9]+"));
        String melhor = null;
        int maiorPontuacao = 0;
        for (Map.Entry<String, List<String>> t : TOPICOS.entrySet()) {
            int pontos = 0;
            for (String chave : t.getValue()) {
                if (palavras.contains(chave)) pontos++;
            }
            if (pontos > maiorPontuacao) {
                maiorPontuacao = pontos;
                melhor = t.getKey();
            }
        }
        return melhor;
    }

    // "Vôlei Brasileirão" -> "volei brasileirao"
    static String normalizar(String texto) {
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase();
    }

    private static String variavel(String nome, String padrao) {
        String valor = System.getenv(nome);
        return valor == null || valor.isEmpty() ? padrao : valor;
    }
}
