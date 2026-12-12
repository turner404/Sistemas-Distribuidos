# Sistema Cliente-Servidor TCP de Arquivos

## 1. Como Compilar

***Requisito: Ter o JDK instalado.***

1. Abra um terminal e navegue até o diretório onde os arquivos `.java` estão.
Compile ambos os arquivos simultaneamente executando:

    ```
    javac *.java
    ```

2. Ou caso makefile esteja disponível

    ```
    make
    ```

Isso gerará os respectivos arquivos `.class` em seu diretório.

## 2. Como Executar

O processo exige dois terminais distintos, pois o Servidor precisa estar em execução antes que o Cliente tente se conectar.

**No Terminal 1 (Servidor):**
```
java ServidorTCP.java
```
*(Aguarde aparecer "Servidor iniciado na porta 12345")*

**No Terminal 2 (Cliente):**
```
java ClienteTCP.java
```
*(O terminal exibirá a indicação para a inserção de comandos indicando um `>`)*

## 3. Bibliotecas Usadas

O projeto foi construído inteiramente com bibliotecas nativas do Java SE, não necessitando de downloads de bibliotecas de terceiros:

*   **`java.io.*`** (Servidor e Cliente): Manipulação de Input/Output Streams (`DataInputStream`, `DataOutputStream`) para leitura/escrita TCP em formato UTF e gerenciamento de diretórios do Sistema Operacional (`File`).
*   **`java.net.Socket`** e **`java.net.ServerSocket`**: Infraestrutura da camada de rede TCP para escuta de portas e estabelecimento da comunicação cliente/servidor.
*   **`java.util.*`** (`HashMap`, `Map`, `Scanner`): `HashMap` foi usado no lado do servidor para armazenar e buscar as contas cadastradas. O `Scanner` foi usado no cliente para capturar os comandos via teclado.
*   **`java.security.*`** (`MessageDigest`, `NoSuchAlgorithmException`): Usadas especificamente pelo cliente para aplicar a função criptográfica de hash SHA-512 na senha em texto plano antes da transmissão.

## 4. Exemplo de Uso

Uma vez que o Servidor e o Cliente estejam rodando, digite os comandos na janela do `ClienteTCP`. O cliente tratará o comando `CONNECT` aplicando o hash na senha automaticamente.

Exemplo de sessão:

```text
> CONNECT admin, password
Resposta: SUCCESS

> PWD
Resposta: /caminho/completo/do/seu/diretorio/atual

> GETFILES
Total de itens: 2
 - documento.pdf
 - imagem.png

> CHDIR src
Resposta: SUCCESS

> EXIT
```