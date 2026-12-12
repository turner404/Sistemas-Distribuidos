# Atividade 2 – Sockets UDP

Questão 01 (Java): Augusto Maccagnan Mendes · Questão 02 (Go): Victórya Carolina Guimarães da Luz

Cada programa roda em um terminal diferente, dentro da pasta da sua questão.

## Requisitos

- JDK 11 ou superior.
- Go 1.22 ou superior.

## Questão 01 – Chat P2P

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
java ./cliente/Cliente.java bia 5002 127.0.0.1:5001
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
go run ./cliente/cliente.go bia 5002 127.0.0.1:5001
```

mais detalhes em `questao_01/README.md`

## Questão 02 – Upload de arquivos

O protocolo está especificado em `questao_02/PROTOCOLO.md`.

### Go

*Arquivo deve estar disponível na pasta **/cliente_arquivos** para que ele consiga transferir*

```
cd questao_02/go
go run ./servidor/servidor.go
go run ./cliente/cliente.go 
```

### Java

*Arquivo deve estar disponível na raiz do Cliente para que ele consiga transferir*

```
cd questao_02/java
java ./servidor/servidor.go
go run ./cliente/cliente.go 
```