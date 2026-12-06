# Chat P2P via UDP - Questão 01

**Autor:** Augusto Maccagnan Mendes

**Data de criação:** 25/11/2026

## 1. Como Compilar

***Requisito: Ter o JDK instalado.***

```
javac *.java
```

Ou, caso o makefile esteja disponível:

```
make
```

## 2. Como Executar

Não há servidor: cada participante é um par (peer). Abra um terminal para cada pessoa.

```
java ChatUDP.java <apelido> <porta> [host:porta ...]
```

- `<apelido>`: de 1 a 64 bytes.
- `<porta>`: porta UDP local onde o par recebe mensagens.
- `[host:porta ...]`: pares que já se conhece (opcional).

Quem recebe uma mensagem guarda o endereço do remetente, então basta um lado conhecer o outro:

**Terminal 1:** `java ChatUDP.java ana 5001`

**Terminal 2:** `java ChatUDP.java bia 5002 127.0.0.1:5001`

Com mais pessoas, cada nova pessoa informa o endereço de quem já está no chat.

## 3. Formato da Mensagem

| Campo        | Tamanho          |
|--------------|------------------|
| tipo         | 1 byte           |
| tam_apl      | 1 byte           |
| apelido      | tam_apl (1 a 64) bytes |
| tam_msg      | 1 byte           |
| mensagem     | tam_msg (0 a 255) bytes |

Tipos: `1` mensagem normal, `2` emoji, `3` URL, `4` ECHO.

**ECHO:** quem recebe um ECHO devolve exatamente o mesmo pacote para quem enviou. Quando o ECHO volta com o próprio apelido, o programa mostra que aquele par está ativo.

**Emoji:** é enviado o código (ex.: `:)`) e quem recebe mostra o ícone correspondente (😀). Códigos: `:)` `:(` `:D` `;)` `<3` `:O`.

## 4. Bibliotecas Usadas

Apenas bibliotecas padrão do Java SE:

* **`java.net.*`** (`DatagramSocket`, `DatagramPacket`, `InetSocketAddress`): envio e recebimento de datagramas UDP.
* **`java.io.*`** (`DataOutputStream`, `DataInputStream`, `ByteArray*Stream`): montar e separar os campos da mensagem em bytes.
* **`java.nio.charset.StandardCharsets`**: converter apelido e mensagem para UTF-8.
* **`java.util.*`** (`Scanner`, `Set`, `Map`): leitura do teclado, lista de pares e tabela de emojis.

Uma `Thread` separada fica recebendo mensagens enquanto a principal lê o teclado.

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
