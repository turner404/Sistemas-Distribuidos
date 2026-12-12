# Atividade RPC – Gerenciamento de Filmes (gRPC)

Servidor em **Python** e cliente em **Java**, conversando via **gRPC**.
Os dados vêm da coleção `movies` da base `sample_mflix` do MongoDB.

```
Atividade-RPC/
├── proto/filmes.proto        contrato gRPC (usado pelos dois lados)
├── servidor/                 servidor Python + MongoDB
│   ├── servidor.py
│   ├── filmes_pb2.py         gerado a partir do .proto
│   └── filmes_pb2_grpc.py    gerado a partir do .proto
└── cliente/                  cliente Java (Maven)
    └── src/main/java/cliente/Cliente.java
```

## Funcionalidades (serviço `FilmeService`)

| RPC                  | Entrada     | Saída         | Erros devolvidos                          |
|----------------------|-------------|---------------|-------------------------------------------|
| `Criar`              | `Filme`     | `Filme`       | `INVALID_ARGUMENT` (title/year vazio, data inválida) |
| `Buscar`             | `FilmeId`   | `Filme`       | `INVALID_ARGUMENT` (id vazio/inválido), `NOT_FOUND` |
| `Atualizar`          | `Filme`     | `Filme`       | `INVALID_ARGUMENT`, `NOT_FOUND`           |
| `Remover`            | `FilmeId`   | `Vazio`       | `INVALID_ARGUMENT`, `NOT_FOUND`           |
| `ListarPorAtor`      | `Ator`      | `ListaFilmes` | `INVALID_ARGUMENT` (nome vazio)           |
| `ListarPorCategoria` | `Categoria` | `ListaFilmes` | `INVALID_ARGUMENT` (nome vazio)           |

- Campos `imdb`, `tomatoes` e `awards` foram ignorados (permitido no enunciado).
- `title` e `year` são obrigatórios. `lastupdated` é preenchido pelo servidor.
- Por ator: nome parcial, sem diferenciar maiúsculas (`hanks` acha "Tom Hanks").
- Por categoria: nome exato do gênero, sem diferenciar maiúsculas (`drama`).
- As listagens devolvem no máximo 20 filmes, dos mais recentes para os mais antigos.
- Os erros usam os códigos de status do próprio gRPC; o cliente captura a
  `StatusRuntimeException` e mostra `ERRO [CÓDIGO]: mensagem`.

## 1. MongoDB com a base sample_mflix

**Opção A – Atlas:** crie um cluster gratuito, carregue o *Sample Dataset* e use a
string de conexão na variável `MONGO_URI` (passo 2).

**Opção B – Local com Docker:**

```
docker run -d --name mongo-filmes -p 27017:27017 mongo:7
curl -O https://atlas-education.s3.amazonaws.com/sampledata.archive
docker cp sampledata.archive mongo-filmes:/tmp/s.archive
docker exec mongo-filmes mongorestore --archive=/tmp/s.archive --nsInclude=sample_mflix.movies
```

## 2. Servidor (Python 3.10+)

```
cd servidor
pip install -r requirements.txt
python servidor.py
```

Sem `MONGO_URI` ele usa `mongodb://localhost:27017`. Com Atlas (PowerShell):

```
$env:MONGO_URI = "mongodb+srv://usuario:senha@cluster.xxxxx.mongodb.net"
python servidor.py
```

Aguarde: `Servidor gRPC de filmes na porta 50051`.

> Se o Windows bloquear a DLL do grpcio ("política de Controle de Aplicativo"),
> rode o servidor num container:
> `docker run --rm -p 50051:50051 -e MONGO_URI=mongodb://host.docker.internal:27017 -v "${PWD}:/app" -w /app python:3.12-slim sh -c "pip install -r requirements.txt && python servidor.py"`

## 3. Cliente (Java 17+)

Não precisa instalar Maven: o `mvnw` baixa sozinho. O Maven também gera as
classes gRPC do Java a partir de `../proto/filmes.proto`.

```
cd cliente
./mvnw -q compile exec:java                                   (Windows: mvnw.cmd)
./mvnw -q compile exec:java -Dexec.args="192.168.0.10:50051"  (servidor em outra máquina)
```

## Regerar o código do servidor (só se mudar o .proto)

```
python -m grpc_tools.protoc -I proto --python_out=servidor --grpc_python_out=servidor proto/filmes.proto
```

## Exemplo de uso

```text
1) Criar filme        2) Buscar por id
3) Atualizar filme    4) Remover filme
5) Listar por ator    6) Listar por categoria
0) Sair
> 5
Ator: tom hanks
573a13ecf29313caabdd2280  2014  Toy Story That Time Forgot
573a13ddf29313caabdb4773  2013  Toy Story of Terror
573a13c9f29313caabd7a6ee  2013  Captain Phillips
...
20 filme(s) (máximo 20).

> 2
Id: 000000000000000000000000
ERRO [NOT_FOUND]: filme 000000000000000000000000 não existe

> 2
Id: abc
ERRO [INVALID_ARGUMENT]: id inválido: abc

> 1
Título:
Ano: 2020
...
ERRO [INVALID_ARGUMENT]: campo title vazio
```
