# Protocolo de upload de arquivos via UDP (Questão 2)

## Visão geral

O arquivo é enviado em partes de até 1024 bytes. Como o UDP não garante entrega nem ordem, o protocolo usa o esquema *stop-and-wait*: o cliente só envia o pacote seguinte após receber a confirmação (ACK) do atual. Se a confirmação não chegar em 500 ms, o pacote é retransmitido (no máximo 10 tentativas). O servidor identifica cada transferência pelo endereço (IP:porta) do cliente, o que permite transferências simultâneas.

## Formato dos pacotes

Todos os pacotes têm o mesmo cabeçalho de 5 bytes, seguido de um conteúdo (payload) de tamanho variável:

```
+------------+-----------------------------+------------------+
| Tipo (1 B) | Sequência (4 B, big-endian) | Payload (0..n B) |
+------------+-----------------------------+------------------+
```

| Tipo | Nome  | Sentido            | Sequência               | Payload                                          |
|------|-------|--------------------|-------------------------|--------------------------------------------------|
| 1    | START | cliente → servidor | 0                       | tamanho do arquivo (8 B, big-endian) + nome (UTF-8) |
| 2    | DATA  | cliente → servidor | 1, 2, ..., N            | até 1024 bytes do arquivo                        |
| 3    | END   | cliente → servidor | N + 1                   | checksum SHA-1 do arquivo (20 B)                 |
| 4    | ACK   | servidor → cliente | a do pacote confirmado  | vazio                                            |
| 5    | OK    | servidor → cliente | a do END                | vazio (arquivo íntegro e gravado)                |
| 6    | ERRO  | servidor → cliente | a do END                | vazio (tamanho ou SHA-1 não conferem)            |

N = ⌈tamanho / 1024⌉. Um arquivo vazio tem N = 0 (somente START e END).

## Diagrama de sequência

```
Cliente                                        Servidor
   |--- START (seq 0, tamanho, nome) ------------>|
   |<----------------------------- ACK (seq 0) ---|
   |--- DATA (seq 1, 1024 B) -------------------->|
   |<----------------------------- ACK (seq 1) ---|
   |                    ...                       |
   |--- DATA (seq N, <= 1024 B) ----------------->|
   |<----------------------------- ACK (seq N) ---|
   |--- END (seq N+1, SHA-1) -------------------->|
   |<----------------------- OK / ERRO (seq N+1) -|
```

## Regras

**Cliente.** Envia um pacote e aguarda a resposta com o mesmo número de sequência; respostas com outro número (duplicadas) são ignoradas. Sem resposta em 500 ms, reenvia o pacote; após 10 tentativas, desiste.

**Servidor.**
- START: cria (ou reinicia) a transferência do cliente e responde ACK.
- DATA com a sequência esperada: acrescenta o conteúdo ao arquivo e responde ACK. DATA já recebido (ACK perdido): apenas reenvia o ACK. DATA com sequência futura: ignora.
- END: compara o tamanho recebido com o declarado no START e o SHA-1 calculado com o recebido. Se ambos conferem, grava o arquivo em `servidor_arquivos/` e responde OK; caso contrário, não grava e responde ERRO. A resposta fica guardada para ser reenviada caso o END seja retransmitido.
- Somente o nome base do arquivo é usado, evitando gravação fora da pasta padrão.
- Ao final de cada transferência, uma linha é registrada em `servidor.log` com início, fim, nome, tamanho, origem e resultado.
