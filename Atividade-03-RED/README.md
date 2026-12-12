# Atividade RED – Gerenciamento de Filmes (TCP + Protocol Buffers)

Servidor Python: Victórya Carolina Guimarães da Luz · Cliente Java: Augusto Maccagnan Mendes

**Data de criação:** 01/12/2026

Comunicação entre dois processos por **socket TCP**, com os dados codificados em
**Protocol Buffers** (representação externa de dados). O servidor usa a coleção
`movies` da base `sample_mflix` do MongoDB.

```
Atividade-RED/
├── proto/filmes.proto        formato das mensagens (usado pelos dois lados)
├── servidor/                 servidor TCP em Python + MongoDB
│   ├── servidor.py
│   └── filmes_pb2.py         gerado a partir do .proto
└── cliente/                  cliente TCP em Java (Maven)
    └── src/main/java/cliente/Cliente.java
```

## Protocolo

São só duas mensagens, definidas em `proto/filmes.proto`:

- `Requisicao` (cliente → servidor): `operacao` + `filme` (criar/atualizar) ou
  `id` (buscar/remover) ou `filtro` (nome do ator ou da categoria).
- `Resposta` (servidor → cliente): `sucesso`, `erro` (mensagem quando falha) e
  `filmes` (um filme no CRUD, vários nas listagens).

O TCP é um fluxo de bytes e não separa mensagens, por isso cada mensagem vai
precedida do seu tamanho:

```
[ 4 bytes: tamanho N (big-endian) ][ N bytes: mensagem protobuf ]
```

Em Java: `writeInt` / `readInt` + `readFully`. Em Python: `struct.pack(">I")` /
`struct.unpack(">I")`. O cliente mantém a conexão aberta e manda várias
requisições; o servidor atende vários clientes ao mesmo tempo (uma thread por cliente).

```
Cliente (Java)                               Servidor (Python)
   | -- [tam][Requisicao{BUSCAR, id}] ------>  |  ParseFromString
   |                                           |  consulta o MongoDB
   | <----- [tam][Resposta{sucesso, filmes}] - |  SerializeToString
```

## Operações e erros

| Operação               | Usa      | Erros devolvidos                                   |
|------------------------|----------|----------------------------------------------------|
| `CRIAR`                | `filme`  | title vazio, year vazio, data fora de AAAA-MM-DD   |
| `BUSCAR`               | `id`     | id vazio, id inválido, filme não existe            |
| `ATUALIZAR`            | `filme`  | os do CRIAR + id inválido, filme não existe         |
| `REMOVER`              | `id`     | id vazio, id inválido, filme não existe            |
| `LISTAR_POR_ATOR`      | `filtro` | nome vazio                                         |
| `LISTAR_POR_CATEGORIA` | `filtro` | nome vazio                                         |

- Os campos `imdb`, `tomatoes` e `awards` foram ignorados, como o enunciado permite.
- Na busca por ator, o nome pode ser parcial e não diferencia maiúsculas
  (`hanks` encontra "Tom Hanks").
- Na busca por categoria, o nome do gênero tem que ser exato, mas também não
  diferencia maiúsculas (`drama`).
- As listagens devolvem no máximo 20 filmes, dos mais recentes para os mais antigos.

## Como executar

**1. MongoDB com a base sample_mflix.** Pode ser o Atlas com o *Sample Dataset*
(passando a string de conexão em `MONGO_URI`) ou local com Docker:

```
docker run -d --name mongo-filmes -p 27017:27017 mongo:7
curl -O https://atlas-education.s3.amazonaws.com/sampledata.archive
docker cp sampledata.archive mongo-filmes:/tmp/s.archive
docker exec mongo-filmes mongorestore --archive=/tmp/s.archive --nsInclude=sample_mflix.movies
```

**2. Servidor (Python 3.8+):**

```
cd servidor
pip install -r requirements.txt
python servidor.py
```

Aguarde a mensagem `Servidor TCP de filmes na porta 7000`. Com Atlas (PowerShell):
`$env:MONGO_URI = "mongodb+srv://usuario:senha@cluster.xxxxx.mongodb.net"`.

**3. Cliente (Java 17+).** O `mvnw` baixa o Maven sozinho e gera as classes a partir do `.proto`:

```
cd cliente
./mvnw -q compile exec:java                                    (Windows: mvnw.cmd)
./mvnw -q compile exec:java -Dexec.args="192.168.0.10 7000"    (servidor em outra máquina)
```

**Regerar o código Python** (só se mudar o `.proto`):

```
pip install grpcio-tools
python -m grpc_tools.protoc -I proto --python_out=servidor proto/filmes.proto
```

## Exemplo de uso

```text
> 5
Ator: tom hanks
573a13ecf29313caabdd2280  2014  Toy Story That Time Forgot
573a13d7f29313caabda31b0  2013  Saving Mr. Banks
...
20 filme(s) (máximo 20).

> 2
Id: 000000000000000000000000
ERRO: filme 000000000000000000000000 não existe

> 2
Id: abc
ERRO: id inválido: abc

> 1
Título:
...
ERRO: campo title vazio
```

Log do servidor:

```text
Servidor TCP de filmes na porta 7000
Cliente conectado: ('127.0.0.1', 50621)
BUSCAR: ok
ATUALIZAR: ok
REMOVER: erro - filme 6b158bb2c79ccffa92b34c7e não existe
Cliente desconectado: ('127.0.0.1', 50621)
```
