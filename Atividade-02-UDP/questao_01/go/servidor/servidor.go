// Servidor TCP que mantém a lista de pessoas ativas no chat (opcionais a, b e c).
//
// Protocolo (texto, uma linha por mensagem):
//
//	cliente -> servidor : "<porta_udp> <apelido>\n"   (registro, 1ª linha)
//	servidor -> cliente : "OK\n" ou "ERRO\n"          (ERRO = apelido inválido ou já em uso)
//	cliente -> servidor : "LISTA\n"                   (pedido da lista, a cada 2s)
//	servidor -> cliente : "<endereco_udp> <apelido>\n" para cada ativo, terminando com uma linha vazia
//
package main

import (
	"bufio"
	"fmt"
	"net"
	"strings"
	"sync"
)

var (
	mu     sync.Mutex
	ativos = map[string]string{}
)

func main() {
	ln, err := net.Listen("tcp", ":9000")
	if err != nil {
		fmt.Println("erro:", err)
		return
	}
	fmt.Println("Servidor TCP na porta 9000")
	for {
		conn, err := ln.Accept()
		if err != nil {
			continue
		}
		go atender(conn)
	}
}

func atender(conn net.Conn) {
	fmt.Println("Atendendo conexão de", conn.RemoteAddr())
	defer conn.Close()
	leitor := bufio.NewReader(conn)

	linha, err := leitor.ReadString('\n')
	if err != nil {
		fmt.Println("erro lendo registro:", err)
		return
	}

	partes := strings.SplitN(strings.TrimSpace(linha), " ", 2)
	if len(partes) != 2 || len(partes[1]) < 1 || len(partes[1]) > 64 {
		fmt.Fprintln(conn, "ERRO")
		return
	}
	porta, apelido := partes[0], partes[1]
	ip, _, _ := net.SplitHostPort(conn.RemoteAddr().String())
	endereco := net.JoinHostPort(ip, porta)

	mu.Lock()
	_, existe := ativos[apelido]
	if !existe {
		ativos[apelido] = endereco
	}
	mu.Unlock()
	if existe {
		fmt.Fprintln(conn, "ERRO")
		return
	}
	fmt.Fprintln(conn, "OK")
	fmt.Println("entrou:", apelido, endereco)

	defer func() {
		mu.Lock()
		delete(ativos, apelido)
		mu.Unlock()
		fmt.Println("saiu:", apelido)
	}()

	for {
		if _, err := leitor.ReadString('\n'); err != nil {
			return
		}
		var resposta strings.Builder
		mu.Lock()
		for nome, end := range ativos {
			resposta.WriteString(end + " " + nome + "\n")
		}
		mu.Unlock()
		resposta.WriteString("\n")
		conn.Write([]byte(resposta.String()))
	}
}
