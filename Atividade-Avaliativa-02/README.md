# Atividade 2 – Sockets UDP em Java

Questão 01: Augusto Maccagnan Mendes · Questão 02: Victórya Carolina Guimarães da Luz

Requisito: JDK 11 ou superior. Nenhuma biblioteca externa é necessária. Cada programa roda em um terminal diferente, dentro da pasta da sua questão.

## Questão 1 – Chat P2P

```
cd questao_01
java ChatUDP.java ana 5001
java ChatUDP.java bia 5002 127.0.0.1:5001
```

Detalhes em `questao_01/README.md`.

## Questão 2 – Upload de arquivos

```
cd questao_02
java ServidorUDP.java
java ClienteUDP.java
```

O protocolo está especificado em `questao_02/README.md`.
