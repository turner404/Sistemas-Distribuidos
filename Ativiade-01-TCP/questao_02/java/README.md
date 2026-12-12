# Sistema de Arquivos TCP (Protocolo Binário) - Questão 02

**Descrição:** Documentação para a versão de protocolo binário que suporta manipulação nativa de bytes para upload e download de arquivos, implementada dentro do pacote `questao_02`.

**Autor:** Desenvolvedor (Assistente)

**Data de criação:** 05/10/2026

**Datas de atualização:** 05/10/2026

## 1. Como Compilar

1. Abra um terminal e navegue até o diretório onde os arquivos `.java` estão.
Compile ambos os arquivos simultaneamente executando:
    
    ```
    javac *.java
    ```

2. Ou caso makefile esteja disponível

    ```
    make
    ```

## 2. Como Executar

A execução também deve ocorrer a partir do diretório pai, referenciando a classe através de seu *Fully Qualified Name* (nome com o pacote). É necessário rodar o servidor em um terminal e o cliente em outro.

**No Terminal 1 (Servidor):**
```bash
java ServidorTCP.java
```
*(Ele criará automaticamente a pasta `servidor_arquivos` e um arquivo de log chamado `servidor.log`)*

**No Terminal 2 (Cliente):**
```bash
java ClienteTCP.java
```
*(Ele criará automaticamente a pasta `cliente_arquivos` de onde os uploads e downloads serão gerenciados).*

## 3. Bibliotecas Usadas

Este projeto emprega apenas componentes padrão do Java SE, focando na manipulação pura de fluxos de bytes e não exigindo `.jar` externos.

* **`java.io.*`**: Essencial pela leitura e escrita baseadas em pacotes de bytes (`DataInputStream.readByte()`, `DataOutputStream.writeByte()`, `FileInputStream`, `FileOutputStream`).
* **`java.net.*`**: Para criar e gerir os Soquetes TCP (`Socket`, `ServerSocket`).
* **`java.nio.charset.StandardCharsets`**: Para forçar a conversão de *Strings* (nomes de arquivo) para um array de bytes puramente UTF-8 de forma segura durante a serialização na rede.
* **`java.util.logging.*`**: Usada exclusivamente no Servidor para gravar eventos (`FileHandler`, `Logger`, `Level`) num arquivo de texto físico em vez de imprimir apenas no console.
* **`java.util.Scanner`**: Captura as digitações do usuário no terminal do cliente.

## 4. Exemplo de Uso

Ao iniciar o `ClienteTCP`, certifique-se de colocar algum arquivo dentro da pasta `cliente_arquivos` gerada, caso queira testar o comando `ADDFILE`.

Exemplo de sessão:

```text
Comandos: ADDFILE <nome> | DELETE <nome> | GETFILESLIST | GETFILE <nome> | EXIT
> ADDFILE foto.png
Status da operação: SUCCESS

> GETFILESLIST
Status da operação: SUCCESS
Ficheiros armazenados no servidor (1):
 - foto.png

> GETFILE foto.png
Status da operação: SUCCESS
Download concluído: 1048576 bytes recebidos com sucesso.

> DELETE foto.png
Status da operação: SUCCESS

> EXIT
```