# Upload de Arquivos via UDP - Questão 02

**Autora:** Victórya Carolina Guimarães da Luz

**Data de criação:** 25/11/2026


Implementação em **Go**. O chat da Questão 01 foi feito em Java.

## 1. Como Compilar

***Requisito: Ter o Go 1.22 ou superior instalado.***

Dentro da pasta `questao_02`:

```
go build -o servidor_udp ./servidor
go build -o cliente_udp ./cliente
```

(No Windows, use `servidor_udp.exe` e `cliente_udp.exe`.)

## 2. Como Executar

**No Terminal 1 (Servidor):**
```
go run ./servidor
```
*(Cria a pasta `servidor_arquivos` e o arquivo de log `servidor.log`. Aguarde "Servidor UDP iniciado na porta 6000".)*

**No Terminal 2 (Cliente):**
```
go run ./cliente [ip do servidor]
```
*(Padrão: 127.0.0.1. Cria a pasta `cliente_arquivos`; coloque nela os arquivos a enviar.)*

## 3. Protocolo

Todo pacote do cliente começa com o **tipo** (1 byte) e o **número de sequência** (4 bytes, big-endian). Os números são inteiros sem sinal em big-endian (ordem de rede), o que é compatível com `writeInt`/`writeLong` do Java e com `struct.pack('>I')` do Python, então clientes e servidores de outras linguagens conseguem conversar com este.

```
INICIO (tipo 1): [1 B tipo][4 B seq=0][1 B tam nome][nome][8 B tamanho do arquivo]
DADOS  (tipo 2): [1 B tipo][4 B seq=1..N][até 1024 B do arquivo]
FIM    (tipo 3): [1 B tipo][4 B seq=N+1][20 B SHA-1 do arquivo]

ACK    (tipo 4, servidor -> cliente): [1 B tipo][4 B seq][1 B status]
       status: 1 = OK, 2 = ERRO
```

O tamanho do bloco de DADOS não precisa ser enviado: é o tamanho do datagrama menos 5 bytes.

**Fluxo (pare-e-espere):**

```
Cliente                                   Servidor
   | --- INICIO (seq 0, nome, tamanho) --->  |  abre nome.part
   | <-------------- ACK 0 OK ------------   |
   | --- DADOS (seq 1, 1024 B) ----------->  |  grava + atualiza SHA-1
   | <-------------- ACK 1 OK ------------   |
   |                 ...                     |
   | --- FIM (seq N+1, SHA-1) ------------>  |  compara SHA-1
   | <------------ ACK N+1 OK/ERRO -------   |  OK: renomeia; ERRO: apaga
```

- O cliente só envia o próximo pacote depois de receber o ACK do atual.
- Se o ACK não chega em 1 segundo, o cliente reenvia o pacote (até 5 vezes).
- Se o servidor recebe um pacote repetido (o ACK anterior se perdeu), ele não grava de novo, só confirma de novo.
- O arquivo é gravado como `nome.part` e só vira `nome` se o SHA-1 conferir.
- O servidor guarda uma transferência por endereço de origem, então mais de um cliente pode enviar ao mesmo tempo.

## 4. Opcionais Feitos

- **a) Log:** `servidor.log` registra início e fim de cada transferência com horário, nome, tamanho, origem e resultado do checksum.
- **c) Barra de estado:** o cliente mostra o percentual enviado e quantos bytes faltam.
- **d) Transferências simultâneas:** cada cliente (endereço) tem seu próprio estado no servidor.

## 5. Bibliotecas Usadas

Apenas a biblioteca padrão do Go:

* **`net`** (`ListenUDP`, `ReadFromUDP`, `WriteToUDP`, `SetReadDeadline`): comunicação UDP e tempo limite para esperar o ACK.
* **`encoding/binary`**: montar e ler os campos numéricos dos pacotes em big-endian.
* **`crypto/sha1`**: cálculo do SHA-1.
* **`os`**, **`io`**, **`path/filepath`**: ler e gravar os arquivos, renomear o `.part` e tirar caminhos do nome recebido.
* **`log`**: log do servidor na tela e em `servidor.log`.
* **`bufio`**, **`strings`**: leitura dos comandos do teclado.

## 6. Exemplo de Uso

Testado com arquivos de texto e binários de 0 B, 100 B, 4 KiB e 4 MiB, e com dois clientes enviando ao mesmo tempo.

```text
Comandos: UPLOAD <nome> | EXIT
> UPLOAD foto.png
Enviado: 100% (4194304 de 4194304 bytes, faltam 0)
Status da operação: SUCCESS (checksum confere)

Comandos: UPLOAD <nome> | EXIT
> EXIT
```

Log do servidor:

```text
2026/11/25 15:41:42 INICIO arquivo=foto.png tamanho=4194304 origem=127.0.0.1:50427
2026/11/25 15:41:43 FIM arquivo=foto.png tamanho=4194304 origem=127.0.0.1:50427 checksum=OK
```
