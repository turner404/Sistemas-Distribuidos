"""
============================================================================
Descrição: Coletor de tweets. Lê os tweets do arquivo tweets.json,
           faz um pré-processamento simples (tira espaços extras, descarta
           textos vazios e mantém só os campos usados) e envia cada tweet,
           em JSON, para a fila "tweets" do RabbitMQ.
Uso:       python coletor.py [arquivo.json]
Autora: Victórya Carolina Guimarães da Luz
Data de criação: 20/11/2026
============================================================================
"""
import json
import os
import sys
import time

import pika

FILA = "tweets"


def conectar():
    """Conecta no RabbitMQ (endereço e usuário podem vir de variáveis de ambiente)."""
    host = os.environ.get("RABBIT_HOST", "localhost")
    usuario = os.environ.get("RABBIT_USER", "sd")
    senha = os.environ.get("RABBIT_PASS", "sd")
    parametros = pika.ConnectionParameters(host, credentials=pika.PlainCredentials(usuario, senha))
    return pika.BlockingConnection(parametros)


def main():
    arquivo = sys.argv[1] if len(sys.argv) > 1 else "tweets.json"
    with open(arquivo, encoding="utf-8") as f:
        tweets = json.load(f)

    conexao = conectar()
    canal = conexao.channel()
    canal.queue_declare(queue=FILA, durable=True)  # fila sobrevive a reinício do broker

    enviados = 0
    for t in tweets:
        texto = " ".join(t.get("texto", "").split())  # remove espaços extras
        if not texto:
            continue
        tweet = {"id": t["id"], "usuario": t["usuario"], "data": t["data"], "texto": texto}
        canal.basic_publish(
            exchange="",
            routing_key=FILA,
            body=json.dumps(tweet, ensure_ascii=False).encode("utf-8"),
            properties=pika.BasicProperties(delivery_mode=2),  # mensagem persistente
        )
        enviados += 1
        print(f"Enviado para a fila: [{tweet['id']}] {texto}")
        time.sleep(0.5)  # só para ficar fácil de acompanhar a demonstração

    print(f"{enviados} tweet(s) enviados para a fila '{FILA}'.")
    conexao.close()


if __name__ == "__main__":
    main()
