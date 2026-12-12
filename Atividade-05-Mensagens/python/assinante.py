"""
============================================================================
Descrição: Assinante de tópicos. Cria uma fila própria e durável
           ("assinante.<nome>") e liga essa fila aos tópicos escolhidos no
           exchange "topicos". Como a fila é durável, depois de assinar uma
           vez o assinante recebe também os tweets publicados enquanto
           estava desligado.
Uso:       python assinante.py <nome> <topico> [<topico> ...]
           ex.: python assinante.py ana futebol volei
Autora: Victórya Carolina Guimarães da Luz
Data de criação: 20/11/2026
============================================================================
"""
import json
import sys

import pika

from coletor import conectar

EXCHANGE = "topicos"


def main():
    if len(sys.argv) < 3:
        print("Uso: python assinante.py <nome> <topico> [<topico> ...]")
        print("Tópicos: futebol, volei, basquete")
        sys.exit(1)
    nome, topicos = sys.argv[1], sys.argv[2:]

    conexao = conectar()
    canal = conexao.channel()
    canal.exchange_declare(exchange=EXCHANGE, exchange_type="direct", durable=True)

    # assinatura: fila do assinante ligada a cada tópico de interesse
    fila = f"assinante.{nome}"
    canal.queue_declare(queue=fila, durable=True)
    for topico in topicos:
        canal.queue_bind(queue=fila, exchange=EXCHANGE, routing_key=topico)
    print(f"'{nome}' assinou: {', '.join(topicos)}. Aguardando tweets (Ctrl+C para sair)...")

    def notificar(ch, metodo, propriedades, corpo):
        tweet = json.loads(corpo)
        print(f"[{metodo.routing_key}] {tweet['usuario']} ({tweet['data']}): {tweet['texto']}")
        ch.basic_ack(delivery_tag=metodo.delivery_tag)

    canal.basic_consume(queue=fila, on_message_callback=notificar)
    try:
        canal.start_consuming()
    except KeyboardInterrupt:
        conexao.close()


if __name__ == "__main__":
    main()
