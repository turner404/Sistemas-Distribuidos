# Atividade Serviço de Mensagens – Notificação de Tweets (RabbitMQ)

Python (coletor e assinante): Victórya Carolina Guimarães da Luz · Java (classificador): Augusto Maccagnan Mendes

**Data de criação:** 20/11/2026

Comunicação indireta com **fila de mensagens** e **publish-subscribe** no RabbitMQ.

| Componente     | Linguagem | O que faz                                                        |
|----------------|-----------|------------------------------------------------------------------|
| `coletor.py`   | Python    | lê `tweets.json`, pré-processa e envia para a fila `tweets`      |
| `Classificador`| Java      | consome a fila, descobre o tópico e publica no exchange `topicos` |
| `assinante.py` | Python    | assina um ou mais tópicos e recebe as notificações               |

As duas linguagens só conversam pelo RabbitMQ (mensagens em JSON): o coletor
(Python) alimenta o classificador (Java), e o classificador (Java) alimenta os
assinantes (Python).

```
coletor.py ──► [fila: tweets] ──► Classificador ──► [exchange: topicos] ──► fila assinante.ana ──► assinante.py ana
  (Python)                         (Java)           routing key = tópico ──► fila assinante.bia ──► assinante.py bia
                                     │
                                     └─ sem tópico: descartado
```

## Como funciona

1. **Coleta:** o coletor lê os tweets de um arquivo JSON (no lugar da busca no
   Twitter), tira espaços extras, descarta textos vazios e mantém só
   `id`, `usuario`, `data` e `texto`.
2. **Fila:** cada tweet vai para a fila durável `tweets`, como mensagem persistente.
3. **Classificação:** o classificador deixa o texto em minúsculas, tira os acentos e
   conta quantas palavras-chave de cada tópico aparecem. O tópico com mais palavras
   vence. Se nenhuma aparece, o tweet é **descartado**. Se houver mais de um
   classificador rodando, o RabbitMQ divide os tweets entre eles.
4. **Publicação:** o tweet é publicado no exchange `topicos` (tipo *direct*), com o
   nome do tópico como routing key: `futebol`, `volei` ou `basquete`.
5. **Assinatura:** cada assinante tem uma fila durável própria (`assinante.<nome>`)
   ligada aos tópicos que escolheu. Depois de assinar uma vez, ele recebe também os
   tweets publicados enquanto estava desligado.

## Requisitos

- Docker (para o RabbitMQ)
- Python 3.8+
- Java 17+ (o `mvnw` baixa o Maven sozinho)

## Como executar

**1. RabbitMQ** (painel em http://localhost:15672, usuário `sd`, senha `sd`):

```
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 -e RABBITMQ_DEFAULT_USER=sd -e RABBITMQ_DEFAULT_PASS=sd rabbitmq:3-management
```

**2. Assinantes** (um terminal para cada; assine **antes** de coletar):

```
cd python
pip install -r requirements.txt
python assinante.py ana futebol volei
python assinante.py bia basquete
```

**3. Classificador:**

```
cd java
./mvnw -q compile exec:java          (Windows: mvnw.cmd -q compile exec:java)
```

**4. Coletor:**

```
cd python
python coletor.py                    (ou: python coletor.py outro_arquivo.json)
```

### Rodando em máquinas diferentes

Todos os programas usam as variáveis `RABBIT_HOST`, `RABBIT_USER` e `RABBIT_PASS`
(padrão: `localhost`, `sd`, `sd`). Para usar o RabbitMQ de outra máquina (PowerShell):

```
$env:RABBIT_HOST = "192.168.0.10"
```

O usuário padrão `guest` do RabbitMQ só funciona em localhost; por isso o
container cria o usuário `sd`.

## Exemplo de execução

Classificador:

```text
Classificador aguardando tweets na fila 'tweets'...
-> futebol        Que GOL do Flamengo no fim do jogo! Esse atacante está voando no Brasileirão.
-> volei          Bloqueio perfeito da seleção de vôlei, levantador jogou demais hoje!
-> basquete       Que enterrada no último quarto! A NBA está cada vez melhor.
DESCARTADO        Receita de bolo de cenoura com cobertura de chocolate, quem quer?
...
```

Assinante `ana` (futebol, volei):

```text
'ana' assinou: futebol, volei. Aguardando tweets (Ctrl+C para sair)...
[futebol] @torcedor_rubro (2026-11-20 19:02): Que GOL do Flamengo no fim do jogo! Esse atacante está voando no Brasileirão.
[volei] @volei_br (2026-11-20 19:05): Bloqueio perfeito da seleção de vôlei, levantador jogou demais hoje!
...
```

Assinante `bia` (basquete):

```text
'bia' assinou: basquete. Aguardando tweets (Ctrl+C para sair)...
[basquete] @cesta3 (2026-11-20 19:07): Que enterrada no último quarto! A NBA está cada vez melhor.
...
```
