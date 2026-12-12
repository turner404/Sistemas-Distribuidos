// Cliente do chat P2P via UDP.
//
// Uso: go run cliente.go <apelido> <porta_udp> [servidor_tcp]
//
//	ex: go run cliente.go alice 5001
//	    go run cliente.go bob 5002 127.0.0.1:9000
//
// Formato da mensagem UDP:
//
//	tipo(1 byte) | tam_apl(1 byte) | apelido(1-64 bytes) | tam_msg(1 byte) | mensagem(0-255 bytes)
//
// Tipos: 1 = normal, 2 = emoji, 3 = URL, 4 = ECHO
//
// Comandos: /lista  /echo <apelido>  /sair
// Emoji (opcional d): digite um atalho como :feliz: e ele é enviado como tipo 2.
package main

import (
	"bufio"
	"fmt"
	"net"
	"os"
	"strings"
	"sync"
	"time"
)

var emojis = map[string]string{
	":feliz:":   "😀",
	":triste:":  "😢",
	":rindo:":   "😂",
	":coracao:": "❤️",
	":joia:":    "👍",
}

func codificar(tipo byte, apelido, msg string) []byte {
	b := []byte{tipo, byte(len(apelido))}
	b = append(b, apelido...)
	b = append(b, byte(len(msg)))
	b = append(b, msg...)
	return b
}

func decodificar(b []byte) (tipo byte, apelido, msg string, ok bool) {
	if len(b) < 2 {
		return
	}
	tipo = b[0]
	tamApl := int(b[1])
	if tipo < 1 || tipo > 4 || tamApl < 1 || tamApl > 64 || len(b) < 3+tamApl {
		return
	}
	apelido = string(b[2 : 2+tamApl])
	tamMsg := int(b[2+tamApl])
	if len(b) < 3+tamApl+tamMsg {
		return
	}
	msg = string(b[3+tamApl : 3+tamApl+tamMsg])
	ok = true
	return
}

func enviar(udp *net.UDPConn, endereco string, pacote []byte) {
	destino, err := net.ResolveUDPAddr("udp", endereco)
	if err != nil {
		return
	}
	udp.WriteToUDP(pacote, destino)
}

func main() {
	if len(os.Args) < 3 {
		fmt.Println("uso: go run cliente.go <apelido> <porta_udp> [servidor_tcp]")
		return
	}
	apelido, porta := os.Args[1], os.Args[2]
	servidor := "127.0.0.1:9000"
	if len(os.Args) > 3 {
		servidor = os.Args[3]
	}
	if len(apelido) < 1 || len(apelido) > 64 {
		fmt.Println("o apelido deve ter de 1 a 64 bytes")
		return
	}

	endLocal, _ := net.ResolveUDPAddr("udp", ":"+porta)
	udp, err := net.ListenUDP("udp", endLocal)
	if err != nil {
		fmt.Println("erro UDP:", err)
		return
	}
	tcp, err := net.Dial("tcp", servidor)
	if err != nil {
		fmt.Println("erro TCP:", err)
		return
	}
	defer tcp.Close()
	leitorTCP := bufio.NewReader(tcp)
	writerTCP := bufio.NewWriter(tcp)
	fmt.Fprintf(writerTCP, "%s %s\n", porta, apelido)
	writerTCP.Flush()

	resp, _ := leitorTCP.ReadString('\n')
	if strings.TrimSpace(resp) != "OK" {
		fmt.Println("servidor recusou o apelido (inválido ou já em uso)")
		return
	}

	var mu sync.Mutex
	pares := map[string]string{}

	go func() {
		for {

			fmt.Fprintln(tcp, "LISTA")

			novos := map[string]string{}
			for {
				linha, err := leitorTCP.ReadString('\n')
				if err != nil {
					fmt.Println("conexão com o servidor encerrada")
					os.Exit(1)
				}
				linha = strings.TrimSpace(linha)
				if linha == "" {
					break
				}
				p := strings.SplitN(linha, " ", 2)
				novos[p[1]] = p[0]
			}
			mu.Lock()
			pares = novos
			mu.Unlock()
			time.Sleep(2 * time.Second)
		}
	}()

	go func() {
		buf := make([]byte, 1024)
		for {
			n, origem, err := udp.ReadFromUDP(buf)
			if err != nil {
				return
			}
			tipo, nick, msg, ok := decodificar(buf[:n])
			if !ok {
				continue
			}
			if tipo == 4 {
				if nick == apelido {
					fmt.Printf("<%s está ativo>\n", msg)
				} else {
					udp.WriteToUDP(buf[:n], origem)
				}
				continue
			}
			fmt.Printf("[%s] %s\n", nick, msg)
		}
	}()

	fmt.Println("Conectado como", apelido, "- comandos: /lista, /echo <apelido>, /sair")
	entrada := bufio.NewScanner(os.Stdin)
	for entrada.Scan() {
		linha := strings.TrimSpace(entrada.Text())
		switch {
		case linha == "":
			continue
		case linha == "/sair":
			return
		case linha == "/lista":
			mu.Lock()
			for nome, end := range pares {
				fmt.Println(nome, end)
			}
			mu.Unlock()
		case strings.HasPrefix(linha, "/echo "):
			alvo := strings.TrimSpace(strings.TrimPrefix(linha, "/echo "))
			mu.Lock()
			end, existe := pares[alvo]
			mu.Unlock()
			if !existe {
				fmt.Println("apelido não encontrado")
				continue
			}
			enviar(udp, end, codificar(4, apelido, alvo))
		default:
			tipo, msg := byte(1), linha
			if e, existe := emojis[linha]; existe {
				tipo, msg = 2, e
			} else if strings.HasPrefix(linha, "http://") || strings.HasPrefix(linha, "https://") {
				tipo = 3
			}
			if len(msg) > 255 {
				fmt.Println("mensagem muito longa (máximo 255 bytes)")
				continue
			}
			pacote := codificar(tipo, apelido, msg)
			mu.Lock()
			for nome, end := range pares {
				if nome != apelido {
					enviar(udp, end, pacote)
				}
			}
			mu.Unlock()
		}
	}
}
