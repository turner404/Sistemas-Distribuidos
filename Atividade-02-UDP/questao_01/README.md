# Chat P2P via UDP - Questão 01

**Autor:** Augusto Maccagnan Mendes

**Data de criação:** 25/11/2026


## Argumentos

- `<apelido>`: de 1 a 64 bytes.
- `<porta>`: porta UDP local onde o par recebe mensagens.
- `[host:porta ...]`: especificar servidor diretório (opcional).

## 1. Como Executar

### Java

Servidor TCP Diretório

```
cd questao_01/java
java ./servidor/Servidor.java
```

Cliente

```
cd questao_01/java
java ./cliente/Cliente.java ana 5001
java ./cliente/Cliente.java bia 5002 127.0.0.1:9000
```

### Go

Servidor TCP Diretório

```
cd questao_01/go
go run ./servidor/servidor.go
```

Cliente

```
cd questao_01/go
go run ./cliente/cliente.go ana 5001
go run ./cliente/cliente.go bia 5002 127.0.0.1:9000
```

## 2. Formato da Mensagem

| Campo        | Tamanho          |
|--------------|------------------|
| tipo         | 1 byte           |
| tam_apl      | 1 byte           |
| apelido      | tam_apl (1 a 64) bytes |
| tam_msg      | 1 byte           |
| mensagem     | tam_msg (0 a 255) bytes |

Tipos: `1` mensagem normal, `2` emoji, `3` URL, `4` ECHO.

**ECHO:** quem recebe um ECHO devolve exatamente o mesmo pacote para quem enviou. Quando o ECHO volta com o próprio apelido, o programa mostra que aquele par está ativo.

**Emoji:** é enviado o código (ex.: `:feliz:`) e quem recebe mostra o ícone correspondente (😀). Códigos: `:feliz:` `:triste:` `:rindo:` `:coracao:` `:joia:`.

## 4. Bibliotecas Usadas

### Java

Apenas bibliotecas padrão do Java SE:

* **`java.net.*`** (`DatagramSocket`, `DatagramPacket`, `InetSocketAddress`): envio e recebimento de datagramas UDP.
* **`java.io.*`** (`DataOutputStream`, `DataInputStream`, `ByteArray*Stream`): montar e separar os campos da mensagem em bytes.
* **`java.nio.charset.StandardCharsets`**: converter apelido e mensagem para UTF-8.
* **`java.util.*`** (`Scanner`, `Set`, `Map`): leitura do teclado, lista de pares e tabela de emojis.

Uma `Thread` separada fica recebendo mensagens enquanto a principal lê o teclado.

### Go

* **`bufio`**: buffer utilizado na comunicação UDP.
* **`fmt`**: padrão de formatação do Go.
* **`net`**: implementação de sockets de Go.
* **`strings`**: manipulação de string das mensagens.
* **`sync`**: controle entre threads para atualização da lista de pares.

## 5. Exemplo de Uso

```text
Chat iniciado na porta 5002 como "bia"
Comandos: <texto> | /emoji <código> | /url <link> | /echo | /sair
oi ana
[ana] oi bia, tudo bem?
[ana] 😀
/url https://utfpr.edu.br
/echo
* /127.0.0.1:5001 está ativo
/sair
```
