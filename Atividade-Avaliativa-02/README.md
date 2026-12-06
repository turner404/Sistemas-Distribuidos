# Atividade 2 – Sockets UDP

Questão 01 (Java): Augusto Maccagnan Mendes · Questão 02 (Go): Victórya Carolina Guimarães da Luz

Cada programa roda em um terminal diferente, dentro da pasta da sua questão.

## Questão 01 – Chat P2P (Java)

Requisito: JDK 11 ou superior.

```
cd questao_01
java ChatUDP.java ana 5001
java ChatUDP.java bia 5002 127.0.0.1:5001
```

Detalhes em `questao_01/README.md`.

## Questão 02 – Upload de arquivos (Go)

Requisito: Go 1.22 ou superior.

```
cd questao_02
go run ./servidor
go run ./cliente
```

O protocolo está especificado em `questao_02/README.md`.
